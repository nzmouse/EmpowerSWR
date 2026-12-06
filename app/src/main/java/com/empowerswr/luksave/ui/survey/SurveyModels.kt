package com.empowerswr.luksave.ui.survey

import com.google.gson.JsonElement
import com.google.gson.JsonParser

/**
 * One row of the public active-surveys list on survey.empowerswr.com (active.php).
 * Pure Kotlin so it is tested on a computer.
 *
 * Audience is a short text: "all", "palm", "rse", or team ids as "team:12 team:15" or "team:12,15".
 * Several parts can be mixed ("palm team:12"); a worker matches if ANY part matches.
 */
data class SurveyItem(
    val id: String,
    val titleEn: String,
    val titleBi: String,
    val blurbEn: String,
    val blurbBi: String,
    val anonymous: Boolean,
    val audience: String,
    /** ISO-8601 with a zone (the server sends UTC, like 2026-12-01T00:00:00Z), or blank for no limit. */
    val startsAt: String?,
    val endsAt: String?,
    /** Optional. A Custom Tab cannot report its address back to the app, so this is carried but not used to detect completion. */
    val thankYouUrl: String?
)

object SurveyFeedParser {

    /** Parses the JSON body. Rows with a missing or unsafe id are dropped; a body that is not the expected shape gives null. */
    fun parse(body: String): List<SurveyItem>? {
        val root: JsonElement = try {
            JsonParser.parseString(body)
        } catch (_: Exception) {
            return null
        }
        if (!root.isJsonObject) return null
        val arr = root.asJsonObject.get("surveys")
        if (arr == null || !arr.isJsonArray) return null
        val out = ArrayList<SurveyItem>()
        for (el in arr.asJsonArray) {
            if (!el.isJsonObject) continue
            val o = el.asJsonObject
            fun str(key: String): String? {
                val v = o.get(key) ?: return null
                return if (v.isJsonPrimitive) v.asString.trim().takeIf { it.isNotEmpty() } else null
            }
            val id = str("id") ?: continue
            if (!SurveyUrls.isValidId(id)) continue
            val titleEn = str("title_en") ?: str("title_bi") ?: continue
            val titleBi = str("title_bi") ?: titleEn
            val anon = o.get("anonymous")
            // A survey counts as anonymous only when the server says so clearly. Anything else is treated as NOT anonymous,
            // so the app never promises anonymity it cannot be sure of.
            val anonymous = anon != null && anon.isJsonPrimitive &&
                (anon.asString == "1" || anon.asString.equals("true", ignoreCase = true))
            out += SurveyItem(
                id = id,
                titleEn = titleEn,
                titleBi = titleBi,
                blurbEn = str("blurb_en") ?: str("blurb_bi") ?: "",
                blurbBi = str("blurb_bi") ?: str("blurb_en") ?: "",
                anonymous = anonymous,
                audience = str("audience") ?: "all",
                startsAt = str("starts_at"),
                endsAt = str("ends_at"),
                thankYouUrl = str("thank_you_url")
            )
        }
        return out
    }
}

object SurveyUrls {
    const val HOST = "survey.empowerswr.com"
    private val ID_RE = Regex("^[A-Za-z0-9-]{8,64}$")

    fun isValidId(id: String): Boolean = ID_RE.matches(id)

    /**
     * The address the worker opens. Built here from the id only, never taken from the feed, so a bad feed cannot send
     * workers to another site, and so nothing else (no worker id, token or device id) can ride along.
     */
    fun openUrl(id: String, lang: String = "bi"): String {
        require(isValidId(id)) { "bad survey id" }
        val l = if (lang == "en") "en" else "bi"
        return "https://$HOST/?id=$id&lang=$l"
    }
}
