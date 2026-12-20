package com.igorgoulart.smartpos.ui.home

import com.igorgoulart.smartpos.ui.UiText
import com.igorgoulart.smartpos.core.ui.R
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.igorgoulart.smartpos.data.remote.ApiException
import com.igorgoulart.smartpos.data.HomeDataSource
import com.igorgoulart.smartpos.data.Session
import com.igorgoulart.smartpos.data.SessionExpiredException
import com.igorgoulart.smartpos.data.StoreUnit
import com.igorgoulart.smartpos.data.UnitSelectionStore
import com.igorgoulart.smartpos.data.UserProfile
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HomeUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val profile: UserProfile? = null,
    val units: List<StoreUnit> = emptyList(),
    val selectedUnitId: String? = null,
    val error: UiText? = null
) {
    val selectedUnit: StoreUnit? get() = units.firstOrNull { it.id == selectedUnitId }
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    sessions: StateFlow<Session?>,
    private val repository: HomeDataSource,
    private val selections: UnitSelectionStore
) : ViewModel() {
    private val current = MutableStateFlow(HomeUiState())
    private val refreshes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val state = current.asStateFlow()

    init {
        viewModelScope.launch {
            sessions.map { it?.email }.distinctUntilChanged().collectLatest { email ->
                current.value = HomeUiState(loading = email != null)
                if (email == null) return@collectLatest
                refreshes.onStart { emit(Unit) }.collectLatest {
                    load()
                }
            }
        }
    }

    fun refresh() {
        refreshes.tryEmit(Unit)
    }

    fun selectUnit(unitId: String) {
        val state = current.value
        val profile = state.profile ?: return
        val unit = state.units.firstOrNull { it.id == unitId && it.active } ?: return
        selections.write(profile.id, unit.id)
        current.update { it.copy(selectedUnitId = unit.id) }
    }

    private suspend fun load() {
        current.update { it.copy(loading = it.profile == null, refreshing = true, error = null) }
        try {
            val data = repository.load()
            val savedId = withContext(Dispatchers.IO) { selections.read(data.profile.id) }
            val state = current.value
            val preferred = state.selectedUnitId.takeIf { state.profile?.id == data.profile.id } ?: savedId
            val selected = data.units.firstOrNull { it.id == preferred } ?: data.units.firstOrNull()
            selections.write(data.profile.id, selected?.id)
            current.value = HomeUiState(profile = data.profile, units = data.units, selectedUnitId = selected?.id, loading = false)
        } catch (exception: IOException) {
            val message = when (exception) {
                is SessionExpiredException -> UiText(R.string.session_expired)
                is ApiException -> when (exception.status) {
                    401 -> UiText(R.string.session_validation_failed)
                    403 -> UiText(R.string.data_forbidden)
                    else -> UiText(R.string.home_load_failed)
                }
                else -> UiText(R.string.profile_refresh_failed)
            }
            current.update { it.copy(loading = false, refreshing = false, error = message) }
        }
    }
}
