package com.empowerswr.luksave.network

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Header

interface ListFilesService {
    @GET("list_files.php")
    suspend fun listFiles(@Header("Authorization") token: String): List<FileItem>
}

data class FileItem(
    val name: String,
    val url: String,
    val extension: String,
    // Optional: when the file was last changed. list_files.php does not send this yet; once it does
    // (any of these names, as epoch seconds/millis or a date text) re-signing by date starts to work.
    @SerializedName(
        value = "modified",
        alternate = ["last_modified", "lastModified", "modified_at", "updated_at", "uploaded_at", "date", "mtime"]
    )
    val modified: Any? = null,
    // Optional: folder inside the worker's folder ("To Sign", "Signed"). If the server doesn't send it,
    // the folder is read from the file's URL.
    @SerializedName(value = "folder", alternate = ["dir", "prefix", "path"])
    val folder: String? = null,
    // Optional: ETag of the file (changes whenever it is replaced), and for a Signed/ copy the ETag of the
    // To Sign/ file it was signed from. If both are present they decide "signed or not"; otherwise dates are used.
    @SerializedName("etag")
    val etag: String? = null,
    @SerializedName("signed_from_etag")
    val signedFromEtag: String? = null
)