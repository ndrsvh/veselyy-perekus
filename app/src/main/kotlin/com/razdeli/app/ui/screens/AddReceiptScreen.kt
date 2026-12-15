package com.razdeli.app.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import com.razdeli.domain.money.MoneyMath
import com.razdeli.domain.ocr.ReceiptReconciler
import com.razdeli.domain.ocr.ReconciliationSuggestion
import kotlinx.coroutines.launch
import java.util.UUID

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
    coordinator: ReceiptScanCoordinator,
    localModelState: LocalModelUiState,
    startManual: Boolean = false,
    editReceiptId: String? = null,
    initialImageUri: Uri? = null,
    onConsumeInitialImage: () -> Unit = {},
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

    var scanTab by remember(startManual, editReceiptId) { mutableStateOf(!startManual && editingReceipt == null) }
    var scanning by remember { mutableStateOf(false) }
    var scanProgressText by remember { mutableStateOf("Ищем QR-код ФНС и разбираем позиции прямо на устройстве") }
    var scanStatusNote by remember { mutableStateOf<String?>(null) }
    var usedLocalVlm by remember { mutableStateOf(false) }
    var lastScannedUri by remember { mutableStateOf<Uri?>(null) }
    var cropRect by remember { mutableStateOf(NormalizedCropRect()) }
    var cropDialogBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var expectedTotalMinor by remember { mutableStateOf<Long?>(null) }

    var merchant by remember(editReceiptId) { mutableStateOf(editingReceipt?.merchantName.orEmpty()) }
    var paidBy by remember(editReceiptId) {
        mutableStateOf(editingReceipt?.paidByMemberId ?: myMemberId ?: members.firstOrNull()?.memberId.orEmpty())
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
    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }

    fun parseRublesToMinor(text: String): Long {
        val norm = text.trim().replace(',', '.')
        val value = norm.toDoubleOrNull() ?: return 0L
        return kotlin.math.round(value * 100.0).toLong()
    }

    fun processImageUri(uri: Uri, manualCrop: NormalizedCropRect? = null) {
        scope.launch {
            lastScannedUri = uri
            scanTab = true
            scanning = true
            scanProgressText = "Открываем фото чека…"
            val outcome = coordinator.scanImageUri(
                uri = uri,
                preferVlm = true,
                cropRect = manualCrop,
                onProgress = { msg -> scanProgressText = msg },
            )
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
            scanTab = false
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

    LaunchedEffect(initialImageUri) {
        if (initialImageUri != null) {
            onConsumeInitialImage()
            processImageUri(initialImageUri)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val uri = pendingCaptureUri
        if (ok && uri != null) {
            processImageUri(uri)
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) processImageUri(uri)
    }

    val itemsMinor = lines.sumOf { parseRublesToMinor(it.rublesText) }
    val adjMinor = parseRublesToMinor(adjRublesText)
    val totalMinor = itemsMinor + adjMinor
    val discrepancy = expectedTotalMinor?.let { it - totalMinor }
    val validItemCount = lines.count { it.name.isNotBlank() && parseRublesToMinor(it.rublesText) > 0L }
    val canSave = validItemCount > 0

    fun submitReceipt() {
        val cleanItems = lines.mapNotNull { l ->
            val minor = parseRublesToMinor(l.rublesText)
            if (l.name.isNotBlank() && minor > 0L) {
                ReceiptItemData(
                    itemId = l.id,
                    name = l.name.trim(),
                    quantityMillis = l.quantityMillis.coerceAtLeast(1),
                    totalMinor = minor,
                )
            } else {
                null
            }
        }
        if (cleanItems.isEmpty()) return
        val adjustments = if (adjMinor != 0L) {
            listOf(
                ReceiptAdjustmentData(
                    adjustmentId = UUID.randomUUID().toString(),
                    kind = if (adjMinor < 0L) AdjustmentKind.DISCOUNT else AdjustmentKind.DELIVERY,
                    title = adjTitle.trim().ifEmpty { "Доставка и сборы" },
                    amountMinor = adjMinor,
                    splitMode = SplitMode.PROPORTIONAL,
                )
            )
        } else {
            emptyList()
        }
        onSave(paidBy, merchant, cleanItems, adjustments, editingReceipt?.receiptId, lastScannedUri)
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            HeroTabs(
                tabs = listOf("Скан чека", "Вручную"),
                selectedIndex = if (scanTab) 0 else 1,
                onSelect = { idx -> scanTab = idx == 0 },
            )
        }

        AnimatedContent(
            targetState = scanTab,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            label = "addReceiptTab",
        ) { isScanMode ->
            if (isScanMode) {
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
                                        text = if (scanning) "Распознаём локально…" else "Сканирование офлайн",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = hero.foreground,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = if (scanning) {
                                            scanProgressText
                                        } else if (localModelState.isReadyAndEnabled) {
                                            "Локальная ${localModelState.modelName} активна: фото чека и QR ФНС разбираются прямо на телефоне без интернета."
                                        } else {
                                            "Сфотографируйте бумажный чек или выберите скриншот. Данные никуда не отправляются."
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
                                        onClick = {
                                            runCatching {
                                                val uri = coordinator.createCaptureUri()
                                                pendingCaptureUri = uri
                                                takePictureLauncher.launch(uri)
                                            }.onFailure {
                                                scanStatusNote = "Камера недоступна, выберите фото из галереи"
                                            }
                                        },
                                        color = HeroColor.PRIMARY,
                                        variant = HeroButtonVariant.SOLID,
                                        shape = CircleShape,
                                        height = 52.dp,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Сфотографировать чек",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                        )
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
                                        height = 48.dp,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(19.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Выбрать фото или скриншот",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!scanning) {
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
                                        HeroChip(
                                            text = "Активна",
                                            color = HeroColor.SUCCESS,
                                            variant = HeroChipVariant.DOT,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = hero.foregroundSubtle,
                                            modifier = Modifier.size(20.dp),
                                        )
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
                                    scanTab = false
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
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (expectedTotalMinor != null) {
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
                                    val draftAdjs = if (adjMinor != 0L) {
                                        listOf(ReceiptAdjustmentData("a", AdjustmentKind.DELIVERY, adjTitle, adjMinor))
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
                                                "Сошлось до копейки: ${MoneyMath.formatRubles(totalMinor)}"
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

                    if (lastScannedUri != null || scanStatusNote != null) {
                        item(key = "scan_tools_card") {
                            HeroCard(contentPadding = PaddingValues(14.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (scanStatusNote != null) {
                                        Text(
                                            text = scanStatusNote!!,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = hero.foregroundMuted,
                                        )
                                    }
                                    if (lastScannedUri != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            HeroButton(
                                                onClick = { lastScannedUri?.let(::openRegionCropper) },
                                                color = HeroColor.DEFAULT,
                                                variant = HeroButtonVariant.FLAT,
                                                height = 40.dp,
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "Выделить область",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                )
                                            }
                                            if (!usedLocalVlm) {
                                                HeroButton(
                                                    onClick = {
                                                        if (localModelState.isReadyAndEnabled) {
                                                            lastScannedUri?.let { processImageUri(it) }
                                                        } else {
                                                            onOpenAiSheet()
                                                        }
                                                    },
                                                    color = HeroColor.DEFAULT,
                                                    variant = HeroButtonVariant.BORDERED,
                                                    height = 40.dp,
                                                    modifier = Modifier.weight(1f),
                                                ) {
                                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = if (localModelState.isReadyAndEnabled) "Через Gemma 4" else "Улучшить ИИ",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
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

                    item(key = "merchant_and_payer") {
                        HeroCard(contentPadding = PaddingValues(16.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                HeroInput(
                                    value = merchant,
                                    onValueChange = { merchant = it },
                                    label = "Заведение или магазин",
                                    placeholder = "Например, Пиццерия или Кофейня",
                                )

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
                                        val payerName = members.firstOrNull { it.memberId == paidBy }?.displayName.orEmpty()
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
                                            val selected = member.memberId == paidBy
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
                                                        paidBy = member.memberId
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
                        }
                    }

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
                                    FormattedMoneyText(
                                        minor = itemsMinor,
                                        fontSize = 15.sp,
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
                                                onClick = {
                                                    if (lines.size > 1) lines.removeAt(idx)
                                                },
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
                                            // Степпер количества (1 шт, 2 шт, 3 шт...)
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = hero.content1,
                                                    border = androidx.compose.foundation.BorderStroke(1.dp, hero.dividerStrong),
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
                                                    border = androidx.compose.foundation.BorderStroke(1.dp, hero.dividerStrong),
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
                                                        text = "${MoneyMath.formatRubles(unitMinor)}/шт",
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
                                                placeholder = "0 ₽",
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
                                    Text(
                                        text = "Добавить позицию",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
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
                                            placeholder = "0 ₽",
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            textAlign = TextAlign.End,
                                            modifier = Modifier.width(92.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!scanTab) {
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
                                text = "Итого по чеку",
                                style = MaterialTheme.typography.labelSmall,
                                color = hero.foregroundMuted,
                            )
                            FormattedMoneyText(
                                minor = totalMinor,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = hero.foreground,
                            )
                        }

                        HeroButton(
                            onClick = ::submitReceipt,
                            color = HeroColor.PRIMARY,
                            variant = HeroButtonVariant.SOLID,
                            shape = CircleShape,
                            height = 48.dp,
                            enabled = canSave,
                            contentPadding = PaddingValues(horizontal = 24.dp),
                        ) {
                            Text(
                                text = if (editingReceipt != null) "Сохранить" else "Сохранить чек",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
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
                lastScannedUri?.let { uri -> processImageUri(uri, manualCrop = chosen) }
            },
        )
    }
}
