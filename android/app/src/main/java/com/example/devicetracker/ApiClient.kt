package com.example.devicetracker

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class ApiClient(private val baseUrl: String, private val deviceToken: String, private val deviceId: String) {
    fun heartbeat(lat: Double?, lng: Double?, battery: Int?, network: String?) {
        val body = JSONObject().apply {
            if (lat != null && lng != null) { put("lat", lat); put("lng", lng) }
            if (battery != null) put("battery", battery)
            if (network != null) put("network", network)
        }
        post("/api/devices/$deviceId/heartbeat", body)
    }

    fun pendingCommands(): String = get("/api/devices/$deviceId/commands/pending")

    fun ack(commandId: String, result: String) {
        post("/api/devices/$deviceId/commands/$commandId/ack", JSONObject().put("result", result))
    }

    private fun post(path: String, body: JSONObject): String = request("POST", path, body.toString())
    private fun get(path: String): String = request("GET", path, null)

    private fun request(method: String, path: String, body: String?): String {
        val conn = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("x-device-token", deviceToken)
        if (body != null) {
            conn.doOutput = true
            conn.outputStream.use { it.write(body.toByteArray()) }
        }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        return stream.bufferedReader().readText()
    }
}
