package com.bxc.voidline.data

import com.bxc.voidline.data.model.*
import com.bxc.voidline.data.plugins.PluginCatalog
import com.bxc.voidline.data.repo.MockData
import com.bxc.voidline.data.updates.sha256Hex
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Checks the catalog published in /plugins: valid manifests and hashes that match the packages. */
class OfficialCatalogTest {
    private val dir = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
        .map { File(it, "plugins/bxc-plugins.json") }.first { it.exists() }.parentFile

    @Test fun officialCatalogIsConsistent() {
        val repo = MockData.repositories.first { it.id == "r-off" }
        val c = PluginCatalog()
        val url = c.catalogUrl(repo.url, repo.catalogPath)!!
        assertEquals("https://raw.githubusercontent.com/jaimezegpi/BXC-VOID/HEAD/plugins/bxc-plugins.json", url)
        val list = c.parseCatalog(File(dir, "bxc-plugins.json").readText(), url, repo)
        assertTrue(list.size >= 2)
        list.forEach { m ->
            assertEquals(ManifestCheck.Valid, validateManifest(m, MockData.APP_VERSION))
            assertEquals(PluginTrust.OFFICIAL, m.trust)
            val rel = m.packageUrl!!.removePrefix("https://raw.githubusercontent.com/jaimezegpi/BXC-VOID/HEAD/plugins/")
            val pkg = File(dir, rel)
            assertEquals("hash de ${m.id}", m.sha256, sha256Hex(pkg.readBytes()))
            val content = c.parseContent(pkg.readText(), m.id)
            assertTrue(content.lensProfiles.isNotEmpty() || content.directorPresets.isNotEmpty())
        }
    }
}
