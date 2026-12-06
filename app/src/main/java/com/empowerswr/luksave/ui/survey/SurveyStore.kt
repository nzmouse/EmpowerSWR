package com.empowerswr.luksave.ui.survey

import android.content.Context
import androidx.core.content.edit

/**
 * What this phone remembers about surveys, in its own SharedPreferences file (like WhatsNewStore).
 * Local only: nothing here is ever sent to a server, and logging out does not clear it.
 * Holds the ids opened ("seen"), the ids the worker said they finished ("done"), and the last good list for use offline.
 * The saved list is the public list only (no worker data).
 */
object SurveyStore {
    private const val PREFS = "LuksaveSurveys"
    private const val KEY_SEEN = "seen_ids"
    private const val KEY_DONE = "done_ids"
    private const val KEY_CACHE = "feed_cache"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun seen(context: Context): Set<String> = prefs(context).getStringSet(KEY_SEEN, emptySet())?.toSet() ?: emptySet()
    fun done(context: Context): Set<String> = prefs(context).getStringSet(KEY_DONE, emptySet())?.toSet() ?: emptySet()

    fun markSeen(context: Context, id: String) {
        val now = seen(context) + id
        prefs(context).edit { putStringSet(KEY_SEEN, now) }
    }

    fun markDone(context: Context, id: String) {
        val p = prefs(context)
        val seenNow = seen(context) + id
        val doneNow = done(context) + id
        p.edit { putStringSet(KEY_SEEN, seenNow); putStringSet(KEY_DONE, doneNow) }
    }

    fun cachedBody(context: Context): String? = prefs(context).getString(KEY_CACHE, null)
    fun saveCachedBody(context: Context, body: String) = prefs(context).edit { putString(KEY_CACHE, body) }
}
