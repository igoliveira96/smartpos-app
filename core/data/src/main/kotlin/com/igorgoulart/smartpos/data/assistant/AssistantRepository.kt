package com.igorgoulart.smartpos.data.assistant

import com.igorgoulart.smartpos.data.remote.apiCall
import javax.inject.Inject

class AssistantRepository @Inject constructor(private val api: AssistantApi) : AssistantDataSource {
    override suspend fun chat(unitId: String, message: String): AssistantResponse =
        apiCall { api.chat(unitId, AssistantRequest(message)) }
}
