package com.bxc.voidline.data

import com.bxc.voidline.data.ai.Http
import com.bxc.voidline.data.cloud.WebDavBackup
import com.bxc.voidline.data.cloud.WebDavClient
import com.bxc.voidline.data.cloud.WebDavException
import com.bxc.voidline.data.model.*
import com.bxc.voidline.data.repo.BxcStore
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.Base64

/** In-memory WebDAV server: enough of PROPFIND/MKCOL/PUT/GET to exercise the client. */
class WebDavBackupTest {
    private lateinit var server: HttpServer
    private val files = sortedMapOf<String, ByteArray>()
    private val dirs = sortedSetOf("/dav")
    private var puts = 0
    private val auth = "Basic " + Base64.getEncoder().encodeToString("ana:app-pass".toByteArray())

    @Before fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/dav") { ex ->
            val path = ex.requestURI.path.trimEnd('/')
            val body = ex.requestBody.readBytes()
            fun send(code: Int, out: ByteArray = ByteArray(0)) { ex.sendResponseHeaders(code, if (out.isEmpty()) -1 else out.size.toLong()); if (out.isNotEmpty()) ex.responseBody.use { it.write(out) } else ex.close() }
            if (ex.requestHeaders.getFirst("Authorization") != auth) { send(401); return@createContext }
            when (ex.requestMethod) {
                "MKCOL" -> if (path in dirs) send(405) else if (path.substringBeforeLast('/') in dirs) { dirs += path; send(201) } else send(409)
                "PUT" -> if (path.substringBeforeLast('/') in dirs) { files[path] = body; puts++; send(201) } else send(409)
                "GET" -> files[path]?.let { send(200, it) } ?: send(404)
                "PROPFIND" -> if (path !in dirs) send(404) else {
                    val kids = (dirs.filter { it.substringBeforeLast('/') == path } + files.keys.filter { it.substringBeforeLast('/') == path })
                    val xml = "<d:multistatus xmlns:d=\"DAV:\">" + (listOf(path) + kids).joinToString("") { "<d:response><d:href>$it/</d:href></d:response>" } + "</d:multistatus>"
                    send(207, xml.toByteArray())
                }
                else -> send(405)
            }
        }
        server.start()
    }
    @After fun stop() = server.stop(0)

    private fun dav(pass: String = "app-pass") = WebDavClient(Http(), "http://127.0.0.1:${server.address.port}/dav", "ana", pass)

    private fun asset(id: String, uri: String?) = Asset(id, "p-1", "t$id", AssetType.PHOTO, ArtKind.LAKE, "r", "JPG", "/", "2026-12-12 10:0$id", false,
        listOf(AssetVersion("$id-v0", "Original", AssetOrigin.CAPTURE, null, createdAt = "now", uri = uri)), isMock = uri == null, uri = uri)

    @Test fun backupIsIncrementalAndRestoreAddsOnlyMissing() {
        val project = Project("p-1", "Viaje", "", "", "", "", ArtKind.LAKE)
        val assets = listOf(asset("1", "content://1"), asset("2", "content://2"), asset("3", null))
        val b = WebDavBackup(dav())
        val r1 = b.backup("BXC-AAAA1111", listOf(project), assets, { "bytes-$it".toByteArray() })
        assertEquals(2, r1.uploaded)
        val r2 = b.backup("BXC-AAAA1111", listOf(project), assets, { "bytes-$it".toByteArray() })
        assertEquals(0, r2.uploaded); assertEquals(2, r2.skipped)
        assertEquals(listOf("BXC-AAAA1111"), b.listBackups())
        assertEquals(2, b.manifestInfo("BXC-AAAA1111")!!.second) // mock asset excluded

        val saved = mutableListOf<String>()
        val res = b.restore("BXC-AAAA1111", setOf("1")) { name, data, _ -> saved += "$name=${String(data)}"; "content://restored/$name" }
        assertEquals(listOf("2-v0.jpg=bytes-content://2"), saved)
        assertEquals("content://restored/2-v0.jpg", res.assets.single().uri)

        val store = BxcStore(projects = emptyList(), assets = listOf(asset("1", "content://1")))
        store.importRestored(res.projects, res.assets)
        assertEquals(2, store.assets.value.size)
        assertEquals("Viaje", store.projects.value.single().name)
    }

    @Test fun wrongPasswordIsClearError() {
        val e = assertThrows(WebDavException::class.java) { WebDavBackup(dav("bad")).listBackups() }
        assertEquals(401, e.code)
    }
}
