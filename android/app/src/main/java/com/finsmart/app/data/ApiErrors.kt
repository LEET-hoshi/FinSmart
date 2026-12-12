package com.finsmart.app.data

import org.json.JSONObject
import retrofit2.Response

fun Response<*>.errorMessage(): String {
    val error = runCatching { JSONObject(errorBody()?.string().orEmpty()) }.getOrNull()
    val message = error?.optString("message").orEmpty().ifBlank { "Ошибка сервера (HTTP ${code()})" }
    val details = error?.optJSONObject("details") ?: return message
    val texts = details.keys().asSequence().map { details.optString(it) }.filter { it.isNotBlank() }.toList()
    return texts.ifEmpty { listOf(message) }.joinToString("\n")
}
