package com.veyra.app.data.remote

import com.google.gson.JsonElement
import com.google.gson.JsonParser

internal fun parseErrorDetail(body: String?): JsonElement? {
    if (body.isNullOrBlank()) return null
    return runCatching { JsonParser.parseString(body).asJsonObject["detail"] }.getOrNull()
}
