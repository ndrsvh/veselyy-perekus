package com.razdeli.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.ui.theme.LocalRazdeliColors
import kotlin.math.abs

/**
 * Пружинный тактильный клик в стиле Apple: мягкое сжатие при нажатии + лёгкий haptic.
 */
fun Modifier.appleClickable(
    pressedScale: Float = 0.965f,
    haptic: Boolean = false,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hapticFeedback = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "applePressScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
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
 * Тональная обводка Material 3: в Expressive разделение строится поверхностями,
 * тонкий контур рисуется только для активного акцента.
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

fun parseHexColor(hex: String, fallback: Color = Color(0xFF5E6AD2)): Color {
    val clean = hex.removePrefix("#")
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

@Composable
fun MemberAvatar(
    name: String,
    colorHex: String,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier,
) {
    val bg = remember(colorHex) { parseHexColor(colorHex) }
    val corner = (size.value * 0.34f).dp
    val fontSize = (size.value * 0.35f).sp
    val initials = remember(name) { memberInitials(name) }
    val shape = remember(corner) { RoundedCornerShape(corner) }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(bg.copy(alpha = 0.96f), bg.copy(alpha = 0.80f))
                )
            )
            .border(0.6.dp, Color.White.copy(alpha = 0.28f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            fontSize = fontSize,
            maxLines = 1,
        )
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
 * Рендерит сумму в копейках в эстетике Apple Wallet:
 * табличные цифры (tnum) + приглушённые уменьшенные копейки и знак рубля.
 */
@Composable
fun FormattedMoneyText(
    minor: Long,
    modifier: Modifier = Modifier,
    withSign: Boolean = false,
    fontSize: TextUnit = 15.sp,
    fontWeight: FontWeight = FontWeight.SemiBold,
    color: Color = LocalRazdeliColors.current.text,
) {
    val annotated = remember(minor, withSign, fontSize, color) {
        buildAnnotatedString {
            if (minor == 0L) {
                append("0")
                withStyle(SpanStyle(fontSize = fontSize * 0.78f, color = color.copy(alpha = 0.72f))) {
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
                    withStyle(SpanStyle(fontSize = fontSize * 0.72f, color = color.copy(alpha = 0.65f))) {
                        append(',')
                        if (kopecks < 10L) append('0')
                        append(kopecks.toString())
                    }
                }
                withStyle(SpanStyle(fontSize = fontSize * 0.78f, color = color.copy(alpha = 0.72f))) {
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
            fontSize = fontSize,
            fontWeight = fontWeight,
            letterSpacing = (-0.4).sp,
            fontFeatureSettings = "tnum",
        ),
        maxLines = 1,
    )
}

@Composable
fun AppleSegmentedControl(
    leftLabel: String,
    rightLabel: String,
    selectedRight: Boolean,
    onSelectRight: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRazdeliColors.current
    val haptic = LocalHapticFeedback.current
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface2)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
            .padding(3.dp),
    ) {
        val halfWidth = maxWidth / 2
        val thumbOffset by animateDpAsState(
            targetValue = if (selectedRight) halfWidth else 0.dp,
            animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
            label = "segThumb",
        )

        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(halfWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(9.dp))
                .background(colors.surface1)
                .glassBorder(RoundedCornerShape(9.dp), width = 0.5.dp),
        )

        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            if (selectedRight) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectRight(false)
                            }
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = leftLabel,
                    color = if (!selectedRight) colors.text else colors.text2,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            if (!selectedRight) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectRight(true)
                            }
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = rightLabel,
                    color = if (selectedRight) colors.text else colors.text2,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun StatusRingIcon(
    doneCount: Int,
    totalCount: Int,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRazdeliColors.current
    val isComplete = totalCount > 0 && doneCount >= totalCount

    Box(
        modifier = modifier
            .size(34.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(colors.surface2),
        contentAlignment = Alignment.Center,
    ) {
        if (isComplete) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(colors.posSoft)
                    .border(1.3.dp, colors.pos, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = colors.pos,
                    modifier = Modifier.size(13.dp),
                )
            }
        } else {
            val ratio = if (totalCount > 0) (doneCount.toFloat() / totalCount).coerceIn(0.15f, 1f) else 0.15f
            Canvas(modifier = Modifier.size(18.dp)) {
                val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                val inset = 1.dp.toPx()
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                drawArc(
                    color = colors.warn.copy(alpha = 0.24f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = stroke,
                )
                drawArc(
                    color = colors.warn,
                    startAngle = -90f,
                    sweepAngle = 360f * ratio,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = stroke,
                )
            }
        }
    }
}

@Composable
fun NearbyOrbAnimation(
    active: Boolean,
    connectedSuccess: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRazdeliColors.current
    val orbColor = if (connectedSuccess) colors.pos else colors.accent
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

    Box(modifier = modifier.size(104.dp), contentAlignment = Alignment.Center) {
        if (active) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val minR = size.minDimension * 0.27f
                val maxR = size.minDimension * 0.5f
                listOf(p1, p2, p3).forEach { p ->
                    val radius = minR + (maxR - minR) * p
                    drawCircle(
                        color = orbColor.copy(alpha = (1f - p) * 0.65f),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 1.6.dp.toPx()),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(orbColor.copy(alpha = 0.85f), orbColor)
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.38f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (connectedSuccess) Icons.Rounded.Check else Icons.Rounded.WifiTethering,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

/**
 * Material 3 Expressive Wavy Progress Indicator:
 * мягко колышется синусоидой, пока чек в процессе разметки,
 * и плавно выпрямляется в ровную зелёную линию при 100%.
 */
@Composable
fun ExpressiveWavyProgress(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRazdeliColors.current
    val clamped = progress.coerceIn(0f, 1f)
    val isComplete = clamped >= 0.999f

    val animatedProgress by animateFloatAsState(
        targetValue = clamped,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "wavyProgress",
    )
    val amplitude by animateFloatAsState(
        targetValue = if (isComplete) 0f else 3.2f,
        animationSpec = spring(dampingRatio = 0.8f),
        label = "wavyAmp",
    )

    val infinite = rememberInfiniteTransition(label = "wavyPhase")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1700, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
    ) {
        val cy = size.height / 2f
        val strokePx = 4.5.dp.toPx()
        val endX = size.width * animatedProgress

        // Неактивный трек
        drawLine(
            color = colors.surface3,
            start = Offset(endX.coerceAtLeast(strokePx), cy),
            end = Offset(size.width - strokePx / 2f, cy),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
        )

        // Активная волнистая часть
        if (endX > strokePx) {
            val ampPx = amplitude.dp.toPx()
            val path = Path()
            val waveLen = 22.dp.toPx()
            val steps = (endX / 3f).toInt().coerceAtLeast(8)
            for (i in 0..steps) {
                val x = (endX * i) / steps
                val y = cy + ampPx * sin((x / waveLen) * (2f * PI).toFloat() - phase)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(
                    if (isComplete) listOf(colors.pos, colors.pos) else listOf(colors.accent, colors.pos)
                ),
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
fun DynamicIslandToast(
    message: String?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRazdeliColors.current
    AnimatedVisibility(
        visible = message != null,
        enter = slideInVertically(
            initialOffsetY = { -it },
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        ) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xFF141418))
                .border(0.6.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = colors.pos,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = message.orEmpty(),
                color = Color(0xFFF5F5F7),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
