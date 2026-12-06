package com.empowerswr.luksave.ui.whatsnew

import android.content.Context
import androidx.core.content.edit
import androidx.core.content.pm.PackageInfoCompat

/**
 * Remembers the last versionCode whose "What's new" the worker has seen.
 * Uses its own small SharedPreferences file, so logging out (PrefsHelper.clearPrefs) does not make the card come back.
 */
object WhatsNewStore {
    private const val PREFS = "LuksaveWhatsNew"
    private const val KEY_LAST_SEEN = "last_seen_version_code"

    fun lastSeen(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_LAST_SEEN, 0)

    fun markSeen(context: Context, versionCode: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt(KEY_LAST_SEEN, versionCode) }
    }

    /** This build's versionCode (the same number as versionCode in app/build.gradle.kts). */
    fun currentVersionCode(context: Context): Int = try {
        PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0)).toInt()
    } catch (_: Exception) {
        0
    }

    /** True when the app was installed new: Android sets both times equal on a fresh install and moves the update time on an update. */
    private fun isFreshInstall(context: Context): Boolean = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        kotlin.math.abs(info.lastUpdateTime - info.firstInstallTime) < 5_000L
    } catch (_: Exception) {
        true
    }

    /**
     * Run when the app is ready (logged in, Home showing). Returns the notes to show, or null.
     * A fresh install saves the current code here and returns null. The code is saved again by [markSeen] when the worker closes the card.
     */
    fun evaluate(context: Context): WhatsNewRelease? {
        val current = currentVersionCode(context)
        if (current <= 0) return null
        val decision = WhatsNewGate.decide(lastSeen(context), current, isFreshInstall(context))
        decision.saveNow?.let { markSeen(context, it) }
        // A newer build with no notes of its own: remember it so nothing is checked again until the next release.
        if (decision.show == null && lastSeen(context) in 1 until current) markSeen(context, current)
        return decision.show
    }

    /** Called as soon as the app starts so a fresh install is recorded before the worker logs in (and before any later update). */
    fun recordFreshInstall(context: Context) {
        val current = currentVersionCode(context)
        if (current > 0 && lastSeen(context) <= 0 && isFreshInstall(context)) markSeen(context, current)
    }
}
