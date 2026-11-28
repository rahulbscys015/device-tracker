package com.example.devicetracker

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import org.json.JSONObject
import kotlin.concurrent.thread

/**
 * MVP skeleton: periodically sends heartbeat and polls commands.
 * Production: use ForegroundService + FusedLocationProvider + FCM + WorkManager.
 */
class TrackerService : Service() {
    private var running = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (running) return START_STICKY
        running = true
        val baseUrl = intent?.getStringExtra("baseUrl") ?: return START_NOT_STICKY
        val deviceId = intent.getStringExtra("deviceId") ?: return START_NOT_STICKY
        val deviceToken = intent.getStringExtra("deviceToken") ?: return START_NOT_STICKY
        val api = ApiClient(baseUrl, deviceToken, deviceId)

        thread {
            while (running) {
                try {
                    // TODO: replace with real location/battery/network providers.
                    api.heartbeat(null, null, null, "unknown")
                    val pending = JSONObject(api.pendingCommands()).optJSONArray("commands")
                    if (pending != null) {
                        for (i in 0 until pending.length()) {
                            val cmd = pending.getJSONObject(i)
                            val type = cmd.optString("type")
                            val id = cmd.optString("id")
                            val result = handleCommand(type, cmd.optJSONObject("payload"))
                            api.ack(id, result)
                        }
                    }
                } catch (e: Exception) {
                    Log.w("TrackerService", "tick failed", e)
                }
                Thread.sleep(60_000)
            }
        }
        return START_STICKY
    }

    private fun handleCommand(type: String, payload: JSONObject?): String {
        return when (type) {
            "RING" -> { Log.i("TrackerService", "RING requested"); "ring:todo" }
            "LOCK" -> { Log.i("TrackerService", "LOCK requested - requires DevicePolicyManager/MDM"); "lock:requires-mdm" }
            "MESSAGE" -> { Log.i("TrackerService", "MESSAGE: ${payload?.optString("text")}"); "message:todo" }
            "MARK_LOST" -> { Log.i("TrackerService", "Marked lost"); "marked-lost" }
            else -> "unsupported"
        }
    }

    override fun onDestroy() { running = false; super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null
}
