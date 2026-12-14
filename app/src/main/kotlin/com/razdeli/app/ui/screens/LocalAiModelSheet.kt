package com.razdeli.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.razdeli.app.ocr.LocalModelManager
import com.razdeli.app.ocr.LocalModelStatus
import com.razdeli.app.ocr.LocalModelUiState
import com.razdeli.app.ui.theme.LocalRazdeliColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val aiBadgeShape = MaterialShapes.SoftBurst.toShape()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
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
                            .size(46.dp)
                            .clip(aiBadgeShape)
                            .background(scheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = scheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "Локальный ИИ для чеков",
                            style = MaterialTheme.typography.titleLarge,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = "Google Gemma 4 E2B, полностью офлайн",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                FilledTonalIconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", modifier = Modifier.size(18.dp))
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainerHigh,
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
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
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = colors.pos,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Column {
                                        Text(
                                            text = "${modelState.modelName} готова",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = scheme.onSurface,
                                        )
                                        Text(
                                            text = "На устройстве (${LocalModelManager.formatGb(modelState.installedSizeBytes)}), работает без интернета",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Switch(
                                    checked = modelState.enabled,
                                    onCheckedChange = onToggleEnabled,
                                )
                            }
                            Text(
                                text = "При сканировании модель видит фото чека целиком, исправляет опечатки термопринтера и сверяет итог с QR ФНС.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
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
                                Text(title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                                Text("$pct%", style = MaterialTheme.typography.titleSmall, color = scheme.primary)
                            }
                            LinearWavyProgressIndicator(
                                progress = { modelState.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(12.dp),
                            )
                            Text(
                                text = "${LocalModelManager.formatGb(modelState.downloadedBytes)} из ${LocalModelManager.formatGb(modelState.totalBytes)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }

                        LocalModelStatus.NOT_INSTALLED, LocalModelStatus.ERROR -> {
                            Text(
                                text = "Зачем нужна локальная Gemma 4?",
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = "Быстрый встроенный OCR уже работает сразу, но на мелких или мятых чеках даёт опечатки в названиях. Gemma 4 E2B (2.41 ГБ, Apache 2.0) смотрит на фото прямо на телефоне, без бэкенда и ключей, и раскладывает сложные чеки и скриншоты доставок в чистый список.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                            if (modelState.availableStorageBytes > 0L) {
                                Text(
                                    text = "Свободно на телефоне: ${LocalModelManager.formatGb(modelState.availableStorageBytes)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            if (modelState.downloadedBytes > 0L && modelState.status == LocalModelStatus.NOT_INSTALLED) {
                                Text(
                                    text = "Уже скачано ${LocalModelManager.formatGb(modelState.downloadedBytes)}, загрузка продолжится с этого места.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = scheme.primary,
                                )
                            }
                            if (!modelState.errorMessage.isNullOrBlank()) {
                                Text(
                                    text = modelState.errorMessage,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = scheme.error,
                                )
                            }
                        }
                    }
                }
            }

            when (modelState.status) {
                LocalModelStatus.DOWNLOADING, LocalModelStatus.IMPORTING -> {
                    FilledTonalButton(
                        onClick = onCancelDownload,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Поставить на паузу", style = MaterialTheme.typography.labelLarge)
                    }
                }

                LocalModelStatus.READY -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FilledTonalButton(
                            onClick = onImportFile,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Другой файл", style = MaterialTheme.typography.labelLarge)
                        }
                        FilledTonalButton(
                            onClick = onDeleteModel,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = scheme.errorContainer,
                                contentColor = scheme.onErrorContainer,
                            ),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Удалить", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                LocalModelStatus.NOT_INSTALLED, LocalModelStatus.ERROR -> {
                    Button(
                        onClick = onDownloadDefault,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        val label = if (modelState.downloadedBytes > 0L) {
                            "Продолжить загрузку Gemma 4 E2B"
                        } else {
                            "Скачать Gemma 4 E2B (2.41 ГБ)"
                        }
                        Text(label, style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = onImportFile,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Выбрать готовый файл .litertlm", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
