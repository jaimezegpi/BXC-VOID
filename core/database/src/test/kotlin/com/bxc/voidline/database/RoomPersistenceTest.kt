package com.bxc.voidline.database

import androidx.test.core.app.ApplicationProvider
import com.bxc.voidline.data.model.*
import com.bxc.voidline.data.repo.BxcStore
import com.bxc.voidline.data.repo.MockData
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoomPersistenceTest {
    private lateinit var db: BxcDatabase

    @Before fun open() { db = BxcDatabase.inMemory(ApplicationProvider.getApplicationContext()) }
    @After fun close() { db.close() }

    @Test fun emptyDatabaseLoadsNull() = runTest {
        assertNull(RoomPersistence(db).load())
    }

    @Test fun roundTripKeepsVersionsAndParams() = runTest {
        val p = RoomPersistence(db)
        MockData.projects.forEach { p.saveProject(it) }
        MockData.assets.forEach { p.saveAsset(it) }
        val snap = p.load()!!
        assertEquals(MockData.projects.map { it.id }, snap.projects.map { it.id })
        val a1 = snap.assets.first { it.id == MockData.assets[0].id }
        assertEquals(MockData.assets[0].versions, a1.versions)
        assertEquals("70%", a1.versions[1].params["intensidad"])
    }

    @Test fun originalVersionIsNeverOverwritten() = runTest {
        val p = RoomPersistence(db)
        val a = MockData.assets[1]
        p.saveAsset(a)
        val tampered = a.copy(versions = listOf(a.original.copy(label = "MODIFICADO")))
        p.saveAsset(tampered)
        assertEquals("Original", p.load()!!.assets.first().original.label)
    }

    @Test fun storeRestoresFromRoom() = runTest {
        val p = RoomPersistence(db)
        val s1 = BxcStore(persistence = p, scope = this)
        s1.restore()
        val a = s1.addCapture(AssetType.PHOTO, ArtKind.MOUNTAIN, "content://media/1", "2026-12-12 20:00")
        s1.addDerivedVersion(a.id, "Mejorar", "OpenAI Images", "gpt-image-2", mapOf("intensidad" to "50%"), "2026-12-12 20:01", "content://media/2")
        // Wait for the store's write-through jobs (Room runs them on its own threads).
        coroutineContext[kotlinx.coroutines.Job]!!.children.toList().forEach { it.join() }

        val s2 = BxcStore(projects = emptyList(), assets = emptyList(), persistence = p, scope = this)
        s2.restore()
        assertEquals(s1.installId, s2.installId)
        val r = s2.asset(a.id)!!
        assertEquals(2, r.versions.size)
        assertEquals("content://media/1", r.uri)
        assertEquals("content://media/2", r.versions[1].uri)
        assertFalse(r.isMock)
    }
}
