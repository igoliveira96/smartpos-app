package com.igorgoulart.smartpos

import android.content.Context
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
import com.igorgoulart.smartpos.data.HomeRepository
import com.igorgoulart.smartpos.data.StoreUnit
import com.igorgoulart.smartpos.data.TokenPair
import com.igorgoulart.smartpos.data.UnitSelectionStore
import com.igorgoulart.smartpos.data.UserProfile
import com.igorgoulart.smartpos.data.UserUnits
import com.igorgoulart.smartpos.ui.AuthViewModel
import com.igorgoulart.smartpos.ui.SmartPosScreen
import com.igorgoulart.smartpos.ui.home.HomeViewModel
import com.igorgoulart.smartpos.ui.theme.SmartPOSTheme
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class HomeJourneyTest {
    @get:Rule
    val compose = createComposeRule()
    private lateinit var server: MockWebServer
    private lateinit var store: EncryptedSessionStore

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        store = EncryptedSessionStore(ApplicationProvider.getApplicationContext<Context>(), "home-journey-test").apply { clear() }
    }

    @After
    fun tearDown() {
        server.shutdown()
        store.clear()
    }

    @Test
    fun authenticatedHomeLoadsRealEndpointsAndChangesUnitWithoutChangingAssignments() {
        val requests = ConcurrentLinkedQueue<RecordedRequest>()
        val profile = UserProfile("user-home", "Ana Martins", "ana@example.com", true)
        val units = listOf(StoreUnit("1", "Loja Centro", "CTR", true), StoreUnit("2", "Loja Norte", "NRT", true), StoreUnit("3", "Loja Inativa", "OLD", false))
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests.add(request)
                return when (request.path) {
                    "/api/v1/auth/login" -> response(Json.encodeToString(TokenPair("access", "Bearer", 900, "refresh", "2035-01-01T00:00:00Z")))
                    "/api/v1/me" -> response(Json.encodeToString(profile))
                    "/api/v1/me/units" -> response(Json.encodeToString(UserUnits(profile.id, units)))
                    "/api/v1/auth/logout" -> MockResponse().setResponseCode(204)
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val auth = AuthRepository(TestNetwork.authApi(server.url("/").toString()), store)
        val selections = object : UnitSelectionStore {
            private val selected = mutableMapOf<String, String?>()
            override fun read(userId: String): String? = selected[userId]
            override fun write(userId: String, unitId: String?) { selected[userId] = unitId }
        }
        val factory = viewModelFactory {
            initializer { AuthViewModel(auth) }
            initializer { HomeViewModel(auth.session, HomeRepository(TestNetwork.homeApi(server.url("/").toString(), auth)), selections) }
        }
        lateinit var homeModel: HomeViewModel
        compose.setContent {
            val authModel: AuthViewModel = viewModel(factory = factory)
            homeModel = viewModel(factory = factory)
            val authState by authModel.state.collectAsStateWithLifecycle()
            val session by authModel.session.collectAsStateWithLifecycle()
            val homeState by homeModel.state.collectAsStateWithLifecycle()
            SmartPOSTheme {
                SmartPosScreen(authState, session?.email, authModel::emailChanged, authModel::passwordChanged, authModel::login, authModel::logout, homeState, homeModel::refresh, homeModel::selectUnit)
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 2 }
        compose.onAllNodes(hasSetTextAction())[0].performTextInput(profile.email)
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("test-password")
        compose.onNodeWithText("Entrar").performScrollTo().performClick()
        compose.waitUntil(10_000) { homeModel.state.value.profile != null }
        compose.onNodeWithContentDescription("Abrir menu").performClick()
        compose.onNodeWithText("Configurações").performClick()
        compose.onNodeWithText("Olá, Ana").assertIsDisplayed()
        assertEquals(2, homeModel.state.value.units.size)
        compose.onNodeWithContentDescription("Trocar unidade").performClick()
        compose.onNodeWithText("Loja Norte").performClick()
        compose.onNodeWithText("Confirmar unidade").performClick()
        assertEquals("2", selections.read(profile.id))
        compose.onNodeWithText("NRT").assertIsDisplayed()
        val protected = requests.filter { it.path == "/api/v1/me" || it.path == "/api/v1/me/units" }
        assertEquals(2, protected.size)
        assertTrue(protected.all { it.getHeader("Authorization") == "Bearer access" && it.method == "GET" })
        compose.onNodeWithText("Sair da conta").performClick()
        compose.waitUntil(5_000) { auth.session.value == null }
        compose.onNodeWithText("Entre para começar").assertIsDisplayed()
        compose.waitUntil(5_000) { homeModel.state.value.profile == null }
        assertTrue(homeModel.state.value.units.isEmpty())
        assertNull(store.read())
    }

    private fun response(body: String) = MockResponse().setHeader("Content-Type", "application/json").setBody(body)
}
