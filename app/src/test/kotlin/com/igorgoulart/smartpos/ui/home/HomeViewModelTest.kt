package com.igorgoulart.smartpos.ui.home

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igorgoulart.smartpos.data.HomeData
import com.igorgoulart.smartpos.data.HomeDataSource
import com.igorgoulart.smartpos.data.Session
import com.igorgoulart.smartpos.data.StoreUnit
import com.igorgoulart.smartpos.data.UnitSelectionStore
import com.igorgoulart.smartpos.data.UserProfile
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val owner = ViewModelStore()
    private val sessions = MutableStateFlow<Session?>(session("ana@example.com"))
    private val selections = MemorySelections()
    private val data = HomeData(
        UserProfile("user-1", "Ana Martins", "ana@example.com", true),
        listOf(StoreUnit("unit-1", "Loja Centro", "CTR", true), StoreUnit("unit-2", "Loja Norte", "NRT", true))
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        owner.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun `restores selected unit belonging to authenticated user`() = runTest {
        selections.write(data.profile.id, "unit-2")
        val model = model { data }
        val state = model.state.first { !it.loading }
        assertEquals("unit-2", state.selectedUnitId)
    }

    @Test
    fun `revoked selection is replaced by an available linked unit`() = runTest {
        selections.write(data.profile.id, "revoked-unit")
        val model = model { data }
        assertEquals("unit-1", model.state.first { !it.loading }.selectedUnitId)
        assertEquals("unit-1", selections.read(data.profile.id))
        model.selectUnit("not-linked")
        assertEquals("unit-1", model.state.value.selectedUnitId)
    }

    @Test
    fun `logout clears profile and units while preserving account scoped preference`() = runTest {
        val model = model { data }
        model.state.first { !it.loading }
        model.selectUnit("unit-2")
        sessions.value = null
        val state = model.state.first { it.profile == null }
        assertTrue(state.units.isEmpty())
        assertNull(state.selectedUnit)
        assertEquals("unit-2", selections.read("user-1"))
        assertNull(selections.read("other-user"))
    }

    @Test
    fun `temporary refresh failure preserves loaded profile and selection`() = runTest {
        var fail = false
        val model = model { if (fail) throw IOException("offline") else data }
        model.state.first { !it.loading }
        model.selectUnit("unit-2")
        fail = true
        model.refresh()
        val state = model.state.first { it.error != null }
        assertEquals(data.profile, state.profile)
        assertEquals("unit-2", state.selectedUnitId)
        assertTrue(!state.loading && !state.refreshing)
    }

    @Test
    fun `late response after logout cannot restore another session home`() = runTest {
        val response = CompletableDeferred<HomeData>()
        val model = model { response.await() }
        sessions.value = null
        response.complete(data)
        val state = model.state.first { !it.loading }
        assertNull(state.profile)
        assertTrue(state.units.isEmpty())
    }

    @Test
    fun `empty assignment clears saved selection`() = runTest {
        selections.write(data.profile.id, "unit-2")
        val model = model { data.copy(units = emptyList()) }
        val state = model.state.first { !it.loading }
        assertNull(state.selectedUnit)
        assertNull(selections.read(data.profile.id))
        assertNull(state.error)
    }

    private fun model(source: HomeDataSource): HomeViewModel = ViewModelProvider(
        owner, viewModelFactory { initializer { HomeViewModel(sessions, source, selections) } }
    )[HomeViewModel::class.java]

    private class MemorySelections : UnitSelectionStore {
        private val values = mutableMapOf<String, String?>()
        override fun read(userId: String): String? = values[userId]
        override fun write(userId: String, unitId: String?) { values[userId] = unitId }
    }

    companion object {
        private fun session(email: String) = Session(email, "access", "refresh", Long.MAX_VALUE - 60_000, Long.MAX_VALUE)
    }
}
