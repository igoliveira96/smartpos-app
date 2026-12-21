package com.igorgoulart.smartpos.data.assistant

import com.igorgoulart.smartpos.data.remote.ApiException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class AssistantRepositoryTest {
    @Test fun sendsExactAssistantContractAndReturnsAnswer() = runBlocking<Unit> {
        MockWebServer().use { server ->
            server.start()
            val api = Retrofit.Builder().baseUrl(server.url("/"))
                .addConverterFactory(Json.asConverterFactory("application/json".toMediaType()))
                .build().create(AssistantApi::class.java)
            server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody("""{"answer":"Estoque consultado."}"""))
            val repository = AssistantRepository(api)
            assertEquals("Estoque consultado.", repository.chat("unit-1", "Estoque?").answer)
            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/api/v1/units/unit-1/assistant/chat", request.path)
            assertEquals(AssistantRequest("Estoque?"), Json.decodeFromString<AssistantRequest>(request.body.readUtf8()))
            server.enqueue(MockResponse().setResponseCode(403))
            val error = assertThrows(ApiException::class.java) {
                runBlocking { repository.chat("unit-1", "Estoque?") }
            }
            assertEquals(403, error.status)
        }
    }
}
