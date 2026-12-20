package com.igorgoulart.smartpos.data

import com.igorgoulart.smartpos.TestNetwork
import com.igorgoulart.smartpos.data.remote.ApiException
import java.io.IOException

import java.time.Clock
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.Instant
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AuthRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var store: MemorySessionStore
    private lateinit var repository: AuthRepository
    private val clock = AtomicLong(Instant.parse("2026-12-14T12:00:00Z").toEpochMilli())

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        store = MemorySessionStore()
        repository = AuthRepository(TestNetwork.authApi(server.url("/").toString()), store, object : Clock() {
            override fun getZone(): ZoneId = ZoneOffset.UTC
            override fun withZone(zone: ZoneId): Clock = this
            override fun instant(): Instant = Instant.ofEpochMilli(clock.get())
        })
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `login uses backend contract and persists session`() = runBlocking<Unit> {
        server.enqueue(pair("access-1", "refresh-1"))
        repository.login("operador@example.com", "test-password")
        val request = requireNotNull(server.takeRequest(2, TimeUnit.SECONDS))
        assertEquals("/api/v1/auth/login", request.path)
        val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
        assertEquals("operador@example.com", body.getValue("email").jsonPrimitive.content)
        assertEquals("test-password", body.getValue("password").jsonPrimitive.content)
        assertEquals("refresh-1", store.saved?.refreshToken)
        assertEquals(store.saved, repository.session.value)
        assertEquals(clock.get() + 900_000, store.saved?.accessExpiresAt)
    }

    @Test
    fun `legacy challenge response cannot create a session`() {
        server.enqueue(MockResponse().setHeader("Content-Type", "application/json")
            .setBody("""{"mfaRequired":true,"challengeToken":"old-challenge","expiresAt":"2035-01-01T00:00:00Z"}"""))
        assertThrows(IOException::class.java) {
            runBlocking { repository.login("operador@example.com", "test-password") }
        }
        assertEquals(1, server.requestCount)
        assertNull(repository.session.value)
        assertNull(store.saved)
    }

    @Test
    fun `invalid json response keeps login state empty`() {
        server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody("{"))
        assertThrows(IOException::class.java) {
            runBlocking { repository.login("operador@example.com", "test-password") }
        }
        assertNull(repository.session.value)
        assertNull(store.saved)
    }

    @Test
    fun `empty successful token response becomes a recoverable error`() {
        server.enqueue(MockResponse().setResponseCode(204))
        assertThrows(IOException::class.java) {
            runBlocking { repository.login("operador@example.com", "test-password") }
        }
        assertNull(repository.session.value)
        assertNull(store.saved)
    }

    @Test
    fun `valid access token does not call refresh`() = runBlocking<Unit> {
        login()
        assertEquals("access-1", repository.accessToken())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `concurrent requests rotate refresh token once`() = runBlocking<Unit> {
        login()
        clock.addAndGet(880_000)
        server.enqueue(pair("access-2", "refresh-2").setBodyDelay(100, TimeUnit.MILLISECONDS))
        val tokens = List(12) { async(Dispatchers.IO) { repository.accessToken() } }.awaitAll()
        assertTrue(tokens.all { it == "access-2" })
        assertEquals(2, server.requestCount)
        server.takeRequest()
        val refresh = requireNotNull(server.takeRequest(2, TimeUnit.SECONDS))
        assertEquals("/api/v1/auth/refresh", refresh.path)
        assertEquals("{\"refreshToken\":\"refresh-1\"}", refresh.body.readUtf8())
        assertEquals("refresh-2", store.saved?.refreshToken)
    }

    @Test
    fun `concurrent unauthorized responses use the same rotation`() = runBlocking<Unit> {
        login()
        server.enqueue(pair("access-2", "refresh-2"))
        val tokens = List(8) { async(Dispatchers.IO) { repository.accessToken("access-1") } }.awaitAll()
        assertTrue(tokens.all { it == "access-2" })
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `refresh rejection removes saved session`() = runBlocking<Unit> {
        login()
        server.enqueue(MockResponse().setResponseCode(401))
        assertThrows(SessionExpiredException::class.java) {
            runBlocking { repository.accessToken("access-1") }
        }
        assertNull(store.saved)
        assertNull(repository.session.value)
    }

    @Test
    fun `temporary refresh failure preserves session for retry`() = runBlocking<Unit> {
        login()
        server.enqueue(MockResponse().setResponseCode(503))
        assertThrows(ApiException::class.java) {
            runBlocking { repository.accessToken("access-1") }
        }
        assertEquals("refresh-1", store.saved?.refreshToken)
        assertEquals(store.saved, repository.session.value)
        server.enqueue(pair("access-2", "refresh-2"))
        assertEquals("access-2", repository.accessToken("access-1"))
    }

    @Test
    fun `restoring an expired access token rotates saved refresh token`() = runBlocking<Unit> {
        store.saved = Session("operador@example.com", "old-access", "saved-refresh", clock.get() - 1000, clock.get() + 86_400_000)
        server.enqueue(pair("new-access", "new-refresh"))
        repository.restore()
        assertEquals("new-access", repository.session.value?.accessToken)
        assertEquals("new-refresh", store.saved?.refreshToken)
        val request = requireNotNull(server.takeRequest(2, TimeUnit.SECONDS))
        assertEquals("/api/v1/auth/refresh", request.path)
        assertTrue(request.body.readUtf8().contains("saved-refresh"))
    }

    @Test
    fun `expired refresh session is removed without network request`() = runBlocking<Unit> {
        store.saved = Session("operador@example.com", "old-access", "expired-refresh", clock.get() - 1000, clock.get() - 1)
        repository.restore()
        assertNull(repository.session.value)
        assertNull(store.saved)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `logout revokes the rotated refresh token and clears session`() = runBlocking<Unit> {
        login()
        server.enqueue(pair("access-2", "refresh-2"))
        repository.accessToken("access-1")
        server.enqueue(MockResponse().setResponseCode(204))
        assertTrue(repository.logout())
        server.takeRequest()
        server.takeRequest()
        val request = requireNotNull(server.takeRequest(2, TimeUnit.SECONDS))
        assertEquals("/api/v1/auth/logout", request.path)
        assertEquals("{\"refreshToken\":\"refresh-2\"}", request.body.readUtf8())
        assertNull(store.saved)
        assertNull(repository.session.value)
        assertThrows(SessionExpiredException::class.java) {
            runBlocking { repository.accessToken("access-2") }
        }
    }

    @Test
    fun `logout clears terminal even when server is unavailable`() = runBlocking<Unit> {
        login()
        server.enqueue(MockResponse().setResponseCode(503))
        assertFalse(repository.logout())
        assertNull(store.saved)
        assertNull(repository.session.value)
    }

    @Test
    fun `authenticated client retries unauthorized request with renewed bearer`() = runBlocking<Unit> {
        login()
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(pair("access-2", "refresh-2"))
        server.enqueue(MockResponse().setBody("ok"))
        TestNetwork.authenticatedClient(server.url("/").toString(), repository).newCall(Request.Builder().url(server.url("api/v1/example")).build()).execute().use {
            assertEquals(200, it.code)
        }
        server.takeRequest()
        assertEquals("Bearer access-1", server.takeRequest().getHeader("Authorization"))
        assertEquals("/api/v1/auth/refresh", server.takeRequest().path)
        assertEquals("Bearer access-2", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun `second unauthorized response stops retrying`() = runBlocking<Unit> {
        login()
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(pair("access-2", "refresh-2"))
        server.enqueue(MockResponse().setResponseCode(401))
        TestNetwork.authenticatedClient(server.url("/").toString(), repository).newCall(Request.Builder().url(server.url("api/v1/example")).build()).execute().use {
            assertEquals(401, it.code)
        }
        assertEquals(4, server.requestCount)
    }

    private suspend fun login() {
        server.enqueue(pair("access-1", "refresh-1"))
        repository.login("operador@example.com", "test-password")
    }

    private fun pair(access: String, refresh: String): MockResponse = MockResponse()
        .setHeader("Content-Type", "application/json")
        .setBody(Json.encodeToString(TokenPair(access, "Bearer", 900, refresh, "2035-01-01T00:00:00Z")))

    private class MemorySessionStore : SessionStore {
        var saved: Session? = null
        override fun read(): Session? = saved
        override fun write(session: Session) { saved = session }
        override fun clear() { saved = null }
    }
}
