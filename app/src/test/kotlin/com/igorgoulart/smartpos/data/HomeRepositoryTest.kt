package com.igorgoulart.smartpos.data

import com.igorgoulart.smartpos.TestNetwork
import com.igorgoulart.smartpos.data.remote.ApiException

import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HomeRepositoryTest {
    private lateinit var server: MockWebServer
    private val user = UserProfile("user-1", "Ana Martins", "ana@example.com", true)
    private val units = listOf(
        StoreUnit("unit-2", "Loja Norte", "NRT", true),
        StoreUnit("unit-3", "Loja Inativa", "OLD", false),
        StoreUnit("unit-1", "Loja Centro", "CTR", true)
    )

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `loads profile and linked active units using current endpoints`() = runBlocking<Unit> {
        server.dispatcher = dispatcher()
        val result = HomeRepository(TestNetwork.homeApi(server.url("/").toString())).load()
        assertEquals(user, result.profile)
        assertEquals(listOf("unit-1", "unit-2"), result.units.map { it.id })
        assertEquals(setOf("/api/v1/me", "/api/v1/me/units"), List(2) { server.takeRequest().path }.toSet())
    }

    @Test
    fun `rejects units returned for a different user`() {
        server.dispatcher = dispatcher(assignedUser = "other-user")
        assertThrows(IOException::class.java) {
            runBlocking { HomeRepository(TestNetwork.homeApi(server.url("/").toString())).load() }
        }
    }

    @Test
    fun `server error does not turn into an empty successful unit list`() {
        server.dispatcher = dispatcher(failUnits = true)
        val error = assertThrows(ApiException::class.java) {
            runBlocking { HomeRepository(TestNetwork.homeApi(server.url("/").toString())).load() }
        }
        assertEquals(503, error.status)
    }

    @Test
    fun `home uses authenticated client and refreshes rejected access token`() = runBlocking<Unit> {
        val rejected = AtomicBoolean(false)
        val authorizations = mutableListOf<String?>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                synchronized(authorizations) { authorizations += request.getHeader("Authorization") }
                return when (request.path) {
                    "/api/v1/auth/login" -> tokenPair("access-1", "refresh-1")
                    "/api/v1/auth/refresh" -> tokenPair("access-2", "refresh-2")
                    "/api/v1/me" -> if (!rejected.getAndSet(true)) MockResponse().setResponseCode(401) else response(Json.encodeToString(user))
                    "/api/v1/me/units" -> response(Json.encodeToString(UserUnits(user.id, units)))
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val auth = AuthRepository(TestNetwork.authApi(server.url("/").toString()), object : SessionStore {
            override fun read(): Session? = null
            override fun write(session: Session) {}
            override fun clear() {}
        })
        auth.login(user.email, "test-password")
        val result = HomeRepository(TestNetwork.homeApi(server.url("/").toString(), auth)).load()
        assertEquals(user, result.profile)
        assertEquals("refresh-2", auth.session.value?.refreshToken)
        assertTrue(authorizations.contains("Bearer access-1"))
        assertTrue(authorizations.contains("Bearer access-2"))
        assertEquals(5, server.requestCount)
    }

    private fun dispatcher(assignedUser: String = user.id, failUnits: Boolean = false) = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
            "/api/v1/me" -> response(Json.encodeToString(user))
            "/api/v1/me/units" -> if (failUnits) MockResponse().setResponseCode(503) else response(Json.encodeToString(UserUnits(assignedUser, units)))
            else -> MockResponse().setResponseCode(404)
        }
    }

    private fun response(body: String) = MockResponse().setHeader("Content-Type", "application/json").setBody(body)

    private fun tokenPair(access: String, refresh: String) = response(
        Json.encodeToString(TokenPair(access, "Bearer", 900, refresh, "2035-01-01T00:00:00Z"))
    )
}
