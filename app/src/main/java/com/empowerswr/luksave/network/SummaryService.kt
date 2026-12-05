package com.empowerswr.luksave.network

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header

/**
 * The contract summary of the worker's current team (server: docs/server-fix/summary.php).
 * Returned as [Response] so a 404 (summary.php not on the server yet) or a {"found":false} can be
 * explained to the worker, and the HTTP status can be written to Logcat (tag LuksaveSummary).
 */
interface SummaryService {
    @GET("summary.php")
    suspend fun summary(@Header("Authorization") token: String): Response<String>
}
