package com.igorgoulart.smartpos

import androidx.test.core.app.ActivityScenario
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.igorgoulart.smartpos.data.AuthRepository
import com.igorgoulart.smartpos.data.Session
import com.igorgoulart.smartpos.data.SessionStore
import com.igorgoulart.smartpos.data.StoreUnit
import com.igorgoulart.smartpos.data.TokenPair
import com.igorgoulart.smartpos.data.UnitSelectionStore
import com.igorgoulart.smartpos.data.UserProfile
import com.igorgoulart.smartpos.data.UserUnits
import com.igorgoulart.smartpos.di.ApiBaseUrl
import com.igorgoulart.smartpos.di.EndpointModule
import com.igorgoulart.smartpos.di.StorageModule
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import java.util.concurrent.ConcurrentLinkedQueue
import javax.inject.Inject
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
@UninstallModules(EndpointModule::class, StorageModule::class)
class HiltAppJourneyTest {
    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    @BindValue
    @ApiBaseUrl
    @JvmField
    var baseUrl = "http://127.0.0.1/"

    @BindValue
    @JvmField
    val sessionStore: SessionStore = object : SessionStore {
        private var saved: Session? = null
        override fun read(): Session? = saved
        override fun write(session: Session) { saved = session }
        override fun clear() { saved = null }
    }

    @BindValue
    @JvmField
    val unitSelections: UnitSelectionStore = object : UnitSelectionStore {
        private val selections = mutableMapOf<String, String?>()
        override fun read(userId: String): String? = selections[userId]
        override fun write(userId: String, unitId: String?) { selections[userId] = unitId }
    }

    @Inject
    lateinit var auth: AuthRepository

    private lateinit var server: MockWebServer
    private var scenario: ActivityScenario<MainActivity>? = null
    private val requests = ConcurrentLinkedQueue<RecordedRequest>()

    @Before
    fun setUp() {
        val profile = UserProfile("hilt-user", "Ana Martins", "ana@example.com", true)
        val units = listOf(StoreUnit("1", "Loja Centro", "CTR", true), StoreUnit("2", "Loja Norte", "NRT", true))
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    requests.add(request)
                    return when (request.path) {
                        "/api/v1/auth/login" -> response(Json.encodeToString(TokenPair("access-1", "Bearer", 1, "refresh-1", "2035-01-01T00:00:00Z")))
                        "/api/v1/auth/refresh" -> response(Json.encodeToString(TokenPair("access-2", "Bearer", 900, "refresh-2", "2035-01-01T00:00:00Z")))
                        "/api/v1/auth/logout" -> MockResponse().setResponseCode(204)
                        "/api/v1/me" -> response(Json.encodeToString(profile))
                        "/api/v1/me/units" -> response(Json.encodeToString(UserUnits(profile.id, units)))
                        else -> MockResponse().setResponseCode(404)
                    }
                }
            }
            start()
        }
        baseUrl = server.url("/").toString()
        hilt.inject()
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario?.close()
        server.shutdown()
    }

    @Test
    fun hiltCreatesActivityViewModelsAndRetrofitGraphForFullAuthenticatedJourney() {
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 2 }
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("ana@example.com")
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("test-password")
        compose.onNodeWithText("Entrar").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Abrir menu").performClick()
        compose.onNodeWithText("Configurações").performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("Olá, Ana")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Loja Centro").assertIsDisplayed()
        compose.waitUntil(20_000) { auth.session.value?.refreshToken == "refresh-2" }
        compose.onNodeWithContentDescription("Trocar unidade").performClick()
        compose.onNodeWithText("Loja Norte").performClick()
        compose.onNodeWithText("Confirmar unidade").performClick()
        assertEquals("2", unitSelections.read("hilt-user"))
        scenario?.recreate()
        compose.onNodeWithText("NRT").assertIsDisplayed()
        compose.onNodeWithText("Sair da conta").performClick()
        compose.waitUntil(5_000) { auth.session.value == null }
        compose.onNodeWithText("Entre para começar").assertIsDisplayed()
        assertTrue(requests.any { it.path == "/api/v1/me" && it.getHeader("Authorization") == "Bearer access-2" })
        assertEquals(1, requests.count { it.path == "/api/v1/auth/refresh" })
        val refresh = requests.first { it.path == "/api/v1/auth/refresh" }
        assertEquals(null, refresh.getHeader("Authorization"))
        val logout = requests.first { it.path == "/api/v1/auth/logout" }
        assertEquals("{\"refreshToken\":\"refresh-2\"}", logout.body.readUtf8())
    }

    private fun response(body: String): MockResponse = MockResponse().setHeader("Content-Type", "application/json").setBody(body)
}
