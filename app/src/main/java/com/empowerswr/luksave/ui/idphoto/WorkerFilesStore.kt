package com.empowerswr.luksave.ui.idphoto

import android.content.Context
import com.empowerswr.luksave.PrefsHelper
import com.empowerswr.luksave.network.FileItem
import com.empowerswr.luksave.network.ListFilesService
import com.empowerswr.luksave.network.NetworkModule
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber

/**
 * Shared list_files.php cache so Home, Profile and the ID-photo flow agree on whether
 * the worker already has a PHOTO.jpg, and can refresh after a successful upload.
 */
object WorkerFilesStore {
    private val mutex = Mutex()
    private val _files = MutableStateFlow<List<FileItem>>(emptyList())
    val files: StateFlow<List<FileItem>> = _files
    private val _photo = MutableStateFlow<FileItem?>(null)
    val photo: StateFlow<FileItem?> = _photo
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision
    @Volatile private var justUploadedUntil = 0L

    fun markDirty() {
        justUploadedUntil = System.currentTimeMillis() + 60_000L
        _revision.value = _revision.value + 1
    }

    /** True for a short time after a successful upload, so Home can hide the prompt before list_files catches up. */
    fun hideHomePrompt(photo: FileItem?): Boolean {
        if (photo != null) return true
        return System.currentTimeMillis() < justUploadedUntil
    }

    suspend fun refresh(
        context: Context,
        service: ListFilesService = NetworkModule.listFilesService
    ) {
        mutex.withLock {
            val token = PrefsHelper.getToken(context)
            if (token.isNullOrEmpty()) {
                _files.value = emptyList()
                _photo.value = null
                _ready.value = true
                return
            }
            try {
                val list = service.listFiles("Bearer $token").map { item ->
                    item.copy(name = IdPhotoFiles.displayName(item.name))
                }
                _files.value = list
                val found = IdPhotoFiles.newestIdPhoto(list)
                _photo.value = found
                if (found != null) justUploadedUntil = 0L
                _ready.value = true
            } catch (e: Exception) {
                Timber.e(e, "Failed to refresh worker files for ID photo")
                _ready.value = true
            }
        }
    }

    suspend fun refreshAfterUpload(context: Context) {
        markDirty()
        repeat(4) { i ->
            delay(if (i == 0) 400L else 1500L)
            refresh(context)
            if (_photo.value != null) return
        }
    }
}
