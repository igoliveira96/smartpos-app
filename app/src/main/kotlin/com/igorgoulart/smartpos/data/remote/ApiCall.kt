package com.igorgoulart.smartpos.data.remote

import java.io.IOException
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class ApiException(val status: Int, val code: String? = null) : IOException("HTTP $status")

suspend fun <T> apiCall(block: suspend () -> T): T = try {
    block()
} catch (exception: HttpException) {
    val code = runCatching { exception.response()?.errorBody()?.string()?.let { Json.parseToJsonElement(it).jsonObject["code"]?.jsonPrimitive?.content } }.getOrNull()
    throw ApiException(exception.code(), code)
} catch (exception: SerializationException) {
    throw IOException("Resposta inválida do servidor.", exception)
} catch (exception: KotlinNullPointerException) {
    throw IOException("Resposta vazia do servidor.", exception)
}
