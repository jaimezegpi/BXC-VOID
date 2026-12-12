package com.bxc.voidline.data.ai

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

data class HttpResponse(val code: Int, val body: ByteArray, val contentType: String?) {
    val text: String get() = body.toString(Charsets.UTF_8)
    val ok: Boolean get() = code in 200..299
}

sealed interface Part {
    data class Field(val name: String, val value: String) : Part
    data class File(val name: String, val filename: String, val mime: String, val bytes: ByteArray) : Part
}

/** Minimal blocking HTTP client (HttpURLConnection). Call from an IO dispatcher. */
open class Http(private val connectTimeoutMs: Int = 15_000, private val readTimeoutMs: Int = 180_000) {

    open fun request(method: String, url: String, headers: Map<String, String> = emptyMap(), body: ByteArray? = null, contentType: String? = null): HttpResponse {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = connectTimeoutMs
            c.readTimeout = readTimeoutMs
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "BXC-Voidline/0.1")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                contentType?.let { c.setRequestProperty("Content-Type", it) }
                c.setFixedLengthStreamingMode(body.size)
                c.outputStream.use { it.write(body) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            return HttpResponse(code, bytes, c.contentType)
        } finally {
            c.disconnect()
        }
    }

    fun get(url: String, headers: Map<String, String> = emptyMap()) = request("GET", url, headers)

    fun postJson(url: String, json: String, headers: Map<String, String> = emptyMap()) =
        request("POST", url, headers, json.toByteArray(Charsets.UTF_8), "application/json")

    fun postMultipart(url: String, parts: List<Part>, headers: Map<String, String> = emptyMap()): HttpResponse {
        val boundary = "----bxc" + UUID.randomUUID().toString().replace("-", "")
        val out = ByteArrayOutputStream()
        fun w(s: String) = out.write(s.toByteArray(Charsets.UTF_8))
        parts.forEach { p ->
            w("--$boundary\r\n")
            when (p) {
                is Part.Field -> { w("Content-Disposition: form-data; name=\"${p.name}\"\r\n\r\n"); w(p.value); w("\r\n") }
                is Part.File -> {
                    w("Content-Disposition: form-data; name=\"${p.name}\"; filename=\"${p.filename}\"\r\n")
                    w("Content-Type: ${p.mime}\r\n\r\n"); out.write(p.bytes); w("\r\n")
                }
            }
        }
        w("--$boundary--\r\n")
        return request("POST", url, headers, out.toByteArray(), "multipart/form-data; boundary=$boundary")
    }
}
