package com.bxc.voidline.data

import com.bxc.voidline.data.ai.*
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress

class DomoAiAdapterTest {
    private lateinit var server: HttpServer
    private val calls = mutableListOf<Pair<String, String>>()
    private var polls = 0
    private var finalStatus = "SUCCESS"
    private val mp4 = byteArrayOf(0, 0, 0, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())
    private val base get() = "http://127.0.0.1:${server.address.port}"

    @Before fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex ->
            val body = String(ex.requestBody.readBytes())
            calls += (ex.requestMethod + " " + ex.requestURI.path) to body
            val auth = ex.requestHeaders.getFirst("Authorization")
            val path = ex.requestURI.path
            val (code, ct, out) = when {
                path == "/out.mp4" -> Triple(200, "video/mp4", mp4)
                auth != "Bearer domo-key" -> Triple(401, "application/json", """{"message":"Invalid API key"}""".toByteArray())
                path == "/v1/video/video2video" -> Triple(200, "application/json", """{"code":0,"data":{"task_id":"t-1"}}""".toByteArray())
                path == "/v1/tasks/t-1" -> {
                    polls++
                    val st = if (polls < 3) "PROCESSING" else finalStatus
                    Triple(200, "application/json", """{"code":0,"data":{"task_id":"t-1","status":"$st","credits":12,"output_videos":[{"url":"$base/out.mp4","width":1280,"height":720}]}}""".toByteArray())
                }
                else -> Triple(404, "application/json", """{"message":"not found"}""".toByteArray())
            }
            ex.responseHeaders.add("Content-Type", ct)
            ex.sendResponseHeaders(code, out.size.toLong())
            ex.responseBody.use { it.write(out) }
        }
        server.start()
    }

    @After fun stop() = server.stop(0)

    private fun cfg() = ProviderConfig("domoai", base, "illustration-v20", consentGiven = true)
    private fun req() = AiJobRequest("domoai", AiCapability.VIDEO_TO_VIDEO, "a-5", mapOf("seconds" to "3"), prompt = "1980s film look", input = mp4)

    @Test fun createsPollsAndDownloads() = runTest {
        val updates = DomoAiAdapter(pollMs = 0).run(req(), cfg(), "domo-key").toList()
        val done = updates.last()
        assertEquals(AiJobState.DONE, done.state)
        assertArrayEquals(mp4, done.output)
        assertTrue(done.message.contains("12 créditos"))
        val create = calls.first { it.first == "POST /v1/video/video2video" }.second
        assertTrue(create.contains("\"seconds\":3"))
        assertTrue(create.contains("\"model\":\"illustration-v20\""))
        assertTrue(create.contains("bytes_base64_encoded"))
        assertEquals(3, polls)
        assertTrue(updates.zipWithNext().all { (a, b) -> b.progress >= a.progress || b.state == AiJobState.DONE })
    }

    @Test fun failedTaskIsReported() = runTest {
        finalStatus = "FAILED"
        assertEquals(AiJobState.FAILED, DomoAiAdapter(pollMs = 0).run(req(), cfg(), "domo-key").toList().last().state)
    }

    @Test fun badKeyIsAuthError() = runTest {
        val r = DomoAiAdapter().testConnection(cfg(), "nope")
        assertEquals("AUTH", (r as ConnectionResult.Error).code)
        assertTrue(DomoAiAdapter().testConnection(cfg(), "domo-key") is ConnectionResult.Ok)
        val job = DomoAiAdapter(pollMs = 0).run(req(), cfg(), "nope").toList().last()
        assertTrue(job.message.startsWith("AUTH"))
    }

    @Test fun noConsentNoUpload() = runTest {
        DomoAiAdapter(pollMs = 0).run(req(), cfg().copy(consentGiven = false), "domo-key").toList()
        assertTrue(calls.isEmpty())
    }

    @Test fun legacyEndpointNormalized() {
        assertEquals("https://api.domoai.com", DomoAiAdapter().base("https://api.domoai.com/v1/video/video2video"))
    }
}
