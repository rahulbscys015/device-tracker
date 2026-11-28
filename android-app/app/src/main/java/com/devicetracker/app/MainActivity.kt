package com.devicetracker.app

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        updateStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        val baseUrl = findViewById<EditText>(R.id.inputBaseUrl)
        val deviceId = findViewById<EditText>(R.id.inputDeviceId)
        val deviceToken = findViewById<EditText>(R.id.inputDeviceToken)
        val status = findViewById<TextView>(R.id.statusText)

        baseUrl.setText(prefs.baseUrl)
        deviceId.setText(prefs.deviceId)
        deviceToken.setText(prefs.deviceToken)

        findViewById<Button>(R.id.btnSave).setOnClickListener {
            prefs.baseUrl = baseUrl.text.toString()
            prefs.deviceId = deviceId.text.toString()
            prefs.deviceToken = deviceToken.text.toString()
            if (!prefs.isConfigured()) {
                status.text = "Status: fill all fields"
                return@setOnClickListener
            }
            prefs.trackingEnabled = true
            requestNeededPermissions()
            ContextCompat.startForegroundService(this, Intent(this, TrackerService::class.java))
            status.text = "Status: tracking started"
        }

        findViewById<Button>(R.id.btnStop).setOnClickListener {
            prefs.trackingEnabled = false
            stopService(Intent(this, TrackerService::class.java))
            status.text = "Status: tracking stopped"
        }

        findViewById<Button>(R.id.btnAdmin).setOnClickListener {
            val cn = ComponentName(this, AdminReceiver::class.java)
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, cn)
                putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Allow Device Tracker to lock the device when you send a LOCK command.")
            }
            startActivity(intent)
        }

        updateStatus()
        if (prefs.trackingEnabled && prefs.isConfigured()) {
            requestNeededPermissions()
            ContextCompat.startForegroundService(this, Intent(this, TrackerService::class.java))
        }
    }

    private fun requestNeededPermissions() {
        val perms = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms += Manifest.permission.POST_NOTIFICATIONS
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms += Manifest.permission.BLUETOOTH_CONNECT
            perms += Manifest.permission.BLUETOOTH_SCAN
        }
        val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) permLauncher.launch(missing.toTypedArray())
        // Background location must be requested separately on Android 10+ after foreground is granted.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val bg = Manifest.permission.ACCESS_BACKGROUND_LOCATION
            if (ContextCompat.checkSelfPermission(this, bg) != PackageManager.PERMISSION_GRANTED) {
                permLauncher.launch(arrayOf(bg))
            }
        }
    }

    private fun updateStatus() {
        val status = findViewById<TextView>(R.id.statusText)
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = dpm.isAdminActive(ComponentName(this, AdminReceiver::class.java))
        status.text = "Status: ${if (prefs.trackingEnabled) "enabled" else "stopped"} | configured=${prefs.isConfigured()} | admin=$admin"
    }
}
