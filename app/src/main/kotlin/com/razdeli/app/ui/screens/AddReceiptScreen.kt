package com.razdeli.app.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.ocr.LocalModelStatus
import com.razdeli.app.ocr.LocalModelUiState
import com.razdeli.app.ocr.NormalizedCropRect
import com.razdeli.app.ocr.ReceiptScanCoordinator
import com.razdeli.app.ui.components.AppleSegmentedControl
import com.razdeli.app.ui.components.FormattedMoneyText
import com.razdeli.app.ui.components.ReceiptRegionCropDialog
import com.razdeli.app.ui.components.appleClickable
import com.razdeli.app.ui.components.glassBorder
import com.razdeli.app.ui.components.parseHexColor
import com.razdeli.app.ui.theme.LocalRazdeliColors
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
    val rublesText: String = "",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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
    val colors = LocalRazdeliColors.current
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
                    add(DraftLine(id = item.itemId, name = item.name, rublesText = minorToEditText(item.totalMinor)))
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
            scanProgressText = "Открываю фото чека…"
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
                    lines += DraftLine(id = it.itemId, name = it.name, rublesText = minorToEditText(it.totalMinor))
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

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.hairlineStrong,
        focusedContainerColor = colors.surface2,
        unfocusedContainerColor = colors.surface2,
        focusedTextColor = colors.text,
        unfocusedTextColor = colors.text,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        TopAppBar(
            title = {
                Text(
                    text = if (editingReceipt != null) "Редактировать чек" else "Новый чек",
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Назад",
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        )

        LazyColumn(
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                AppleSegmentedControl(
                    leftLabel = "Скан чека",
                    rightLabel = "Вручную",
                    selectedRight = !scanTab,
                    onSelectRight = { scanTab = !it },
                )
            }

            if (scanTab) {
                item {
                    val cardShape = RoundedCornerShape(26.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(colors.surface1)
                            .background(Brush.verticalGradient(listOf(colors.accentSoft, Color.Transparent)))
                            .glassBorder(cardShape)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (scanning) {
                            ContainedLoadingIndicator(
                                modifier = Modifier.size(64.dp),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoCamera,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }

                        Text(
                            text = if (scanning) "Распознаём локально…" else "Сканирование офлайн",
                            color = colors.text,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (scanning) {
                                scanProgressText
                            } else if (localModelState.isReadyAndEnabled) {
                                "Локальная ${localModelState.modelName} активна: фото чека и QR ФНС разбираются прямо на телефоне без интернета."
                            } else {
                                "Сфотографируйте бумажный чек или выберите скриншот. Для чистых названий и сложных чеков можно подключить локальную Gemma 4."
                            },
                            color = colors.text2,
                            fontSize = 13.5.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 19.sp,
                        )

                        if (!scanning) {
                            Button(
                                onClick = {
                                    runCatching {
                                        val uri = coordinator.createCaptureUri()
                                        pendingCaptureUri = uri
                                        takePictureLauncher.launch(uri)
                                    }.onFailure {
                                        scanStatusNote = "Камера недоступна, выберите фото из галереи"
                                    }
                                },
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                            ) {
                                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Сфотографировать чек", style = MaterialTheme.typography.labelLarge)
                            }

                            FilledTonalButton(
                                onClick = {
                                    pickPhotoLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp),
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Выбрать фото или скриншот", style = MaterialTheme.typography.labelLarge)
                            }

                            FilledTonalButton(
                                onClick = onOpenAiSheet,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                val aiPillText = when (localModelState.status) {
                                    LocalModelStatus.READY -> if (localModelState.enabled) {
                                        "${localModelState.modelName} подключена (офлайн)"
                                    } else {
                                        "${localModelState.modelName} отключена"
                                    }
                                    LocalModelStatus.DOWNLOADING -> "Загрузка Gemma 4: ${(localModelState.progress * 100).toInt()}%"
                                    LocalModelStatus.IMPORTING -> "Импорт модели: ${(localModelState.progress * 100).toInt()}%"
                                    else -> "Подключить локальную Gemma 4 (2.4 ГБ)"
                                }
                                Text(text = aiPillText, style = MaterialTheme.typography.labelLarge)
                            }

                            TextButton(
                                onClick = {
                                    merchant = "Хинкальная №1"
                                    expectedTotalMinor = 307_000L
                                    scanStatusNote = "Демо-чек с контрольной суммой QR ФНС"
                                    lines.clear()
                                    lines += listOf(
                                        DraftLine(name = "Хинкали с говядиной 6 шт", rublesText = "720"),
                                        DraftLine(name = "Хачапури по-аджарски", rublesText = "590"),
                                        DraftLine(name = "Салат с томатами и сыром", rublesText = "480"),
                                        DraftLine(name = "Шашлык из курицы", rublesText = "690"),
                                        DraftLine(name = "Лимонад тархун 1 л", rublesText = "420"),
                                    )
                                    adjTitle = "Сервисный сбор"
                                    adjRublesText = "170"
                                    scanTab = false
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Подставить демо-чек для проверки")
                            }
                        }
                    }
                }
            } else {
                if (expectedTotalMinor != null) {
                    item {
                        val isMatch = discrepancy == 0L
                        val smartSuggestion = remember(lines.toList(), adjRublesText, expectedTotalMinor) {
                            if (isMatch) null else {
                                val draftItems = lines.mapNotNull { l ->
                                    val minor = parseRublesToMinor(l.rublesText)
                                    if (l.name.isNotBlank() && minor > 0L) {
                                        ReceiptItemData(l.id, l.name, 1000, minor)
                                    } else null
                                }
                                val draftAdjs = if (adjMinor != 0L) {
                                    listOf(ReceiptAdjustmentData("a", AdjustmentKind.DELIVERY, adjTitle, adjMinor))
                                } else emptyList()
                                ReceiptReconciler.diagnose(draftItems, draftAdjs, expectedTotalMinor)
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (isMatch) colors.posSoft else colors.warnSoft)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (isMatch) {
                                        "Сошлось до копейки: ${MoneyMath.formatRubles(totalMinor)}"
                                    } else {
                                        "Расхождение с чеком: ${MoneyMath.formatRubles(discrepancy ?: 0L, withSign = true)}"
                                    },
                                    color = if (isMatch) colors.pos else colors.warn,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.weight(1f),
                                )
                                if (isMatch) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.pos, modifier = Modifier.size(18.dp))
                                }
                            }
                            if (!isMatch && smartSuggestion != null) {
                                FilledTonalButton(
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
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(smartSuggestion.label, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                item {
                    val cardShape = RoundedCornerShape(22.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(colors.surface1)
                            .glassBorder(cardShape)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (scanStatusNote != null) {
                            Text(scanStatusNote!!, color = colors.text2, fontSize = 12.5.sp)
                        }
                        if (lastScannedUri != null) {
                            FilledTonalButton(
                                onClick = { lastScannedUri?.let(::openRegionCropper) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Выделить область позиций на фото", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        if (!usedLocalVlm && lastScannedUri != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.accentSoft)
                                    .border(0.6.dp, colors.accentRing, RoundedCornerShape(14.dp))
                                    .appleClickable(haptic = true) {
                                        if (localModelState.isReadyAndEnabled) {
                                            lastScannedUri?.let { processImageUri(it) }
                                        } else {
                                            onOpenAiSheet()
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (localModelState.isReadyAndEnabled) {
                                        "Перераспознать этот чек через ${localModelState.modelName}"
                                    } else {
                                        "Улучшить названия и точность через локальную Gemma 4"
                                    },
                                    color = colors.accent,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Заведение или магазин", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            OutlinedTextField(
                                value = merchant,
                                onValueChange = { merchant = it },
                                placeholder = { Text("Например, Пиццерия", color = colors.text3) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Кто оплатил чек", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                members.forEach { m ->
                                    val selected = m.memberId == paidBy
                                    FilterChip(
                                        selected = selected,
                                        onClick = { paidBy = m.memberId },
                                        label = { Text(m.displayName) },
                                        leadingIcon = if (selected) {
                                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        shape = CircleShape,
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    val cardShape = RoundedCornerShape(22.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(colors.surface1)
                            .glassBorder(cardShape)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Позиции", color = colors.text2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            FormattedMoneyText(minor = totalMinor, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.text)
                        }

                        lines.forEachIndexed { idx, line ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = line.name,
                                    onValueChange = { lines[idx] = line.copy(name = it) },
                                    placeholder = { Text("Блюдо", color = colors.text3) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = fieldColors,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = line.rublesText,
                                    onValueChange = { lines[idx] = line.copy(rublesText = it) },
                                    placeholder = { Text("₽", color = colors.text3) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = fieldColors,
                                    modifier = Modifier.width(92.dp),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.surface2)
                                        .clickable {
                                            if (lines.size > 1) lines.removeAt(idx)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Удалить", tint = colors.text2, modifier = Modifier.size(16.dp))
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surface2)
                                .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
                                .appleClickable { lines += DraftLine() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("+ Добавить позицию", color = colors.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline, modifier = Modifier.padding(vertical = 4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = adjTitle,
                                onValueChange = { adjTitle = it },
                                placeholder = { Text("Доставка или чаевые", color = colors.text3) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = adjRublesText,
                                onValueChange = { adjRublesText = it },
                                placeholder = { Text("₽", color = colors.text3) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors,
                                modifier = Modifier.width(92.dp),
                            )
                        }
                    }
                }

                item {
                    Button(
                        onClick = {
                            val cleanItems = lines.mapNotNull { l ->
                                val minor = parseRublesToMinor(l.rublesText)
                                if (l.name.isNotBlank() && minor > 0L) {
                                    ReceiptItemData(
                                        itemId = l.id,
                                        name = l.name.trim(),
                                        quantityMillis = 1000,
                                        totalMinor = minor,
                                    )
                                } else {
                                    null
                                }
                            }
                            if (cleanItems.isEmpty()) return@Button
                            val adjustments = if (adjMinor != 0L) {
                                listOf(
                                    ReceiptAdjustmentData(
                                        adjustmentId = UUID.randomUUID().toString(),
                                        kind = if (adjMinor < 0L) AdjustmentKind.DISCOUNT else AdjustmentKind.DELIVERY,
                                        title = adjTitle.trim().ifEmpty { "Доставка / сборы" },
                                        amountMinor = adjMinor,
                                        splitMode = SplitMode.PROPORTIONAL,
                                    )
                                )
                            } else {
                                emptyList()
                            }
                                onSave(paidBy, merchant, cleanItems, adjustments, editingReceipt?.receiptId, lastScannedUri)
                        },
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                    ) {
                        Text(
                            text = if (editingReceipt != null) "Сохранить изменения" else "Сохранить и раздать рядом",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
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
