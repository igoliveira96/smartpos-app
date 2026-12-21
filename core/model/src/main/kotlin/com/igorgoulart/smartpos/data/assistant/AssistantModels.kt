package com.igorgoulart.smartpos.data.assistant

import kotlinx.serialization.Serializable

@Serializable
data class AssistantRequest(val message: String)

@Serializable
data class AssistantResponse(val answer: String)

fun interface AssistantDataSource {
    suspend fun chat(unitId: String, message: String): AssistantResponse
}
