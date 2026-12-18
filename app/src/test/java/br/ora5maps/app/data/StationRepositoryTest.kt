package br.ora5maps.app.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.ora5maps.core.api.ApiError
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class StationRepositoryTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
        .allowMainThreadQueries().build()
    private val fakeOcm = FakeOcm()
    private val repo = StationRepository(db.stations()) { fakeOcm }
    private val a = testStation("ocm-1")
    private val b = testStation("ocm-2")
    private val manual = testStation("manual-x").copy(isManual = true)

    @After fun close() = db.close()

    @Test fun refreshKeepsFavoritesAndManual() = runTest {
        repo.addManual(manual); fakeOcm.result = listOf(a, b); repo.refresh("k"); repo.setFavorite(a.id, true)
        fakeOcm.result = listOf(a.copy(name = "novo")); repo.refresh("k")
        val all = repo.all().first()
        assertTrue(all.first { it.id == a.id }.isFavorite); assertEquals("novo", all.first { it.id == a.id }.name)
        assertTrue(all.any { it.id == manual.id }); assertFalse(all.any { it.id == b.id })
    }

    @Test fun badKeyKeepsCache() = runTest {
        fakeOcm.result = listOf(a); repo.refresh("k"); fakeOcm.error = ApiError.Unauthorized("Open Charge Map")
        assertEquals(RefreshResult.Unauthorized, repo.refresh("errada")); assertEquals(1, repo.all().first().size)
    }

    @Test fun noKey() = runTest { assertEquals(RefreshResult.NoKey, repo.refresh("")); assertEquals(0, fakeOcm.calls) }

    @Test fun offline() = runTest { fakeOcm.error = ApiError.Network(IOException()); assertEquals(RefreshResult.Offline, repo.refresh("k")) }

    @Test fun okCountsAndRoundTripsConnectors() = runTest {
        fakeOcm.result = listOf(a, b)
        assertEquals(RefreshResult.Ok(2), repo.refresh("k"))
        assertEquals(a.connectors, repo.all().first().first { it.id == a.id }.connectors)
    }

    @Test fun emptyResponseKeepsCache() = runTest {
        fakeOcm.result = listOf(a); repo.refresh("k"); fakeOcm.result = emptyList(); repo.refresh("k")
        assertEquals(1, repo.all().first().size)
    }
}
