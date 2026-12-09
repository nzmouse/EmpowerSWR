package com.empowerswr.luksave.ui.screens

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.empowerswr.luksave.ui.pdf.ContractFiles
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.empowerswr.luksave.network.FileItem
import com.empowerswr.luksave.network.ListFilesService
import com.empowerswr.luksave.network.UploadService
import com.empowerswr.luksave.PrefsHelper
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import retrofit2.HttpException
import java.io.File
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.net.toUri
import com.empowerswr.luksave.MainActivity
import com.empowerswr.luksave.findActivity
import java.net.URLEncoder
import timber.log.Timber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentsScreen(
    uploadService: UploadService,
    listFilesService: ListFilesService,
    navController: NavController
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var isUploading by remember { mutableStateOf(false) }
    var selectedDocumentType by remember { mutableStateOf("") }
    var files by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var isLoadingFiles by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var lastClickTime by rememberSaveable { mutableStateOf(0L) }
    var lastNavigatedFile by rememberSaveable { mutableStateOf<String?>(null) }
    var navigationAttemptCount by remember { mutableStateOf(0) }
    var showUploadChoice by remember { mutableStateOf(false) }

    val documentTypes = listOf(
        "Passport" to "PPT",
        "National ID Card" to "NID",
        "Birth Certificate" to "BC",
        "Driving Licence" to "DL",
        "Police Clearance" to "PC",
        "Medical" to "MED",
        "Contract" to "CON",
        // Letters: codes agreed with File Bot (file name "<Firstname Surname> - <CODE>.pdf")
        "Chief Letter" to "REF_CH",
        "Pastor Letter" to "REF_PS",
        "Spouse Letter" to "SPO",
        "Family Letter" to "FAM",
        "Combined / not sure (Reference)" to "REF"   // File Bot reads it and splits it
    )

    var expanded by remember { mutableStateOf(false) }
    val localContext = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val interactionSource = remember { MutableInteractionSource() }

    LaunchedEffect(Unit) {
        Timber.i("ScreenUsage: DocumentsScreen displayed, workerId=${PrefsHelper.getWorkerId(context) ?: "unknown"}, timestamp=${System.currentTimeMillis()}")
    }

    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Press) {
                expanded = true
                focusManager.clearFocus()
            }
        }
    }

    fun loadFiles() {
        scope.launch {
            isLoadingFiles = true
            isRefreshing = true
            try {
                val token = PrefsHelper.getToken(localContext)
                if (token.isNullOrEmpty()) {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Please log in to view documents")
                        navController.navigate("login") {
                            popUpTo(navController.graph.startDestinationId) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                    Timber.w("File list failed: No valid JWT")
                } else {
                    val fileList = listFilesService.listFiles("Bearer $token")
                    files = fileList?.map { item ->
                        item.copy(name = item.name.replace("+", " ").replace("%20", " ").trim())
                    } ?: emptyList()
                }
            } catch (e: HttpException) {
                Timber.tag("DocumentsScreen").e(e, "File list failed: HTTP ${e.code()} ${e.message()}")
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Failed to load files: HTTP ${e.code()}")
                }
            } catch (e: Exception) {
                Timber.tag("DocumentsScreen").e(e, "File list failed: ${e.message}")
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Failed to load files: ${e.message ?: "Unknown error"}")
                }
            } finally {
                isLoadingFiles = false
                isRefreshing = false
            }
        }
    }

    LaunchedEffect(Unit) {
        loadFiles()
    }

    // Reload the list when coming back to this screen (e.g. after signing a document),
    // so the newest file is shown. The first load above covers the first visit.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var firstResume = true
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (firstResume) firstResume = false else loadFiles()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // PDF picker (system document picker – no media permissions needed)
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && selectedDocumentType.isNotEmpty()) {
            isUploading = true
            coroutineScope.launch {
                try {
                    uploadFile(localContext, uri, selectedDocumentType, documentTypes, uploadService, isScanned = false)
                    snackbarHostState.showSnackbar("Upload successful")
                    loadFiles()
                } catch (e: HttpException) {
                    Timber.tag("DocumentsScreen").e(e, "Upload failed: HTTP ${e.code()} ${e.message()}")
                    val errorBody = e.response()?.errorBody()?.string()
                    snackbarHostState.showSnackbar("Upload failed: HTTP ${e.code()} ${errorBody ?: e.message()}")
                } catch (e: Exception) {
                    Timber.tag("DocumentsScreen").e(e, "Upload failed: ${e.message}")
                    snackbarHostState.showSnackbar("Upload failed: ${e.message ?: "Unknown error"}")
                } finally {
                    isUploading = false
                }
            }
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Please select a file and document type")
            }
        }
    }

    // Photo picker (Android Photo Picker – no READ_MEDIA_* permissions)
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && selectedDocumentType.isNotEmpty()) {
            isUploading = true
            coroutineScope.launch {
                try {
                    val pdfFile = imageUriToPdfFile(localContext, uri)
                    if (pdfFile == null) {
                        snackbarHostState.showSnackbar("Could not convert photo to PDF")
                        return@launch
                    }
                    // Upload the generated PDF (treat as scanned so it gets .pdf extension)
                    uploadFileFromLocalFile(
                        localContext,
                        pdfFile,
                        selectedDocumentType,
                        documentTypes,
                        uploadService
                    )
                    snackbarHostState.showSnackbar("Photo converted to PDF and uploaded")
                    loadFiles()
                } catch (e: HttpException) {
                    Timber.tag("DocumentsScreen").e(e, "Upload failed: HTTP ${e.code()} ${e.message()}")
                    snackbarHostState.showSnackbar("Upload failed: HTTP ${e.code()} ${e.message()}")
                } catch (e: Exception) {
                    Timber.tag("DocumentsScreen").e(e, "Upload failed: ${e.message}")
                    snackbarHostState.showSnackbar("Upload failed: ${e.message ?: "Unknown error"}")
                } finally {
                    isUploading = false
                }
            }
        }
    }

    val scannerOptions = GmsDocumentScannerOptions.Builder()
        .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
        .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
        .setPageLimit(
            when (selectedDocumentType) {
                "Contract", "Medical" -> 20
                "Driving Licence" -> 2   // front + back
                else -> 1
            }
        )
        .build()
    val scanner = GmsDocumentScanning.getClient(scannerOptions)
    val scannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        scope.launch {
            if (activityResult.resultCode == Activity.RESULT_OK) {
                val result = GmsDocumentScanningResult.fromActivityResultIntent(activityResult.data)
                if (result != null && selectedDocumentType.isNotEmpty()) {
                    isUploading = true
                    try {
                        val pdfUri = result.pdf?.uri
                        if (pdfUri != null) {
                            uploadFile(localContext, pdfUri, selectedDocumentType, documentTypes, uploadService, isScanned = true)
                            snackbarHostState.showSnackbar("Scan and upload successful")
                            loadFiles()
                        } else {
                            snackbarHostState.showSnackbar("Failed to scan document")
                            Timber.tag("DocumentsScreen").e("Scanner failed: No PDF URI")
                        }
                    } catch (e: HttpException) {
                        Timber.tag("DocumentsScreen").e(e, "Upload failed: HTTP ${e.code()} ${e.message()}")
                        snackbarHostState.showSnackbar("Upload failed: HTTP ${e.code()} ${e.message()}")
                    } catch (e: Exception) {
                        Timber.tag("DocumentsScreen").e(e, "Upload failed: ${e.message}")
                        snackbarHostState.showSnackbar("Upload failed: ${e.message ?: "Unknown error"}")
                    } finally {
                        isUploading = false
                    }
                }
            } else if (activityResult.resultCode == Activity.RESULT_CANCELED) {
                snackbarHostState.showSnackbar("Scan cancelled")
            } else {
                snackbarHostState.showSnackbar("Scan failed")
                Timber.tag("DocumentsScreen").e("Scan failed: resultCode=${activityResult.resultCode}")
            }
        }
    }

    val refreshState = rememberPullToRefreshState()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Button(
                onClick = { navController.navigate("idPhoto") },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Foto blong ID / ID photo")
            }
            Spacer(modifier = Modifier.height(16.dp))

            // Document type dropdown
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = selectedDocumentType,
                    onValueChange = { },
                    label = { Text("Select Document Type") },
                    modifier = Modifier.fillMaxWidth(),
                    readOnly = true,
                    interactionSource = interactionSource,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.None),
                    trailingIcon = {
                        IconButton(onClick = {
                            expanded = true
                            focusManager.clearFocus()
                        }) {
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = "Dropdown"
                            )
                        }
                    }
                )
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = {
                        expanded = false
                        focusManager.clearFocus()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset(y = 8.dp)
                ) {
                    documentTypes.forEach { (type, _) ->
                        DropdownMenuItem(
                            text = { Text(type) },
                            onClick = {
                                selectedDocumentType = type
                                expanded = false
                                focusManager.clearFocus()
                                Timber.d("DocumentsScreen: Selected document type: $type")
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Scan + Upload buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Button(
                    onClick = {
                        if (selectedDocumentType.isEmpty()) {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Please select a document type")
                            }
                        } else {
                            val token = PrefsHelper.getToken(localContext)
                            if (token.isNullOrEmpty()) {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Please log in to scan documents")
                                    navController.navigate("login") {
                                        popUpTo(navController.graph.startDestinationId) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            } else {
                                coroutineScope.launch {
                                    try {
                                        val activity = localContext.findActivity()
                                        if (activity != null) {
                                            scanner.getStartScanIntent(activity)
                                                .addOnSuccessListener { intentSender ->
                                                    scannerLauncher.launch(
                                                        IntentSenderRequest.Builder(intentSender).build()
                                                    )
                                                }
                                                .addOnFailureListener { e ->
                                                    coroutineScope.launch {
                                                        snackbarHostState.showSnackbar("Failed to start scanner: ${e.message ?: "Unknown error"}")
                                                    }
                                                }
                                        } else {
                                            snackbarHostState.showSnackbar("Activity context required to start scanner")
                                        }
                                    } catch (e: Exception) {
                                        snackbarHostState.showSnackbar("Scanner error: ${e.message ?: "Unknown error"}")
                                        Timber.tag("DocumentsScreen").e(e, "Scanner error")
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp)
                ) {
                    Text("Scan Document")
                }

                Button(
                    onClick = {
                        if (selectedDocumentType.isEmpty()) {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Please select a document type")
                            }
                        } else {
                            val token = PrefsHelper.getToken(localContext)
                            if (token.isNullOrEmpty()) {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Please log in to upload documents")
                                    navController.navigate("login") {
                                        popUpTo(navController.graph.startDestinationId) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            } else {
                                showUploadChoice = true
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp)
                ) {
                    Text("Upload Document")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Documents to Sign (still needs a signature, including a newer version), Signed Documents
            // (the up-to-date signed copy), then Uploaded Documents. See ContractFiles for what goes where.
            val docEntries = remember(files) {
                files.map { ContractFiles.Entry(it, it.url, ContractFiles.parseDate(it.modified), it.folder, it.etag, it.signedFromEtag) }
            }
            val toSignList = remember(docEntries) { ContractFiles.documentsToSign(docEntries) }
            val signedList = remember(docEntries) { ContractFiles.signedDocuments(docEntries) }
            val mainFiles = remember(docEntries) { ContractFiles.uploadedList(docEntries).map { it.item } }
            val signingSectionsShown = toSignList.isNotEmpty() || signedList.isNotEmpty()

            // Row and icon share this. A second tap within 2 seconds does not open another copy.
            val openListedFile: (String, Boolean) -> Unit = { url, forSigning ->
                val currentTime = System.currentTimeMillis()
                if (isDocumentOpenAllowed(currentTime, lastClickTime)) {
                    lastClickTime = currentTime
                    scope.launch {
                        val fn = ContractFiles.fileNameOf(url)
                        val encodedFilename = URLEncoder.encode(fn, "UTF-8")
                        val encodedUrl = URLEncoder.encode(url, "UTF-8")
                        val route = if (forSigning) "contractSigning" else "documentViewer"
                        navController.navigate("$route/$encodedFilename/$encodedUrl")
                    }
                }
            }

            // File list
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { loadFiles() },
                state = refreshState,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (files.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            LazyColumn {
                                if (toSignList.isNotEmpty()) {
                                    item {
                                        Text(
                                            text = "Documents to Sign",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                    }
                                    items(toSignList) { ts ->
                                        val name = ContractFiles.fileNameOf(ts.unsigned.url)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(
                                                    onClickLabel = "Read and sign",
                                                    onClick = { openListedFile(ts.unsigned.url, true) }
                                                )
                                                .padding(vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PictureAsPdf,
                                                contentDescription = name,
                                                modifier = Modifier.size(50.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(ContractFiles.label(ts.unsigned.url, ts.unsigned.folder) ?: "Document (to sign)", fontWeight = FontWeight.Bold)
                                                Text(
                                                    toSignRowHint(signed = false, stale = ts.staleSigned != null),
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                            IconButton(onClick = { openListedFile(ts.unsigned.url, true) }) {
                                                Icon(
                                                    Icons.Default.Edit,
                                                    "Sign $name",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 8.dp),
                                            thickness = 1.dp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                        )
                                    }
                                }
                                if (signedList.isNotEmpty()) {
                                    item {
                                        Spacer(modifier = Modifier.height(if (toSignList.isNotEmpty()) 16.dp else 0.dp))
                                        Text(
                                            text = "Signed Documents",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                    }
                                    items(signedList) { signed ->
                                        val name = ContractFiles.fileNameOf(signed.url)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(
                                                    onClickLabel = "View signed copy",
                                                    onClick = { openListedFile(signed.url, false) }
                                                )
                                                .padding(vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PictureAsPdf,
                                                contentDescription = name,
                                                modifier = Modifier.size(50.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("${ContractFiles.titleOf(signed.url)} (signed)", color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)
                                                Text(toSignRowHint(signed = true, stale = false), style = MaterialTheme.typography.bodySmall)
                                            }
                                            IconButton(onClick = { openListedFile(signed.url, false) }) {
                                                Icon(
                                                    Icons.Default.Edit,
                                                    "View signed $name",
                                                    tint = Color(0xFF2E7D32)
                                                )
                                            }
                                        }
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 8.dp),
                                            thickness = 1.dp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                        )
                                    }
                                }
                                item {
                                    Spacer(modifier = Modifier.height(if (signingSectionsShown) 16.dp else 0.dp))
                                    Text(
                                        text = "Uploaded Documents",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                                items(mainFiles) { file ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (file.extension in listOf("jpg", "jpeg", "png")) {
                                            AsyncImage(
                                                model = file.url,
                                                contentDescription = file.name,
                                                modifier = Modifier.size(50.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.PictureAsPdf,
                                                contentDescription = file.name,
                                                modifier = Modifier.size(50.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(ContractFiles.label(file.url, file.folder) ?: file.name, modifier = Modifier.weight(1f))
                                        IconButton(
                                            onClick = {
                                                val currentTime = System.currentTimeMillis()
                                                if (currentTime - lastClickTime > 2000) {
                                                    lastClickTime = currentTime
                                                    val fullFilename = ContractFiles.fileNameOf(file.url)

                                                    scope.launch {
                                                        val encodedFilename = URLEncoder.encode(fullFilename, "UTF-8")
                                                        val encodedUrl = URLEncoder.encode(file.url, "UTF-8")

                                                        // Signed copies (incl. legacy "- CON") and ordinary documents open in the viewer.
                                                        // Documents to sign are handled in "Documents to Sign"; other old files with
                                                        // "Contract" in the name, and root LOO / IEA files, still open for signing.
                                                        val kind = ContractFiles.kindOf(file.url, file.folder)
                                                        val oldStyleContract = kind == ContractFiles.Kind.OTHER &&
                                                            (ContractFiles.isRootContract(file.url, file.folder) || fullFilename.contains("Contract", ignoreCase = true))
                                                        if (kind == ContractFiles.Kind.TO_SIGN || oldStyleContract) {
                                                            navController.navigate("contractSigning/$encodedFilename/$encodedUrl")
                                                        } else {
                                                            navController.navigate("documentViewer/$encodedFilename/$encodedUrl")
                                                        }
                                                    }
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Default.Visibility, "View ${file.name}")
                                        }
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    try {
                                                        val fullFilename = ContractFiles.fileNameOf(file.url)
                                                        val downloadId = downloadFile(context, file.url, fullFilename.substringBeforeLast("."), fullFilename.substringAfterLast("."))
                                                        snackbarHostState.showSnackbar("Downloading $fullFilename")
                                                        (context.findActivity() as? MainActivity)?.storeDownload(downloadId, fullFilename)
                                                    } catch (e: Exception) {
                                                        Timber.tag("DocumentsScreen").e(e, "Download failed")
                                                        snackbarHostState.showSnackbar("Download failed: ${e.message}")
                                                    }
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Download,
                                                contentDescription = "Download ${file.name}"
                                            )
                                        }
                                    }
                                    if (file != mainFiles.last()) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 8.dp),
                                            thickness = 1.dp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "No documents found",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            if (isUploading) {
                Spacer(modifier = Modifier.height(16.dp))
                CircularProgressIndicator()
            }
        }
    }

    // Upload choice dialog (PDF vs Photo)
    if (showUploadChoice) {
        AlertDialog(
            onDismissRequest = { showUploadChoice = false },
            title = { Text("Upload Document") },
            text = { Text("Choose a PDF file or select a photo (it will be converted to PDF)") },
            confirmButton = {
                TextButton(onClick = {
                    showUploadChoice = false
                    pdfPicker.launch("application/pdf")
                }) { Text("PDF") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showUploadChoice = false
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }) { Text("Photo") }
            }
        )
    }
}

/** How soon a second tap may open another document. The row and the pen share it. */
internal const val DOCUMENT_OPEN_GUARD_MS = 2_000L

internal fun isDocumentOpenAllowed(nowMillis: Long, lastClickMillis: Long): Boolean =
    nowMillis - lastClickMillis > DOCUMENT_OPEN_GUARD_MS

/** Hint under a Documents to Sign row. An unsigned row does not tell the worker to tap the pen. */
internal fun toSignRowHint(signed: Boolean, stale: Boolean): String = when {
    signed -> "Signed. Tap to view your signed copy"
    stale -> "A new version needs your signature again"
    else -> "Tap to read and sign"
}

/**
 * Converts a selected image URI into a single-page PDF file in the app cache.
 * Returns the generated File, or null on failure.
 */
private fun imageUriToPdfFile(context: Context, imageUri: Uri): File? {
    return try {
        val bitmap = context.contentResolver.openInputStream(imageUri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: return null

        // Scale down very large images to keep PDF size reasonable
        val maxDim = 2000
        val scaled: Bitmap = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val scale = maxDim.toFloat() / maxOf(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            ).also { if (it != bitmap) bitmap.recycle() }
        } else {
            bitmap
        }

        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(scaled.width, scaled.height, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        page.canvas.drawBitmap(scaled, 0f, 0f, null)
        pdfDocument.finishPage(page)

        val pdfFile = File(context.cacheDir, "photo_${System.currentTimeMillis()}.pdf")
        pdfFile.outputStream().use { out -> pdfDocument.writeTo(out) }
        pdfDocument.close()
        scaled.recycle()

        pdfFile
    } catch (e: Exception) {
        Timber.tag("DocumentsScreen").e(e, "Failed to convert image to PDF")
        null
    }
}

/**
 * Uploads a file that is already a local File (used for the photo→PDF path).
 */
private suspend fun uploadFileFromLocalFile(
    context: Context,
    localFile: File,
    docType: String,
    docTypes: List<Pair<String, String>>,
    uploadService: UploadService
) {
    val (givenName, surname) = PrefsHelper.getWorkerDetails(context)
    val capitalizedGivenName = givenName.split(" ").joinToString(" ") { it.lowercase().replaceFirstChar { c -> c.uppercaseChar() } }
    val capitalizedSurname = surname.split(" ").joinToString(" ") { it.lowercase().replaceFirstChar { c -> c.uppercaseChar() } }
    val code = docTypes.find { it.first == docType }?.second ?: run {
        Timber.tag("DocumentsScreen").e("Invalid docType %s", docType)
        return
    }
    val fileName = "$capitalizedGivenName $capitalizedSurname - $code.pdf"

    val contentType = "application/pdf".toMediaType()
    val requestFile = localFile.asRequestBody(contentType)
    val body = MultipartBody.Part.createFormData("file", fileName, requestFile)
    val token = PrefsHelper.getToken(context)

    try {
        uploadService.uploadFile("Bearer $token", body)
    } catch (e: HttpException) {
        Timber.tag("DocumentsScreen").e(e, "Upload failed: HTTP")
        val errorBody = e.response()?.errorBody()?.string()
        throw HttpException(e.response()!!).apply {
            initCause(Exception("HTTP ${e.code()}: ${errorBody ?: e.message()}"))
        }
    }
}

private suspend fun uploadFile(
    context: Context,
    uri: Uri,
    docType: String,
    docTypes: List<Pair<String, String>>,
    uploadService: UploadService,
    isScanned: Boolean = false
) {
    val contentResolver = context.contentResolver
    val (givenName, surname) = PrefsHelper.getWorkerDetails(context)
    val capitalizedGivenName = givenName.split(" ").joinToString(" ") { it.lowercase().replaceFirstChar { it -> it.uppercaseChar() } }
    val capitalizedSurname = surname.split(" ").joinToString(" ") { it.lowercase().replaceFirstChar { it -> it.uppercaseChar() } }
    val code = docTypes.find { it.first == docType }?.second ?: run {
        Timber.tag("DocumentsScreen").e("Invalid docType %s", docType)
        return
    }
    val extension = if (isScanned) {
        "pdf"
    } else {
        val mimeType = contentResolver.getType(uri)?.lowercase()
        when (mimeType) {
            "application/pdf" -> "pdf"
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            else -> {
                Timber.tag("DocumentsScreen").e("Unsupported MIME type: %s", mimeType)
                return
            }
        }
    }
    val fileName = "$capitalizedGivenName $capitalizedSurname - $code.$extension"
    val tempFile = File(context.cacheDir, fileName)

    try {
        contentResolver.openInputStream(uri)?.use { input ->
            tempFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: run {
            Timber.tag("DocumentsScreen").e("Could not open input stream for uri")
            return
        }
    } catch (e: Exception) {
        Timber.tag("DocumentsScreen").e(e, "File copy failed")
        throw e
    }

    val contentType = if (isScanned) {
        "application/pdf".toMediaType()
    } else {
        contentResolver.getType(uri)?.toMediaType() ?: "application/octet-stream".toMediaType()
    }
    val requestFile = tempFile.asRequestBody(contentType)
    val body = MultipartBody.Part.createFormData("file", fileName, requestFile)
    val token = PrefsHelper.getToken(context)
    try {
        uploadService.uploadFile("Bearer $token", body)
    } catch (e: HttpException) {
        Timber.tag("DocumentsScreen").e(e, "Upload failed: HTTP")
        val errorBody = e.response()?.errorBody()?.string()
        throw HttpException(e.response()!!).apply { initCause(Exception("HTTP ${e.code()}: ${errorBody ?: e.message()}")) }
    }
}

private fun downloadFile(context: Context, url: String, name: String, extension: String): Long {
    val normalizedName = name.replace("+", " ").replace("%20", " ").trim()
    val targetFilename = "$normalizedName.$extension"
    val file = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), targetFilename)
    if (file.exists()) {
        file.delete()
    }
    val request = DownloadManager.Request(url.toUri())
        .setTitle("Downloading $normalizedName")
        .setDescription("Downloading $targetFilename")
        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, targetFilename)
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setAllowedOverMetered(true)
        .setAllowedOverRoaming(true)
    val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    val downloadId = downloadManager.enqueue(request)
    Timber.i("Started download: $targetFilename with ID: $downloadId")
    (context.findActivity() as? MainActivity)?.storeDownload(downloadId, targetFilename)
    return downloadId
}
