package com.empowerswr.luksave.ui.idphoto

import android.content.Context
import com.empowerswr.luksave.network.FileItem
import org.json.JSONArray
import org.json.JSONObject

data class IdPhotoCheckResult(
    val compatible: Boolean,
    val hintsBi: List<String>,
    val hintsEn: List<String>
)

/** On-device check result cache, keyed by file name and etag (or modified date / content hash). */
object IdPhotoCheckCache {
    private const val PREFS = "id_photo_checks"
    private const val HINT_SEP = "\u001e"

    fun get(context: Context, item: FileItem, contentHash: String? = null): IdPhotoCheckResult? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val keys = buildList {
            add(IdPhotoFiles.cacheKey(item, contentHash))
            val etag = item.etag?.trim().orEmpty()
            val name = IdPhotoFiles.displayName(item.name.ifBlank { item.url })
            if (etag.isNotEmpty()) add("$name|etag:$etag")
            val mod = item.modified?.toString()?.trim().orEmpty()
            if (mod.isNotEmpty()) add("$name|mod:$mod")
        }.distinct()
        for (k in keys) {
            val raw = prefs.getString(k, null) ?: continue
            parse(raw)?.let { return it }
        }
        return null
    }

    fun put(context: Context, item: FileItem, result: IdPhotoCheckResult, contentHash: String? = null) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putString(IdPhotoFiles.cacheKey(item, contentHash), format(result)).apply()
    }

    private fun format(result: IdPhotoCheckResult): String {
        val o = JSONObject()
        o.put("v", 1)
        o.put("ok", result.compatible)
        o.put("bi", JSONArray(result.hintsBi))
        o.put("en", JSONArray(result.hintsEn))
        return o.toString()
    }

    private fun parse(raw: String): IdPhotoCheckResult? = try {
        val o = JSONObject(raw)
        fun arr(key: String): List<String> {
            val a = o.optJSONArray(key) ?: return emptyList()
            return buildList {
                for (i in 0 until a.length()) add(a.optString(i))
            }.filter { it.isNotBlank() }
        }
        IdPhotoCheckResult(
            compatible = o.optBoolean("ok", false),
            hintsBi = arr("bi"),
            hintsEn = arr("en")
        )
    } catch (_: Exception) {
        // Older "ok|hints" form, if any.
        val parts = raw.split('|')
        if (parts.isEmpty()) null
        else IdPhotoCheckResult(
            compatible = parts[0] == "1" || parts[0].equals("true", true),
            hintsBi = parts.getOrNull(1)?.split(HINT_SEP)?.filter { it.isNotBlank() } ?: emptyList(),
            hintsEn = parts.getOrNull(2)?.split(HINT_SEP)?.filter { it.isNotBlank() } ?: emptyList()
        )
    }
}
