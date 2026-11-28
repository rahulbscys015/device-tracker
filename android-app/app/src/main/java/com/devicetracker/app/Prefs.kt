package com.devicetracker.app

import android.content.Context

class Prefs(context: Context) {
    private val p = context.getSharedPreferences("device_tracker", Context.MODE_PRIVATE)

    var baseUrl: String
        get() = p.getString("baseUrl", "") ?: ""
        set(v) = p.edit().putString("baseUrl", v.trim().trimEnd('/')).apply()

    var deviceId: String
        get() = p.getString("deviceId", "") ?: ""
        set(v) = p.edit().putString("deviceId", v.trim()).apply()

    var deviceToken: String
        get() = p.getString("deviceToken", "") ?: ""
        set(v) = p.edit().putString("deviceToken", v.trim()).apply()

    var trackingEnabled: Boolean
        get() = p.getBoolean("trackingEnabled", false)
        set(v) = p.edit().putBoolean("trackingEnabled", v).apply()

    fun isConfigured(): Boolean = baseUrl.isNotBlank() && deviceId.isNotBlank() && deviceToken.isNotBlank()
}
