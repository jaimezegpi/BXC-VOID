package com.bxc.voidline.data.ai

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class HttpResponse(val code: Int, val body: ByteArray, val contentType: String?) {
    val text: String get() = body.toString(Charsets.UTF_8)
    val ok: Boolean get() = code in 200..299
}

sealed interface Part {
    data class Field(val name: String, val value: String) : Part
    data class File(val name: String, val filename: String, val mime: String, val bytes: ByteArray) : Part
}

/**
 * Minimal blocking HTTP client on OkHttp (any method, including WebDAV PROPFIND/MKCOL).
 * Call from an IO dispatcher.
 */
open class Http(connectTimeoutMs: Long = 15_000, readTimeoutMs: Long = 180_000) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(connectTimeoutMs, TimeUnit.MILLISECONDS)
        .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
        .writeTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .build()

    open fun request(method: String, url: String, headers: Map<String, String> = emptyMap(), body: ByteArray? = null, contentType: String? = null): HttpResponse {
        val rb = when {
            body != null -> body.toRequestBody(contentType?.toMediaTypeOrNull())
            method in setOf("POST", "PUT", "PATCH", "PROPPATCH") -> ByteArray(0).toRequestBody(null)
            else -> null
        }
        val req = Request.Builder().url(url).method(method, rb).header("User-Agent", "BXC-Voidline/0.1")
        headers.forEach { (k, v) -> req.header(k, v) }
        client.newCall(req.build()).execute().use { r ->
            return HttpResponse(r.code, r.body?.bytes() ?: ByteArray(0), r.header("Content-Type"))
        }
    }

    fun get(url: String, headers: Map<String, String> = emptyMap()) = request("GET", url, headers)

    fun postJson(url: String, json: String, headers: Map<String, String> = emptyMap()) =
        request("POST", url, headers, json.toByteArray(Charsets.UTF_8), "application/json")

    fun postMultipart(url: String, parts: List<Part>, headers: Map<String, String> = emptyMap()): HttpResponse {
        val mb = MultipartBody.Builder().setType(MultipartBody.FORM)
        parts.forEach { p ->
            when (p) {
                is Part.Field -> mb.addFormDataPart(p.name, p.value)
                is Part.File -> mb.addFormDataPart(p.name, p.filename, p.bytes.toRequestBody(p.mime.toMediaType()))
            }
        }
        val body = mb.build()
        val buf = okio.Buffer().also { body.writeTo(it) }.readByteArray()
        return request("POST", url, headers, buf, body.contentType().toString())
    }
}
