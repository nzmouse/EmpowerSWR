package com.empowerswr.luksave.ui.idphoto

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Size
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import coil.compose.AsyncImage
import com.empowerswr.luksave.PrefsHelper
import com.empowerswr.luksave.network.UploadService
import com.empowerswr.luksave.ui.pdf.ContractSummary
import com.empowerswr.luksave.ui.pdf.SummaryLangToggle
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import timber.log.Timber
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private enum class Step { GUIDE, CAPTURE, REVIEW }

/**
 * ID-photo flow: short Do/Don't guide, CameraX capture with a 3:4 oval guide, on-device checks,
 * crop/JPEG, then upload to uploads.php as "<Firstname Surname> - PHOTO.jpg".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IdPhotoScreen(
    uploadService: UploadService,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var lang by remember { mutableStateOf(ContractSummary.Lang.BI) }
    val bi = lang == ContractSummary.Lang.BI
    var step by remember { mutableStateOf(Step.GUIDE) }
    var capturePath by remember { mutableStateOf<String?>(null) }
    var previewBmp by remember { mutableStateOf<Bitmap?>(null) }
    var report by remember { mutableStateOf<IdPhotoSpec.Report?>(null) }
    var outputFile by remember { mutableStateOf<File?>(null) }
    var sending by remember { mutableStateOf(false) }
    var sentOk by remember { mutableStateOf<Boolean?>(null) }
    var sendError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    BackHandler {
        when (step) {
            Step.GUIDE -> onClose()
            Step.CAPTURE -> step = Step.GUIDE
            Step.REVIEW -> {
                if (sentOk == true) onClose() else {
                    previewBmp = null
                    outputFile = null
                    capturePath = null
                    report = null
                    sentOk = null
                    step = Step.CAPTURE
                }
            }
        }
    }

    fun analyseFile(path: String) {
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching { analyseStill(context, path) }
            }
            result.onSuccess { (bmp, rep, file) ->
                previewBmp = bmp
                report = rep
                outputFile = file
                capturePath = path
                step = Step.REVIEW
            }.onFailure { e ->
                Timber.e(e, "ID photo analyse failed")
                report = IdPhotoSpec.evaluate(0, null, 0, 0, null, null, null)
                capturePath = path
                step = Step.REVIEW
            }
        }
    }

    Scaffold(
        topBar = {
            val onPrimary = MaterialTheme.colorScheme.onPrimary
            CenterAlignedTopAppBar(
                title = { Text(if (bi) IdPhotoCopy.TITLE_BI else IdPhotoCopy.TITLE_EN) },
                navigationIcon = {
                    IconButton(onClick = {
                        when (step) {
                            Step.GUIDE -> onClose()
                            Step.CAPTURE -> step = Step.GUIDE
                            Step.REVIEW -> if (sentOk == true) onClose() else { step = Step.CAPTURE; sentOk = null }
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, if (bi) IdPhotoCopy.BACK_BI else IdPhotoCopy.BACK_EN)
                    }
                },
                actions = {
                    SummaryLangToggle(
                        lang = lang,
                        onLangChange = { lang = it },
                        showEnglish = true,
                        onClose = onClose,
                        closeDescription = if (bi) "Klosem" else "Close"
                    )
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = onPrimary,
                    navigationIconContentColor = onPrimary,
                    actionIconContentColor = onPrimary
                )
            )
        }
    ) { padding ->
        when (step) {
            Step.GUIDE -> GuideStep(
                bi = bi,
                modifier = Modifier.padding(padding),
                onStart = { step = Step.CAPTURE }
            )
            Step.CAPTURE -> CaptureStep(
                bi = bi,
                modifier = Modifier.padding(padding),
                onCaptured = { analyseFile(it) }
            )
            Step.REVIEW -> ReviewStep(
                bi = bi,
                modifier = Modifier.padding(padding),
                bitmap = previewBmp,
                file = outputFile,
                report = report,
                sending = sending,
                sentOk = sentOk,
                sendError = sendError,
                onRetake = {
                    sentOk = null
                    sendError = null
                    previewBmp = null
                    outputFile = null
                    step = Step.CAPTURE
                },
                onSend = {
                    val f = outputFile ?: return@ReviewStep
                    val meta = report?.asMetadata() ?: "id-photo-checks v1; faces=?"
                    sending = true
                    sendError = null
                    scope.launch {
                        val outcome = withContext(Dispatchers.IO) { uploadIdPhoto(context, uploadService, f, meta) }
                        sending = false
                        if (outcome == null) {
                            sentOk = true
                            WorkerFilesStore.markDirty()
                            withContext(Dispatchers.IO) { WorkerFilesStore.refreshAfterUpload(context) }
                        } else {
                            sentOk = false
                            sendError = outcome
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun GuideStep(bi: Boolean, modifier: Modifier, onStart: () -> Unit) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(if (bi) IdPhotoCopy.SUB_BI else IdPhotoCopy.SUB_EN, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(8.dp))
        Text(if (bi) IdPhotoCopy.ASK_HELP_BI else IdPhotoCopy.ASK_HELP_EN, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(if (bi) IdPhotoCopy.RECENT_BI else IdPhotoCopy.RECENT_EN, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(4.dp))
        Text(if (bi) IdPhotoCopy.GLASSES_NOTE_BI else IdPhotoCopy.GLASSES_NOTE_EN, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))
        Text(if (bi) IdPhotoCopy.GUIDE_TITLE_BI else IdPhotoCopy.GUIDE_TITLE_EN, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        Spacer(Modifier.height(12.dp))
        IdPhotoCopy.tips.forEach { tip ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (tip.good) Color(0xFFE8F5E9) else Color(0xFFFFEBEE))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IdPhotoGuideArt(tip.art)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (tip.good) (if (bi) "I stret" else "Do") else (if (bi) "No mekem" else "Don't"), fontWeight = FontWeight.Bold, color = if (tip.good) Color(0xFF1B5E20) else Color(0xFFB71C1C))
                    Text(if (bi) tip.titleBi else tip.titleEn, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text(if (bi) IdPhotoCopy.START_BI else IdPhotoCopy.START_EN, fontSize = 18.sp)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CaptureStep(bi: Boolean, modifier: Modifier, onCaptured: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPermission = it }
    LaunchedEffect(Unit) { if (!hasPermission) ask.launch(Manifest.permission.CAMERA) }

    if (!hasPermission) {
        Column(modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(if (bi) IdPhotoCopy.PERMISSION_BI else IdPhotoCopy.PERMISSION_EN, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Button(onClick = { ask.launch(Manifest.permission.CAMERA) }) {
                Text(if (bi) IdPhotoCopy.ALLOW_BI else IdPhotoCopy.ALLOW_EN)
            }
        }
        return
    }

    var useFront by remember { mutableStateOf(false) }
    var liveReport by remember { mutableStateOf<IdPhotoSpec.Report?>(null) }
    val capture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .build()
            )
            .build()
    }
    val taking = remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize()) {
        // 4.1: keep the preview at the camera's own 3:4 shape so nothing is cropped (FILL_CENTER on a
        // full-height view zoomed in), and the guide oval matches what is actually captured.
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
          Box(Modifier.aspectRatio(IdPhotoSpec.ASPECT_W.toFloat() / IdPhotoSpec.ASPECT_H)) {
            CameraPreview(
                useFront = useFront,
                imageCapture = capture,
                lifecycleOwner = lifecycleOwner,
                onLiveReport = { liveReport = it }
            )
            OvalGuideOverlay(Modifier.fillMaxSize(), ok = liveReport?.failed?.isEmpty() == true)
            liveReport?.let { rep ->
                val hint = rep.warnings.firstOrNull()
                if (hint != null) {
                    Text(
                        if (bi) hint.hintBi else hint.hintEn,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.TopCenter).padding(12.dp)
                            .background(Color(0xCC000000), RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
          }
        }
        Text(
            if (useFront) (if (bi) IdPhotoCopy.FRONT_BI else IdPhotoCopy.FRONT_EN)
            else (if (bi) IdPhotoCopy.BACK_CAM_BI else IdPhotoCopy.BACK_CAM_EN),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { useFront = !useFront }, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Default.Cameraswitch, if (bi) IdPhotoCopy.SWITCH_BI else IdPhotoCopy.SWITCH_EN, modifier = Modifier.size(32.dp))
            }
            FilledIconButton(
                onClick = {
                    if (taking.value) return@FilledIconButton
                    taking.value = true
                    val file = File(context.cacheDir, "id-photo-capture.jpg")
                    val opts = ImageCapture.OutputFileOptions.Builder(file).build()
                    capture.takePicture(opts, ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                            taking.value = false
                            onCaptured(file.absolutePath)
                        }
                        override fun onError(exception: ImageCaptureException) {
                            taking.value = false
                            Timber.e(exception, "ID photo capture failed")
                        }
                    })
                },
                modifier = Modifier.size(76.dp),
                enabled = !taking.value
            ) {
                if (taking.value) CircularProgressIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 3.dp)
                else Icon(Icons.Default.PhotoCamera, if (bi) IdPhotoCopy.TAKE_BI else IdPhotoCopy.TAKE_EN, modifier = Modifier.size(36.dp))
            }
            Spacer(Modifier.size(56.dp))
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun CameraPreview(
    useFront: Boolean,
    imageCapture: ImageCapture,
    lifecycleOwner: LifecycleOwner,
    onLiveReport: (IdPhotoSpec.Report) -> Unit
) {
    val context = LocalContext.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }
    val detector = remember {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setMinFaceSize(0.15f)
                .build()
        )
    }
    DisposableEffect(detector) { onDispose { detector.close() } }
    val busy = remember { AtomicBoolean(false) }
    val lastEmit = remember { AtomicLong(0L) }

    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    LaunchedEffect(useFront, previewView) {
        val view = previewView ?: return@LaunchedEffect
        val provider = withContext(Dispatchers.IO) { ProcessCameraProvider.getInstance(context).get() }
        val preview = Preview.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .build()
            )
            .build().also { it.setSurfaceProvider(view.surfaceProvider) }
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(480, 640),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
            )
            .build()
        analysis.setAnalyzer(executor) { proxy ->
            val now = System.currentTimeMillis()
            if (busy.get() || now - lastEmit.get() < 280) {
                proxy.close()
                return@setAnalyzer
            }
            busy.set(true)
            lastEmit.set(now)
            analyseProxy(proxy, detector) { report ->
                onLiveReport(report)
                busy.set(false)
            }
        }
        val selector = if (useFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        try {
            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture, analysis)
        } catch (e: Exception) {
            Timber.e(e, "Camera bind failed")
        }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            PreviewView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            }
        },
        update = { previewView = it }
    )
}

@Composable
private fun OvalGuideOverlay(modifier: Modifier, ok: Boolean) {
    val color = if (ok) Color(0xFF66BB6A) else Color.White
    Canvas(modifier) {
        val aspect = IdPhotoSpec.ASPECT_W.toFloat() / IdPhotoSpec.ASPECT_H
        var frameH = size.height * 0.86f
        var frameW = frameH * aspect
        if (frameW > size.width * 0.92f) {
            frameW = size.width * 0.92f
            frameH = frameW / aspect
        }
        val left = (size.width - frameW) / 2f
        val top = (size.height - frameH) / 2f
        val frame = Rect(left, top, left + frameW, top + frameH)
        drawRect(color, topLeft = Offset(left, top), size = androidx.compose.ui.geometry.Size(frameW, frameH), style = Stroke(width = 3.dp.toPx()))
        val ovalW = frameW * IdPhotoSpec.HEAD_WIDTH_TARGET.toFloat()
        val ovalH = frameH * IdPhotoSpec.HEAD_TARGET.toFloat()
        val ox = frame.left + (frameW - ovalW) / 2f
        val oy = frame.top + (frameH - ovalH) / 2f
        drawOval(
            color,
            topLeft = Offset(ox, oy),
            size = androidx.compose.ui.geometry.Size(ovalW, ovalH),
            style = Stroke(width = 3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f)))
        )
    }
}

@Composable
private fun ReviewStep(
    bi: Boolean,
    modifier: Modifier,
    bitmap: Bitmap?,
    file: File?,
    report: IdPhotoSpec.Report?,
    sending: Boolean,
    sentOk: Boolean?,
    sendError: String?,
    onRetake: () -> Unit,
    onSend: () -> Unit
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (bitmap != null) {
            AsyncImage(
                model = file ?: bitmap,
                contentDescription = if (bi) IdPhotoCopy.TITLE_BI else IdPhotoCopy.TITLE_EN,
                modifier = Modifier
                    .width(210.dp)
                    .height(280.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop
            )
        } else if (file != null) {
            AsyncImage(model = file, contentDescription = null, modifier = Modifier.width(210.dp).height(280.dp))
        }
        Spacer(Modifier.height(12.dp))
        val warnings = report?.warnings.orEmpty()
        if (sentOk == true) {
            Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF2E7D32), modifier = Modifier.size(40.dp))
            Text(if (bi) IdPhotoCopy.SENT_BI else IdPhotoCopy.SENT_EN, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        } else if (warnings.isEmpty()) {
            Text(if (bi) IdPhotoCopy.ALL_GOOD_BI else IdPhotoCopy.ALL_GOOD_EN, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        } else {
            Icon(Icons.Default.Warning, null, tint = Color(0xFFF9A825), modifier = Modifier.size(32.dp))
            Text(if (bi) IdPhotoCopy.WARN_SEND_BI else IdPhotoCopy.WARN_SEND_EN, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        warnings.forEach { c ->
            Text("• " + if (bi) c.hintBi else c.hintEn, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp))
        }
        if (sendError != null) {
            Text(sendError, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(16.dp))
        if (sentOk != true) {
            Button(onClick = onSend, enabled = !sending && file != null, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                if (sending) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                else Text(if (bi) IdPhotoCopy.SEND_BI else IdPhotoCopy.SEND_EN, fontSize = 18.sp)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onRetake, enabled = !sending, modifier = Modifier.fillMaxWidth()) {
                Text(if (bi) IdPhotoCopy.RETAKE_BI else IdPhotoCopy.RETAKE_EN)
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun analyseProxy(proxy: ImageProxy, detector: FaceDetector, done: (IdPhotoSpec.Report) -> Unit) {
    val media = proxy.image
    if (media == null) {
        proxy.close()
        return
    }
    val rot = proxy.imageInfo.rotationDegrees
    val imgW = if (rot == 90 || rot == 270) proxy.height else proxy.width
    val imgH = if (rot == 90 || rot == 270) proxy.width else proxy.height
    val input = InputImage.fromMediaImage(media, rot)
    val yPlane = try {
        val buf = proxy.planes[0].buffer
        val arr = ByteArray(buf.remaining())
        buf.get(arr)
        arr
    } catch (_: Exception) { null }
    detector.process(input)
        .addOnSuccessListener { faces ->
            val face = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
            val geom = face?.let { toGeom(it) }
            val mean = yPlane?.let { it.fold(0L) { s, b -> s + (b.toInt() and 0xFF) }.toDouble() / it.size }
            val report = IdPhotoSpec.evaluate(
                faceCount = faces.size,
                face = geom,
                imageW = imgW,
                imageH = imgH,
                meanLuma = mean,
                blur = null, // Laplacian on a live Y plane is expensive; still + after-capture do it
                bg = null,
                crop = IdPhotoSpec.RectI(0, 0, imgW, imgH)
            )
            done(report)
        }
        .addOnFailureListener {
            done(IdPhotoSpec.evaluate(0, null, imgW, imgH, null, null, null))
        }
        .addOnCompleteListener { proxy.close() }
}

private fun toGeom(face: Face): IdPhotoSpec.FaceGeom {
    val b = face.boundingBox
    val eye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position?.y
        ?: face.getLandmark(FaceLandmark.RIGHT_EYE)?.position?.y
    return IdPhotoSpec.FaceGeom(
        box = IdPhotoSpec.RectI(b.left, b.top, b.right, b.bottom),
        eyeY = eye?.toDouble(),
        yawDeg = face.headEulerAngleY,
        pitchDeg = face.headEulerAngleX,
        rollDeg = face.headEulerAngleZ,
        leftEyeOpen = face.leftEyeOpenProbability,
        rightEyeOpen = face.rightEyeOpenProbability,
        smiling = face.smilingProbability
    )
}

private fun analyseStill(context: Context, path: String): Triple<Bitmap, IdPhotoSpec.Report, File> {
    val bmp = IdPhotoEncoder.loadOriented(path)
    val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setMinFaceSize(0.1f)
            .build()
    )
    val input = InputImage.fromBitmap(bmp, 0)
    val faces = try {
        val task = detector.process(input)
        val latch = java.util.concurrent.CountDownLatch(1)
        var result: List<Face> = emptyList()
        task.addOnCompleteListener {
            result = task.result ?: emptyList()
            latch.countDown()
        }
        latch.await()
        result
    } finally {
        detector.close()
    }
    val main = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
    val geom = main?.let { toGeom(it) }
    val crop = if (geom != null) IdPhotoSpec.cropRect(bmp.width, bmp.height, geom.box, geom.eyeY) else {
        // Fallback: centre 3:4 crop of the whole image
        val h = bmp.height
        val w = (h * 3) / 4
        val l = ((bmp.width - w) / 2).coerceAtLeast(0)
        IdPhotoSpec.RectI(l, 0, (l + w).coerceAtMost(bmp.width), h)
    }
    val cropped = IdPhotoEncoder.crop(bmp, crop)
    val (px, pw, ph) = IdPhotoEncoder.argbPixels(cropped, step = 4)
    val faceInCrop = geom?.let {
        IdPhotoSpec.FaceGeom(
            box = IdPhotoSpec.RectI(
                it.box.left - crop.left, it.box.top - crop.top,
                it.box.right - crop.left, it.box.bottom - crop.top
            ),
            eyeY = it.eyeY?.minus(crop.top),
            yawDeg = it.yawDeg, pitchDeg = it.pitchDeg, rollDeg = it.rollDeg,
            leftEyeOpen = it.leftEyeOpen, rightEyeOpen = it.rightEyeOpen, smiling = it.smiling
        )
    }
    // Map face box into the downsampled pixel grid for background stats
    val scaleX = pw.toDouble() / cropped.width
    val scaleY = ph.toDouble() / cropped.height
    val facePx = faceInCrop?.let {
        IdPhotoSpec.RectI(
            (it.box.left * scaleX).toInt(), (it.box.top * scaleY).toInt(),
            (it.box.right * scaleX).toInt(), (it.box.bottom * scaleY).toInt()
        )
    }
    val mean = IdPhotoSpec.meanLuma(px)
    val blur = IdPhotoSpec.laplacianVariance(px, pw, ph)
    val bg = facePx?.let { IdPhotoSpec.backgroundStats(px, pw, ph, it) }
    val report = IdPhotoSpec.evaluate(
        faceCount = faces.size,
        face = faceInCrop,
        imageW = cropped.width,
        imageH = cropped.height,
        meanLuma = mean,
        blur = blur,
        bg = bg,
        crop = IdPhotoSpec.RectI(0, 0, cropped.width, cropped.height)
    )
    val jpeg = IdPhotoEncoder.encodeJpeg(cropped)
    val out = File(context.cacheDir, "id-photo-out.jpg")
    IdPhotoEncoder.writeJpeg(out, jpeg, report.asMetadata())
    if (cropped != bmp) cropped.recycle()
    return Triple(bmp, report, out)
}

private suspend fun uploadIdPhoto(context: Context, uploadService: UploadService, file: File, metadata: String): String? {
    val token = PrefsHelper.getToken(context) ?: return if (true) "Yu mas log in bakegen." else null
    val (givenName, surname) = PrefsHelper.getWorkerDetails(context)
    fun cap(s: String) = s.split(" ").joinToString(" ") { part ->
        part.lowercase().replaceFirstChar { c -> c.uppercaseChar() }
    }
    val fileName = "${cap(givenName)} ${cap(surname)} - PHOTO.jpg"
    return try {
        val body = MultipartBody.Part.createFormData("file", fileName, file.asRequestBody("image/jpeg".toMediaType()))
        val reply = uploadService.uploadFile(
            token = "Bearer $token",
            file = body,
            isSigned = "false",
            targetFolder = null,
            photoChecks = metadata
        )
        Timber.i("ID photo upload of '$fileName' (${file.length()} bytes): ${reply.take(300)}")
        val lower = reply.lowercase()
        if ("error" in lower && "success" !in lower) reply.take(200) else null
    } catch (e: Exception) {
        Timber.e(e, "ID photo upload failed")
        e.message ?: e.javaClass.simpleName
    }
}
