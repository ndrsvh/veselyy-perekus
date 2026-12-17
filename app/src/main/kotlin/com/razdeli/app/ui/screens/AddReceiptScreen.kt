package com.razdeli.app.ui.screens

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.ocr.LocalModelStatus
import com.razdeli.app.ocr.LocalModelUiState
import com.razdeli.app.ocr.NormalizedCropRect
import com.razdeli.app.ocr.ReceiptScanCoordinator
import com.razdeli.app.ui.components.FormattedMoneyText
import com.razdeli.app.ui.components.MemberAvatar
import com.razdeli.app.ui.components.ReceiptCameraDialog
import com.razdeli.app.ui.components.ReceiptRegionCropDialog
import com.razdeli.app.ui.heroui.HeroButton
import com.razdeli.app.ui.heroui.HeroButtonVariant
import com.razdeli.app.ui.heroui.HeroCard
import com.razdeli.app.ui.heroui.HeroChip
import com.razdeli.app.ui.heroui.HeroChipVariant
import com.razdeli.app.ui.heroui.HeroColor
import com.razdeli.app.ui.heroui.HeroIconButton
import com.razdeli.app.ui.heroui.HeroInput
import com.razdeli.app.ui.heroui.HeroRadius
import com.razdeli.app.ui.heroui.HeroTabs
import com.razdeli.app.ui.heroui.HeroTheme
import com.razdeli.domain.crdt.AdjustmentKind
import com.razdeli.domain.crdt.GroupState
import com.razdeli.domain.crdt.ReceiptAdjustmentData
import com.razdeli.domain.crdt.ReceiptItemData
import com.razdeli.domain.crdt.SplitMode
import com.razdeli.domain.money.CurrencyConverter
import com.razdeli.domain.money.MoneyMath
import com.razdeli.domain.money.TravelCurrency
import com.razdeli.domain.ocr.ReceiptReconciler
import com.razdeli.domain.ocr.ReconciliationSuggestion
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToLong

private data class DraftLine(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val quantityMillis: Int = 1000,
    val rublesText: String = "",
) {
    val discreteUnits: Int
        get() = if (quantityMillis >= 2000 && quantityMillis % 1000 == 0) quantityMillis / 1000 else 1
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddReceiptScreen(
    myMemberId: String?,
    groupState: GroupState?,
    presentMemberIds: Set<String> = emptySet(),
    coordinator: ReceiptScanCoordinator,
    localModelState: LocalModelUiState,
    startManual: Boolean = false,
    editReceiptId: String? = null,
    initialPaidByMemberId: String? = null,
    initialImageUris: List<Uri> = emptyList(),
    onConsumeInitialImages: () -> Unit = {},
    onOpenAiSheet: () -> Unit = {},
    onBack: () -> Unit,
    onSave: (
        paidByMemberId: String,
        merchantName: String,
        items: List<ReceiptItemData>,
        adjustments: List<ReceiptAdjustmentData>,
        editingReceiptId: String?,
        sourcePhotoUri: Uri?,
    ) -> Unit,
    onSaveQuickExpense: (
        paidByMemberId: String,
        title: String,
        totalMinor: Long,
        splitMemberIds: Set<String>,
    ) -> Unit = { _, _, _, _ -> },
) {
    val hero = HeroTheme.colors
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val state = groupState ?: return
    val members = state.members.values.toList()
    val editingReceipt = remember(editReceiptId, state.receipts) {
        editReceiptId?.let { state.receipts[it] }
    }

    fun minorToEditText(minor: Long): String {
        val rub = minor / 100L
        val kop = kotlin.math.abs(minor % 100L)
        return if (kop == 0L) rub.toString() else "$rub.${kop.toString().padStart(2, '0')}"
    }

    // 0 = Скан, 1 = Позиции, 2 = Поровну (быстрый расход)
    var activeTab by remember(startManual, editReceiptId) {
        mutableIntStateOf(if (editingReceipt != null || startManual) 1 else 0)
    }

    var scanning by remember { mutableStateOf(false) }
    var scanProgressText by remember { mutableStateOf("Ищем QR-код ФНС и разбираем позиции прямо на устройстве") }
    var scanStatusNote by remember { mutableStateOf<String?>(null) }
    var usedLocalVlm by remember { mutableStateOf(false) }
    val scannedUris = remember { mutableStateListOf<Uri>() }
    val lastScannedUri: Uri? = scannedUris.firstOrNull()
    var splitViewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var splitViewExpanded by remember { mutableStateOf(true) }
    var cropRect by remember { mutableStateOf(NormalizedCropRect()) }
    var cropDialogBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var expectedTotalMinor by remember { mutableStateOf<Long?>(null) }

    // Встроенная камера CameraX и текстовый импорт доставки
    var showCameraDialog by remember { mutableStateOf(false) }
    var cameraMultiFrameInitial by remember { mutableStateOf(false) }
    var cameraAppendMode by remember { mutableStateOf(false) }
    var showPasteTextDialog by remember { mutableStateOf(false) }
    var pastedReceiptText by remember { mutableStateOf("") }
    val context = LocalContext.current

    // Мультивалюта для поездок
    var selectedCurrency by remember { mutableStateOf(CurrencyConverter.SUPPORTED.first()) }
    var currencyRateText by remember { mutableStateOf("1") }
    val effectiveRate = if (selectedCurrency.code == "RUB") {
        1.0
    } else {
        currencyRateText.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
            ?: selectedCurrency.defaultRateToRub
    }

    var merchant by remember(editReceiptId) { mutableStateOf(editingReceipt?.merchantName.orEmpty()) }
    var paidBy by remember(editReceiptId, initialPaidByMemberId) {
        mutableStateOf(
            editingReceipt?.paidByMemberId
                ?: initialPaidByMemberId?.takeIf { id -> members.any { it.memberId == id } }
                ?: myMemberId
                ?: members.firstOrNull()?.memberId.orEmpty()
        )
    }
    val lines = remember(editReceiptId) {
        mutableStateListOf<DraftLine>().apply {
            if (editingReceipt != null && editingReceipt.items.isNotEmpty()) {
                editingReceipt.items.forEach { item ->
                    add(
                        DraftLine(
                            id = item.itemId,
                            name = item.name,
                            quantityMillis = item.quantityMillis,
                            rublesText = minorToEditText(item.totalMinor),
                        )
                    )
                }
            } else {
                add(DraftLine())
                add(DraftLine())
            }
        }
    }
    var adjTitle by remember(editReceiptId) { mutableStateOf(editingReceipt?.adjustments?.firstOrNull()?.title.orEmpty()) }
    var adjRublesText by remember(editReceiptId) {
        mutableStateOf(editingReceipt?.adjustments?.firstOrNull()?.amountMinor?.let(::minorToEditText).orEmpty())
    }

    // Состояние быстрого расхода «Поровну»
    var quickTitle by remember { mutableStateOf("") }
    var quickAmountText by remember { mutableStateOf("") }
    var quickSelectedMembers by remember(members, presentMemberIds) {
        val defaultPool = presentMemberIds.filter { id -> members.any { it.memberId == id } }.toSet()
        mutableStateOf(defaultPool.ifEmpty { members.map { it.memberId }.toSet() })
    }

    fun parseRublesToMinor(text: String): Long {
        val norm = text.trim().replace(',', '.')
        val value = norm.toDoubleOrNull() ?: return 0L
        return kotlin.math.round(value * 100.0).toLong()
    }

    fun loadSplitViewPreview(uri: Uri) {
        scope.launch {
            splitViewBitmap = coordinator.loadPreviewBitmap(uri, maxDimension = 1200)
            splitViewExpanded = true
        }
    }

    fun processImageUris(uris: List<Uri>, manualCrop: NormalizedCropRect? = null, appendToExisting: Boolean = false) {
        if (uris.isEmpty()) return
        scope.launch {
            if (appendToExisting) {
                scannedUris.addAll(uris)
            } else {
                scannedUris.clear()
                scannedUris.addAll(uris)
            }
            val effectiveUris = scannedUris.toList()
            effectiveUris.firstOrNull()?.let(::loadSplitViewPreview)

            activeTab = 0
            scanning = true
            scanProgressText = if (effectiveUris.size > 1) {
                "Склеиваю и разбираю ${effectiveUris.size} кадра чека…"
            } else {
                "Открываем фото чека…"
            }
            val outcome = if (effectiveUris.size == 1) {
                coordinator.scanImageUri(
                    uri = effectiveUris.first(),
                    preferVlm = true,
                    cropRect = manualCrop,
                    onProgress = { msg -> scanProgressText = msg },
                )
            } else {
                coordinator.scanMultipleImageUris(
                    uris = effectiveUris,
                    preferVlm = true,
                    onProgress = { msg -> scanProgressText = msg },
                )
            }
            scanning = false
            usedLocalVlm = outcome.usedLocalVlm
            scanStatusNote = outcome.statusNote
            expectedTotalMinor = outcome.parsed.expectedTotalMinor
            if (outcome.parsed.merchantName.isNotBlank() && outcome.parsed.merchantName != "Чек") {
                merchant = outcome.parsed.merchantName
            }
            if (outcome.parsed.items.isNotEmpty()) {
                lines.clear()
                outcome.parsed.items.forEach { it ->
                    lines += DraftLine(
                        id = it.itemId,
                        name = it.name,
                        quantityMillis = it.quantityMillis,
                        rublesText = minorToEditText(it.totalMinor),
                    )
                }
            }
            val firstAdj = outcome.parsed.adjustments.firstOrNull()
            if (firstAdj != null) {
                adjTitle = firstAdj.title
                adjRublesText = minorToEditText(firstAdj.amountMinor)
            }
            activeTab = 1
        }
    }

    fun openRegionCropper(uri: Uri) {
        scope.launch {
            val bmp = coordinator.loadPreviewBitmap(uri, maxDimension = 1400)
            if (bmp != null) {
                cropDialogBitmap = bmp
            }
        }
    }

    val docScannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(res.data)
            val uris = scanResult?.pages?.map { it.imageUri }.orEmpty()
            if (uris.isNotEmpty()) {
                processImageUris(uris)
            }
        }
    }

    fun launchSmartDocumentScanner() {
        val activity = context as? Activity
        if (activity == null) {
            showCameraDialog = true
            return
        }
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(5)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options)
            .getStartScanIntent(activity)
            .addOnSuccessListener { intentSender ->
                docScannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            }
            .addOnFailureListener {
                cameraMultiFrameInitial = false
                cameraAppendMode = false
                showCameraDialog = true
            }
    }

    LaunchedEffect(initialImageUris) {
        if (initialImageUris.isNotEmpty()) {
            val copy = initialImageUris.toList()
            onConsumeInitialImages()
            processImageUris(copy)
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) processImageUris(listOf(uri))
    }

    val rawItemsMinor = lines.sumOf { parseRublesToMinor(it.rublesText) }
    val rawAdjMinor = parseRublesToMinor(adjRublesText)
    val rawTotalMinor = rawItemsMinor + rawAdjMinor
    val rubTotalMinor = CurrencyConverter.convertMinorToRubMinor(rawTotalMinor, effectiveRate)
    val discrepancy = if (selectedCurrency.code == "RUB") {
        expectedTotalMinor?.let { it - rawTotalMinor }
    } else null
    val validItemCount = lines.count { it.name.isNotBlank() && parseRublesToMinor(it.rublesText) > 0L }
    val canSaveItems = validItemCount > 0

    val rawQuickMinor = parseRublesToMinor(quickAmountText)
    val rubQuickMinor = CurrencyConverter.convertMinorToRubMinor(rawQuickMinor, effectiveRate)
    val canSaveQuick = quickTitle.isNotBlank() && rubQuickMinor > 0L && quickSelectedMembers.isNotEmpty()

    fun submitReceipt() {
        val cleanItems = lines.mapNotNull { l ->
            val rawMinor = parseRublesToMinor(l.rublesText)
            val rubMinor = CurrencyConverter.convertMinorToRubMinor(rawMinor, effectiveRate)
            if (l.name.isNotBlank() && rubMinor > 0L) {
                ReceiptItemData(
                    itemId = l.id,
                    name = l.name.trim(),
                    quantityMillis = l.quantityMillis.coerceAtLeast(1),
                    totalMinor = rubMinor,
                )
            } else {
                null
            }
        }
        if (cleanItems.isEmpty()) return
        val rubAdjMinor = CurrencyConverter.convertMinorToRubMinor(rawAdjMinor, effectiveRate)
        val adjustments = if (rubAdjMinor != 0L) {
            listOf(
                ReceiptAdjustmentData(
                    adjustmentId = UUID.randomUUID().toString(),
                    kind = if (rubAdjMinor < 0L) AdjustmentKind.DISCOUNT else AdjustmentKind.DELIVERY,
                    title = adjTitle.trim().ifEmpty { "Доставка и сборы" },
                    amountMinor = rubAdjMinor,
                    splitMode = SplitMode.PROPORTIONAL,
                )
            )
        } else {
            emptyList()
        }
        val finalMerchant = if (selectedCurrency.code != "RUB" && rawTotalMinor > 0L) {
            val base = merchant.trim().ifEmpty { "Чек" }
            val tag = CurrencyConverter.formatForeignAmount(rawTotalMinor, selectedCurrency)
            if (base.contains(selectedCurrency.symbol)) base else "$base ($tag)"
        } else {
            merchant
        }
        onSave(paidBy, finalMerchant, cleanItems, adjustments, editingReceipt?.receiptId, lastScannedUri)
    }

    fun submitQuickExpense() {
        if (!canSaveQuick) return
        val baseTitle = quickTitle.trim()
        val finalTitle = if (selectedCurrency.code != "RUB") {
            val tag = CurrencyConverter.formatForeignAmount(rawQuickMinor, selectedCurrency)
            "$baseTitle ($tag)"
        } else {
            baseTitle
        }
        onSaveQuickExpense(paidBy, finalTitle, rubQuickMinor, quickSelectedMembers)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(hero.background)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        TopAppBar(
            title = {
                Text(
                    text = if (editingReceipt != null) "Редактировать чек" else "Новый чек",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = hero.foreground,
                )
            },
            navigationIcon = {
                Box(modifier = Modifier.padding(start = 8.dp)) {
                    HeroIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Назад",
                        onClick = onBack,
                        variant = HeroButtonVariant.FLAT,
                        size = 38.dp,
                        shape = CircleShape,
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = hero.background,
                scrolledContainerColor = hero.content1,
            ),
        )

        if (editingReceipt == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                HeroTabs(
                    tabs = listOf("Скан", "Позиции", "Поровну"),
                    selectedIndex = activeTab,
                    onSelect = { activeTab = it },
                )
            }
        }

        AnimatedContent(
            targetState = activeTab,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            label = "addReceiptTab",
        ) { tab ->
            when (tab) {
                0 -> {
                    // ВКЛАДКА 0: СКАНИРОВАНИЕ (Встроенная CameraX + мульти-кадр + галерея)
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item(key = "scan_hero_card") {
                            HeroCard(
                                shape = RoundedCornerShape(HeroRadius.XLarge),
                                contentPadding = PaddingValues(24.dp),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(68.dp)
                                            .clip(CircleShape)
                                            .background(hero.content2)
                                            .border(1.dp, hero.dividerStrong, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (scanning) {
                                            CircularProgressIndicator(
                                                strokeWidth = 3.dp,
                                                color = hero.primary,
                                                modifier = Modifier.size(30.dp),
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.PhotoCamera,
                                                contentDescription = null,
                                                tint = hero.foreground,
                                                modifier = Modifier.size(30.dp),
                                            )
                                        }
                                    }

                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = if (scanning) "Распознаём локально…" else "Живой сканер чеков",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = hero.foreground,
                                            textAlign = TextAlign.Center,
                                        )
                                        Text(
                                            text = if (scanning) {
                                                scanProgressText
                                            } else if (localModelState.isReadyAndEnabled) {
                                                "Умный скан выпрямляет чек и убирает тени, а PP-OCRv5 и локальная ${localModelState.modelName} разбирают позиции офлайн."
                                            } else {
                                                "Умный скан сам выравнивает перспективу и убирает тени, а встроенный PP-OCRv5 разбирает позиции прямо на телефоне. Без интернета."
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = hero.foregroundMuted,
                                            textAlign = TextAlign.Center,
                                            lineHeight = 20.sp,
                                        )
                                    }

                                    if (scanStatusNote != null && !scanning) {
                                        HeroChip(
                                            text = scanStatusNote!!,
                                            color = HeroColor.WARNING,
                                            variant = HeroChipVariant.FLAT,
                                        )
                                    }

                                    if (!scanning) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        HeroButton(
                                            onClick = ::launchSmartDocumentScanner,
                                            color = HeroColor.PRIMARY,
                                            variant = HeroButtonVariant.SOLID,
                                            shape = CircleShape,
                                            height = 52.dp,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(20.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Умный скан (ровный чек)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            HeroButton(
                                                onClick = {
                                                    cameraMultiFrameInitial = false
                                                    cameraAppendMode = false
                                                    showCameraDialog = true
                                                },
                                                color = HeroColor.DEFAULT,
                                                variant = HeroButtonVariant.FLAT,
                                                shape = CircleShape,
                                                height = 46.dp,
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Быстрая камера", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                            }
                                            HeroButton(
                                                onClick = {
                                                    pickPhotoLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                    )
                                                },
                                                color = HeroColor.DEFAULT,
                                                variant = HeroButtonVariant.FLAT,
                                                shape = CircleShape,
                                                height = 46.dp,
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Из галереи", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                            }
                                        }

                                        HeroButton(
                                            onClick = {
                                                cameraMultiFrameInitial = true
                                                cameraAppendMode = false
                                                showCameraDialog = true
                                            },
                                            color = HeroColor.DEFAULT,
                                            variant = HeroButtonVariant.BORDERED,
                                            shape = CircleShape,
                                            height = 42.dp,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(17.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Длинный чек (несколько кадров)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }

                        if (!scanning) {
                            item(key = "paste_text_receipt_card") {
                                HeroCard(
                                    onClick = { showPasteTextDialog = true },
                                    contentPadding = PaddingValues(14.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(hero.content2)
                                                .border(1.dp, hero.divider, RoundedCornerShape(12.dp)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentPaste,
                                                contentDescription = null,
                                                tint = hero.foreground,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = "Вставить чек текстом",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = hero.foreground,
                                            )
                                            Text(
                                                text = "Заказ из Яндекс Еды, Самоката, ВкусВилла или чата",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = hero.foregroundMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = hero.foregroundSubtle, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }

                            item(key = "local_ai_card") {
                                val aiSubtitle = when (localModelState.status) {
                                    LocalModelStatus.READY -> if (localModelState.enabled) {
                                        "Подключена офлайн для сложных чеков"
                                    } else {
                                        "Загружена, но сейчас отключена"
                                    }
                                    LocalModelStatus.DOWNLOADING -> "Загрузка модели: ${(localModelState.progress * 100).toInt()}%"
                                    LocalModelStatus.IMPORTING -> "Импорт модели: ${(localModelState.progress * 100).toInt()}%"
                                    else -> "Офлайн-модель 2.4 ГБ для чистых названий"
                                }
                                HeroCard(
                                    onClick = onOpenAiSheet,
                                    contentPadding = PaddingValues(14.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(hero.content2)
                                                .border(1.dp, hero.divider, RoundedCornerShape(12.dp)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoAwesome,
                                                contentDescription = null,
                                                tint = if (localModelState.isReadyAndEnabled) hero.success else hero.foreground,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = localModelState.modelName.ifBlank { "Локальная Gemma 4" },
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = hero.foreground,
                                            )
                                            Text(
                                                text = aiSubtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = hero.foregroundMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (localModelState.isReadyAndEnabled) {
                                            HeroChip(text = "Активна", color = HeroColor.SUCCESS, variant = HeroChipVariant.DOT)
                                        } else {
                                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = hero.foregroundSubtle, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }

                            item(key = "demo_receipt_btn") {
                                HeroButton(
                                    onClick = {
                                        merchant = "Хинкальная №1"
                                        expectedTotalMinor = 307_000L
                                        scanStatusNote = "Демо-чек с контрольной суммой QR ФНС"
                                        lines.clear()
                                        lines += listOf(
                                            DraftLine(name = "Хинкали с говядиной", quantityMillis = 6000, rublesText = "720"),
                                            DraftLine(name = "Хачапури по-аджарски", quantityMillis = 1000, rublesText = "590"),
                                            DraftLine(name = "Салат с томатами и сыром", quantityMillis = 1000, rublesText = "480"),
                                            DraftLine(name = "Шашлык из курицы", quantityMillis = 2000, rublesText = "690"),
                                            DraftLine(name = "Лимонад тархун 0,5 л", quantityMillis = 2000, rublesText = "420"),
                                        )
                                        adjTitle = "Сервисный сбор"
                                        adjRublesText = "170"
                                        activeTab = 1
                                    },
                                    color = HeroColor.DEFAULT,
                                    variant = HeroButtonVariant.LIGHT,
                                    height = 42.dp,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "Подставить демо-чек для проверки",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = hero.foregroundMuted,
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // ВКЛАДКА 1: ПОЗИЦИИ (Split-View фото сверху + мультивалюта + степперы кол-ва)
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Сверка по фото прямо над списком (Split-View с pinch-to-zoom)
                        val previewBmp = splitViewBitmap
                        if (previewBmp != null && lastScannedUri != null) {
                            SplitViewReceiptPhotoHeader(
                                bitmap = previewBmp,
                                frameCount = scannedUris.size,
                                expanded = splitViewExpanded,
                                onToggleExpand = { splitViewExpanded = !splitViewExpanded },
                                onCropRegion = { lastScannedUri?.let(::openRegionCropper) },
                                onAppendFrame = {
                                    cameraMultiFrameInitial = false
                                    cameraAppendMode = true
                                    showCameraDialog = true
                                },
                            )
                        }

                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) {
                            if (expectedTotalMinor != null && selectedCurrency.code == "RUB") {
                                item(key = "reconciliation_banner") {
                                    val isMatch = discrepancy == 0L
                                    val smartSuggestion = remember(lines.toList(), adjRublesText, expectedTotalMinor) {
                                        if (isMatch) null else {
                                            val draftItems = lines.mapNotNull { l ->
                                                val minor = parseRublesToMinor(l.rublesText)
                                                if (l.name.isNotBlank() && minor > 0L) {
                                                    ReceiptItemData(l.id, l.name, l.quantityMillis.coerceAtLeast(1), minor)
                                                } else null
                                            }
                                            val draftAdjs = if (rawAdjMinor != 0L) {
                                                listOf(ReceiptAdjustmentData("a", AdjustmentKind.DELIVERY, adjTitle, rawAdjMinor))
                                            } else emptyList()
                                            ReceiptReconciler.diagnose(draftItems, draftAdjs, expectedTotalMinor)
                                        }
                                    }

                                    HeroCard(
                                        backgroundColor = if (isMatch) hero.successFlat else hero.warningFlat,
                                        borderColor = if (isMatch) hero.success.copy(alpha = 0.35f) else hero.warning.copy(alpha = 0.45f),
                                        elevation = 0.dp,
                                        contentPadding = PaddingValues(14.dp),
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Icon(
                                                    imageVector = if (isMatch) Icons.Rounded.Check else Icons.Rounded.WarningAmber,
                                                    contentDescription = null,
                                                    tint = if (isMatch) hero.success else hero.warning,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Text(
                                                    text = if (isMatch) {
                                                        "Сошлось до копейки: ${MoneyMath.formatRubles(rawTotalMinor)}"
                                                    } else {
                                                        "Расхождение с чеком: ${MoneyMath.formatRubles(discrepancy ?: 0L, withSign = true)}"
                                                    },
                                                    color = if (isMatch) hero.success else hero.warning,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            if (!isMatch && smartSuggestion != null) {
                                                HeroButton(
                                                    onClick = {
                                                        when (smartSuggestion) {
                                                            is ReconciliationSuggestion.FixItemPrice -> {
                                                                val idx = lines.indexOfFirst { it.id == smartSuggestion.itemId }
                                                                if (idx >= 0) {
                                                                    lines[idx] = lines[idx].copy(rublesText = minorToEditText(smartSuggestion.newTotalMinor))
                                                                }
                                                            }
                                                            is ReconciliationSuggestion.ApplyAdjustment -> {
                                                                adjTitle = smartSuggestion.title
                                                                adjRublesText = minorToEditText(smartSuggestion.amountMinor)
                                                            }
                                                        }
                                                    },
                                                    color = HeroColor.WARNING,
                                                    variant = HeroButtonVariant.SOLID,
                                                    shape = CircleShape,
                                                    height = 40.dp,
                                                    modifier = Modifier.fillMaxWidth(),
                                                ) {
                                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(smartSuggestion.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (scanStatusNote != null || (lastScannedUri != null && !usedLocalVlm)) {
                                item(key = "scan_note_card") {
                                    HeroCard(contentPadding = PaddingValues(14.dp)) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            if (scanStatusNote != null) {
                                                Text(
                                                    text = scanStatusNote!!,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = hero.foregroundMuted,
                                                )
                                            }
                                            if (lastScannedUri != null && !usedLocalVlm) {
                                                HeroButton(
                                                    onClick = {
                                                        if (localModelState.isReadyAndEnabled) {
                                                            processImageUris(scannedUris.toList())
                                                        } else {
                                                            onOpenAiSheet()
                                                        }
                                                    },
                                                    color = HeroColor.DEFAULT,
                                                    variant = HeroButtonVariant.BORDERED,
                                                    shape = CircleShape,
                                                    height = 38.dp,
                                                    modifier = Modifier.fillMaxWidth(),
                                                ) {
                                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = if (localModelState.isReadyAndEnabled) "Перераспознать через Gemma 4" else "Улучшить точность через Gemma 4",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Заведение, кто оплатил и валюта поездки
                            item(key = "merchant_and_payer") {
                                HeroCard(contentPadding = PaddingValues(16.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                        HeroInput(
                                            value = merchant,
                                            onValueChange = { merchant = it },
                                            label = "Заведение или магазин",
                                            placeholder = "Например, Пиццерия или Кофейня",
                                        )

                                        TravelCurrencyPickerRow(
                                            selected = selectedCurrency,
                                            rateText = currencyRateText,
                                            onSelectCurrency = { cur ->
                                                selectedCurrency = cur
                                                currencyRateText = if (cur.defaultRateToRub % 1.0 == 0.0) {
                                                    cur.defaultRateToRub.toInt().toString()
                                                } else {
                                                    cur.defaultRateToRub.toString()
                                                }
                                            },
                                            onRateChange = { currencyRateText = it },
                                        )

                                        PayerAvatarStrip(
                                            members = members,
                                            selectedMemberId = paidBy,
                                            onSelect = { paidBy = it },
                                        )
                                    }
                                }
                            }

                            // Позиции с количеством
                            item(key = "items_card") {
                                HeroCard(contentPadding = PaddingValues(16.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text(
                                                    text = "Позиции",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = hero.foreground,
                                                )
                                                HeroChip(
                                                    text = "${lines.size} шт.",
                                                    color = HeroColor.DEFAULT,
                                                    variant = HeroChipVariant.FLAT,
                                                )
                                            }
                                            Text(
                                                text = CurrencyConverter.formatForeignAmount(rawItemsMinor, selectedCurrency),
                                                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Bold,
                                                color = hero.foreground,
                                            )
                                        }

                                        lines.forEachIndexed { idx, line ->
                                            val lineMinor = parseRublesToMinor(line.rublesText)
                                            val qty = line.discreteUnits
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(hero.content2.copy(alpha = 0.55f))
                                                    .border(1.dp, hero.divider, RoundedCornerShape(16.dp))
                                                    .padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    HeroInput(
                                                        value = line.name,
                                                        onValueChange = { lines[idx] = line.copy(name = it) },
                                                        placeholder = "Блюдо или товар",
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    HeroIconButton(
                                                        icon = Icons.Rounded.Close,
                                                        contentDescription = "Удалить позицию",
                                                        onClick = { if (lines.size > 1) lines.removeAt(idx) },
                                                        variant = HeroButtonVariant.FLAT,
                                                        size = 38.dp,
                                                        iconSize = 16.dp,
                                                        shape = CircleShape,
                                                        enabled = lines.size > 1,
                                                    )
                                                }

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    ) {
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = hero.content1,
                                                            border = BorderStroke(1.dp, hero.dividerStrong),
                                                            onClick = {
                                                                val nextQty = (qty - 1).coerceAtLeast(1)
                                                                lines[idx] = line.copy(quantityMillis = nextQty * 1000)
                                                            },
                                                            modifier = Modifier.size(32.dp),
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Text("−", fontWeight = FontWeight.Bold, color = hero.foreground)
                                                            }
                                                        }
                                                        Text(
                                                            text = "$qty шт",
                                                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                                            fontWeight = FontWeight.Bold,
                                                            color = hero.foreground,
                                                            modifier = Modifier.width(46.dp),
                                                            textAlign = TextAlign.Center,
                                                        )
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = hero.content1,
                                                            border = BorderStroke(1.dp, hero.dividerStrong),
                                                            onClick = {
                                                                val nextQty = (qty + 1).coerceAtMost(50)
                                                                lines[idx] = line.copy(quantityMillis = nextQty * 1000)
                                                            },
                                                            modifier = Modifier.size(32.dp),
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Text("+", fontWeight = FontWeight.Bold, color = hero.foreground)
                                                            }
                                                        }
                                                        if (qty > 1 && lineMinor > 0L) {
                                                            val unitMinor = (lineMinor + qty / 2L) / qty
                                                            Text(
                                                                text = "${CurrencyConverter.formatForeignAmount(unitMinor, selectedCurrency)}/шт",
                                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                                color = hero.foregroundMuted,
                                                                maxLines = 1,
                                                                modifier = Modifier.padding(start = 2.dp),
                                                            )
                                                        }
                                                    }

                                                    HeroInput(
                                                        value = line.rublesText,
                                                        onValueChange = { lines[idx] = line.copy(rublesText = it) },
                                                        placeholder = "0 ${selectedCurrency.symbol}",
                                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                        textAlign = TextAlign.End,
                                                        modifier = Modifier.width(104.dp),
                                                    )
                                                }
                                            }
                                        }

                                        HeroButton(
                                            onClick = { lines += DraftLine() },
                                            color = HeroColor.DEFAULT,
                                            variant = HeroButtonVariant.BORDERED,
                                            height = 42.dp,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Добавить позицию", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                        }

                                        HorizontalDivider(thickness = 1.dp, color = hero.divider, modifier = Modifier.padding(vertical = 2.dp))

                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = "Доставка, чаевые или скидка",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = hero.foregroundMuted,
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                HeroInput(
                                                    value = adjTitle,
                                                    onValueChange = { adjTitle = it },
                                                    placeholder = "Сервисный сбор или скидка",
                                                    modifier = Modifier.weight(1f),
                                                )
                                                HeroInput(
                                                    value = adjRublesText,
                                                    onValueChange = { adjRublesText = it },
                                                    placeholder = "0 ${selectedCurrency.symbol}",
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                    textAlign = TextAlign.End,
                                                    modifier = Modifier.width(104.dp),
                                                )
                                            }
                                            if (rawItemsMinor > 0L) {
                                                Row(
                                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = "Чаевые:",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = hero.foregroundMuted,
                                                    )
                                                    listOf(5, 10, 15).forEach { pct ->
                                                        val tipMinor = (rawItemsMinor * pct / 100.0).roundToLong()
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = hero.content2,
                                                            border = BorderStroke(1.dp, hero.divider),
                                                            onClick = {
                                                                adjTitle = "Чаевые $pct%"
                                                                adjRublesText = minorToEditText(tipMinor)
                                                            },
                                                        ) {
                                                            Text(
                                                                text = "+$pct%",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = hero.foreground,
                                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    // ВКЛАДКА 2: БЫСТРЫЙ РАСХОД «ПОРОВНУ» (такси, аренда, билеты — без позиций!)
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item(key = "quick_expense_card") {
                            HeroCard(contentPadding = PaddingValues(18.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = "Быстрый расход на всех",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = hero.foreground,
                                        )
                                        Text(
                                            text = "Для такси, аренды домика или билетов без списка блюд.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = hero.foregroundMuted,
                                        )
                                    }

                                    HeroInput(
                                        value = quickTitle,
                                        onValueChange = { quickTitle = it },
                                        label = "За что платили",
                                        placeholder = "Например, Такси или Аренда домика",
                                    )

                                    TravelCurrencyPickerRow(
                                        selected = selectedCurrency,
                                        rateText = currencyRateText,
                                        onSelectCurrency = { cur ->
                                            selectedCurrency = cur
                                            currencyRateText = if (cur.defaultRateToRub % 1.0 == 0.0) {
                                                cur.defaultRateToRub.toInt().toString()
                                            } else {
                                                cur.defaultRateToRub.toString()
                                            }
                                        },
                                        onRateChange = { currencyRateText = it },
                                    )

                                    HeroInput(
                                        value = quickAmountText,
                                        onValueChange = { quickAmountText = it },
                                        label = "Общая сумма (${selectedCurrency.symbol})",
                                        placeholder = "0",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    )

                                    PayerAvatarStrip(
                                        members = members,
                                        selectedMemberId = paidBy,
                                        onSelect = { paidBy = it },
                                    )

                                    HorizontalDivider(color = hero.divider)

                                    // Выбор участников, между кем делим поровну
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "На кого делим (${quickSelectedMembers.size} из ${members.size})",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = hero.foregroundMuted,
                                            )
                                            if (rubQuickMinor > 0L && quickSelectedMembers.isNotEmpty()) {
                                                val perPerson = rubQuickMinor / quickSelectedMembers.size
                                                Text(
                                                    text = "по ${MoneyMath.formatRubles(perPerson)}",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                    fontWeight = FontWeight.Bold,
                                                    color = hero.foreground,
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            members.forEach { member ->
                                                val picked = member.memberId in quickSelectedMembers
                                                val alpha by animateFloatAsState(
                                                    targetValue = if (picked) 1f else 0.45f,
                                                    animationSpec = tween(160),
                                                    label = "quickMemberAlpha",
                                                )
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                                    modifier = Modifier
                                                        .graphicsLayer { this.alpha = alpha }
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            quickSelectedMembers = if (picked) {
                                                                quickSelectedMembers - member.memberId
                                                            } else {
                                                                quickSelectedMembers + member.memberId
                                                            }
                                                        }
                                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                                ) {
                                                    MemberAvatar(
                                                        name = member.displayName,
                                                        colorHex = member.avatarColorHex,
                                                        size = 42.dp,
                                                        memberId = member.memberId,
                                                        bordered = picked,
                                                        ringColor = hero.primary,
                                                        ringGapColor = hero.content1,
                                                    )
                                                    Text(
                                                        text = member.displayName,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = if (picked) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (picked) hero.foreground else hero.foregroundMuted,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Липкая нижняя панель сохранения для вкладок «Позиции» и «Поровну»
        if (activeTab == 1 || activeTab == 2) {
            val shownRubMinor = if (activeTab == 1) rubTotalMinor else rubQuickMinor
            val shownForeignMinor = if (activeTab == 1) rawTotalMinor else rawQuickMinor
            val isEnabled = if (activeTab == 1) canSaveItems else canSaveQuick

            Surface(
                color = hero.content1,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(thickness = 1.dp, color = hero.divider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = if (selectedCurrency.code != "RUB" && shownForeignMinor > 0L) {
                                    "${CurrencyConverter.formatForeignAmount(shownForeignMinor, selectedCurrency)} → в рублях"
                                } else {
                                    if (activeTab == 1) "Итого по чеку" else "К распределению"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = hero.foregroundMuted,
                            )
                            FormattedMoneyText(
                                minor = shownRubMinor,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = hero.foreground,
                            )
                        }

                        HeroButton(
                            onClick = { if (activeTab == 1) submitReceipt() else submitQuickExpense() },
                            color = HeroColor.PRIMARY,
                            variant = HeroButtonVariant.SOLID,
                            shape = CircleShape,
                            height = 48.dp,
                            enabled = isEnabled,
                            contentPadding = PaddingValues(horizontal = 24.dp),
                        ) {
                            Text(
                                text = when {
                                    editingReceipt != null -> "Сохранить"
                                    activeTab == 2 -> "Разделить"
                                    else -> "Сохранить чек"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCameraDialog) {
        ReceiptCameraDialog(
            coordinator = coordinator,
            initialMultiFrameMode = cameraMultiFrameInitial,
            onDismiss = { showCameraDialog = false },
            onPickFromGallery = {
                pickPhotoLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onCapturedUris = { uris ->
                showCameraDialog = false
                processImageUris(uris, appendToExisting = cameraAppendMode)
            },
        )
    }

    if (showPasteTextDialog) {
        AlertDialog(
            onDismissRequest = { showPasteTextDialog = false },
            containerColor = hero.content1,
            title = {
                Text("Импорт чека из текста", fontWeight = FontWeight.Bold, color = hero.foreground)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Вставьте список позиций с ценами из доставки или переписки. Парсер сам разберёт названия, количество и суммы.",
                        style = MaterialTheme.typography.bodySmall,
                        color = hero.foregroundMuted,
                    )
                    HeroButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            if (clip.isNotBlank()) {
                                pastedReceiptText = clip
                            }
                        },
                        color = HeroColor.DEFAULT,
                        variant = HeroButtonVariant.FLAT,
                        shape = CircleShape,
                        height = 36.dp,
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Вставить из буфера", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                    HeroInput(
                        value = pastedReceiptText,
                        onValueChange = { pastedReceiptText = it },
                        placeholder = "Хинкали 4 шт 480 ₽\nХачапури 590 ₽\nКола 2×147 = 294",
                        singleLine = false,
                    )
                }
            },
            confirmButton = {
                HeroButton(
                    onClick = {
                        val rawLines = pastedReceiptText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                        val boxes = rawLines.mapIndexed { idx, line ->
                            com.razdeli.domain.ocr.OcrBox(
                                text = line,
                                xMin = 0f,
                                yMin = idx * 30f,
                                xMax = 1000f,
                                yMax = idx * 30f + 24f,
                            )
                        }
                        val parsed = com.razdeli.domain.ocr.HeuristicReceiptParser.parse(boxes, null)
                        if (parsed.merchantName.isNotBlank() && parsed.merchantName != "Чек") {
                            merchant = parsed.merchantName
                        }
                        expectedTotalMinor = parsed.expectedTotalMinor
                        lines.clear()
                        if (parsed.items.isNotEmpty()) {
                            lines += parsed.items.map {
                                DraftLine(
                                    name = it.name,
                                    quantityMillis = it.quantityMillis,
                                    rublesText = minorToEditText(it.totalMinor),
                                )
                            }
                            scanStatusNote = "Разобрано из текста: ${parsed.items.size} поз."
                        } else {
                            lines += DraftLine(name = "", rublesText = "")
                            scanStatusNote = "Не удалось выделить позиции с ценами, проверьте формат"
                        }
                        parsed.adjustments.firstOrNull()?.let { a ->
                            adjTitle = a.title
                            adjRublesText = minorToEditText(a.amountMinor)
                        }
                        showPasteTextDialog = false
                        activeTab = 1
                    },
                    enabled = pastedReceiptText.isNotBlank(),
                    color = HeroColor.PRIMARY,
                    variant = HeroButtonVariant.SOLID,
                    shape = CircleShape,
                    height = 38.dp,
                ) {
                    Text("Разобрать")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteTextDialog = false }) { Text("Отмена") }
            },
        )
    }

    val cropBmp = cropDialogBitmap
    if (cropBmp != null) {
        ReceiptRegionCropDialog(
            bitmap = cropBmp,
            initialRect = cropRect,
            onDismiss = { cropDialogBitmap = null },
            onConfirmCrop = { chosen ->
                cropRect = chosen
                cropDialogBitmap = null
                lastScannedUri?.let { uri -> processImageUris(listOf(uri), manualCrop = chosen) }
            },
        )
    }
}

/**
 * Сворачиваемое Split-View окно с зуммируемым фото чека прямо над списком позиций.
 */
@Composable
private fun SplitViewReceiptPhotoHeader(
    bitmap: Bitmap,
    frameCount: Int,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onCropRegion: () -> Unit,
    onAppendFrame: () -> Unit,
) {
    val hero = HeroTheme.colors
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offsetX by remember(bitmap) { mutableFloatStateOf(0f) }
    var offsetY by remember(bitmap) { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(hero.content1),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = if (frameCount > 1) "Фото чека ($frameCount кадра)" else "Сверка с фото чека",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = hero.foreground,
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = hero.foregroundMuted,
                    modifier = Modifier.size(18.dp),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = CircleShape,
                    color = hero.content2,
                    border = BorderStroke(1.dp, hero.divider),
                    onClick = onCropRegion,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.Crop, contentDescription = null, tint = hero.foreground, modifier = Modifier.size(14.dp))
                        Text("Область", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = hero.foreground)
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = hero.content2,
                    border = BorderStroke(1.dp, hero.divider),
                    onClick = onAppendFrame,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.AddAPhoto, contentDescription = null, tint = hero.foreground, modifier = Modifier.size(14.dp))
                        Text("+ Кадр", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = hero.foreground)
                    }
                }
            }
        }

        AnimatedVisibility(visible = expanded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .background(Color.Black)
                    .pointerInput(bitmap) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 4.5f)
                            scale = nextScale
                            if (nextScale > 1f) {
                                offsetX += pan.x
                                offsetY += pan.y
                            } else {
                                offsetX = 0f
                                offsetY = 0f
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "Фото чека для сверки",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offsetX,
                            translationY = offsetY,
                        ),
                )
                if (scale == 1f) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 6.dp),
                    ) {
                        Text(
                            text = "Сведите двумя пальцами для зума",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = hero.divider)
    }
}

@Composable
private fun TravelCurrencyPickerRow(
    selected: TravelCurrency,
    rateText: String,
    onSelectCurrency: (TravelCurrency) -> Unit,
    onRateChange: (String) -> Unit,
) {
    val hero = HeroTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Валюта чека",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = hero.foregroundMuted,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CurrencyConverter.SUPPORTED.forEach { cur ->
                val active = cur.code == selected.code
                Surface(
                    shape = CircleShape,
                    color = if (active) hero.primary else hero.content2,
                    border = if (active) null else BorderStroke(1.dp, hero.divider),
                    onClick = { onSelectCurrency(cur) },
                ) {
                    Text(
                        text = "${cur.symbol} ${cur.code}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) hero.primaryForeground else hero.foreground,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
        if (selected.code != "RUB") {
            HeroInput(
                value = rateText,
                onValueChange = onRateChange,
                label = "Курс: 1 ${selected.symbol} в рублях (₽)",
                placeholder = selected.defaultRateToRub.toString(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
    }
}

@Composable
private fun PayerAvatarStrip(
    members: List<com.razdeli.domain.crdt.MemberState>,
    selectedMemberId: String,
    onSelect: (String) -> Unit,
) {
    val hero = HeroTheme.colors
    val haptic = LocalHapticFeedback.current

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Кто оплатил чек",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = hero.foregroundMuted,
            )
            val payerName = members.firstOrNull { it.memberId == selectedMemberId }?.displayName.orEmpty()
            if (payerName.isNotBlank()) {
                Text(
                    text = payerName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = hero.foreground,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            members.forEach { member ->
                val selected = member.memberId == selectedMemberId
                val itemAlpha by animateFloatAsState(
                    targetValue = if (selected) 1f else 0.52f,
                    animationSpec = tween(180),
                    label = "payerAlpha",
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .graphicsLayer { alpha = itemAlpha }
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(member.memberId)
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    MemberAvatar(
                        name = member.displayName,
                        colorHex = member.avatarColorHex,
                        size = 42.dp,
                        memberId = member.memberId,
                        bordered = selected,
                        ringColor = hero.primary,
                        ringGapColor = hero.content1,
                    )
                    Text(
                        text = member.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) hero.foreground else hero.foregroundMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
