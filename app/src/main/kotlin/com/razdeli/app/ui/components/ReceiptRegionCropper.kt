package com.razdeli.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.razdeli.app.ocr.NormalizedCropRect
import kotlin.math.hypot
import kotlin.math.min

private enum class CropDragHandle {
    NONE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, MOVE
}

/**
 * Полноэкранная ручная разметка области чека в стиле Google Lens:
 * пользователь тянет скруглённые углы рамки поверх фото, выделяя блок позиций
 * (а QR ФНС на полном фото всё равно считывается автоматически).
 */
@Composable
fun ReceiptRegionCropDialog(
    bitmap: Bitmap,
    initialRect: NormalizedCropRect,
    onDismiss: () -> Unit,
    onConfirmCrop: (NormalizedCropRect) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    var rect by remember(initialRect) { mutableStateOf(initialRect) }
    var activeHandle by remember { mutableStateOf(CropDragHandle.NONE) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Верхняя панель
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalIconButton(
                        onClick = onDismiss,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color(0xFF27272A),
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                    }
                    Column {
                        Text(
                            text = "Область позиций",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                        )
                        Text(
                            text = "QR ФНС считается со всего фото",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.65f),
                        )
                    }
                }
                TextButton(
                    onClick = { rect = NormalizedCropRect(0f, 0f, 1f, 1f) },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CropFree,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Весь чек", color = Color.White)
                }
            }

            // Интерактивный холст с фото и рамкой Google Lens
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                val density = LocalDensity.current
                val boxW = with(density) { maxWidth.toPx() }
                val boxH = with(density) { maxHeight.toPx() }
                val bmpW = bitmap.width.toFloat().coerceAtLeast(1f)
                val bmpH = bitmap.height.toFloat().coerceAtLeast(1f)
                val fitScale = min(boxW / bmpW, boxH / bmpH)
                val imgW = bmpW * fitScale
                val imgH = bmpH * fitScale
                val imgLeft = (boxW - imgW) / 2f
                val imgTop = (boxH - imgH) / 2f
                val touchRadiusPx = with(density) { 44.dp.toPx() }

                Image(
                    bitmap = imageBitmap,
                    contentDescription = "Фото чека",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(imgW, imgH, imgLeft, imgTop) {
                            detectDragGestures(
                                onDragStart = { pos ->
                                    val l = imgLeft + rect.left * imgW
                                    val t = imgTop + rect.top * imgH
                                    val r = imgLeft + rect.right * imgW
                                    val b = imgTop + rect.bottom * imgH

                                    val dTL = hypot(pos.x - l, pos.y - t)
                                    val dTR = hypot(pos.x - r, pos.y - t)
                                    val dBL = hypot(pos.x - l, pos.y - b)
                                    val dBR = hypot(pos.x - r, pos.y - b)
                                    val minCorner = minOf(dTL, dTR, dBL, dBR)

                                    activeHandle = when {
                                        minCorner <= touchRadiusPx && minCorner == dTL -> CropDragHandle.TOP_LEFT
                                        minCorner <= touchRadiusPx && minCorner == dTR -> CropDragHandle.TOP_RIGHT
                                        minCorner <= touchRadiusPx && minCorner == dBL -> CropDragHandle.BOTTOM_LEFT
                                        minCorner <= touchRadiusPx && minCorner == dBR -> CropDragHandle.BOTTOM_RIGHT
                                        pos.x in l..r && pos.y in t..b -> CropDragHandle.MOVE
                                        else -> CropDragHandle.NONE
                                    }
                                },
                                onDragEnd = { activeHandle = CropDragHandle.NONE },
                                onDragCancel = { activeHandle = CropDragHandle.NONE },
                                onDrag = { change, dragAmount ->
                                    if (activeHandle == CropDragHandle.NONE) return@detectDragGestures
                                    change.consume()
                                    val dx = dragAmount.x / imgW
                                    val dy = dragAmount.y / imgH
                                    val minSpan = 0.10f

                                    rect = when (activeHandle) {
                                        CropDragHandle.TOP_LEFT -> rect.copy(
                                            left = (rect.left + dx).coerceIn(0f, rect.right - minSpan),
                                            top = (rect.top + dy).coerceIn(0f, rect.bottom - minSpan),
                                        )
                                        CropDragHandle.TOP_RIGHT -> rect.copy(
                                            right = (rect.right + dx).coerceIn(rect.left + minSpan, 1f),
                                            top = (rect.top + dy).coerceIn(0f, rect.bottom - minSpan),
                                        )
                                        CropDragHandle.BOTTOM_LEFT -> rect.copy(
                                            left = (rect.left + dx).coerceIn(0f, rect.right - minSpan),
                                            bottom = (rect.bottom + dy).coerceIn(rect.top + minSpan, 1f),
                                        )
                                        CropDragHandle.BOTTOM_RIGHT -> rect.copy(
                                            right = (rect.right + dx).coerceIn(rect.left + minSpan, 1f),
                                            bottom = (rect.bottom + dy).coerceIn(rect.top + minSpan, 1f),
                                        )
                                        CropDragHandle.MOVE -> {
                                            val w = rect.right - rect.left
                                            val h = rect.bottom - rect.top
                                            val nl = (rect.left + dx).coerceIn(0f, 1f - w)
                                            val nt = (rect.top + dy).coerceIn(0f, 1f - h)
                                            NormalizedCropRect(nl, nt, nl + w, nt + h)
                                        }
                                        CropDragHandle.NONE -> rect
                                    }
                                },
                            )
                        }
                ) {
                    val l = imgLeft + rect.left * imgW
                    val t = imgTop + rect.top * imgH
                    val r = imgLeft + rect.right * imgW
                    val b = imgTop + rect.bottom * imgH
                    val scrim = Color.Black.copy(alpha = 0.62f)

                    // Затемняем 4 полосы вокруг выделенной области
                    drawRect(scrim, topLeft = Offset(imgLeft, imgTop), size = Size(imgW, (t - imgTop).coerceAtLeast(0f)))
                    drawRect(scrim, topLeft = Offset(imgLeft, b), size = Size(imgW, (imgTop + imgH - b).coerceAtLeast(0f)))
                    drawRect(scrim, topLeft = Offset(imgLeft, t), size = Size((l - imgLeft).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)))
                    drawRect(scrim, topLeft = Offset(r, t), size = Size((imgLeft + imgW - r).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)))

                    // Тонкая рамка области
                    drawRect(
                        color = Color.White.copy(alpha = 0.72f),
                        topLeft = Offset(l, t),
                        size = Size((r - l).coerceAtLeast(1f), (b - t).coerceAtLeast(1f)),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )

                    // Сетка третей во время перетаскивания
                    if (activeHandle != CropDragHandle.NONE) {
                        val gridColor = Color.White.copy(alpha = 0.32f)
                        val strokeW = 1.dp.toPx()
                        val w = r - l
                        val h = b - t
                        drawLine(gridColor, Offset(l + w / 3f, t), Offset(l + w / 3f, b), strokeWidth = strokeW)
                        drawLine(gridColor, Offset(l + 2f * w / 3f, t), Offset(l + 2f * w / 3f, b), strokeWidth = strokeW)
                        drawLine(gridColor, Offset(l, t + h / 3f), Offset(r, t + h / 3f), strokeWidth = strokeW)
                        drawLine(gridColor, Offset(l, t + 2f * h / 3f), Offset(r, t + 2f * h / 3f), strokeWidth = strokeW)
                    }

                    // 4 фирменных скруглённых уголка в стиле Google Lens
                    val arm = min(28.dp.toPx(), min(r - l, b - t) * 0.35f)
                    val cornerRadius = 10.dp.toPx()
                    val bracketStroke = Stroke(
                        width = 4.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    )
                    val accent = Color.White

                    // Top-Left
                    drawPath(
                        Path().apply {
                            moveTo(l, t + arm)
                            lineTo(l, t + cornerRadius)
                            quadraticTo(l, t, l + cornerRadius, t)
                            lineTo(l + arm, t)
                        },
                        color = accent,
                        style = bracketStroke,
                    )
                    // Top-Right
                    drawPath(
                        Path().apply {
                            moveTo(r - arm, t)
                            lineTo(r - cornerRadius, t)
                            quadraticTo(r, t, r, t + cornerRadius)
                            lineTo(r, t + arm)
                        },
                        color = accent,
                        style = bracketStroke,
                    )
                    // Bottom-Left
                    drawPath(
                        Path().apply {
                            moveTo(l, b - arm)
                            lineTo(l, b - cornerRadius)
                            quadraticTo(l, b, l + cornerRadius, b)
                            lineTo(l + arm, b)
                        },
                        color = accent,
                        style = bracketStroke,
                    )
                    // Bottom-Right
                    drawPath(
                        Path().apply {
                            moveTo(r - arm, b)
                            lineTo(r - cornerRadius, b)
                            quadraticTo(r, b, r, b - cornerRadius)
                            lineTo(r, b - arm)
                        },
                        color = accent,
                        style = bracketStroke,
                    )
                }
            }

            // Нижняя панель с кнопкой подтверждения
            Surface(
                color = Color(0xFF111113),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalButton(
                            onClick = onDismiss,
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color(0xFF27272A),
                                contentColor = Color.White,
                            ),
                            modifier = Modifier.height(50.dp),
                        ) {
                            Text("Отмена")
                        }
                        Button(
                            onClick = { onConfirmCrop(rect) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color(0xFF09090B),
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Распознать область", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Полноэкранный просмотрщик сохранённого фото чека с зумом двумя пальцами (pinch-to-zoom).
 */
@Composable
fun ReceiptPhotoViewerDialog(
    bitmap: Bitmap,
    title: String,
    onDismiss: () -> Unit,
) {
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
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
        ) {
            Image(
                bitmap = imageBitmap,
                contentDescription = title,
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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(
                        text = title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
                FilledTonalIconButton(
                    onClick = onDismiss,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color(0xFF27272A),
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                }
            }
        }
    }
}
