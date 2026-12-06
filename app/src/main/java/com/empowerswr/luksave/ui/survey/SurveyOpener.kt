package com.empowerswr.luksave.ui.survey

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import timber.log.Timber

/**
 * Opens a survey in a Chrome Custom Tab (own tab, outside the app, so the app cannot read it and it cannot read the app),
 * falling back to the phone's browser. The address is only ?id=..&lang=.. (see [SurveyUrls.openUrl]).
 * No extras, no headers, nothing about the worker.
 */
object SurveyOpener {

    fun open(context: Context, surveyId: String, lang: String = "bi"): Boolean {
        val uri = Uri.parse(SurveyUrls.openUrl(surveyId, lang))
        try {
            val tab = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
                .build()
            if (context !is Activity) tab.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            tab.launchUrl(context, uri)
            return true
        } catch (e: Exception) {
            Timber.w("Custom Tab not available, using the browser (%s)", e.javaClass.simpleName)
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, uri)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Timber.e("No browser to open the survey (%s)", e.javaClass.simpleName)
            false
        }
    }
}
