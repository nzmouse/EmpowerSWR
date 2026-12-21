package com.empowerswr.luksave.network

import org.json.JSONObject

/** Reads the server's `message` (or `error`) field from a JSON body. */
object ApiMessages {
    fun fromJson(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return try {
            val json = JSONObject(raw)
            json.optString("message").takeIf { it.isNotBlank() }
                ?: json.optString("error").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    fun fromJsonOr(raw: String?, fallback: String): String = fromJson(raw) ?: fallback
}
