package com.igorgoulart.smartpos.ui.assistant

import com.igorgoulart.smartpos.core.ui.R
import com.igorgoulart.smartpos.data.StoreUnit
import com.igorgoulart.smartpos.data.assistant.AssistantResponse
import com.igorgoulart.smartpos.data.remote.ApiException
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AssistantViewModelTest {
    private val unit = StoreUnit("unit-1", "Loja Centro", "CTR", true)

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun sendsOneRequestAndRetainsConversationOnReturn() = runTest {
        val pending = CompletableDeferred<AssistantResponse>()
        val calls = mutableListOf<Pair<String, String>>()
        val model = AssistantViewModel { id, message ->
            calls += id to message
            pending.await()
        }
        model.bindContext("user", unit)
        model.open()
        model.edit("  Estoque baixo?  ")
        model.send()
        model.edit("Outra pergunta")
        model.send()
        assertTrue(model.state.value.sending)
        assertEquals(listOf("unit-1" to "Estoque baixo?"), calls)
        pending.complete(AssistantResponse("Há dois produtos."))
        assertEquals(listOf(ChatMessage("Estoque baixo?", true), ChatMessage("Há dois produtos.", false)), model.state.value.messages)
        model.close()
        model.open()
        assertEquals("Outra pergunta", model.state.value.composer)
        assertEquals(2, model.state.value.messages.size)
    }

    @Test fun invalidInputAndMissingUnitPreventSubmission() = runTest {
        val model = AssistantViewModel { _, _ -> error("Unexpected request") }
        model.open()
        assertFalse(model.state.value.open)
        model.bindContext("user", unit)
        model.open()
        model.edit(" ")
        model.send()
        model.edit("x".repeat(2001))
        model.send()
        assertTrue(model.state.value.messages.isEmpty())
        assertFalse(model.state.value.canSend)
    }

    @Test fun accessDeniedAndUncertainOutcomeDoNotReplay() = runTest {
        var calls = 0
        val model = AssistantViewModel { _, _ ->
            if (++calls == 1) throw ApiException(403)
            throw IOException("timeout")
        }
        model.bindContext("user", unit)
        model.open()
        model.edit("Estoque?")
        model.send()
        assertEquals(R.string.data_forbidden, model.state.value.error?.resource)
        model.edit("Adicione 10 unidades")
        model.send()
        assertEquals(R.string.assistant_uncertain_outcome, model.state.value.error?.resource)
        model.close()
        model.open()
        assertEquals(2, calls)
        assertFalse(model.state.value.sending)
    }

    @Test fun clearingConversationPreservesContextAndDoesNotReplayRequests() = runTest {
        val pending = CompletableDeferred<AssistantResponse>()
        var calls = 0
        val model = AssistantViewModel { _, _ -> calls++; pending.await() }
        model.bindContext("user", unit)
        model.open()
        assertFalse(model.state.value.canClear)
        model.edit("Estoque?")
        model.send()
        model.edit("Unsent text")
        assertFalse(model.state.value.canClear)
        model.clearConversation()
        assertEquals(1, model.state.value.messages.size)
        pending.complete(AssistantResponse("Stock checked."))
        assertTrue(model.state.value.canClear)
        model.clearConversation()
        assertTrue(model.state.value.messages.isEmpty())
        assertEquals("", model.state.value.composer)
        assertNull(model.state.value.error)
        assertEquals(unit, model.state.value.unit)
        assertTrue(model.state.value.open)
        assertEquals(1, model.state.value.completedRequests)
        assertEquals(1, calls)
        assertFalse(model.state.value.canClear)
    }

    @Test fun changingUnitClearsPendingConversation() = runTest {
        val pending = CompletableDeferred<AssistantResponse>()
        val model = AssistantViewModel { _, _ -> pending.await() }
        model.bindContext("user", unit)
        model.open()
        model.edit("Estoque?")
        model.send()
        model.bindContext("user", unit.copy(id = "unit-2"))
        pending.complete(AssistantResponse("Old response"))
        assertTrue(model.state.value.messages.isEmpty())
        assertFalse(model.state.value.open)
        assertFalse(model.state.value.sending)
        model.bindContext(null, null)
        assertNull(model.state.value.unit)
    }
}
