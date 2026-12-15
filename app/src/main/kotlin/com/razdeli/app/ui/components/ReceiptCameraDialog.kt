package com.razdeli.app.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.razdeli.app.ocr.ReceiptScanCoordinator
import com.razdeli.domain.money.MoneyMath
import com.razdeli.domain.ocr.FnsQrData
import com.razdeli.domain.ocr.FnsQrParser
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Полноэкранная встроенная камера CameraX для чеков:
 * - Живой поиск QR ФНС в кадре с зелёной подсветкой рамки и тактильным откликом.
 * - Режим длинного чека (несколько кадров подряд с автоматической склейкой стыка).
 * - Кнопка фонарика и мгновенный переход в галерею.
 */
@OptIn(ExperimentalGetImage::class)
@Composable
fun ReceiptCameraDialog(
    coordinator: ReceiptScanCoordinator,
    initialMultiFrameMode: Boolean = false,
    onDismiss: () -> Unit,
    onPickFromGallery: () -> Unit,
    onCapturedUris: (List<Uri>) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var torchEnabled by remember { mutableStateOf(false) }
    var multiFrameMode by remember { mutableStateOf(initialMultiFrameMode) }
    var capturing by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var liveFnsQr by remember { mutableStateOf<FnsQrData?>(null) }
    var lastQrHapticId by remember { mutableStateOf<String?>(null) }
    val capturedUris = remember { mutableStateListOf<Uri>() }

    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }
    val disposed = remember { AtomicBoolean(false) }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val barcodeScanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build()
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            disposed.set(true)
            runCatching { cameraProviderRef?.unbindAll() }
            runCatching { barcodeScanner.close() }
            runCatching { analysisExecutor.shutdown() }
        }
    }

    fun takePhoto() {
        val capture = imageCaptureRef ?: return
        if (capturing) return
        capturing = true
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val outFile = coordinator.createCaptureFile()
        val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()
        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    capturing = false
                    val uri = coordinator.uriForCaptureFile(outFile)
                    if (multiFrameMode) {
                        capturedUris += uri
                    } else {
                        onCapturedUris(listOf(uri))
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    capturing = false
                    cameraError = "Не удалось сделать снимок (${exception.message})"
                }
            },
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            if (hasCameraPermission && cameraError == null) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        }
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraProviderFuture.addListener(
                            {
                                runCatching {
                                    if (disposed.get()) return@addListener
                                    val provider = cameraProviderFuture.get()
                                    cameraProviderRef = provider
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    val imageCapture = ImageCapture.Builder()
                                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                                        .build()
                                    imageCaptureRef = imageCapture

                                    var lastAnalyzedMs = 0L
                                    val analysis = ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .setTargetResolution(Size(1280, 720))
                                        .build()
                                    analysis.setAnalyzer(analysisExecutor) { proxy ->
                                        if (disposed.get()) {
                                            proxy.close()
                                            return@setAnalyzer
                                        }
                                        val now = System.currentTimeMillis()
                                        if (now - lastAnalyzedMs < 240L) {
                                            proxy.close()
                                            return@setAnalyzer
                                        }
                                        val mediaImage = proxy.image
                                        if (mediaImage == null) {
                                            proxy.close()
                                            return@setAnalyzer
                                        }
                                        lastAnalyzedMs = now
                                        val inputImage = InputImage.fromMediaImage(
                                            mediaImage,
                                            proxy.imageInfo.rotationDegrees,
                                        )
                                        runCatching {
                                            barcodeScanner.process(inputImage)
                                                .addOnSuccessListener { barcodes ->
                                                    if (disposed.get()) return@addOnSuccessListener
                                                    val found = barcodes.firstNotNullOfOrNull { b ->
                                                        b.rawValue?.let(FnsQrParser::parse)
                                                    }
                                                    if (found != null) {
                                                        liveFnsQr = found
                                                        val key = "${found.fiscalDrive}_${found.totalMinor}"
                                                        if (lastQrHapticId != key) {
                                                            lastQrHapticId = key
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        }
                                                    }
                                                }
                                                .addOnCompleteListener { proxy.close() }
                                        }.onFailure {
                                            proxy.close()
                                        }
                                    }

                                    provider.unbindAll()
                                    cameraRef = provider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        imageCapture,
                                        analysis,
                                    )
                                }.onFailure { err ->
                                    cameraError = err.message ?: "Камера недоступна"
                                }
                            },
                            ContextCompat.getMainExecutor(ctx),
                        )
                        previewView
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // Уголки видоискателя (подсвечиваются зелёным, когда QR ФНС в кадре!)
                val frameColor by animateColorAsState(
                    targetValue = if (liveFnsQr != null) Color(0xFF22C55E) else Color.White.copy(alpha = 0.85f),
                    animationSpec = tween(220),
                    label = "qrFrameColor",
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp, vertical = 140.dp),
                ) {
                    val arm = 30.dp.toPx()
                    val r = 14.dp.toPx()
                    val stroke = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val w = size.width
                    val h = size.height

                    // TL
                    drawPath(Path().apply { moveTo(0f, arm); lineTo(0f, r); quadraticTo(0f, 0f, r, 0f); lineTo(arm, 0f) }, frameColor, style = stroke)
                    // TR
                    drawPath(Path().apply { moveTo(w - arm, 0f); lineTo(w - r, 0f); quadraticTo(w, 0f, w, r); lineTo(w, arm) }, frameColor, style = stroke)
                    // BL
                    drawPath(Path().apply { moveTo(0f, h - arm); lineTo(0f, h - r); quadraticTo(0f, h, r, h); lineTo(arm, h) }, frameColor, style = stroke)
                    // BR
                    drawPath(Path().apply { moveTo(w - arm, h); lineTo(w - r, h); quadraticTo(w, h, w, h - r); lineTo(w, h - arm) }, frameColor, style = stroke)
                }
            } else {
                // Фоллбэк без разрешения камеры или на устройстве без камеры
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = cameraError ?: "Нужен доступ к камере",
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Разрешите камеру для мгновенного сканирования чеков или выберите фото из галереи.",
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                    if (!hasCameraPermission) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White,
                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        ) {
                            Text(
                                text = "Разрешить камеру",
                                color = Color(0xFF09090B),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF27272A),
                        onClick = {
                            onDismiss()
                            onPickFromGallery()
                        },
                    ) {
                        Text(
                            text = "Выбрать из галереи",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                        )
                    }
                }
            }

            // Верхняя панель: закрыть, статус QR ФНС, фонарик
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.58f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    onClick = onDismiss,
                    modifier = Modifier.size(42.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }

                // Живой бейдж QR ФНС / режима съёмки
                val qr = liveFnsQr
                Surface(
                    shape = CircleShape,
                    color = if (qr != null) Color(0xDD15803D) else Color.Black.copy(alpha = 0.58f),
                    border = BorderStroke(1.dp, if (qr != null) Color(0xFF22C55E) else Color.White.copy(alpha = 0.16f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (qr != null) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Text(
                                text = "QR ФНС: ${MoneyMath.formatRubles(qr.totalMinor)}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                            )
                        } else {
                            Text(
                                text = if (multiFrameMode) "Длинный чек (кадров: ${capturedUris.size})" else "Наведите на чек и QR ФНС",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = if (torchEnabled) Color.White else Color.Black.copy(alpha = 0.58f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    onClick = {
                        torchEnabled = !torchEnabled
                        cameraRef?.cameraControl?.enableTorch(torchEnabled)
                    },
                    modifier = Modifier.size(42.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                            contentDescription = "Фонарик",
                            tint = if (torchEnabled) Color(0xFF09090B) else Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Нижняя панель затвора + переключатель длинного чека + галерея
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                AnimatedVisibility(
                    visible = multiFrameMode && capturedUris.isNotEmpty(),
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        onClick = { onCapturedUris(capturedUris.toList()) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color(0xFF09090B), modifier = Modifier.size(18.dp))
                            Text(
                                text = "Склеить и разобрать (${capturedUris.size})",
                                color = Color(0xFF09090B),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Галерея
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onDismiss()
                                onPickFromGallery()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF27272A)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Галерея", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Text("Галерея", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                    }

                    // Кнопка-затвор в стиле Apple Camera
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .border(3.5.dp, Color.White, CircleShape)
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(if (capturing) Color.White.copy(alpha = 0.6f) else Color.White)
                            .clickable(enabled = hasCameraPermission && cameraError == null && !capturing) {
                                takePhoto()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (capturing) {
                            CircularProgressIndicator(
                                color = Color(0xFF09090B),
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }

                    // Переключатель «Длинный чек (несколько кадров)»
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                multiFrameMode = !multiFrameMode
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (multiFrameMode) Color.White else Color(0xFF27272A)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Layers,
                                contentDescription = "Длинный чек",
                                tint = if (multiFrameMode) Color(0xFF09090B) else Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            text = if (capturedUris.isNotEmpty()) "Кадров: ${capturedUris.size}" else "Несколько",
                            color = if (multiFrameMode) Color.White else Color.White.copy(alpha = 0.8f),
                            fontSize = 11.sp,
                            fontWeight = if (multiFrameMode) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}
