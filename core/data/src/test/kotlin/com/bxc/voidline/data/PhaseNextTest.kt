package com.bxc.voidline.data

import com.bxc.voidline.data.model.*
import com.bxc.voidline.data.plugins.FetchResult
import com.bxc.voidline.data.plugins.PluginCatalog
import com.bxc.voidline.data.repo.BxcStore
import com.bxc.voidline.data.repo.MemoryPersistence
import com.bxc.voidline.data.updates.GitHubReleases
import com.bxc.voidline.data.updates.UpdateCheck
import com.bxc.voidline.data.updates.sha256Hex
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress

class PhaseNextTest {
    private lateinit var server: HttpServer
    private val routes = mutableMapOf<String, Pair<Int, String>>()
    private val base get() = "http://127.0.0.1:${server.address.port}"

    @Before fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex ->
            val (code, body) = routes[ex.requestURI.path] ?: (404 to "{}")
            val b = body.toByteArray()
            ex.sendResponseHeaders(code, b.size.toLong()); ex.responseBody.use { it.write(b) }
        }
        server.start()
    }
    @After fun stop() = server.stop(0)

    private val pkg = """{"lensProfiles":[{"id":"noir","name":"Noir 50","description":"Alto contraste","look":{"vignette":0.8,"grain":0.9,"tint":"#20000000"}}],
        |"directorPresets":[{"id":"doc","name":"Documental","sceneType":"Calle","fps":25}]}""".trimMargin()

    private fun catalog(hash: String) = """{"plugins":[{"id":"bxc.official.noir","name":"Noir Pack","version":"1.0.0","author":"BXC",
        |"category":"LENS_PROFILES","description":"d","minAppVersion":"0.1.0","permissions":[],"dependencies":[],"sha256":"$hash","package":"packages/noir.json"}]}""".trimMargin()

    private val repo get() = PluginRepository("r-off", "Off", "$base/plugins/bxc-plugins.json", "GitHub", PluginTrust.OFFICIAL, "", true, isMock = false)

    @Test fun catalogUrlMapping() {
        val c = PluginCatalog()
        assertEquals("https://raw.githubusercontent.com/o/r/HEAD/plugins/x.json", c.catalogUrl("https://github.com/o/r.git", "plugins/x.json"))
        assertEquals("https://gitlab.com/g/s/r/-/raw/HEAD/bxc-plugins.json", c.catalogUrl("https://gitlab.com/g/s/r", "bxc-plugins.json"))
        assertNull(c.catalogUrl("http://insecure.lan/repo", "x.json"))
    }

    @Test fun fetchVerifyAndInstall() = runTest {
        routes["/plugins/bxc-plugins.json"] = 200 to catalog(sha256Hex(pkg.toByteArray()))
        routes["/plugins/packages/noir.json"] = 200 to pkg
        val c = PluginCatalog()
        val list = (c.fetchCatalog(repo) as FetchResult.Ok).value
        assertEquals("$base/plugins/packages/noir.json", list.single().packageUrl)
        val text = (c.downloadPackage(list.single()) as FetchResult.Ok).value

        val mem = MemoryPersistence()
        val s = BxcStore(persistence = mem, scope = this); s.restore()
        assertEquals(ManifestCheck.Valid, s.installPackage(list.single(), text))
        val content = s.pluginContent.value
        assertEquals("bxc.official.noir/noir", content.lensProfiles.single().id)
        assertEquals(0.5f, content.lensProfiles.single().look!!.grain) // clamped
        assertEquals(25, content.directorPresets.single().fps)

        // survives restart
        testScheduler.advanceUntilIdle()
        val s2 = BxcStore(persistence = mem, scope = this); s2.restore()
        assertEquals("Noir Pack", s2.installed.value.first { it.manifest.id == "bxc.official.noir" }.manifest.name)
        assertEquals(1, s2.pluginContent.value.lensProfiles.size)

        s2.setEnabled("bxc.official.noir", false); testScheduler.advanceUntilIdle()
        assertTrue(s2.pluginContent.value.lensProfiles.isEmpty())
    }

    @Test fun tamperedPackageRejected() {
        routes["/plugins/bxc-plugins.json"] = 200 to catalog(sha256Hex("otro".toByteArray()))
        routes["/plugins/packages/noir.json"] = 200 to pkg
        val c = PluginCatalog()
        val m = (c.fetchCatalog(repo) as FetchResult.Ok).value.single()
        assertEquals("HASH", (c.downloadPackage(m) as FetchResult.Error).code)
    }

    private fun release(tag: String, pre: Boolean, draft: Boolean = false) =
        """{"tag_name":"$tag","name":"$tag","body":"Cambios $tag","prerelease":$pre,"draft":$draft,"published_at":"2026-12-12T10:00:00Z",
        |"assets":[{"name":"bxc-$tag.apk","size":123,"browser_download_url":"https://x/$tag.apk","digest":"sha256:ABCDEF"}]}""".trimMargin()

    @Test fun releasesChannelAndCompare() {
        routes["/repos/o/r/releases"] = 200 to "[${release("v0.3.0-beta", true)},${release("v0.2.0", false)},${release("v9.0.0", false, draft = true)}]"
        val g = GitHubReleases(apiBase = base)
        val stable = g.check("https://github.com/o/r", "0.1.0", includePrerelease = false) as UpdateCheck.Available
        assertEquals("0.2.0", stable.release.version)
        assertEquals("abcdef", stable.release.sha256)
        assertEquals("https://x/v0.2.0.apk", stable.release.apkUrl)
        val beta = g.check("https://github.com/o/r", "0.1.0", includePrerelease = true) as UpdateCheck.Available
        assertEquals("0.3.0", beta.release.version)
        assertTrue(g.check("https://github.com/o/r", "0.2.0", false) is UpdateCheck.UpToDate)
    }

    @Test fun releasesErrors() {
        val g = GitHubReleases(apiBase = base)
        assertEquals("NOT_FOUND", (g.check("https://github.com/o/none", "0.1.0", false) as UpdateCheck.Error).code)
        assertEquals("REPO", (g.check("https://gitlab.com/o/r", "0.1.0", false) as UpdateCheck.Error).code)
        routes["/repos/o/empty/releases"] = 200 to "[]"
        assertTrue(g.check("https://github.com/o/empty", "0.1.0", false) is UpdateCheck.UpToDate)
    }
}
