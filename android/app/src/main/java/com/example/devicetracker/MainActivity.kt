package com.example.devicetracker

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/**
 * MVP skeleton UI. Production: add proper auth, EncryptedSharedPreferences,
 * runtime permission flow, and FCM registration.
 */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = layoutInflater.inflate(R.layout.activity_main, null)
        setContentView(layout)

        val baseUrl = findViewById<EditText>(R.id.baseUrl)
        val deviceId = findViewById<EditText>(R.id.deviceId)
        val deviceToken = findViewById<EditText>(R.id.deviceToken)
        val status = findViewById<TextView>(R.id.status)

        findViewById<Button>(R.id.startTracking).setOnClickListener {
            val intent = Intent(this, TrackerService::class.java).apply {
                putExtra("baseUrl", baseUrl.text.toString())
                putExtra("deviceId", deviceId.text.toString())
                putExtra("deviceToken", deviceToken.text.toString())
            }
            startService(intent)
            status.text = "Tracking service started (scaffold)."
        }
    }
}
