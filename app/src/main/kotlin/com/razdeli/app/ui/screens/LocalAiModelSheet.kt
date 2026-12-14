package com.razdeli.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.razdeli.app.ocr.LocalModelManager
import com.razdeli.app.ocr.LocalModelStatus
import com.razdeli.app.ocr.LocalModelUiState
import com.razdeli.app.ui.heroui.HeroButton
import com.razdeli.app.ui.heroui.HeroButtonVariant
import com.razdeli.app.ui.heroui.HeroCard
import com.razdeli.app.ui.heroui.HeroChip
import com.razdeli.app.ui.heroui.HeroChipVariant
import com.razdeli.app.ui.heroui.HeroColor
import com.razdeli.app.ui.heroui.HeroIconButton
import com.razdeli.app.ui.heroui.HeroSwitch
import com.razdeli.app.ui.heroui.HeroTheme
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
    val hero = HeroTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = hero.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(hero.content2),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = hero.foreground,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "Локальный ИИ для чеков",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = hero.foreground,
                        )
                        Text(
                            text = "Google Gemma 4 E2B, полностью офлайн",
                            style = MaterialTheme.typography.bodySmall,
                            color = hero.foregroundMuted,
                        )
                    }
                }
                HeroIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Закрыть",
                    onClick = onDismiss,
                    size = 36.dp,
                    iconSize = 18.dp,
                )
            }

            HeroCard(
                borderColor = hero.dividerStrong,
                contentPadding = PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (modelState.status) {
                        LocalModelStatus.READY -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = hero.success,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Column {
                                        Text(
                                            text = "${modelState.modelName} готова",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = hero.foreground,
                                        )
                                        Text(
                                            text = "На устройстве (${LocalModelManager.formatGb(modelState.installedSizeBytes)}), без интернета",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = hero.foregroundMuted,
                                        )
                                    }
                                }
                                HeroSwitch(
                                    checked = modelState.enabled,
                                    onCheckedChange = onToggleEnabled,
                                    color = HeroColor.SUCCESS,
                                )
                            }
                            Text(
                                text = "Модель видит фото чека целиком, исправляет опечатки термопринтера и сверяет итог с QR ФНС.",
                                style = MaterialTheme.typography.bodySmall,
                                color = hero.foregroundMuted,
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
                                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = hero.foreground)
                                HeroChip(text = "$pct%", color = HeroColor.PRIMARY, variant = HeroChipVariant.FLAT)
                            }
                            LinearProgressIndicator(
                                progress = { modelState.progress },
                                color = hero.primary,
                                trackColor = hero.content2,
                                strokeCap = StrokeCap.Round,
                                gapSize = 0.dp,
                                drawStopIndicator = {},
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp),
                            )
                            Text(
                                text = "${LocalModelManager.formatGb(modelState.downloadedBytes)} из ${LocalModelManager.formatGb(modelState.totalBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = hero.foregroundMuted,
                            )
                        }

                        LocalModelStatus.NOT_INSTALLED, LocalModelStatus.ERROR -> {
                            Text(
                                text = "Зачем нужна локальная Gemma 4?",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = hero.foreground,
                            )
                            Text(
                                text = "Встроенный OCR уже работает сразу, но на мятых чеках даёт опечатки. Gemma 4 E2B (2.41 ГБ, Apache 2.0) анализирует фото прямо на телефоне, без серверов и ключей, и раскладывает сложные чеки в идеальный список.",
                                style = MaterialTheme.typography.bodySmall,
                                color = hero.foregroundMuted,
                            )
                            if (modelState.availableStorageBytes > 0L) {
                                HeroChip(
                                    text = "Свободно на телефоне: ${LocalModelManager.formatGb(modelState.availableStorageBytes)}",
                                    color = HeroColor.DEFAULT,
                                    variant = HeroChipVariant.FLAT,
                                )
                            }
                            if (modelState.downloadedBytes > 0L && modelState.status == LocalModelStatus.NOT_INSTALLED) {
                                Text(
                                    text = "Уже скачано ${LocalModelManager.formatGb(modelState.downloadedBytes)}, загрузка продолжится с этого места.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = hero.foreground,
                                )
                            }
                            if (!modelState.errorMessage.isNullOrBlank()) {
                                Text(
                                    text = modelState.errorMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = hero.danger,
                                )
                            }
                        }
                    }
                }
            }

            when (modelState.status) {
                LocalModelStatus.DOWNLOADING, LocalModelStatus.IMPORTING -> {
                    HeroButton(
                        onClick = onCancelDownload,
                        color = HeroColor.DEFAULT,
                        variant = HeroButtonVariant.FLAT,
                        shape = CircleShape,
                        height = 48.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Поставить на паузу", style = MaterialTheme.typography.labelLarge)
                    }
                }

                LocalModelStatus.READY -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HeroButton(
                            onClick = onImportFile,
                            color = HeroColor.DEFAULT,
                            variant = HeroButtonVariant.FLAT,
                            shape = CircleShape,
                            height = 46.dp,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Другой файл", style = MaterialTheme.typography.labelLarge)
                        }
                        HeroButton(
                            onClick = onDeleteModel,
                            color = HeroColor.DANGER,
                            variant = HeroButtonVariant.FLAT,
                            shape = CircleShape,
                            height = 46.dp,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Удалить", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                LocalModelStatus.NOT_INSTALLED, LocalModelStatus.ERROR -> {
                    HeroButton(
                        onClick = onDownloadDefault,
                        color = HeroColor.PRIMARY,
                        variant = HeroButtonVariant.SOLID,
                        shape = CircleShape,
                        height = 50.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (modelState.downloadedBytes > 0L) "Продолжить загрузку Gemma 4" else "Скачать Gemma 4 E2B (2.41 ГБ)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    HeroButton(
                        onClick = onImportFile,
                        color = HeroColor.DEFAULT,
                        variant = HeroButtonVariant.BORDERED,
                        shape = CircleShape,
                        height = 46.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Выбрать готовый файл .litertlm", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
