package com.bxc.voidline.data

import com.bxc.voidline.data.ai.*
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.net.InetSocketAddress
import java.util.Base64

class PinokioAdapterTest {
    private var server: HttpServer? = null
    private val bodies = mutableMapOf<String, String>()
    @After fun stop() { server?.stop(0) }

    /** Fake JPEG: SOI + SOF0 with 1200x900. */
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xC0.toByte(), 0, 17, 8, (900 shr 8).toByte(), (900 and 0xFF).toByte(), (1200 shr 8).toByte(), (1200 and 0xFF).toByte(), 3) + ByteArray(20)

    private fun serve(routes: Map<String, (String) -> Pair<Int, ByteArray>>): String {
        val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        s.createContext("/") { ex ->
            val path = ex.requestURI.path
            val body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
            bodies[path] = body
            val h = routes.entries.firstOrNull { path.startsWith(it.key) }?.value
            val (code, out) = h?.invoke(body) ?: (404 to ByteArray(0))
            ex.sendResponseHeaders(code, if (out.isEmpty()) -1 else out.size.toLong()); if (out.isNotEmpty()) ex.responseBody.use { it.write(out) } else ex.close()
        }
        s.start(); server = s
        return "http://127.0.0.1:${s.address.port}"
    }

    @Test fun helpers() {
        assertEquals(1200 to 900, PinokioAdapter.jpegSize(jpeg))
        assertEquals(1024 to 768, PinokioAdapter.fit(1200, 900))
        assertNull(PinokioAdapter.jpegSize(ByteArray(10)))
        val g = PinokioAdapter.comfyGraph("m.safetensors", "p", "in.jpg", 512 to 512, 7, 0.5f).toString()
        assertTrue(g.contains("\"LoadImage\"") && g.contains("\"denoise\":0.5") && g.contains("\"seed\":7"))
        assertTrue(PinokioAdapter.comfyGraph("m", "p", null, 512 to 512, 7, 1f).toString().contains("EmptyLatentImage"))
    }

    @Test fun a1111Img2ImgWithFixedSeed() = runTest {
        val png = byteArrayOf(1, 2, 3)
        val base = serve(mapOf(
            "/sdapi/v1/sd-models" to { _ -> 200 to "[{\"title\":\"m\"}]".toByteArray() },
            "/sdapi/v1/img2img" to { _ -> 200 to "{\"images\":[\"${Base64.getEncoder().encodeToString(png)}\"]}".toByteArray() },
        ))
        val a = PinokioAdapter(pollMs = 1)
        val cfg = AiProviders.defaultConfig(AiProviders.pinokio).copy(endpoint = base)
        assertTrue(a.testConnection(cfg, null) is ConnectionResult.Ok)
        val ups = a.run(AiJobRequest("pinokio", AiCapability.STYLE, "x", mapOf("seed" to "42"), prompt = "noir film", input = jpeg, rawPrompt = true), cfg, null).toList()
        assertEquals(AiJobState.DONE, ups.last().state)
        assertArrayEquals(png, ups.last().output)
        val sent = bodies["/sdapi/v1/img2img"]!!
        assertTrue(sent.contains("\"seed\":42") && sent.contains("init_images") && sent.contains("\"width\":1024") && sent.contains("noir film"))
        assertEquals(listOf(base to LocalImageApp.A1111), a.scan(base))
    }

    @Test fun comfyFlow() = runTest {
        var polls = 0
        val base = serve(mapOf(
            "/system_stats" to { _ -> 200 to "{\"system\":{}}".toByteArray() },
            "/object_info/CheckpointLoaderSimple" to { _ -> 200 to "{\"CheckpointLoaderSimple\":{\"input\":{\"required\":{\"ckpt_name\":[[\"sdxl.safetensors\"]]}}}}".toByteArray() },
            "/upload/image" to { _ -> 200 to "{\"name\":\"bxc_input.jpg\",\"subfolder\":\"\",\"type\":\"input\"}".toByteArray() },
            "/prompt" to { _ -> 200 to "{\"prompt_id\":\"abc\"}".toByteArray() },
            "/history/abc" to { _ -> polls++; 200 to (if (polls < 2) "{}" else "{\"abc\":{\"outputs\":{\"8\":{\"images\":[{\"filename\":\"BXC_1.png\",\"subfolder\":\"\",\"type\":\"output\"}]}}}}").toByteArray() },
            "/view" to { _ -> 200 to byteArrayOf(9, 9) },
        ))
        val a = PinokioAdapter(pollMs = 1)
        val cfg = AiProviders.defaultConfig(AiProviders.pinokio).copy(endpoint = base)
        val ok = a.testConnection(cfg, null)
        assertTrue(ok.toString(), ok is ConnectionResult.Ok)
        val ups = a.run(AiJobRequest("pinokio", AiCapability.ENHANCE, "x", prompt = "sharpen", input = jpeg, rawPrompt = true), cfg, null).toList()
        assertEquals(ups.last().message, AiJobState.DONE, ups.last().state)
        assertArrayEquals(byteArrayOf(9, 9), ups.last().output)
        assertTrue(bodies["/prompt"]!!.contains("sdxl.safetensors") && bodies["/prompt"]!!.contains("bxc_input.jpg"))
    }

    @Test fun refusesPublicHosts() = runTest {
        val cfg = AiProviders.defaultConfig(AiProviders.pinokio).copy(endpoint = "http://8.8.8.8:7860")
        assertTrue(PinokioAdapter().testConnection(cfg, null) is ConnectionResult.Error)
        assertEquals(AiJobState.FAILED, PinokioAdapter().run(AiJobRequest("pinokio", AiCapability.GENERATE, "x", prompt = "a"), cfg, null).toList().last().state)
    }
}
