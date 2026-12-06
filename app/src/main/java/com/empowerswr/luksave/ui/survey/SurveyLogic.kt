package com.empowerswr.luksave.ui.survey

import java.time.Instant

/** Who a survey is for. Pure Kotlin, tested on a computer. */
object SurveyAudience {

    /** "PALM" or "RSE" from the worker's country text, the same rule the Home "things you must do" card uses. Null when unknown. */
    fun schemeFromCountry(rseCountry: String?): String? {
        val country = rseCountry?.trim()?.uppercase().orEmpty()
        return when {
            country.contains("NZ") || country == "NEW ZEALAND" -> "rse"
            country.contains("AU") || country == "AUSTRALIA" || country == "PALM" -> "palm"
            else -> null
        }
    }

    /**
     * [scheme] is "palm", "rse" or null (unknown). [teamIds] are the worker's team ids, empty when unknown.
     * When the worker's scheme or team is unknown, only surveys for "all" show.
     */
    fun matches(audience: String?, scheme: String?, teamIds: Set<Int>): Boolean {
        val parts = audience.orEmpty().lowercase().split(Regex("[,;\\s]+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return true // blank means "all", the server default
        val s = scheme?.lowercase()
        var lastWasTeam = false
        for (p in parts) {
            when {
                p == "all" -> { return true }
                p == "palm" -> { lastWasTeam = false; if (s == "palm") return true }
                p == "rse" -> { lastWasTeam = false; if (s == "rse") return true }
                p.startsWith("team:") -> {
                    lastWasTeam = true
                    val id = p.removePrefix("team:").toIntOrNull()
                    if (id != null && id in teamIds) return true
                }
                // "team:12,15": a bare number right after a team part is one more team id
                lastWasTeam && p.toIntOrNull() != null -> if (p.toInt() in teamIds) return true
                else -> lastWasTeam = false
            }
        }
        return false
    }
}

object SurveyLogic {

    private fun parseInstant(text: String?): Instant? =
        if (text.isNullOrBlank()) null else try { Instant.parse(text.trim()) } catch (_: Exception) { null }

    /** True when [nowMs] is inside the survey's dates. A blank or unreadable bound means no limit on that side. */
    fun isInDate(item: SurveyItem, nowMs: Long): Boolean {
        val start = parseInstant(item.startsAt)
        val end = parseInstant(item.endsAt)
        if (start != null && nowMs < start.toEpochMilli()) return false
        if (end != null && nowMs > end.toEpochMilli()) return false
        return true
    }

    /** What this worker may see: in date and matching their audience. The server also filters dates; this guards a stale saved copy. */
    fun visible(items: List<SurveyItem>, scheme: String?, teamIds: Set<Int>, nowMs: Long): List<SurveyItem> =
        items.filter { isInDate(it, nowMs) && SurveyAudience.matches(it.audience, scheme, teamIds) }

    /** Still to do: not marked done. */
    fun pending(visible: List<SurveyItem>, done: Set<String>): List<SurveyItem> =
        visible.filter { it.id !in done }

    /** New means never opened on this phone. */
    fun isNew(id: String, seen: Set<String>, done: Set<String>): Boolean = id !in seen && id !in done

    fun newCount(visible: List<SurveyItem>, seen: Set<String>, done: Set<String>): Int =
        visible.count { isNew(it.id, seen, done) }
}
