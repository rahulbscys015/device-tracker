package com.devicetracker.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class TrackerService : Service() {
    companion object {
        const val CHANNEL_ID = "tracker_channel"
        const val CMD_CHANNEL_ID = "tracker_cmd_channel"
        const val NOTIF_ID = 1001
        private const val TAG = "TrackerService"
    }

    private lateinit var prefs: Prefs
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var running = false

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            try { doTick() } catch (e: Exception) { Log.w(TAG, "tick failed", e) }
            handler?.postDelayed(this, 60_000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIF_ID, buildStatusNotification("Tracking active"))
        if (running) return START_STICKY
        running = true
        thread = HandlerThread("tracker-loop").also { it.start() }
        handler = Handler(thread!!.looper)
        handler?.post(tick)
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        handler?.removeCallbacksAndMessages(null)
        thread?.quitSafely()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun doTick() {
        if (!prefs.isConfigured()) return
        val api = ApiClient(prefs.baseUrl, prefs.deviceId, prefs.deviceToken)
        val loc = getLocation()
        val battery = getBatteryPercent()
        val network = getNetworkType()
        val signals = getSignals()
        api.heartbeat(loc?.latitude, loc?.longitude, loc?.accuracy, battery, network, signals)
        val cmds = api.pendingCommands()
        for (cmd in cmds) {
            val id = cmd.optString("id")
            val type = cmd.optString("type")
            val payload = cmd.optJSONObject("payload")
            val result = handleCommand(type, payload)
            try { api.ack(id, result) } catch (e: Exception) { Log.w(TAG, "ack failed $id", e) }
        }
        updateNotification("Last heartbeat: ${java.time.Instant.now()}")
    }

    private fun handleCommand(type: String, payload: org.json.JSONObject?): String {
        return when (type) {
            "RING" -> { showCommandNotification("Ring requested", "Your device was requested to ring."); "rang" }
            "MESSAGE" -> {
                val text = payload?.optString("text").takeUnless { it.isNullOrBlank() } ?: "Message from dashboard"
                showCommandNotification("Device message", text)
                "message-shown"
            }
            "LOCK" -> {
                val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                val admin = ComponentName(this, AdminReceiver::class.java)
                if (dpm.isAdminActive(admin)) {
                    dpm.lockNow()
                    "locked"
                } else {
                    showCommandNotification("Lock requested", "Enable Device Admin in the app to allow lock.")
                    "lock-requires-admin"
                }
            }
            "MARK_LOST" -> { showCommandNotification("Device marked lost", "This device was marked as lost."); "marked-lost" }
            else -> "unsupported:$type"
        }
    }

    private fun getLocation(): Location? {
        try {
            val client = LocationServices.getFusedLocationProviderClient(this)
            val latch = CountDownLatch(1)
            var out: Location? = null
            val cts = CancellationTokenSource()
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                .addOnSuccessListener { out = it; latch.countDown() }
                .addOnFailureListener { latch.countDown() }
            latch.await(20, TimeUnit.SECONDS)
            if (out != null) return out
            // fallback lastLocation
            val latch2 = CountDownLatch(1)
            client.lastLocation.addOnSuccessListener { out = it; latch2.countDown() }
                .addOnFailureListener { latch2.countDown() }
            latch2.await(5, TimeUnit.SECONDS)
            return out
        } catch (e: SecurityException) {
            Log.w(TAG, "no location permission", e)
            return null
        } catch (e: Exception) {
            Log.w(TAG, "location failed", e)
            return null
        }
    }

    private fun getBatteryPercent(): Int? {
        val bm = getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager
        val v = bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return if (v in 0..100) v else null
    }

    private fun getNetworkType(): String {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val net = cm.activeNetwork ?: return "none"
        val caps = cm.getNetworkCapabilities(net) ?: return "unknown"
        return when {
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            else -> "other"
        }
    }

    private fun getSignals(): org.json.JSONObject {
        val s = org.json.JSONObject()
        try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager
            val info = wm.connectionInfo
            val ssid = info?.ssid?.replace("\"", "")?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
            if (ssid != null) s.put("wifiSsid", ssid)
            val rssi = info?.rssi
            if (rssi != null && rssi != -127) s.put("wifiRssi", rssi)
        } catch (_: Exception) {}
        try {
            val bt = (getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)?.adapter
            if (bt != null) {
                s.put("bluetoothEnabled", bt.isEnabled)
                if (bt.isEnabled) {
                    val bonded = try { bt.bondedDevices?.mapNotNull { it.name ?: it.address } ?: emptyList() } catch (_: SecurityException) { emptyList() }
                    s.put("bluetoothPairedCount", bonded.size)
                    if (bonded.isNotEmpty()) s.put("bluetoothPaired", org.json.JSONArray(bonded.take(10)))
                }
            }
        } catch (_: Exception) {}
        s.put("reportedAt", java.time.Instant.now().toString())
        return s
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Tracking", NotificationManager.IMPORTANCE_LOW))
            nm.createNotificationChannel(NotificationChannel(CMD_CHANNEL_ID, "Commands", NotificationManager.IMPORTANCE_HIGH))
        }
    }

    private fun buildStatusNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Device Tracker")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .build()

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildStatusNotification(text))
    }

    private fun showCommandNotification(title: String, text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        val n = NotificationCompat.Builder(this, CMD_CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        nm.notify((System.currentTimeMillis() % 100000).toInt(), n)
    }
}
