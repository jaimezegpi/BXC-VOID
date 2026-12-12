package com.bxc.voidline.data

import com.bxc.voidline.data.ai.*
import com.bxc.voidline.data.model.*
import com.bxc.voidline.data.repo.BxcStore
import com.bxc.voidline.data.repo.MockData
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class StoreTest {
    @Test fun derivedVersionKeepsOriginal() {
        val s = BxcStore()
        val before = s.asset("a-2")!!
        s.addDerivedVersion("a-2", "Atmosphere", "Pinokio", "ComfyUI", mapOf("x" to "1"), "now")
        val after = s.asset("a-2")!!
        assertEquals(before.original, after.original)
        assertEquals(before.versions.size + 1, after.versions.size)
        assertEquals(AssetOrigin.AI_DERIVED, after.versions.last().origin)
        assertEquals(after.versions[after.versions.size - 2].id, after.versions.last().parentVersionId)
    }

    @Test fun captureGoesToActiveContext() {
        val s = BxcStore()
        val p = s.projects.value.first()
        s.setContext(WorkContext.InProject(p))
        val a = s.addCapture(AssetType.PHOTO, ArtKind.LAKE, null, "now")
        assertEquals(p.id, a.projectId)
        assertTrue(a.isMock)
        s.setContext(WorkContext.FreeSpace)
        assertNull(s.addCapture(AssetType.PHOTO, ArtKind.LAKE, "content://x", "now").projectId)
    }

    @Test fun installIdIsRandom() {
        assertNotEquals(BxcStore().installId, BxcStore().installId)
    }

    @Test fun pluginInstallAndRollback() {
        val s = BxcStore()
        assertEquals(ManifestCheck.Valid, s.install(MockData.catalog[2]))
        assertTrue(s.installed.value.any { it.manifest.id == "community.cine.looks" })
        s.rollback("bxc.lens.classic")
        assertEquals("1.1.0", s.installed.value.first { it.manifest.id == "bxc.lens.classic" }.manifest.version)
    }

    @Test fun nativeCommunityPluginRejected() {
        val r = BxcStore().install(MockData.catalog.last())
        assertTrue(r is ManifestCheck.Invalid)
        assertEquals(3, (r as ManifestCheck.Invalid).reasons.size)
    }
}

class VersionTest {
    @Test fun compare() {
        assertTrue(compareVersions("1.10.0", "1.9.9") > 0)
        assertEquals(0, compareVersions("1.0", "1.0.0"))
        assertTrue(compareVersions("0.1.0", "0.2.0") < 0)
    }
}

class AiHubTest {
    private fun adapter(info: ProviderInfo) = MockAiAdapter(info, stepDelayMs = 0)

    @Test fun keyRequired() = runTest {
        val r = adapter(AiProviders.openai).testConnection(AiProviders.defaultConfig(AiProviders.openai))
        assertTrue(r is ConnectionResult.Error)
        val ok = adapter(AiProviders.openai).testConnection(AiProviders.defaultConfig(AiProviders.openai).copy(apiKeyRef = "ks:openai"))
        assertTrue(ok is ConnectionResult.Ok)
    }

    @Test fun pollinationsNeedsNoKey() = runTest {
        val r = adapter(AiProviders.pollinations).testConnection(AiProviders.defaultConfig(AiProviders.pollinations))
        assertTrue(r is ConnectionResult.Ok)
    }

    @Test fun pinokioMustBeLan() = runTest {
        val a = adapter(AiProviders.pinokio)
        assertTrue(a.testConnection(AiProviders.defaultConfig(AiProviders.pinokio)) is ConnectionResult.Ok)
        assertTrue(a.testConnection(AiProviders.defaultConfig(AiProviders.pinokio).copy(endpoint = "http://my.public.host:42000")) is ConnectionResult.Error)
    }

    @Test fun cloudJobNeedsConsent() = runTest {
        val req = AiJobRequest("openai", AiCapability.ENHANCE, "a-1")
        val cfg = AiProviders.defaultConfig(AiProviders.openai).copy(apiKeyRef = "k")
        assertEquals(AiJobState.FAILED, adapter(AiProviders.openai).run(req, cfg).toList().last().state)
        val ok = adapter(AiProviders.openai).run(req, cfg.copy(consentGiven = true)).toList()
        assertEquals(AiJobState.DONE, ok.last().state)
        assertTrue(ok.zipWithNext().all { (a, b) -> b.progress >= a.progress })
    }

    @Test fun unsupportedCapabilityFails() = runTest {
        val req = AiJobRequest("pollinations", AiCapability.VIDEO_TO_VIDEO, "a-1")
        val cfg = AiProviders.defaultConfig(AiProviders.pollinations).copy(consentGiven = true)
        assertEquals(AiJobState.FAILED, adapter(AiProviders.pollinations).run(req, cfg).toList().last().state)
    }
}

class PersistenceTest {
    @Test fun firstLaunchSeedsAndKeepsInstallId() = kotlinx.coroutines.test.runTest {
        val mem = com.bxc.voidline.data.repo.MemoryPersistence()
        val s1 = BxcStore(persistence = mem, scope = this)
        s1.restore()
        assertEquals(MockData.projects.size, mem.projects.size)
        assertEquals(MockData.assets.size, mem.assets.size)
        val id = s1.installId
        val s2 = BxcStore(persistence = mem, scope = this)
        s2.restore()
        assertEquals(id, s2.installId)
    }

    @Test fun changesAreWrittenThroughAndRestored() = kotlinx.coroutines.test.runTest {
        val mem = com.bxc.voidline.data.repo.MemoryPersistence()
        val s1 = BxcStore(persistence = mem, scope = this)
        s1.restore()
        val p = s1.createProject("Corto noir")
        s1.setContext(WorkContext.InProject(p))
        val a = s1.addCapture(AssetType.PHOTO, ArtKind.CITY, "content://real/1", "2026-12-12 19:00")
        s1.addDerivedVersion(a.id, "Mejorar", "OpenAI Images", "gpt-image-1", emptyMap(), "2026-12-12 19:01")
        s1.toggleFavorite(a.id)
        s1.setEnabled("bxc.lens.classic", false)
        testScheduler.advanceUntilIdle()

        val s2 = BxcStore(projects = emptyList(), assets = emptyList(), persistence = mem, scope = this)
        s2.restore()
        val restored = s2.asset(a.id)!!
        assertEquals(2, restored.versions.size)
        assertTrue(restored.favorite)
        assertEquals(p.id, restored.projectId)
        assertEquals(p.id, (s2.context.value as WorkContext.InProject).project.id)
        assertFalse(s2.installed.value.first { it.manifest.id == "bxc.lens.classic" }.enabled)
    }
}
