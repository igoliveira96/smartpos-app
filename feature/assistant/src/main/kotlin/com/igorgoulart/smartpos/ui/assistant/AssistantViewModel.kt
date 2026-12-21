package com.igorgoulart.smartpos.ui.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.igorgoulart.smartpos.core.ui.R
import com.igorgoulart.smartpos.data.SessionExpiredException
import com.igorgoulart.smartpos.data.StoreUnit
import com.igorgoulart.smartpos.data.assistant.AssistantDataSource
import com.igorgoulart.smartpos.data.remote.ApiException
import com.igorgoulart.smartpos.ui.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

const val ASSISTANT_MESSAGE_LIMIT = 2000

data class ChatMessage(val text: String, val fromUser: Boolean)

data class AssistantUiState(
    val ownerId: String? = null,
    val unit: StoreUnit? = null,
    val open: Boolean = false,
    val messages: List<ChatMessage> = emptyList(),
    val composer: String = "",
    val sending: Boolean = false,
    val error: UiText? = null,
    val completedRequests: Int = 0
) {
    val canClear: Boolean
        get() = open && !sending && (messages.isNotEmpty() || composer.isNotEmpty() || error != null)

    val canSend: Boolean
        get() = open && unit != null && !sending &&
            composer.isNotBlank() && composer.trim().length <= ASSISTANT_MESSAGE_LIMIT
}

@HiltViewModel
class AssistantViewModel @Inject constructor(private val source: AssistantDataSource) : ViewModel() {
    private val current = MutableStateFlow(AssistantUiState())
    val state = current.asStateFlow()
    private var request: Job? = null
    private var generation = 0

    fun bindContext(ownerId: String?, unit: StoreUnit?) {
        val activeUnit = unit?.takeIf { ownerId != null && it.active }
        if (current.value.ownerId == ownerId && current.value.unit?.id == activeUnit?.id) {
            current.value = current.value.copy(unit = activeUnit)
            return
        }
        generation++
        request?.cancel()
        current.value = AssistantUiState(ownerId = ownerId, unit = activeUnit)
    }

    fun open() {
        if (current.value.unit != null) current.value = current.value.copy(open = true)
    }

    fun close() {
        current.value = current.value.copy(open = false)
    }

    fun edit(text: String) {
        current.value = current.value.copy(composer = text)
    }

    fun clearConversation() {
        val previous = current.value
        if (!previous.canClear) return
        current.value = previous.copy(messages = emptyList(), composer = "", error = null)
    }

    fun send() {
        val previous = current.value
        val unitId = previous.unit?.id ?: return
        if (!previous.canSend) return
        val message = previous.composer.trim()
        val requestGeneration = generation
        current.value = previous.copy(
            messages = previous.messages + ChatMessage(message, fromUser = true),
            composer = "",
            sending = true,
            error = null
        )
        request = viewModelScope.launch {
            try {
                val result = source.chat(unitId, message)
                if (generation == requestGeneration) {
                    current.value = current.value.copy(
                        messages = current.value.messages + ChatMessage(result.answer, fromUser = false)
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: IOException) {
                if (generation == requestGeneration) {
                    current.value = current.value.copy(error = errorFor(exception))
                }
            } finally {
                if (generation == requestGeneration) {
                    current.value = current.value.copy(
                        sending = false,
                        completedRequests = current.value.completedRequests + 1
                    )
                }
            }
        }
    }

    private fun errorFor(exception: IOException): UiText = UiText(
        when (exception) {
            is SessionExpiredException -> R.string.session_expired
            is ApiException -> when (exception.status) {
                400 -> R.string.assistant_invalid_request
                401 -> R.string.session_expired
                403 -> R.string.data_forbidden
                404 -> R.string.assistant_unit_unavailable
                else -> R.string.assistant_uncertain_outcome
            }
            else -> R.string.assistant_uncertain_outcome
        }
    )
}
