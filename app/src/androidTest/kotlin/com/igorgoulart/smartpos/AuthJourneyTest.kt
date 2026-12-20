package com.igorgoulart.smartpos

import android.content.Context
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ApplicationProvider
import com.igorgoulart.smartpos.data.AuthApi
import com.igorgoulart.smartpos.data.AuthRepository
import com.igorgoulart.smartpos.data.EncryptedSessionStore
import com.igorgoulart.smartpos.data.TokenPair
import com.igorgoulart.smartpos.ui.AuthViewModel
import com.igorgoulart.smartpos.ui.SmartPosScreen
import com.igorgoulart.smartpos.ui.theme.SmartPOSTheme
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class AuthJourneyTest {
    @get:Rule
    val compose = createComposeRule()
    private lateinit var server: MockWebServer
    private lateinit var store: EncryptedSessionStore

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        store = EncryptedSessionStore(ApplicationProvider.getApplicationContext<Context>(), "auth-journey-test").apply { clear() }
    }

    @After
    fun tearDown() {
        server.shutdown()
        store.clear()
    }

    @Test
    fun loginRefreshAndLogoutUseRealRepositoryAndEncryptedStorage() {
        server.enqueue(pair("access-1", "refresh-1", 1))
        server.enqueue(pair("access-2", "refresh-2", 900))
        server.enqueue(MockResponse().setResponseCode(204))
        val repository = AuthRepository(TestNetwork.authApi(server.url("/").toString()), store)
        val factory = viewModelFactory { initializer { AuthViewModel(repository) } }
        compose.setContent {
            val model: AuthViewModel = viewModel(factory = factory)
            val state by model.state.collectAsStateWithLifecycle()
            val session by model.session.collectAsStateWithLifecycle()
            LaunchedEffect(model) { model.maintainSession() }
            SmartPOSTheme {
                SmartPosScreen(state, session?.email, model::emailChanged, model::passwordChanged, model::login, model::logout)
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 2 }
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("operador@example.com")
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("test-password")
        compose.onNodeWithText("Entrar").performScrollTo().performClick()
        compose.waitUntil(20_000) { repository.session.value?.refreshToken == "refresh-2" }
        compose.onNodeWithContentDescription("Abrir menu").performClick()
        compose.onNodeWithText("Configurações").performClick()
        compose.onNodeWithText("Olá").assertIsDisplayed()
        assertEquals("refresh-2", EncryptedSessionStore(ApplicationProvider.getApplicationContext<Context>(), "auth-journey-test").read()?.refreshToken)
        compose.onNodeWithText("Sair da conta").performClick()
        compose.waitUntil(5_000) { repository.session.value == null }
        compose.onNodeWithText("Entre para começar").assertIsDisplayed()
        assertNull(store.read())
        assertEquals("/api/v1/auth/login", requireNotNull(server.takeRequest(2, TimeUnit.SECONDS)).path)
        val refresh = requireNotNull(server.takeRequest(2, TimeUnit.SECONDS))
        assertEquals("/api/v1/auth/refresh", refresh.path)
        assertEquals("{\"refreshToken\":\"refresh-1\"}", refresh.body.readUtf8())
        val logout = requireNotNull(server.takeRequest(2, TimeUnit.SECONDS))
        assertEquals("/api/v1/auth/logout", logout.path)
        assertEquals("{\"refreshToken\":\"refresh-2\"}", logout.body.readUtf8())
    }

    private fun pair(access: String, refresh: String, expiresIn: Long) = MockResponse()
        .setHeader("Content-Type", "application/json")
        .setBody(Json.encodeToString(TokenPair(access, "Bearer", expiresIn, refresh, Instant.now().plusSeconds(86_400).toString())))
}
