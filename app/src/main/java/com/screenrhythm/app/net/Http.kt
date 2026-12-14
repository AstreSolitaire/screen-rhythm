package com.screenrhythm.app.net

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class HttpResponse(val code: Int, val body: String)

/** 轻量 HTTP 客户端，避免为了一次 GET 引入完整网络框架。 */
class HttpClient(
    private val userAgent: String = "ScreenRhythm/1.0 (Android)"
) {
    fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Int = 20_000
    ): HttpResponse = request("GET", url, headers, null, timeoutMs)

    fun postJson(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Int = 60_000
    ): HttpResponse = request("POST", url, headers, body, timeoutMs)

    private fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
        timeoutMs: Int
    ): HttpResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = timeoutMs.coerceAtMost(30_000)
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept", "*/*")
            headers.forEach { (key, value) -> setRequestProperty(key, value) }
        }

        if (body != null) {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }

        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { input ->
                val charset = conn.contentType
                    ?.substringAfter("charset=", "")
                    ?.substringBefore(";")
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                val reader = if (charset != null) {
                    InputStreamReader(input, charset)
                } else {
                    InputStreamReader(input, Charsets.UTF_8)
                }
                BufferedReader(reader).readText()
            } ?: ""
            HttpResponse(code, text)
        } finally {
            conn.disconnect()
        }
    }
}
