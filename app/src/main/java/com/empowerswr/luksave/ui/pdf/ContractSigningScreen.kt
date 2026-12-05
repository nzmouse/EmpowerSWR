package com.empowerswr.luksave.ui.pdf

import android.content.Context
import android.graphics.Bitmap
import android.util.SizeF
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.alamin5g.pdf.PDFView
import com.empowerswr.luksave.PrefsHelper
import com.empowerswr.luksave.network.NetworkModule
import com.empowerswr.luksave.network.SummaryService
import com.empowerswr.luksave.network.UploadService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import timber.log.Timber
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContractSigningScreen(
    filename: String,
    contractUrl: String,
    uploadService: UploadService,
    onClose: () -> Unit,
    summaryService: SummaryService = NetworkModule.summaryService
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pdfFile by remember { mutableStateOf<File?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var currentPage by remember { mutableStateOf(0) }
    var totalPages by remember { mutableStateOf(0) }

    var currentTool by remember { mutableStateOf(Tool.NONE) }
    var showSignaturePad by remember { mutableStateOf(false) }
    var pendingSignatureBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val annotations = remember { mutableStateListOf<PlacedAnnotation>() }
    var placing by remember { mutableStateOf<AnnotationType?>(null) }   // free placement dialog (PDFs without form fields)

    // ----- Fillable-form mode (File Bot's LOO / IEA with real form fields) -----
    // formInfo == null  -> still checking, or the PDF has no form fields (old behaviour is used).
    var formInfo by remember { mutableStateOf<PdfFormSigner.FormInfo?>(null) }
    val isFormPdf = formInfo?.hasFormFields == true
    // How many automatic signing spots the PDF has (signature fields, or a known visa-form box). 0 = signed by hand.
    var spotCount by remember { mutableStateOf<Int?>(null) }   // null = still checking
    val workerTicks = remember { mutableStateListOf<String>() }      // boxes the worker tapped on
    val workerUnticks = remember { mutableStateListOf<String>() }    // OPTIONAL boxes the PDF had ticked and the worker answered "No" on
    var agreedAll by remember { mutableStateOf(false) }              // "I agree to all the conditions above"
    // Conditions must be agreed before signing (not for sign-only visa forms, which have no conditions to read).
    val needsAgree = isFormPdf && formInfo?.conditions?.isNotEmpty() == true
    // No signature box of its own (no field, no known visa form): the worker drags the signature to the right place.
    val needsManualSignature = spotCount != null && (formInfo?.signatureSpots.isNullOrEmpty())
    val isToSignDoc = ContractFiles.kindOf(contractUrl) == ContractFiles.Kind.TO_SIGN
    val hasManualSignature = annotations.any { it.type == AnnotationType.SIGNATURE }
    var formSignature by remember { mutableStateOf<DrawnSignature?>(null) }  // signature for all signature spots
    var showCheckboxList by remember { mutableStateOf(false) }
    // Contract summary (LOO / IEA only). Always show a Samari / Summary entry on those files; the card explains if the server has none yet.
    val wantsSummary = remember(filename) { ContractSummary.isLooOrIea(filename) }
    val fileTitle = remember(filename) { ContractSummary.displayNameOf(filename) }
    var summaryLoad by remember { mutableStateOf<ContractSummary.Load>(ContractSummary.Load.Idle) }
    val summary = (summaryLoad as? ContractSummary.Load.Ready)?.summary
    var showSummary by remember { mutableStateOf(false) }
    var showSummaryReason by remember { mutableStateOf(false) }
    var summaryAutoShown by remember { mutableStateOf(false) }
    var summaryLang by remember { mutableStateOf(ContractSummary.Lang.BI) }
    var summaryRetry by remember { mutableStateOf(0) }
    var confirmUntickedSave by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    // What the viewer shows: the original, or a preview with the worker's ticks/signature applied.
    var viewerFile by remember { mutableStateOf<File?>(null) }
    var viewerVersion by remember { mutableStateOf(0) }
    var viewerStartPage by remember { mutableStateOf(0) }
    var jumpToPage by remember { mutableStateOf<Int?>(null) }   // page to show after the next preview rebuild
    var showLeaveConfirm by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    // Anything the worker has done that would be lost on leaving.
    val hasUnsavedChanges = workerTicks.isNotEmpty() || workerUnticks.isNotEmpty() || formSignature != null || annotations.isNotEmpty()
    val requestClose: () -> Unit = {
        if (isSaving) { /* wait for the save to finish */ }
        else if (hasUnsavedChanges) showLeaveConfirm = true
        else onClose()
    }
    BackHandler(enabled = true) { requestClose() }

    // One place that runs the save for form PDFs and reports success or the real reason for failure.
    var saveWarning by remember { mutableStateOf<String?>(null) }
    val saveForm: () -> Unit = {
        val src = pdfFile
        if (src != null && !isSaving) {
            isSaving = true
            scope.launch {
                val outcome = saveFormAndUpload(src, formSignature, workerTicks.toSet(), filename, contractUrl, uploadService, context, formInfo?.fallbackSpots.orEmpty(), workerUnticks.toSet(), annotations.toList())
                isSaving = false
                if (outcome.error != null) {
                    saveError = outcome.error
                } else if (outcome.warning != null) {
                    // Uploaded, but the server's copy does not look like the signed file: tell the worker.
                    saveWarning = outcome.warning
                } else {
                    Toast.makeText(context, "Signed copy saved and checked on the server", Toast.LENGTH_LONG).show()
                    onClose()
                }
            }
        }
    }

    LaunchedEffect(contractUrl, wantsSummary, summaryRetry) {
        if (!wantsSummary) return@LaunchedEffect
        val token = PrefsHelper.getToken(context)
        if (token == null) {
            summaryLoad = ContractSummary.Load.None(ContractSummary.Load.Reason.NO_TOKEN)
            Timber.tag("LuksaveSummary").w("GET summary.php skipped: no auth token (PrefsHelper.getToken was null)")
            return@LaunchedEffect
        }
        summaryLoad = ContractSummary.Load.Loading
        summaryLoad = try {
            val resp = withContext(Dispatchers.IO) { summaryService.summary("Bearer $token") }
            val errBody = try { resp.errorBody()?.string() } catch (_: Exception) { null }
            val body = resp.body() ?: errBody
            val preview = body?.replace(Regex("\\s+"), " ")?.take(500) ?: ""
            Timber.tag("LuksaveSummary").i("GET summary.php -> HTTP ${resp.code()} ${resp.message()} tokenChars=${token.length} bytes=${body?.length ?: 0} body=$preview")
            val load = ContractSummary.loadFromReply(resp.code(), body)
            when (load) {
                is ContractSummary.Load.Ready -> {
                    val pay = ContractSummary.resolvedPay(load.summary)
                    Timber.tag("LuksaveSummary").i(
                        "summary ready: ${load.summary.facts.size} facts, ${load.summary.sections.size} sections, ${load.summary.conditions.size} condition texts; " +
                            "${ContractSummary.fxDebug(load.summary)}; currency=${pay.currency ?: "none"} hours=${pay.hours} (${pay.hoursFrom}) rate=${pay.rate} rate2=${pay.rateLevel2}"
                    )
                }
                is ContractSummary.Load.None -> Timber.tag("LuksaveSummary").w("summary not shown: ${load.reason}")
                else -> {}
            }
            load
        } catch (e: Exception) {
            Timber.tag("LuksaveSummary").w(e, "GET summary.php failed: ${e.javaClass.simpleName} ${e.message}")
            ContractSummary.loadFromError(e)
        }
    }

    LaunchedEffect(contractUrl) {
        downloadContract(contractUrl, context) { file ->
            pdfFile = file
            viewerFile = file
            if (file == null) {
                isLoading = false
                return@downloadContract
            }
            scope.launch {
                formInfo = withContext(Dispatchers.IO) {
                    try {
                        PdfFormSigner.inspect(file, filename).also { spotCount = it.signatureSpots.size }.takeIf { it.hasFormFields }
                    } catch (e: Exception) {
                        Timber.e(e, "Could not read form fields; using free placement")
                        spotCount = 0
                        null
                    }
                }
                formInfo?.let {
                    Timber.i("Form PDF: ${it.checkboxes.size} checkboxes (${it.untickedCheckboxes.size} unticked), ${it.signatureSpots.size} signature spot(s)${if (it.signOnly) ", sign-only visa form (fixed signature box)" else ""}")
                }
                isLoading = false
            }
        }
    }

    // Rebuild the on-screen preview whenever the worker ticks a box or signs (form mode only).
    val previewKey = Triple(workerTicks.toList() to workerUnticks.toList(), formSignature, annotations.toList())
    LaunchedEffect(previewKey, isFormPdf) {
        val original = pdfFile ?: return@LaunchedEffect
        if (!isFormPdf) return@LaunchedEffect
        if (workerTicks.isEmpty() && workerUnticks.isEmpty() && formSignature == null && annotations.isEmpty()) {
            if (viewerFile != original) { viewerFile = original; viewerStartPage = jumpToPage ?: currentPage; jumpToPage = null; viewerVersion++ }
            return@LaunchedEffect
        }
        val preview = File(context.cacheDir, "preview_${System.currentTimeMillis()}.pdf")
        val result = withContext(Dispatchers.IO) {
            PdfSigningUtils.signFormPdf(original, preview, formSignature, workerTicks.toSet(), flatten = true, fallbackSpots = formInfo?.fallbackSpots.orEmpty(), untickedByWorker = workerUnticks.toSet(), manual = annotations.toList())
        }
        if (result.success) {
            val old = viewerFile
            viewerFile = preview
            viewerStartPage = jumpToPage ?: currentPage
            jumpToPage = null
            viewerVersion++
            if (old != null && old != original && old.name.startsWith("preview_")) old.delete()
        } else {
            preview.delete()
            Timber.e("Preview failed: ${result.message}")
            Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
        }
    }

    // Free placement: show what the worker placed by re-drawing the preview from the original (not from a preview).
    LaunchedEffect(annotations.size, isFormPdf, spotCount) {
        val original = pdfFile ?: return@LaunchedEffect
        if (isFormPdf || spotCount == null) return@LaunchedEffect
        if (annotations.isEmpty()) return@LaunchedEffect
        val preview = File(context.cacheDir, "preview_${System.currentTimeMillis()}.pdf")
        val ok = withContext(Dispatchers.IO) { PdfSigningUtils.fillAndSignContract(original, preview, emptyMap(), annotations.toList()) }
        if (ok) {
            val old = viewerFile
            viewerFile = preview
            viewerStartPage = jumpToPage ?: currentPage
            jumpToPage = null
            viewerVersion++
            if (old != null && old != original && old.name.startsWith("preview_")) old.delete()
        } else {
            preview.delete()
            Toast.makeText(context, "Could not show the placed signature", Toast.LENGTH_LONG).show()
        }
    }

    val signedAlready = formInfo?.let { if (it.signatureSpots.isNotEmpty()) formSignature != null else hasManualSignature } ?: hasManualSignature
    val canSign = !needsAgree || agreedAll
    val canSave = !isSaving && canSign && !(isToSignDoc && !signedAlready)
    // Show the summary by itself the first time a To Sign document opens (once the document and the summary are both ready).
    LaunchedEffect(summary, isLoading, formInfo) {
        if (summary != null && !isLoading && isToSignDoc && !summaryAutoShown) {
            summaryAutoShown = true
            showSummary = true
        }
    }
    val summaryNext = when {
        needsAgree && !agreedAll -> SummaryNext.CONDITIONS
        isToSignDoc && !signedAlready && canSign -> SummaryNext.SIGN
        else -> SummaryNext.DONE
    }
    val showConditionsButton = isFormPdf && formInfo?.let { it.conditions.isNotEmpty() || it.choices.isNotEmpty() } == true
    val showTickButton = !isFormPdf
    val shortName = fileTitle.substringBeforeLast('.').ifBlank { "Sign document" }

    fun requestSave() {
        val info = formInfo
        if (isSaving || pdfFile == null) return
        if (needsAgree && !agreedAll) {
            Toast.makeText(context, "First agree to the conditions", Toast.LENGTH_SHORT).show()
            showCheckboxList = true
            return
        }
        val already = if (info != null && info.signatureSpots.isNotEmpty()) formSignature != null else hasManualSignature
        if (isToSignDoc && !already) {
            Toast.makeText(context, "Please sign first", Toast.LENGTH_LONG).show()
            currentTool = Tool.SIGNATURE
            showSignaturePad = true
            return
        }
        if (isFormPdf && info != null) {
            if (info.signatureSpots.isNotEmpty() && formSignature == null) {
                Toast.makeText(context, "Please sign first", Toast.LENGTH_LONG).show()
                showSignaturePad = true
            } else if (info.untickedCheckboxes.any { it.name !in workerTicks }) {
                confirmUntickedSave = true
            } else {
                saveForm()
            }
        } else {
            isSaving = true
            scope.launch {
                val outcome = saveAndUpload(pdfFile!!, annotations.toList(), filename, contractUrl, uploadService, context)
                isSaving = false
                if (outcome.error == null) onClose() else saveError = outcome.error
            }
        }
    }

    Scaffold(
        // The activity (and the main Scaffold) already sit below the status bar and above the
        // system nav bar. Applying safeDrawing here again, plus TopAppBar's default status-bar
        // insets, doubles the header after a fullscreen dialog (decorFitsSystemWindows = false)
        // leaks unconsumed insets, and leaves a nav-bar-tall gap under the action buttons.
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            CenterAlignedTopAppBar(
                windowInsets = WindowInsets(0.dp),
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            shortName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (totalPages > 0) {
                            Text("Page ${currentPage + 1} of $totalPages", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = requestClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        bottomBar = {
            SigningActionBar(
                showSummary = wantsSummary,
                onSummary = {
                    if (summary != null) showSummary = true else showSummaryReason = true
                },
                showConditions = showConditionsButton,
                showTick = showTickButton,
                conditionsIsNext = needsAgree && !agreedAll,
                signEnabled = canSign,
                signIsNext = canSign && !canSave && !isSaving,
                saveEnabled = canSave,
                isSaving = isSaving,
                onConditions = { showCheckboxList = true },
                onTick = { placing = AnnotationType.CHECKMARK },
                onSign = {
                    if (needsAgree && !agreedAll) {
                        Toast.makeText(context, "First agree to the conditions", Toast.LENGTH_SHORT).show()
                        showCheckboxList = true
                    } else {
                        currentTool = Tool.SIGNATURE
                        showSignaturePad = true
                    }
                },
                onSave = { requestSave() }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // One slim strip under the header (compact summary icon + the next step / signature status), so the PDF keeps most of the screen.
            val stepHint = when {
                needsAgree && !agreedAll -> "Step 1: Conditions"
                needsManualSignature && !hasManualSignature && spotCount != null -> "Drag your signature"
                else -> null
            }
            val lastAnn = annotations.lastOrNull()
            val sigHint = formInfo?.let { info ->
                when {
                    needsAgree && !agreedAll -> null
                    info.signatureSpots.isEmpty() && lastAnn == null -> null
                    formSignature != null -> "Signed"
                    lastAnn != null && lastAnn.type == AnnotationType.SIGNATURE -> "Signature on page ${lastAnn.pageIndex + 1}"
                    lastAnn != null -> "Tick on page ${lastAnn.pageIndex + 1}"
                    info.signatureSpots.isNotEmpty() && formSignature == null && canSign -> "Tap Sign"
                    else -> null
                }
            }
            val statusText = listOfNotNull(stepHint, sigHint).joinToString("  ·  ").ifBlank { null }
            val showStrip = wantsSummary || statusText != null || lastAnn != null
            if (showStrip) {
                val stripColor = when {
                    needsAgree && !agreedAll -> MaterialTheme.colorScheme.tertiaryContainer
                    wantsSummary && summary != null -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                Surface(color = stripColor, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().height(40.dp).padding(end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (wantsSummary) {
                            SummaryEntryChip(
                                load = summaryLoad,
                                lang = summaryLang,
                                onClick = { if (summary != null) showSummary = true else showSummaryReason = true },
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        if (statusText != null) {
                            Text(
                                statusText,
                                fontSize = 13.sp,
                                fontWeight = if (stepHint != null) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .then(if (stepHint != null) Modifier.clickable { showCheckboxList = true } else Modifier)
                                    .padding(horizontal = 8.dp)
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        if (lastAnn != null) {
                            TextButton(onClick = { annotations.removeAt(annotations.lastIndex) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                                Text("Undo", fontSize = 13.sp)
                            }
                        }
                    }
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (isLoading) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                } else {
                    viewerFile?.let { file ->
                        key(file.path, viewerVersion) {
                            AndroidView(
                                factory = { ctx ->
                                    PDFView(ctx).apply {
                                        fromFile(file)
                                            .enableSwipe(true)
                                            .swipeHorizontal(false)
                                            .enableDoubletap(true)
                                            .enableAnnotationRendering(true)
                                            .fitPolicy(PDFView.FitPolicy.WIDTH)
                                            .defaultPage(viewerStartPage)
                                            .onLoad { pages -> totalPages = pages }
                                            .onPageChange { page, _ -> currentPage = page }
                                            .load()
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }

    // Manual placement (no signature box of its own): scroll the pages, drag the stamp, "Place here".
    val placingNow = placing
    val placeFile = pdfFile
    if (placingNow != null && placeFile != null) {
        ManualPlacementDialog(
            file = placeFile,
            startPage = currentPage,
            isSignature = placingNow == AnnotationType.SIGNATURE,
            stamp = pendingSignatureBitmap,
            onPlaced = { pg, shown ->
                val sig = pendingSignatureBitmap
                if (placingNow == AnnotationType.SIGNATURE && sig != null) {
                    annotations.add(PlacedAnnotation(pg, AnnotationType.SIGNATURE, 0f, 0f, 0f, 0f, sig, shown))
                    Timber.i("Signature placed on page $pg at $shown")
                } else {
                    annotations.add(PlacedAnnotation(pg, AnnotationType.CHECKMARK, 0f, 0f, 0f, 0f, null, shown))
                    Timber.i("Tick placed on page $pg at $shown")
                }
                jumpToPage = pg
                pendingSignatureBitmap = null
                placing = null
                currentTool = Tool.NONE
            },
            onDismiss = { placing = null; pendingSignatureBitmap = null }
        )
    }

    if (showSignaturePad) {
        SignaturePadDialog(
            onSignatureCaptured = { drawn ->
                val bmp = drawn.bitmap
                showSignaturePad = false
                val spots = formInfo?.signatureSpots.orEmpty()
                if (isFormPdf && spots.isNotEmpty()) {
                    // Form PDF: the signature goes into every signature box automatically.
                    formSignature = drawn
                    currentTool = Tool.NONE
                    jumpToPage = spots.first().pageIndex.coerceAtLeast(0)   // take the worker to the first signature
                    Toast.makeText(context, "Signature added in ${spots.size} place${if (spots.size == 1) "" else "s"} - check it on the page", Toast.LENGTH_SHORT).show()
                    Timber.i("Signature captured for ${spots.size} form signature spot(s)")
                } else {
                    // Crop to the ink so the box on the page is the signature, not the whole pad
                    val stamp = PdfSigningUtils.signatureForStamping(drawn)
                    pendingSignatureBitmap = stamp?.let { android.graphics.BitmapFactory.decodeByteArray(it.png, 0, it.png.size) } ?: bmp
                    placing = AnnotationType.SIGNATURE
                    Timber.i("Signature captured and ready for placement")
                }
            },
            onDismiss = { showSignaturePad = false }
        )
    }

    if (showSummaryReason) {
        val retryable = (summaryLoad as? ContractSummary.Load.None)?.reason in setOf(
            ContractSummary.Load.Reason.NO_NETWORK, ContractSummary.Load.Reason.SERVER_ERROR, ContractSummary.Load.Reason.NOT_ON_SERVER,
            ContractSummary.Load.Reason.UNAUTHORISED, ContractSummary.Load.Reason.NO_TOKEN
        )
        AlertDialog(
            onDismissRequest = { showSummaryReason = false },
            title = { Text("Samari / Summary") },
            text = { Text(summaryLoad.message(summaryLang), fontSize = 18.sp) },
            confirmButton = {
                if (retryable) TextButton(onClick = { showSummaryReason = false; summaryRetry++ }) { Text(if (summaryLang == ContractSummary.Lang.BI) "Traem bakegen" else "Try again") }
            },
            dismissButton = { TextButton(onClick = { showSummaryReason = false }) { Text(if (summaryLang == ContractSummary.Lang.BI) "Tru" else "Close") } }
        )
    }

    if (showSummary) {
        summary?.let { sm ->
            SummaryDialog(
                summary = sm,
                next = summaryNext,
                lang = summaryLang,
                onLangChange = { summaryLang = it },
                onFinish = { n ->
                    showSummary = false
                    when (n) {
                        SummaryNext.CONDITIONS -> showCheckboxList = true
                        SummaryNext.SIGN -> { currentTool = Tool.SIGNATURE; showSignaturePad = true }
                        SummaryNext.DONE -> {}
                    }
                },
                onDismiss = { showSummary = false }
            )
        }
    }

    if (showCheckboxList) {
        formInfo?.let { info ->
            CheckboxListDialog(
                info = info,
                summary = summary,
                lang = summaryLang,
                onLangChange = { summaryLang = it },
                workerTicks = workerTicks,
                workerUnticks = workerUnticks,
                agreed = agreedAll,
                onAgreedChange = { agreedAll = it },
                onContinue = {
                    showCheckboxList = false
                    // Next step: sign (if the worker has not signed yet).
                    val signed = if (info.signatureSpots.isNotEmpty()) formSignature != null else hasManualSignature
                    if (!signed) { currentTool = Tool.SIGNATURE; showSignaturePad = true }
                },
                onDismiss = { showCheckboxList = false }
            )
        }
    }

    if (confirmUntickedSave) {
        val left = formInfo?.untickedCheckboxes?.count { it.name !in workerTicks } ?: 0
        AlertDialog(
            onDismissRequest = { confirmUntickedSave = false },
            title = { Text("Some boxes are not ticked") },
            text = { Text("$left box${if (left == 1) " is" else "es are"} not ticked. Save and send anyway?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmUntickedSave = false
                    saveForm()
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { confirmUntickedSave = false; showCheckboxList = true }) { Text("Tick boxes") }
            }
        )
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text("Leave without saving?") },
            text = { Text("Your ticks and signature have not been saved or sent. If you leave now they will be lost.") },
            confirmButton = {
                TextButton(onClick = { showLeaveConfirm = false; onClose() }) { Text("Leave") }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirm = false }) { Text("Stay") }
            }
        )
    }

    saveWarning?.let { text ->
        AlertDialog(
            onDismissRequest = { saveWarning = null; onClose() },
            title = { Text("Sent, but please check") },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { saveWarning = null; onClose() }) { Text("OK") } }
        )
    }

    saveError?.let { reason ->
        AlertDialog(
            onDismissRequest = { saveError = null },
            title = { Text("Not saved") },
            text = { Text(reason) },
            confirmButton = { TextButton(onClick = { saveError = null }) { Text("OK") } }
        )
    }

    if (isSaving) {
        Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
            Surface(shape = MaterialTheme.shapes.medium) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Spacer(Modifier.width(16.dp))
                    Text("Saving and sending...")
                }
            }
        }
    }
}

/**
 * The "check the conditions" step of a fillable form (File Bot's LOO / IEA), laid out to be read:
 *  - "Conditions": one row per required box, in plain words, grouped (conditions, deductions from pay). They arrive ticked and
 *    stay ticked. A condition that is not ticked yet can be ticked here.
 *  - "Your choices": boxes File Bot marked in the field name or tooltip ("(optional)" or a choice_ prefix). Each is a Yes / No question (Yes = ticked in the signed copy).
 *  - Then ONE box, "I agree to all the conditions above", unticked until the worker ticks it. "Continue" stays off until they do.
 * Boxes are matched by field name, so overlapping boxes on the page don't matter.
 */
@Composable
private fun CheckboxListDialog(
    info: PdfFormSigner.FormInfo,
    summary: ContractSummary.Summary?,
    lang: ContractSummary.Lang,
    onLangChange: (ContractSummary.Lang) -> Unit,
    workerTicks: MutableList<String>,
    workerUnticks: MutableList<String>,
    agreed: Boolean,
    onAgreedChange: (Boolean) -> Unit,
    onContinue: () -> Unit,
    onDismiss: () -> Unit
) {
    val bi = lang == ContractSummary.Lang.BI
    val conditions = info.conditions
    val choices = info.choices
    val needsAgree = conditions.isNotEmpty()
    val allTicked = conditions.all { it.initiallyTicked || it.name in workerTicks }
    val groups = conditions.groupBy { conditionGroup(it.name, it.label, lang) }
    fun explain(box: PdfFormSigner.CheckboxInfo) = ContractExplanations.shown(
        box.name, box.label, box.tooltip, lang, ContractSummary.conditionCopy(summary, box.name)
    )

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primary)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                        .padding(start = 18.dp, end = 4.dp, top = 10.dp, bottom = 14.dp)
                ) {
                    val onPrimary = MaterialTheme.colorScheme.onPrimary
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (bi) "Jekem ol kondisen" else "Check the conditions", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = onPrimary, modifier = Modifier.weight(1f))
                        CompositionLocalProvider(LocalContentColor provides onPrimary) {
                            SummaryLangToggle(
                                lang = lang,
                                onLangChange = onLangChange,
                                showEnglish = true,
                                onClose = onDismiss,
                                closeDescription = if (bi) "Klosem" else "Close"
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (!needsAgree) (if (bi) "Ansa long ol kwestin daon." else "Answer the questions below.")
                        else if (allTicked) (if (bi) "Jekem evri laen. Ofis i bin tikim olgeta evriwan finis." else "Read every line. The office has already ticked these for you.")
                        else (if (bi) "Jekem evri laen. Tikim olgeta we i no tik yet." else "Read every line. Tick the ones that are not ticked yet."),
                        style = MaterialTheme.typography.bodyLarge, color = onPrimary
                    )
                }

                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    groups.forEach { (title, boxes) ->
                        item(key = "h:$title") {
                            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                        }
                        items(boxes, key = { it.name }) { box ->
                            val fixed = box.initiallyTicked
                            val ticked = fixed || box.name in workerTicks
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)
                                        .then(if (fixed) Modifier else Modifier.clickable {
                                            if (box.name in workerTicks) workerTicks.remove(box.name) else workerTicks.add(box.name)
                                        }),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (fixed) {
                                        Box(Modifier.size(32.dp).background(Color(0xFF2E7D32), CircleShape), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Check, "Ticked", tint = Color.White, modifier = Modifier.size(22.dp))
                                        }
                                    } else {
                                        Checkbox(
                                            checked = ticked,
                                            onCheckedChange = { on -> if (on) { if (box.name !in workerTicks) workerTicks.add(box.name) } else workerTicks.remove(box.name) }
                                        )
                                    }
                                    val ex = explain(box)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(ex.title, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
                                        if (ex.amount != null) Text(ex.amount, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        if (ex.text != null) Text(ex.text, fontSize = 18.sp, lineHeight = 26.sp)
                                        if (!ticked) Text(if (bi) "I no tik yet" else "Not ticked yet", fontSize = 16.sp, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }

                    if (choices.isNotEmpty()) {
                        item(key = "h:choices") {
                            Column(Modifier.padding(top = 14.dp, bottom = 2.dp)) {
                                Text(if (bi) "Ol jis blong yu" else "Your choices", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(if (bi) "Yu decidem olgeta ya. Presem Yes o No." else "You decide these. Press Yes or No.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        items(choices, key = { "c:" + it.name }) { box ->
                            val yes = (box.initiallyTicked && box.name !in workerUnticks) || box.name in workerTicks
                            fun answer(wantYes: Boolean) {
                                if (wantYes) {
                                    workerUnticks.remove(box.name)
                                    if (!box.initiallyTicked && box.name !in workerTicks) workerTicks.add(box.name)
                                } else {
                                    workerTicks.remove(box.name)
                                    if (box.initiallyTicked && box.name !in workerUnticks) workerUnticks.add(box.name)
                                }
                            }
                            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))) {
                                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    val ex = explain(box)
                                    Text(ex.title, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
                                    if (ex.amount != null) Text(ex.amount, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    if (ex.text != null) Text(ex.text, fontSize = 18.sp, lineHeight = 26.sp)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (yes) Button(onClick = { answer(true) }, modifier = Modifier.weight(1f).height(52.dp)) { Text("Yes", fontSize = 18.sp) }
                                        else OutlinedButton(onClick = { answer(true) }, modifier = Modifier.weight(1f).height(52.dp)) { Text("Yes", fontSize = 18.sp) }
                                        if (!yes) Button(onClick = { answer(false) }, modifier = Modifier.weight(1f).height(52.dp)) { Text("No", fontSize = 18.sp) }
                                        else OutlinedButton(onClick = { answer(false) }, modifier = Modifier.weight(1f).height(52.dp)) { Text("No", fontSize = 18.sp) }
                                    }
                                }
                            }
                        }
                    }
                }

                Surface(tonalElevation = 6.dp, shadowElevation = 8.dp) {
                    Column(
                        Modifier.fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (needsAgree) {
                            Row(
                                Modifier.fillMaxWidth()
                                    .border(2.dp, if (agreed) Color(0xFF2E7D32) else MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
                                    .clickable { onAgreedChange(!agreed) }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = agreed, onCheckedChange = { onAgreedChange(it) })
                                Text(if (bi) "Mi agri long evri kondisen antap" else "I agree to all the conditions above", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            if (!agreed) Text(if (bi) "Tikim boks ya blong gohed mo sainem." else "Tick this box to go on and sign.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(56.dp)) { Text(if (bi) "Bak" else "Back", fontSize = 18.sp) }
                            Button(onClick = onContinue, enabled = !needsAgree || agreed, modifier = Modifier.weight(2f).height(56.dp)) {
                                Text(if (needsAgree) (if (bi) "Gohed" else "Continue") else (if (bi) "Finis" else "Done"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Heading a required box is listed under. Field name (deduct_...) first, then the label prefix. */
private fun conditionGroup(name: String, label: String, lang: ContractSummary.Lang): String {
    val bi = lang == ContractSummary.Lang.BI
    val short = ContractExplanations.fieldKey(name)
    return when {
        short.startsWith("deduct_") || label.startsWith("Deduction", ignoreCase = true) ->
            if (bi) "Ol dedaksen long pei blong yu" else "Deductions from your pay"
        label.startsWith("I agree", ignoreCase = true) || short.startsWith("accept_") ->
            if (bi) "Ol kondisen" else "Conditions"
        else -> if (bi) "Narafala kondisen" else "Other conditions"
    }
}

/** The condition in plain words: the label without its "I agree:" / "Deduction:" prefix. */
private fun conditionText(label: String): String =
    PdfFormSigner.choiceQuestion(label).ifBlank { label }

/** An optional choice as a question: "Require an advance?" */
private fun choiceQuestionText(label: String): String {
    val q = PdfFormSigner.choiceQuestion(label).ifBlank { label }
    return if (q.endsWith("?")) q else "$q?"
}

// ---------- Download Contract ----------
private fun downloadContract(url: String, context: Context, onDone: (File?) -> Unit) {
    val file = File(context.cacheDir, "contract_${System.currentTimeMillis()}.pdf")

    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
        try {
            val client = okhttp3.OkHttpClient()
            // Always ask for the newest copy of the file, never a cached one
            val request = okhttp3.Request.Builder().url(url)
                .header("Cache-Control", "no-cache, no-store, max-age=0")
                .header("Pragma", "no-cache")
                .build()
            val response = client.newCall(request).execute()

            if (response.isSuccessful) {
                response.body?.byteStream()?.use { input ->
                    file.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                withContext(kotlinx.coroutines.Dispatchers.Main) {
                    onDone(file)
                }
            } else {
                withContext(kotlinx.coroutines.Dispatchers.Main) { onDone(null) }
            }
        } catch (e: Exception) {
            Timber.e(e, "Contract download failed")
            withContext(kotlinx.coroutines.Dispatchers.Main) { onDone(null) }
        }
    }
}
enum class Tool { NONE, SIGNATURE, CHECKMARK }
// ---------- Save & Upload ----------
/** error != null: the save/upload failed. warning != null: uploaded, but the server's copy doesn't match. */
private data class SaveOutcome(val error: String? = null, val warning: String? = null)

private suspend fun saveAndUpload(
    inputFile: File,
    annotations: List<PlacedAnnotation>,
    originalFilename: String,
    openedUrl: String,
    uploadService: UploadService,
    context: Context
): SaveOutcome {
    val signedFile = File(context.cacheDir, safeCacheName("SIGNED_", originalFilename))

    val success = PdfSigningUtils.fillAndSignContract(
        inputFile = inputFile,
        outputFile = signedFile,
        formValues = emptyMap(), // add form fields later if needed
        annotations = annotations
    )

    if (!success || !signedFile.exists()) {
        Timber.e("Failed to create signed PDF")
        return SaveOutcome(error = "The signed PDF could not be created.")
    }
    Timber.i("PdfSigningUtils returned success=$success, annotations count=${annotations.size}")
    return SaveOutcome(error = uploadSignedFile(signedFile, originalFilename, openedUrl, uploadService, context).error)
}

// ---------- Save & Upload (fillable form PDFs) ----------
private suspend fun saveFormAndUpload(
    inputFile: File,
    signature: DrawnSignature?,
    tickedByWorker: Set<String>,
    originalFilename: String,
    openedUrl: String,
    uploadService: UploadService,
    context: Context,
    fallbackSpots: List<PdfFormSigner.SignatureSpot> = emptyList(),
    untickedByWorker: Set<String> = emptySet(),
    manual: List<PlacedAnnotation> = emptyList()
): SaveOutcome {
    val signedFile = File(context.cacheDir, safeCacheName("SIGNED_", originalFilename))
    // Flatten = bake ticks, typed details and signature into the pages so the signed copy
    // can't be edited afterwards.
    val result = withContext(Dispatchers.IO) {
        PdfSigningUtils.signFormPdf(inputFile, signedFile, signature, tickedByWorker, flatten = true, fallbackSpots = fallbackSpots, untickedByWorker = untickedByWorker, manual = manual)
    }
    if (!result.success || !signedFile.exists() || signedFile.length() == 0L) {
        Timber.e("Failed to create signed form PDF: ${result.message}")
        return SaveOutcome(error = "The signed PDF could not be created: ${result.message}")
    }
    val up = uploadSignedFile(signedFile, originalFilename, openedUrl, uploadService, context)
    if (up.error != null) return SaveOutcome(error = up.error)
    // End-to-end check: ask the server's own file list for the file and compare it with what we sent.
    return SaveOutcome(warning = verifyOnServer(signedFile, up.uploadedName, up.reply, up.folder, context))
}

/** Cache file name with anything odd (slashes, colons, ...) replaced; spaces are fine on Android. */
private fun safeCacheName(prefix: String, original: String): String =
    prefix + original.replace(Regex("[^A-Za-z0-9._ -]"), "_").ifBlank { "contract.pdf" }

private data class UploadResult(val error: String? = null, val uploadedName: String = "", val reply: String = "", val folder: String? = null)

private suspend fun uploadSignedFile(
    signedFile: File,
    originalFilename: String,
    openedUrl: String,
    uploadService: UploadService,
    context: Context
): UploadResult {
    val token = PrefsHelper.getToken(context)
        ?: return UploadResult("You are signed out of the app. Please log in again, then sign the document.")
    return try {
        // A document from To Sign (or an unsigned LOO/IEA in the root folder): the signed copy goes to the
        // worker's Signed/ folder under the EXACT same file name, so File Bot and IRD Assistant can see it.
        // Anything else (e.g. an old "- CON" contract) keeps the old behaviour.
        val target = ContractFiles.signedUploadFor(openedUrl.ifBlank { originalFilename })
        val fileName = target?.fileName ?: run {
            val (givenName, surname) = PrefsHelper.getWorkerDetails(context)
            val docCode = Regex(""" - (CON|LOO|IEA)\.""", RegexOption.IGNORE_CASE)
                .find(originalFilename)?.groupValues?.get(1)?.uppercase() ?: "CON"
            "$givenName $surname - $docCode.pdf"
        }

        val requestFile = signedFile.asRequestBody("application/pdf".toMediaType())
        val body = MultipartBody.Part.createFormData("file", fileName, requestFile)

        val reply = withContext(Dispatchers.IO) {
            uploadService.uploadFile(
                token = "Bearer $token",
                file = body,
                isSigned = "true",
                targetFolder = target?.folder
            )
        }
        Timber.i("Signed contract upload (folder=${target?.folder}) of '$fileName' (${signedFile.length()} bytes), server reply: ${reply.take(500)}")
        serverRejection(reply)?.let { return UploadResult("The server did not accept the document: $it") }
        // New uploads.php answers {"success":true,"stored_as":"Signed/<name>",...}; use what the server says it stored.
        val storedAs = storedAsOf(reply)
        if (storedAs != null) {
            UploadResult(null, storedAs.substringAfterLast('/'),
                reply, if (storedAs.contains('/')) storedAs.substringBeforeLast('/') else null)
        } else {
            UploadResult(null, fileName, reply, target?.folder)
        }
    } catch (e: retrofit2.HttpException) {
        Timber.e(e, "Upload failed (HTTP ${e.code()})")
        val detail = try { e.response()?.errorBody()?.string()?.take(200) } catch (_: Exception) { null }
        UploadResult("The server refused the upload (error ${e.code()}${if (!detail.isNullOrBlank()) ": $detail" else ""}). Please try again.")
    } catch (e: java.io.IOException) {
        Timber.e(e, "Upload failed (network)")
        UploadResult("The upload failed. Please check your internet connection and try again. (${e.message ?: e.javaClass.simpleName})")
    } catch (e: Exception) {
        Timber.e(e, "Upload failed")
        UploadResult("The upload failed: ${e.message ?: e.javaClass.simpleName}")
    }
}

/** `stored_as` from the server's JSON reply (path relative to the worker's folder), or null (old server / not JSON). */
private fun storedAsOf(reply: String): String? = try {
    org.json.JSONObject(reply.trim()).optString("stored_as").trim().ifEmpty { null }
} catch (_: Exception) { null }

/**
 * After a successful upload: reads the worker's file list from the server, downloads the file with the
 * name we uploaded (never from a cache) and compares it with the signed file we sent.
 * Returns null when it matches (or when the check itself could not run), otherwise a plain-English warning.
 */
private suspend fun verifyOnServer(signedFile: File, uploadedName: String, reply: String, folder: String?, context: Context): String? {
    // We asked for a folder but the server did not say where it stored the file: it is the old uploads.php,
    // which ignores the folder and may have put the file in the main folder (over the unsigned one).
    if (folder != null && storedAsOf(reply) == null) {
        Timber.w("verifyOnServer: asked for folder '$folder' but the reply has no stored_as: ${reply.take(200)}")
        return "The signed document was sent, but the server has not been updated to keep signed copies in the \"$folder\" folder yet, " +
            "so it may not show as signed. Please tell the office."
    }
    return try {
        val token = PrefsHelper.getToken(context) ?: return null
        val sent = sha256(signedFile)
        withContext(Dispatchers.IO) {
            val list = com.empowerswr.luksave.network.NetworkModule.listFilesService.listFiles("Bearer $token")
            fun norm(n: String) = ContractFiles.fileNameOf(n).lowercase()
            // New style: look for the same file name inside the Signed folder. Legacy: by name anywhere.
            val inFolder = { it: com.empowerswr.luksave.network.FileItem ->
                folder == null || ContractFiles.folderOf(it.url, it.folder)
                    ?.replace(Regex("[\\s_-]+"), "")?.equals(folder.replace(Regex("[\\s_-]+"), ""), ignoreCase = true) == true
            }
            val match = list.firstOrNull { inFolder(it) && (norm(it.name) == norm(uploadedName) || norm(it.url) == norm(uploadedName)) }
            if (match == null) {
                Timber.w("verifyOnServer: '$uploadedName' not found in ${folder ?: "list"}: ${list.map { it.url }}")
                val where = if (folder != null) "in your \"$folder\" folder" else "in your documents list"
                return@withContext "The server accepted the signed document, but I can't find \"$uploadedName\" $where. " +
                    "It may have been filed under another name or folder (for example \"- CON\"). Please tell the office. " +
                    "(Server said: ${reply.take(120).ifBlank { "nothing" }})"
            }
            val client = okhttp3.OkHttpClient.Builder().followRedirects(true).build()
            val req = okhttp3.Request.Builder().url(match.url)
                .header("Cache-Control", "no-cache, no-store, max-age=0").header("Pragma", "no-cache").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) { Timber.w("verifyOnServer: HTTP ${resp.code}"); return@use null }
                val bytes = resp.body?.bytes() ?: return@use null
                val got = java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                if (got == sent) {
                    Timber.i("verifyOnServer: server copy of '${match.name}' matches the signed file (${bytes.size} bytes)")
                    null
                } else {
                    Timber.w("verifyOnServer: MISMATCH for '${match.name}': server ${bytes.size} bytes, sent ${signedFile.length()} bytes")
                    "The signed document was sent (${signedFile.length() / 1024} KB), but the file your list shows as \"${match.name}\" is a different file " +
                        "(${bytes.size / 1024} KB), so it may still be the unsigned copy. The signed copy may have been filed separately by the office. " +
                        "Please tell the office. (Server said: ${reply.take(120).ifBlank { "nothing" }})"
                }
            }
        }
    } catch (e: Exception) {
        Timber.w(e, "verifyOnServer could not run")
        null
    }
}

private fun sha256(f: File): String {
    val md = java.security.MessageDigest.getInstance("SHA-256")
    f.inputStream().use { ins -> val buf = ByteArray(8192); while (true) { val n = ins.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
    return md.digest().joinToString("") { "%02x".format(it) }
}


/** Material 3 bottom action bar: even, large buttons with an icon and a short label. Save is the filled primary action. */
@Composable
private fun SigningActionBar(
    showSummary: Boolean,
    onSummary: () -> Unit,
    showConditions: Boolean,
    showTick: Boolean,
    conditionsIsNext: Boolean,
    signEnabled: Boolean,
    signIsNext: Boolean,
    saveEnabled: Boolean,
    isSaving: Boolean,
    onConditions: () -> Unit,
    onTick: () -> Unit,
    onSign: () -> Unit,
    onSave: () -> Unit
) {
    Surface(tonalElevation = 3.dp, shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier
                .fillMaxWidth()
                // Horizontal inset only: the parent already reserved the system nav bar.
                // A second safeDrawing Bottom pad left a nav-bar-tall empty band under the buttons.
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                // 50 dp: 6 dp breathing room above the 44 dp buttons (Dan, 4:20 PM VUT).
                .height(50.dp)
                .padding(start = 6.dp, end = 6.dp, top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Always icon-above-label so four buttons stay short and the PDF keeps the screen.
            val stacked = true
            if (showSummary) {
                SigningBarButton(
                    label = "Summary",
                    icon = Icons.AutoMirrored.Filled.ListAlt,
                    onClick = onSummary,
                    modifier = Modifier.weight(1f),
                    stacked = stacked
                )
            }
            if (showConditions) {
                SigningBarButton(
                    label = "Conditions",
                    icon = Icons.Default.CheckBox,
                    onClick = onConditions,
                    modifier = Modifier.weight(1f),
                    stacked = stacked,
                    filled = conditionsIsNext,
                    filledColor = MaterialTheme.colorScheme.tertiary,
                    filledContent = MaterialTheme.colorScheme.onTertiary
                )
            }
            if (showTick) {
                SigningBarButton(
                    label = "Tick",
                    icon = Icons.Default.Check,
                    onClick = onTick,
                    modifier = Modifier.weight(1f),
                    stacked = stacked
                )
            }
            SigningBarButton(
                label = "Sign",
                icon = Icons.Default.Edit,
                onClick = onSign,
                modifier = Modifier.weight(1f),
                stacked = stacked,
                enabled = signEnabled,
                filled = signIsNext,
                filledColor = MaterialTheme.colorScheme.primary,
                filledContent = MaterialTheme.colorScheme.onPrimary
            )
            SigningBarButton(
                label = if (isSaving) "Saving" else "Save",
                icon = Icons.Default.Save,
                onClick = onSave,
                modifier = Modifier.weight(1.15f),
                stacked = stacked,
                enabled = saveEnabled,
                filled = true,
                filledColor = MaterialTheme.colorScheme.secondary,
                filledContent = MaterialTheme.colorScheme.onSecondary,
                isSaving = isSaving
            )
        }
    }
}

@Composable
private fun SigningBarButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = false,
    filledColor: Color = MaterialTheme.colorScheme.secondary,
    filledContent: Color = MaterialTheme.colorScheme.onSecondary,
    isSaving: Boolean = false,
    stacked: Boolean = false
) {
    val body: @Composable RowScope.() -> Unit = if (stacked) ({
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (isSaving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
            else Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp))
            Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.Center)
        }
    }) else ({
        if (isSaving) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
        } else {
            Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    })
    val h = Modifier.fillMaxHeight().then(modifier)
    if (filled) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = h,
            colors = ButtonDefaults.buttonColors(containerColor = filledColor, contentColor = filledContent),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
            content = body
        )
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = h,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
            content = body
        )
    }
}

/** If the server's reply says the file was not accepted, returns its message; otherwise null. */
private fun serverRejection(reply: String): String? {
    val text = reply.trim()
    if (text.isEmpty()) return null
    try {
        val json = org.json.JSONObject(text)
        val ok = when {
            json.has("success") -> json.optBoolean("success", true)
            json.has("status") -> json.optString("status").lowercase().let { it != "error" && it != "fail" && it != "failed" }
            json.has("error") -> json.optString("error").isBlank()
            else -> true
        }
        if (!ok) return json.optString("message").ifBlank { json.optString("error").ifBlank { text.take(200) } }
    } catch (_: Exception) {
        if (Regex("not saved|fail|error", RegexOption.IGNORE_CASE).containsMatchIn(text) &&
            !Regex("success", RegexOption.IGNORE_CASE).containsMatchIn(text)) return text.take(200)
    }
    return null
}
