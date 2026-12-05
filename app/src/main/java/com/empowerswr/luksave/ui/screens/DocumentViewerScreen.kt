package com.empowerswr.luksave.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import com.alamin5g.pdf.PDFView
import com.empowerswr.luksave.network.ListFilesService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.File
import java.io.FileInputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentViewerScreen(
    navController: NavController,
    filename: String,
    url: String,
    listFilesService: ListFilesService,
    downloadCompleteFlow: SharedFlow<Pair<Long, String>>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var pdfFile by remember { mutableStateOf<File?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    val decodedFilename = filename.replace("+", " ").replace("%20", " ").trim()

    // Detailed download with logging
    LaunchedEffect(url) {
        isLoading = true
        scope.launch(Dispatchers.IO) {
            try {
                Timber.d("DocumentViewerScreen: Starting download for $decodedFilename")
                Timber.d("DocumentViewerScreen: URL length: ${url.length}")

                val cacheName = "${url.hashCode()}_$decodedFilename"   // To Sign/ and Signed/ copies share a file name
                val file = File(context.cacheDir, cacheName)
                Timber.d("DocumentViewerScreen: Target cache: ${file.absolutePath}")

                // Always download the newest copy. (An older copy kept under the same name in the cache
                // used to be shown here, even after a signed copy had been uploaded.) The cached copy
                // is only used if the download fails, e.g. no internet.
                // Fresh download
                val client = OkHttpClient.Builder().followRedirects(true).build()
                val request = okhttp3.Request.Builder().url(url)
                    .header("Cache-Control", "no-cache, no-store, max-age=0")
                    .header("Pragma", "no-cache")
                    .build()

                Timber.d("DocumentViewerScreen: Executing request...")
                client.newCall(request).execute().use { response ->
                    Timber.d("DocumentViewerScreen: Response code = ${response.code}")

                    if (response.isSuccessful) {
                        response.body?.byteStream()?.use { input ->
                            File(context.cacheDir, "$cacheName.part").outputStream().use { output ->
                                val bytes = input.copyTo(output)
                                Timber.i("DocumentViewerScreen: Downloaded $bytes bytes")
                            }
                        }

                        val part = File(context.cacheDir, "$cacheName.part")
                        if (part.exists() && isValidPdf(part)) {
                            file.delete()
                            part.renameTo(file)
                            pdfFile = file
                            Timber.i("DocumentViewerScreen: ✅ Valid PDF ready")
                        } else {
                            part.delete()
                            Timber.e("DocumentViewerScreen: Downloaded file invalid")
                            if (file.exists() && isValidPdf(file)) pdfFile = file   // fall back to the older copy
                        }
                    } else {
                        Timber.e("DocumentViewerScreen: HTTP ${response.code}")
                        if (file.exists() && isValidPdf(file)) pdfFile = file       // fall back to the older copy
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "DocumentViewerScreen: Download failed")
                val cached = File(context.cacheDir, "${url.hashCode()}_$decodedFilename")
                if (cached.exists() && isValidPdf(cached)) pdfFile = cached         // no internet: older copy
            } finally {
                isLoading = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(decodedFilename) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        if (isLoading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            pdfFile?.let { file ->
                AndroidView(
                    factory = { ctx ->
                        PDFView(ctx).apply {
                            fromFile(file)
                                .enableSwipe(true)
                                .swipeHorizontal(false)
                                .enableDoubletap(true)
                                .enableAnnotationRendering(true)
                                .fitPolicy(PDFView.FitPolicy.WIDTH)
                                .load()
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                )
            } ?: Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Failed to load document")
            }
        }
    }
}

private fun isValidPdf(file: File): Boolean {
    return try {
        FileInputStream(file).use { input ->
            val header = ByteArray(4)
            input.read(header) == 4 &&
                    header[0] == 0x25.toByte() && header[1] == 0x50.toByte() &&
                    header[2] == 0x44.toByte() && header[3] == 0x46.toByte()
        }
    } catch (e: Exception) {
        false
    }
}