package com.igorgoulart.smartpos.data.assistant

import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Path

interface AssistantApi {
    @POST("api/v1/units/{unitId}/assistant/chat")
    suspend fun chat(@Path("unitId") unitId: String, @Body request: AssistantRequest): AssistantResponse
}
