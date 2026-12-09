package com.empowerswr.luksave.ui.update

import android.app.Activity
import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.empowerswr.luksave.AppVersionResponse
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.android.play.core.ktx.requestAppUpdateInfo
import kotlinx.coroutines.launch
import timber.log.Timber

const val DEFAULT_PLAY_URL = "https://play.google.com/store/apps/details?id=com.empowerswr.luksave"

/** Version helpers. The installed version always comes from the APK itself, never from a constant in the code. */
object UpdateVersion {
    fun installedVersionName(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    } catch (_: Exception) {
        ""
    }

    /** True when [latest] is a higher dotted version than [current] ("4.10" > "4.9", "4.1" == "4.1.0"). */
    fun isNewer(latest: String?, current: String?): Boolean {
        if (latest.isNullOrBlank() || current.isNullOrBlank()) return false
        val l = parts(latest)
        val c = parts(current)
        for (i in 0 until maxOf(l.size, c.size)) {
            val a = l.getOrElse(i) { 0 }
            val b = c.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun parts(v: String): List<Int> =
        v.trim().split(".", "-", " ").map { seg -> seg.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
}

private const val PREFS = "luksave_update"
private const val KEY_LAST_FLEX_PROMPT = "last_flexible_prompt_ms"
private const val FLEX_PROMPT_GAP_MS = 24L * 60 * 60 * 1000 // ask about a flexible update at most once a day
private const val HIGH_PRIORITY = 4 // Play update priority (0-5, set in Play Console) at or above this is forced

/**
 * Google Play In-App Updates.
 *  - Flexible update (default): Play asks, downloads in the background, then a snackbar says "Update now".
 *  - Immediate update (full screen, cannot be skipped): used when the server's minimum_version is higher than
 *    the installed version, or the release was given update priority 4 or 5 in Play Console.
 *  - If Play cannot answer at all (not installed from Play, no Play services), [onPlayUnavailable] runs when the
 *    server says a newer version exists, so the app can show its simple "open Google Play" dialog.
 *
 * In-app updates only appear for installs that came from Google Play, and only once Play shows the new
 * versionCode to that phone. They never appear for a debug or sideloaded build.
 */
@Composable
fun InAppUpdateEffect(
    snackbarHostState: SnackbarHostState,
    fetchServerVersions: suspend () -> AppVersionResponse?,
    onPlayUnavailable: (latestVersion: String?, updateUrl: String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appUpdateManager = remember { AppUpdateManagerFactory.create(context.applicationContext) }
    var forced by remember { mutableStateOf(false) }
    var downloadedPromptShown by remember { mutableStateOf(false) }
    val currentOnUnavailable by rememberUpdatedState(onPlayUnavailable)

    suspend fun showReadySnackbar() {
        if (downloadedPromptShown) return
        downloadedPromptShown = true
        val result = snackbarHostState.showSnackbar(
            message = "Niu Luksave i redi / New version ready",
            actionLabel = "Update now",
            withDismissAction = true,
            duration = SnackbarDuration.Indefinite
        )
        if (result == SnackbarResult.ActionPerformed) {
            appUpdateManager.completeUpdate() // restarts the app on the new version
        } else {
            downloadedPromptShown = false // asked again next time Home opens
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            Timber.i("In-app update flow ended with resultCode=${result.resultCode} (cancelled or failed)")
        }
    }

    // Flexible update: when the background download finishes, offer "Update now".
    DisposableEffect(appUpdateManager) {
        val listener = InstallStateUpdatedListener { state ->
            if (state.installStatus() == InstallStatus.DOWNLOADED) {
                scope.launch { showReadySnackbar() }
            }
        }
        appUpdateManager.registerListener(listener)
        onDispose { appUpdateManager.unregisterListener(listener) }
    }

    fun start(info: AppUpdateInfo, type: Int) {
        try {
            appUpdateManager.startUpdateFlowForResult(
                info, launcher, AppUpdateOptions.newBuilder(type).build()
            )
        } catch (e: Exception) {
            Timber.e(e, "Could not start in-app update")
        }
    }

    suspend fun checkNow(fromStart: Boolean) {
        val server = if (fromStart) fetchServerVersions() else null
        if (fromStart) {
            forced = UpdateVersion.isNewer(server?.minimum_version, UpdateVersion.installedVersionName(context))
        }
        val info = try {
            appUpdateManager.requestAppUpdateInfo()
        } catch (e: Exception) {
            // Play cannot answer (sideload, no Play services, Play not ready). Fall back to the server check.
            Timber.w(e, "Play in-app update info unavailable")
            if (fromStart && UpdateVersion.isNewer(server?.latest_version, UpdateVersion.installedVersionName(context))) {
                currentOnUnavailable(server?.latest_version, server?.update_url)
            }
            return
        }
        when {
            info.installStatus() == InstallStatus.DOWNLOADED -> showReadySnackbar()
            info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS ->
                start(info, AppUpdateType.IMMEDIATE) // resume an immediate update the worker left half done
            info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE -> {
                val wantImmediate = forced || info.updatePriority() >= HIGH_PRIORITY
                when {
                    wantImmediate && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) ->
                        start(info, AppUpdateType.IMMEDIATE)
                    fromStart && info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) && flexibleDue(context) -> {
                        markFlexiblePrompt(context)
                        start(info, AppUpdateType.FLEXIBLE)
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) { checkNow(fromStart = true) }

    // Coming back to the app: finish a downloaded flexible update, resume an immediate one.
    var firstResumeSeen by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!firstResumeSeen) { // the start-up check above covers the first resume
            firstResumeSeen = true
            return@LifecycleEventEffect
        }
        scope.launch { checkNow(fromStart = false) }
    }
}

private fun isDebuggable(context: Context): Boolean =
    (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

private fun flexibleDue(context: Context): Boolean {
    if (isDebuggable(context)) return true
    val last = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LAST_FLEX_PROMPT, 0L)
    return System.currentTimeMillis() - last >= FLEX_PROMPT_GAP_MS
}

private fun markFlexiblePrompt(context: Context) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        .putLong(KEY_LAST_FLEX_PROMPT, System.currentTimeMillis()).apply()
}
