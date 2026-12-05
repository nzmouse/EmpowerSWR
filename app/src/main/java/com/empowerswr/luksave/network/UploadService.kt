package com.empowerswr.luksave.network

import okhttp3.MultipartBody
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

interface UploadService {
    @Multipart
    @POST("uploads.php")
    suspend fun uploadFile(
        @Header("Authorization") token: String,
        @Part file: MultipartBody.Part,
        @Header("X-Is-Signed") isSigned: String = "false",
        // Folder inside the worker's folder where the file should be stored, e.g. "Signed". Not sent when null.
        @Header("X-Target-Folder") targetFolder: String? = null,
        /** Optional check-report note for an ID photo; current servers ignore this header. */
        @Header("X-Photo-Checks") photoChecks: String? = null
    ): String
}
