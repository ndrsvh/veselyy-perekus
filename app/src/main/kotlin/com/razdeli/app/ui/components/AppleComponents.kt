package com.razdeli.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.razdeli.app.data.AvatarSpec
import com.razdeli.app.data.LocalAvatarPhotoStore
import com.razdeli.app.ui.theme.LocalRazdeliColors
import com.razdeli.app.ui.theme.ManropeFontFamily
import kotlin.math.abs

/**
 * Тактильный клик в стиле Google Material 3 Expressive:
 * нативный Android Material Ripple + лёгкий пружинный отклик.
 */
fun Modifier.appleClickable(
    pressedScale: Float = 0.98f,
    haptic: Boolean = false,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hapticFeedback = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.75f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "m3PressScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            onClick = {
                if (haptic) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        )
}

/**
 * Material 3 Expressive (Android 16) Segmented List Shape:
 * верхний элемент — 24dp сверху / 6dp снизу, средний — 6dp, нижний — 6dp сверху / 24dp снизу.
 */
fun expressiveListItemShape(index: Int, totalCount: Int): RoundedCornerShape {
    val large = 24.dp
    val small = 6.dp
    return when {
        totalCount <= 1 -> RoundedCornerShape(large)
        index == 0 -> RoundedCornerShape(topStart = large, topEnd = large, bottomStart = small, bottomEnd = small)
        index == totalCount - 1 -> RoundedCornerShape(topStart = small, topEnd = small, bottomStart = large, bottomEnd = large)
        else -> RoundedCornerShape(small)
    }
}

/**
 * В Material 3 Expressive разделение строится тональными поверхностями (surfaceContainer*),
 * обводка рисуется только для явно выделенного акцента.
 */
@Composable
fun Modifier.glassBorder(
    shape: Shape,
    width: Dp = 1.dp,
    accentGlow: Color? = null,
): Modifier {
    return if (accentGlow != null) {
        this.border(width, accentGlow.copy(alpha = 0.55f), shape)
    } else {
        this
    }
}

fun parseHexColor(hex: String, fallback: Color = Color(0xFF0B57D0)): Color {
    val clean = AvatarSpec.parse(hex).colorHex.removePrefix("#")
    return runCatching {
        when (clean.length) {
            6 -> Color(0xFF000000 or clean.toLong(16))
            8 -> Color(clean.toLong(16))
            else -> fallback
        }
    }.getOrDefault(fallback)
}

fun memberInitials(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return "?"
    val spaceIdx = trimmed.indexOf(' ')
    return if (spaceIdx > 0 && spaceIdx + 1 < trimmed.length) {
        "${trimmed[0]}${trimmed[spaceIdx + 1]}".uppercase()
    } else {
        trimmed.take(2).uppercase()
    }
}

/**
 * Фирменный аватар в стиле HeroUI (`<Avatar isBordered />`):
 * идеальный круг с мягким объёмным градиентом и опциональным кольцом-обводкой с зазором.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MemberAvatar(
    name: String,
    colorHex: String,
    size: Dp = 40.dp,
    memberId: String? = null,
    bordered: Boolean = false,
    ringColor: Color = Color.Transparent,
    ringGapColor: Color = Color.Transparent,
    previewOnClick: Boolean = false,
    onPreviewEditClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val hero = com.razdeli.app.ui.heroui.HeroTheme.colors
    val haptic = LocalHapticFeedback.current
    val spec = remember(colorHex) { AvatarSpec.parse(colorHex) }
    var showPreview by remember { mutableStateOf(false) }
    val baseColor = remember(spec.colorHex, hero.isMonochrome, hero.isDark) {
        if (hero.isMonochrome) {
            if (hero.isDark) Color(0xFF27272A) else Color(0xFFE4E4E7)
        } else {
            parseHexColor(spec.colorHex)
        }
    }
    val initialFg = if (hero.isMonochrome && !hero.isDark) Color(0xFF09090B) else Color.White
    val gradientBrush = remember(baseColor) {
        androidx.compose.ui.graphics.Brush.linearGradient(
            colors = listOf(
                Color(
                    red = (baseColor.red * 1.12f).coerceAtMost(1f),
                    green = (baseColor.green * 1.12f).coerceAtMost(1f),
                    blue = (baseColor.blue * 1.12f).coerceAtMost(1f),
                    alpha = 1f,
                ),
                Color(
                    red = baseColor.red * 0.88f,
                    green = baseColor.green * 0.88f,
                    blue = baseColor.blue * 0.88f,
                    alpha = 1f,
                ),
            )
        )
    }
    val initials = remember(name) { memberInitials(name) }

    val photoStore = LocalAvatarPhotoStore.current
    val rev = photoStore?.revision?.collectAsState()?.value ?: 0
    val photoBitmap = remember(memberId, spec.photoBase64, rev, photoStore) {
        if (photoStore != null) photoStore.resolveBitmap(memberId, spec.photoBase64) else null
    }

    val clickableModifier = if (previewOnClick) {
        Modifier.combinedClickable(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                showPreview = true
            },
            onLongClick = onLongClick?.let { cb ->
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    cb()
                }
            },
        )
    } else {
        Modifier
    }

    val outerModifier = if (bordered) {
        modifier
            .size(size)
            .clip(CircleShape)
            .then(clickableModifier)
            .border(2.dp, if (ringColor != Color.Transparent) ringColor else baseColor, CircleShape)
            .padding(2.5.dp)
            .then(if (ringGapColor != Color.Transparent) Modifier.background(ringGapColor, CircleShape) else Modifier)
            .padding(1.5.dp)
            .clip(CircleShape)
            .background(gradientBrush)
    } else {
        modifier
            .size(size)
            .clip(CircleShape)
            .then(clickableModifier)
            .background(gradientBrush)
    }

    Box(
        modifier = outerModifier,
        contentAlignment = Alignment.Center,
    ) {
        if (photoBitmap != null) {
            Image(
                bitmap = photoBitmap.asImageBitmap(),
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (!spec.emoji.isNullOrBlank()) {
            Text(
                text = spec.emoji,
                fontSize = (size.value * 0.44f).sp,
                maxLines = 1,
            )
        } else {
            Text(
                text = initials,
                color = initialFg,
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.34f).sp,
                letterSpacing = 0.2.sp,
                maxLines = 1,
            )
        }
    }

    if (showPreview) {
        AvatarPreviewDialog(
            name = name,
            spec = spec,
            photoBitmap = photoBitmap,
            baseColor = baseColor,
            initialFg = initialFg,
            initials = initials,
            onDismiss = { showPreview = false },
            onEditClick = onPreviewEditClick?.let { cb ->
                {
                    showPreview = false
                    cb()
                }
            },
        )
    }
}

/**
 * Полноэкранный просмотрщик аватарки участника с зумом щипком и двойным тапом.
 */
@Composable
fun AvatarPreviewDialog(
    name: String,
    spec: AvatarSpec,
    photoBitmap: android.graphics.Bitmap?,
    baseColor: Color,
    initialFg: Color,
    initials: String,
    onDismiss: () -> Unit,
    onEditClick: (() -> Unit)? = null,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val sbpBadge = remember(spec) { spec.formatSbpBadge() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onDismiss() },
                        onDoubleTap = {
                            if (scale > 1.1f) {
                                scale = 1f
                                offsetX = 0f
                                offsetY = 0f
                            } else {
                                scale = 2.2f
                            }
                        },
                    )
                },
        ) {
            // Верхняя панель с кнопкой закрытия
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                    onClick = onDismiss,
                    modifier = Modifier.size(42.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Закрыть",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Крупная аватарка по центру с pinch-to-zoom и панорамированием
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                val frameShape = if (photoBitmap != null) RoundedCornerShape(36.dp) else CircleShape
                Box(
                    modifier = Modifier
                        .size(292.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX
                            translationY = offsetY
                        }
                        .clip(frameShape)
                        .background(baseColor)
                        .border(1.5.dp, Color.White.copy(alpha = 0.22f), frameShape)
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 3.5f)
                                scale = nextScale
                                if (nextScale > 1.02f) {
                                    val maxOffset = 220f * (nextScale - 1f)
                                    offsetX = (offsetX + pan.x).coerceIn(-maxOffset, maxOffset)
                                    offsetY = (offsetY + pan.y).coerceIn(-maxOffset, maxOffset)
                                } else {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { /* не закрывать по тапу на саму аватарку */ },
                                onDoubleTap = {
                                    if (scale > 1.1f) {
                                        scale = 1f
                                        offsetX = 0f
                                        offsetY = 0f
                                    } else {
                                        scale = 2.2f
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (photoBitmap != null) {
                        Image(
                            bitmap = photoBitmap.asImageBitmap(),
                            contentDescription = name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (!spec.emoji.isNullOrBlank()) {
                        Text(
                            text = spec.emoji,
                            fontSize = 132.sp,
                            maxLines = 1,
                        )
                    } else {
                        Text(
                            text = initials,
                            color = initialFg,
                            fontWeight = FontWeight.Bold,
                            fontSize = 96.sp,
                            maxLines = 1,
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    if (sbpBadge != null) {
                        Text(
                            text = "СБП: $sbpBadge",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF4ADE80),
                            textAlign = TextAlign.Center,
                        )
                    }
                    if (photoBitmap != null) {
                        Text(
                            text = "Двойной тап или щипок для приближения",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.55f),
                        )
                    }
                }
            }

            if (onEditClick != null) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    onClick = onEditClick,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 28.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Изменить профиль",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

private fun formatRublesIntegerFast(rubles: Long): String {
    val s = rubles.toString()
    val len = s.length
    if (len <= 3) return s
    val sb = StringBuilder(len + len / 3)
    var first = len % 3
    if (first == 0) first = 3
    sb.append(s, 0, first)
    var i = first
    while (i < len) {
        sb.append('\u00A0')
        sb.append(s, i, i + 3)
        i += 3
    }
    return sb.toString()
}

/**
 * Рендерит сумму в копейках с табличными цифрами (tnum) и приглушёнными копейками.
 */
@Composable
fun FormattedMoneyText(
    minor: Long,
    modifier: Modifier = Modifier,
    withSign: Boolean = false,
    fontSize: TextUnit = 15.sp,
    fontWeight: FontWeight = FontWeight.SemiBold,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    val annotated = remember(minor, withSign, fontSize, color) {
        buildAnnotatedString {
            if (minor == 0L) {
                append("0")
                withStyle(SpanStyle(fontSize = fontSize * 0.78f, color = color.copy(alpha = 0.75f))) {
                    append("\u00A0₽")
                }
            } else {
                val neg = minor < 0L
                val absMinor = abs(minor)
                val rubles = absMinor / 100L
                val kopecks = absMinor % 100L
                val rubStr = formatRublesIntegerFast(rubles)
                if (neg) append('−') else if (withSign) append('+')
                append(rubStr)
                if (kopecks != 0L) {
                    withStyle(SpanStyle(fontSize = fontSize * 0.72f, color = color.copy(alpha = 0.70f))) {
                        append(',')
                        if (kopecks < 10L) append('0')
                        append(kopecks.toString())
                    }
                }
                withStyle(SpanStyle(fontSize = fontSize * 0.78f, color = color.copy(alpha = 0.75f))) {
                    append("\u00A0₽")
                }
            }
        }
    }

    Text(
        text = annotated,
        modifier = modifier,
        color = color,
        style = TextStyle(
            fontFamily = ManropeFontFamily,
            fontSize = fontSize,
            fontWeight = fontWeight,
            letterSpacing = (-0.4).sp,
            fontFeatureSettings = "tnum",
        ),
        maxLines = 1,
    )
}

/**
 * Нативный Material 3 SingleChoiceSegmentedButtonRow (вместо iOS segmented pill).
 */
@Composable
fun AppleSegmentedControl(
    leftLabel: String,
    rightLabel: String,
    selectedRight: Boolean,
    onSelectRight: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    SingleChoiceSegmentedButtonRow(
        modifier = modifier.fillMaxWidth(),
    ) {
        SegmentedButton(
            selected = !selectedRight,
            onClick = {
                if (selectedRight) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectRight(false)
                }
            },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            label = {
                Text(
                    text = leftLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.SemiBold,
                )
            },
        )
        SegmentedButton(
            selected = selectedRight,
            onClick = {
                if (!selectedRight) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectRight(true)
                }
            },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            label = {
                Text(
                    text = rightLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.SemiBold,
                )
            },
        )
    }
}

@Composable
fun StatusRingIcon(
    doneCount: Int,
    totalCount: Int,
    modifier: Modifier = Modifier,
) {
    val hero = com.razdeli.app.ui.heroui.HeroTheme.colors
    val isComplete = totalCount > 0 && doneCount >= totalCount

    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (isComplete) hero.successFlat else hero.content2)
            .border(
                width = 1.dp,
                color = if (isComplete) hero.success.copy(alpha = 0.35f) else hero.divider,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (isComplete) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = hero.success,
                modifier = Modifier.size(19.dp),
            )
        } else {
            val ratio = if (totalCount > 0) (doneCount.toFloat() / totalCount).coerceIn(0.14f, 1f) else 0.14f
            CircularProgressIndicator(
                progress = { ratio },
                color = hero.warning,
                trackColor = hero.warning.copy(alpha = 0.20f),
                strokeWidth = 2.5.dp,
                strokeCap = StrokeCap.Round,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun NearbyOrbAnimation(
    active: Boolean,
    connectedSuccess: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val hero = com.razdeli.app.ui.heroui.HeroTheme.colors
    val orbColor = if (connectedSuccess) hero.success else hero.primary
    val orbContainer = if (connectedSuccess) hero.successFlat else hero.content2
    val orbOnContainer = if (connectedSuccess) hero.success else hero.foreground

    val infinite = rememberInfiniteTransition(label = "nearbyOrb")
    val p1 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "wave1",
    )
    val p2 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, delayMillis = 800, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "wave2",
    )
    val p3 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, delayMillis = 1600, easing = LinearEasing), RepeatMode.Restart),
        label = "wave3",
    )

    Box(modifier = modifier.size(112.dp), contentAlignment = Alignment.Center) {
        if (active) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val minR = size.minDimension * 0.28f
                val maxR = size.minDimension * 0.5f
                listOf(p1, p2, p3).forEach { p ->
                    val radius = minR + (maxR - minR) * p
                    drawCircle(
                        color = orbColor.copy(alpha = (1f - p) * 0.48f),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(orbContainer)
                .border(1.5.dp, orbColor.copy(alpha = 0.4f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (connectedSuccess) Icons.Rounded.Check else Icons.Rounded.WifiTethering,
                contentDescription = null,
                tint = orbOnContainer,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

/**
 * Официальный Material 3 Expressive (1.5.0) LinearWavyProgressIndicator:
 * мягко колышется синусоидой, пока чек разбирается, и выпрямляется при 100%.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveWavyProgress(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRazdeliColors.current
    val scheme = MaterialTheme.colorScheme
    val clamped = progress.coerceIn(0f, 1f)
    val isComplete = clamped >= 0.999f
    val animatedProgress by animateFloatAsState(
        targetValue = clamped,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow),
        label = "m3WavyProgress",
    )

    LinearWavyProgressIndicator(
        progress = { animatedProgress },
        color = if (isComplete) colors.pos else scheme.primary,
        trackColor = scheme.surfaceContainerHighest,
        amplitude = { if (isComplete) 0f else 1f },
        modifier = modifier
            .fillMaxWidth()
            .height(12.dp),
    )
}

/**
 * Нативный Google Material 3 Toast / Snackbar на inverseSurface (вместо iOS Dynamic Island).
 */
@Composable
fun DynamicIslandToast(
    message: String?,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalRazdeliColors.current
    AnimatedVisibility(
        visible = message != null,
        enter = slideInVertically(
            initialOffsetY = { -it },
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        ) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier,
    ) {
        Surface(
            color = scheme.inverseSurface,
            contentColor = scheme.inverseOnSurface,
            shape = CircleShape,
            shadowElevation = 6.dp,
            tonalElevation = 4.dp,
        ) {
            Row(
                modifier = Modifier.padding(
                    start = 16.dp,
                    end = if (actionLabel != null && onAction != null) 8.dp else 16.dp,
                    top = 10.dp,
                    bottom = 10.dp,
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = if (colors.isDark) scheme.inversePrimary else colors.pos,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = message.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (actionLabel != null && onAction != null) {
                    Surface(
                        shape = CircleShape,
                        color = scheme.inverseOnSurface.copy(alpha = 0.16f),
                        onClick = onAction,
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.inverseOnSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}
