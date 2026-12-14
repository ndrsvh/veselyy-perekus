package com.razdeli.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.ocr.LocalModelManager
import com.razdeli.app.ocr.LocalModelStatus
import com.razdeli.app.ocr.LocalModelUiState
import com.razdeli.app.ui.components.appleClickable
import com.razdeli.app.ui.components.glassBorder
import com.razdeli.app.ui.theme.LocalRazdeliColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalAiModelSheet(
    modelState: LocalModelUiState,
    onDismiss: () -> Unit,
    onDownloadDefault: () -> Unit,
    onCancelDownload: () -> Unit,
    onImportFile: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onDeleteModel: () -> Unit,
) {
    val colors = LocalRazdeliColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface1,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(colors.hairlineStrong)
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(colors.accentSoft)
                            .border(0.8.dp, colors.accentRing, RoundedCornerShape(13.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "Локальный ИИ для чеков",
                            color = colors.text,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Google Gemma 4 E2B, полностью офлайн",
                            color = colors.text2,
                            fontSize = 12.5.sp,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.surface2)
                        .appleClickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = colors.text, modifier = Modifier.size(16.dp))
                }
            }

            // Карточка статуса модели
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.surface2)
                    .glassBorder(RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (modelState.status) {
                    LocalModelStatus.READY -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = colors.pos,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column {
                                    Text(
                                        text = "${modelState.modelName} готова",
                                        color = colors.text,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "На устройстве (${LocalModelManager.formatGb(modelState.installedSizeBytes)}), работает без интернета",
                                        color = colors.text2,
                                        fontSize = 12.5.sp,
                                    )
                                }
                            }
                            Switch(
                                checked = modelState.enabled,
                                onCheckedChange = onToggleEnabled,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colors.ctaText,
                                    checkedTrackColor = colors.accent,
                                ),
                            )
                        }
                        Text(
                            text = "При сканировании фото модель видит чек целиком, исправляет опечатки термопринтера и сверяет итог с QR ФНС.",
                            color = colors.text2,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                    }

                    LocalModelStatus.DOWNLOADING, LocalModelStatus.IMPORTING -> {
                        val pct = (modelState.progress * 100f).roundToInt()
                        val title = if (modelState.status == LocalModelStatus.DOWNLOADING) {
                            "Загружается ${modelState.modelName}"
                        } else {
                            "Копируется ${modelState.modelName}"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(title, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("$pct%", color = colors.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        LinearProgressIndicator(
                            progress = { modelState.progress },
                            color = colors.accent,
                            trackColor = colors.surface1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                        )
                        Text(
                            text = "${LocalModelManager.formatGb(modelState.downloadedBytes)} из ${LocalModelManager.formatGb(modelState.totalBytes)}",
                            color = colors.text2,
                            fontSize = 12.5.sp,
                        )
                    }

                    LocalModelStatus.NOT_INSTALLED, LocalModelStatus.ERROR -> {
                        Text(
                            text = "Зачем нужна локальная Gemma 4?",
                            color = colors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Быстрый встроенный OCR уже работает сразу, но на мелких или мятых чеках даёт опечатки в названиях. Gemma 4 E2B (2.41 ГБ, Apache 2.0) смотрит на фото прямо на телефоне, без бэкенда и ключей, и раскладывает сложные чеки и скриншоты доставок в чистый список.",
                            color = colors.text2,
                            fontSize = 13.sp,
                            lineHeight = 18.5.sp,
                        )
                        if (modelState.availableStorageBytes > 0L) {
                            Text(
                                text = "Свободно на телефоне: ${LocalModelManager.formatGb(modelState.availableStorageBytes)}",
                                color = colors.text3,
                                fontSize = 12.sp,
                            )
                        }
                        if (modelState.downloadedBytes > 0L && modelState.status == LocalModelStatus.NOT_INSTALLED) {
                            Text(
                                text = "Уже скачано ${LocalModelManager.formatGb(modelState.downloadedBytes)}, загрузка продолжится с этого места.",
                                color = colors.accent,
                                fontSize = 12.5.sp,
                            )
                        }
                        if (!modelState.errorMessage.isNullOrBlank()) {
                            Text(
                                text = modelState.errorMessage,
                                color = colors.neg,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // Кнопки действий
            when (modelState.status) {
                LocalModelStatus.DOWNLOADING, LocalModelStatus.IMPORTING -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surface2)
                            .border(0.6.dp, colors.hairlineStrong, RoundedCornerShape(16.dp))
                            .appleClickable(haptic = true, onClick = onCancelDownload),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Pause, contentDescription = null, tint = colors.text, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Поставить на паузу", color = colors.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                LocalModelStatus.READY -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(colors.surface2)
                                .border(0.6.dp, colors.hairlineStrong, RoundedCornerShape(15.dp))
                                .appleClickable(haptic = true, onClick = onImportFile),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = colors.text, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Другой файл", color = colors.text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(colors.negSoft)
                                .appleClickable(haptic = true, onClick = onDeleteModel),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = colors.neg, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Удалить", color = colors.neg, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                LocalModelStatus.NOT_INSTALLED, LocalModelStatus.ERROR -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.ctaBg)
                            .appleClickable(haptic = true, onClick = onDownloadDefault),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = colors.ctaText, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        val label = if (modelState.downloadedBytes > 0L) {
                            "Продолжить загрузку Gemma 4 E2B"
                        } else {
                            "Скачать Gemma 4 E2B (2.41 ГБ)"
                        }
                        Text(label, color = colors.ctaText, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surface2)
                            .border(0.6.dp, colors.hairlineStrong, RoundedCornerShape(16.dp))
                            .appleClickable(haptic = true, onClick = onImportFile),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = colors.text, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Выбрать готовый файл .litertlm", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
