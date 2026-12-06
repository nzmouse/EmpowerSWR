package com.empowerswr.luksave.ui.survey

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.util.concurrent.TimeUnit

data class SurveyFeedResult(
    /** Every row the server listed (not yet filtered for this worker). */
    val items: List<SurveyItem>,
    /** True when the phone could not reach the server and this is the last saved copy (or nothing). */
    val offline: Boolean
)

/**
 * Fetches the public list of active surveys.
 *
 * ANONYMITY: this uses its own plain client. It is NOT the app's JWT client: no Authorization header, no token,
 * no worker id, no device id, no cookies, no query string. The request is the same for every worker. The worker's
 * scheme and team are used only afterwards, on the phone, to filter the list.
 */
object SurveyFeed {
    const val FEED_URL = "https://${SurveyUrls.HOST}/active.php"

    /** Exposed for a test that checks the client has no interceptors and no cookie jar. */
    internal fun buildClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .cookieJar(CookieJar.NO_COOKIES)
        .build()

    private val client: OkHttpClient by lazy { buildClient() }

    /** Shows the saved list first through [fetch] fallback; call from any coroutine. */
    suspend fun fetch(context: Context): SurveyFeedResult = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        try {
            val request = Request.Builder().url(FEED_URL).get().build()
            client.newCall(request).execute().use { response ->
                val body = response.body.string()
                val parsed = if (response.isSuccessful) SurveyFeedParser.parse(body) else null
                if (parsed != null) {
                    SurveyStore.saveCachedBody(app, body)
                    SurveyFeedResult(parsed, offline = false)
                } else {
                    Timber.w("Survey feed: bad response (HTTP %d)", response.code)
                    cached(app, offline = true)
                }
            }
        } catch (e: Exception) {
            Timber.w("Survey feed: could not reach the server (%s)", e.javaClass.simpleName)
            cached(app, offline = true)
        }
    }

    /** The last good list, without touching the network. */
    fun cached(context: Context, offline: Boolean = false): SurveyFeedResult {
        val body = SurveyStore.cachedBody(context)
        val items = body?.let { SurveyFeedParser.parse(it) } ?: emptyList()
        return SurveyFeedResult(items, offline)
    }
}
