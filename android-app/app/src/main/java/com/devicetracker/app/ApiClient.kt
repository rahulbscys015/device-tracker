package com.devicetracker.app

import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

class ApiClient(private val baseUrl: String, private val deviceId: String, private val deviceToken: String) {

    fun heartbeat(lat: Double?, lng: Double?, accuracy: Float?, battery: Int?, network: String?, signals: JSONObject? = null): JSONObject {
        val body = JSONObject().apply {
            if (lat != null && lng != null) {
                put("lat", lat)
                put("lng", lng)
                if (accuracy != null) put("accuracy", accuracy.toDouble())
            }
            if (battery != null) put("battery", battery)
            if (network != null) put("network", network)
            if (signals != null) put("signals", signals)
        }
        return JSONObject(post("/api/devices/$deviceId/heartbeat", body))
    }

    fun pendingCommands(): List<JSONObject> {
        val res = JSONObject(get("/api/devices/$deviceId/commands/pending"))
        val arr = res.optJSONArray("commands") ?: return emptyList()
        return (0 until arr.length()).map { arr.getJSONObject(it) }
    }

    fun ack(commandId: String, result: String) {
        post("/api/devices/$deviceId/commands/$commandId/ack", JSONObject().put("result", result))
    }

    private fun get(path: String): String = request("GET", path, null)
    private fun post(path: String, body: JSONObject): String = request("POST", path, body.toString())

    private fun request(method: String, path: String, body: String?): String {
        val conn = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 15000
        conn.readTimeout = 15000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("x-device-token", deviceToken)
        if (body != null) {
            conn.doOutput = true
            conn.outputStream.bufferedWriter().use { it.write(body) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use(BufferedReader::readText) ?: ""
        conn.disconnect()
        if (code !in 200..299) throw RuntimeException("HTTP $code: $text")
        return text
    }
}
