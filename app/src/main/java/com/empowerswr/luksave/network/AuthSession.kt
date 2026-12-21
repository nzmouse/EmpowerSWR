package com.empowerswr.luksave.network

import android.os.Handler
import android.os.Looper
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor

/**
 * In-memory copy of the saved JWT, plus a hook for HTTP 401 session expiry.
 * Network clients read the token from here so every `db.nougro.com` call can send
 * `Authorization: Bearer <token>` without each caller threading the value through.
 */
object AuthSession {
    @Volatile
    var token: String? = null

    @Volatile
    var debugLogging: Boolean = false

    @Volatile
    var onUnauthorized: (() -> Unit)? = null

    private val mainHandler = Handler(Looper.getMainLooper())

    fun notifyUnauthorized() {
        val callback = onUnauthorized ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            callback()
        } else {
            mainHandler.post(callback)
        }
    }
}

/**
 * Attaches the saved Bearer token to `db.nougro.com` requests and treats HTTP 401
 * on authenticated endpoints as session expiry.
 */
class BearerAuthInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val host = original.url.host
        val builder = original.newBuilder()
        val token = AuthSession.token
        if (host.equals(NOUGRO_HOST, ignoreCase = true) &&
            !token.isNullOrBlank() &&
            original.header("Authorization").isNullOrBlank()
        ) {
            builder.header("Authorization", "Bearer $token")
        }
        val response = chain.proceed(builder.build())
        if (response.code == 401 &&
            host.equals(NOUGRO_HOST, ignoreCase = true) &&
            !isUnauthenticatedAuthPath(original.url.encodedPath)
        ) {
            AuthSession.notifyUnauthorized()
        }
        return response
    }

    companion object {
        const val NOUGRO_HOST = "db.nougro.com"

        fun isUnauthenticatedAuthPath(path: String): Boolean {
            val p = path.lowercase()
            return p.contains("/api.php/login") ||
                p.contains("/api.php/register") ||
                p.contains("/api.php/verify_for_reset") ||
                p.contains("/api.php/reset_pin") ||
                p.contains("/api.php/app_version")
        }
    }
}

fun nougroLoggingInterceptor(): HttpLoggingInterceptor {
    return HttpLoggingInterceptor().apply {
        redactHeader("Authorization")
        level = if (AuthSession.debugLogging) {
            HttpLoggingInterceptor.Level.BODY
        } else {
            HttpLoggingInterceptor.Level.NONE
        }
    }
}
