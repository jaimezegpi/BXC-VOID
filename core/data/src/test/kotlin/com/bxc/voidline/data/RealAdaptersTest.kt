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
import java.util.Base64

class RealAdaptersTest {
    private lateinit var server: HttpServer
    private val seen = mutableListOf<Triple<String, Map<String, String>, ByteArray>>()
    private var status = 200
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3)
    private val base get() = "http://127.0.0.1:${server.address.port}"

    @Before fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex ->
            val body = ex.requestBody.readBytes()
            seen += Triple(ex.requestMethod + " " + ex.requestURI.toString(), ex.requestHeaders.mapValues { it.value.joinToString() }, body)
            val path = ex.requestURI.path
            val (ct, out) = when {
                status != 200 -> "application/json" to """{"error":{"message":"Incorrect API key provided"}}""".toByteArray()
                path.startsWith("/prompt/") -> "image/jpeg" to jpeg
                path.startsWith("/v1/models/") -> "application/json" to """{"id":"gpt-image-2"}""".toByteArray()
                path.startsWith("/v1/images/") -> "application/json" to """{"data":[{"b64_json":"${Base64.getEncoder().encodeToString(jpeg)}"}]}""".toByteArray()
                else -> "text/plain" to "no".toByteArray()
            }
            ex.responseHeaders.add("Content-Type", ct)
            ex.sendResponseHeaders(status, out.size.toLong())
            ex.responseBody.use { it.write(out) }
        }
        server.start()
    }

    @After fun stop() = server.stop(0)

    private fun pollCfg() = ProviderConfig("pollinations", "$base/prompt/", "default", consentGiven = true)
    private fun oaiCfg() = ProviderConfig("openai", "$base/v1", "gpt-image-2", consentGiven = true)

    @Test fun pollinationsGeneratesImage() = runTest {
        val updates = PollinationsAdapter().run(AiJobRequest("pollinations", AiCapability.GENERATE, "", prompt = "montaña al alba"), pollCfg()).toList()
        val done = updates.last()
        assertEquals(AiJobState.DONE, done.state)
        assertArrayEquals(jpeg, done.output)
        assertTrue(seen.single().first.startsWith("GET /prompt/monta%C3%B1a%20al%20alba?"))
    }

    @Test fun pollinationsNeedsPromptAndConsent() = runTest {
        val a = PollinationsAdapter()
        assertEquals(AiJobState.FAILED, a.run(AiJobRequest("pollinations", AiCapability.GENERATE, ""), pollCfg()).toList().last().state)
        assertEquals(AiJobState.FAILED, a.run(AiJobRequest("pollinations", AiCapability.GENERATE, "", prompt = "x"), pollCfg().copy(consentGiven = false)).toList().last().state)
        assertTrue(seen.isEmpty())
    }

    @Test fun openAiEditSendsMultipartWithKey() = runTest {
        val req = AiJobRequest("openai", AiCapability.ENHANCE, "a-1", input = jpeg, intensity = 0.9f)
        val done = OpenAiImagesAdapter().run(req, oaiCfg(), secret = "sk-test").toList().last()
        assertEquals(AiJobState.DONE, done.state)
        assertArrayEquals(jpeg, done.output)
        val (line, headers, body) = seen.single()
        assertEquals("POST /v1/images/edits", line)
        assertEquals("Bearer sk-test", headers["Authorization"])
        val text = String(body, Charsets.ISO_8859_1)
        assertTrue(Regex("name=\"model\"[\\s\\S]{0,60}?\r\n\r\ngpt-image-2").containsMatchIn(text))
        assertTrue(text.contains("name=\"image\"; filename=\"input.jpg\""))
        assertTrue(text.contains("strong effect"))
    }

    @Test fun openAiGenerateUsesJson() = runTest {
        val done = OpenAiImagesAdapter().run(AiJobRequest("openai", AiCapability.GENERATE, "", prompt = "ciudad noir"), oaiCfg(), "sk").toList().last()
        assertEquals(AiJobState.DONE, done.state)
        assertEquals("POST /v1/images/generations", seen.single().first)
        assertTrue(String(seen.single().third).contains("\"prompt\":\"ciudad noir\""))
    }

    @Test fun openAiErrorsAreMapped() = runTest {
        status = 401
        val r = OpenAiImagesAdapter().testConnection(oaiCfg(), "bad")
        assertEquals("AUTH", (r as ConnectionResult.Error).code)
        assertEquals("Incorrect API key provided", r.message)
        val job = OpenAiImagesAdapter().run(AiJobRequest("openai", AiCapability.ENHANCE, "a", input = jpeg), oaiCfg(), "bad").toList().last()
        assertEquals(AiJobState.FAILED, job.state)
        assertTrue(job.message.startsWith("AUTH"))
    }

    @Test fun openAiWithoutKeyNeverCallsNetwork() = runTest {
        assertTrue(OpenAiImagesAdapter().testConnection(oaiCfg(), null) is ConnectionResult.Error)
        assertEquals(AiJobState.FAILED, OpenAiImagesAdapter().run(AiJobRequest("openai", AiCapability.ENHANCE, "a", input = jpeg), oaiCfg(), null).toList().last().state)
        assertTrue(seen.isEmpty())
    }

    @Test fun legacyEndpointIsNormalized() {
        assertEquals("https://api.openai.com/v1", OpenAiImagesAdapter().base("https://api.openai.com/v1/images/edits"))
    }

    @Test fun removeRequiresTarget() {
        assertNull(AiPrompts.build(AiCapability.REMOVE, "  ", 0.5f))
        assertNotNull(AiPrompts.build(AiCapability.REMOVE, "el poste", 0.5f))
    }
}
