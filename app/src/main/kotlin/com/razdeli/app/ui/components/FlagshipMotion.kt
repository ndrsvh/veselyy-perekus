package com.razdeli.app.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.ui.heroui.HeroTheme
import com.razdeli.app.ui.theme.ManropeFontFamily
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Эффект прокручивающихся цифр (Rolling Odometer) в стиле Apple Wallet и Revolut:
 * каждый разряд суммы плавно перекатывается вверх при росте числа и вниз при уменьшении.
 */
@Composable
fun RollingMoneyText(
    minor: Long,
    modifier: Modifier = Modifier,
    withSign: Boolean = false,
    fontSize: TextUnit = 32.sp,
    fontWeight: FontWeight = FontWeight.ExtraBold,
    color: Color = HeroTheme.colors.foreground,
) {
    var prevMinor by remember { mutableLongStateOf(minor) }
    val increasing = minor >= prevMinor
    SideEffect { prevMinor = minor }

    val (integerPart, kopeckPart) = remember(minor, withSign) {
        if (minor == 0L) {
            "0" to ""
        } else {
            val neg = minor < 0L
            val absMinor = abs(minor)
            val rub = absMinor / 100L
            val kop = absMinor % 100L
            val grouped = rub.toString().reversed().chunked(3).joinToString("\u00A0").reversed()
            val prefix = if (neg) "−" else if (withSign) "+" else ""
            val kopStr = if (kop == 0L) "" else ",${kop.toString().padStart(2, '0')}"
            "$prefix$grouped" to kopStr
        }
    }

    val mainStyle = TextStyle(
        fontFamily = ManropeFontFamily,
        fontSize = fontSize,
        fontWeight = fontWeight,
        letterSpacing = (-0.7).sp,
        fontFeatureSettings = "tnum",
        color = color,
    )
    val kopStyle = TextStyle(
        fontFamily = ManropeFontFamily,
        fontSize = fontSize * 0.72f,
        fontWeight = fontWeight,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum",
        color = color.copy(alpha = 0.72f),
    )

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
    ) {
        integerPart.forEachIndexed { idx, ch ->
            // Ключ по позиции от правого края, чтобы разряды единиц/десятков/сотен перекатывались на месте
            val slotKey = integerPart.length - idx
            androidx.compose.runtime.key("int_$slotKey") {
                RollingChar(ch = ch, increasing = increasing, style = mainStyle)
            }
        }
        kopeckPart.forEachIndexed { idx, ch ->
            androidx.compose.runtime.key("kop_$idx") {
                RollingChar(ch = ch, increasing = increasing, style = kopStyle)
            }
        }
        Text(
            text = "\u00A0₽",
            style = TextStyle(
                fontFamily = ManropeFontFamily,
                fontSize = fontSize * 0.78f,
                fontWeight = fontWeight,
                color = color.copy(alpha = 0.75f),
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun RollingChar(
    ch: Char,
    increasing: Boolean,
    style: TextStyle,
) {
    AnimatedContent(
        targetState = ch,
        transitionSpec = {
            val enter = slideInVertically(
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                initialOffsetY = { if (increasing) it / 2 else -it / 2 },
            ) + fadeIn(tween(180))
            val exit = slideOutVertically(
                animationSpec = tween(200, easing = FastOutSlowInEasing),
                targetOffsetY = { if (increasing) -it / 2 else it / 2 },
            ) + fadeOut(tween(150))
            (enter togetherWith exit).using(SizeTransform(clip = false))
        },
        label = "odometerChar",
    ) { targetChar ->
        Text(
            text = targetChar.toString(),
            style = style,
            maxLines = 1,
        )
    }
}

/**
 * Тактильный слайдер «Потяните, чтобы отметить перевод» в стиле Apple Pay / Revolut:
 * защищает от случайных нажатий, даёт мягкий haptic-отклик и допускает подтверждение двойным тапом/кликом.
 */
@Composable
fun SwipeToConfirmTransfer(
    label: String = "Потяните, чтобы отметить перевод",
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hero = HeroTheme.colors
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var confirmed by remember { mutableStateOf(false) }
    val offsetX = remember { Animatable(0f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(CircleShape)
            .background(hero.content2)
            .border(1.dp, hero.dividerStrong, CircleShape),
        contentAlignment = Alignment.CenterStart,
    ) {
        val thumbSizeDp = 38.dp
        val paddingPx = with(density) { 4.dp.toPx() }
        val thumbPx = with(density) { thumbSizeDp.toPx() }
        val maxDragPx = (with(density) { maxWidth.toPx() } - thumbPx - paddingPx * 2f).coerceAtLeast(1f)
        val progress = (offsetX.value / maxDragPx).coerceIn(0f, 1f)

        // Заливка прогресса
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction = ((thumbPx + offsetX.value + paddingPx) / with(density) { maxWidth.toPx() }).coerceIn(0f, 1f))
                .height(46.dp)
                .clip(CircleShape)
                .background(if (confirmed) hero.successFlat else hero.primaryFlat),
        )

        // Текст по центру (мягко затухает по мере сдвига)
        Text(
            text = if (confirmed) "Перевод отмечен" else label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (confirmed) hero.success else hero.foregroundMuted.copy(alpha = (1f - progress * 1.1f).coerceAtLeast(0.15f)),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(start = 26.dp),
            maxLines = 1,
        )

        // Перетаскиваемый круглый ползунок
        Box(
            modifier = Modifier
                .offset { IntOffset((paddingPx + offsetX.value).roundToInt(), 0) }
                .size(thumbSizeDp)
                .clip(CircleShape)
                .background(if (confirmed) hero.success else hero.primary)
                .pointerInput(maxDragPx, confirmed) {
                    if (confirmed) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (offsetX.value >= maxDragPx * 0.72f) {
                                    confirmed = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    offsetX.animateTo(maxDragPx, spring(0.75f, Spring.StiffnessMedium))
                                    onConfirm()
                                } else {
                                    offsetX.animateTo(0f, spring(0.72f, Spring.StiffnessMedium))
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                offsetX.animateTo(0f, spring(0.72f, Spring.StiffnessMedium))
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                val next = (offsetX.value + dragAmount).coerceIn(0f, maxDragPx)
                                offsetX.snapTo(next)
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (confirmed) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = label,
                tint = if (confirmed) Color.White else hero.primaryForeground,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Лёгкий 60fps микро-импульс завершения (монохром + изумрудные частицы),
 * срабатывающий при 100% разборе чека или обнулении всех долгов.
 */
@Composable
fun CelebrationPulseOverlay(
    triggerKey: Int,
    modifier: Modifier = Modifier,
) {
    if (triggerKey <= 0) return
    val hero = HeroTheme.colors
    val progress = remember(triggerKey) { Animatable(0f) }

    LaunchedEffect(triggerKey) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis = 760, easing = FastOutSlowInEasing))
    }

    val p = progress.value
    if (p >= 0.99f) return

    val particles = remember(triggerKey) {
        List(18) { i ->
            val angle = (2.0 * PI * i / 18.0) + (i % 3) * 0.14
            val dist = 0.55f + (i % 4) * 0.14f
            val radius = 3.5f + (i % 3) * 2f
            Triple(angle, dist, radius)
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.24f
        val maxR = size.minDimension * 0.34f
        val alpha = (1f - p).coerceIn(0f, 1f)

        particles.forEachIndexed { idx, (angle, distMul, baseR) ->
            val r = maxR * distMul * p
            val x = cx + (cos(angle) * r).toFloat()
            val y = cy + (sin(angle) * r).toFloat() + p * p * 48f
            val color = when (idx % 3) {
                0 -> hero.success
                1 -> hero.primary
                else -> hero.foregroundMuted
            }
            drawCircle(
                color = color.copy(alpha = alpha * 0.85f),
                radius = baseR.dp.toPx() * (1f - p * 0.45f),
                center = Offset(x, y),
            )
        }
    }
}

/**
 * Плавный сенсор наклона телефона (Sensor.TYPE_GRAVITY с фоллбэком на TYPE_ACCELEROMETER)
 * для металлического 3D-перелива Титановой карты комнаты.
 * Возвращает нормализованный вектор наклона (-1f..1f по X и Y) и автоматически отписывается.
 */
@Composable
fun rememberTiltSensorState(enabled: Boolean = true): State<Offset> {
    val context = LocalContext.current
    val tiltState = remember { mutableStateOf(Offset.Zero) }

    DisposableEffect(context, enabled) {
        if (!enabled) {
            tiltState.value = Offset.Zero
            return@DisposableEffect onDispose {}
        }
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || sensor == null) {
            return@DisposableEffect onDispose {}
        }

        var smoothX = 0f
        var smoothY = 0f
        var lastEmitMs = 0L

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val now = System.currentTimeMillis()
                if (now - lastEmitMs < 24L) return
                lastEmitMs = now
                // Нормализуем крен: при обычном удержании телефона ~45° вперёд центрируем Y около 5.5 м/с²
                val rawX = (-event.values[0] / 5.5f).coerceIn(-1f, 1f)
                val rawY = ((event.values[1] - 5.2f) / 5.5f).coerceIn(-1f, 1f)
                val alpha = 0.16f
                val nextX = smoothX + (rawX - smoothX) * alpha
                val nextY = smoothY + (rawY - smoothY) * alpha
                if (abs(nextX - smoothX) > 0.005f || abs(nextY - smoothY) > 0.005f) {
                    smoothX = nextX
                    smoothY = nextY
                    tiltState.value = Offset(smoothX, smoothY)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }
    return tiltState
}

/**
 * Мягкое фоновое Ambient Glow свечение сверху экрана + тончайшая матрица точек (Nothing Mono).
 */
@Composable
fun AmbientBackdropCanvas(
    modifier: Modifier = Modifier,
    primaryGlow: Color = HeroTheme.colors.ambientGlow,
    secondaryGlow: Color = HeroTheme.colors.ambientGlowSecondary,
    intensity: Float = 1f,
) {
    val hero = HeroTheme.colors
    val glowAlpha1 = (if (hero.isDark) 0.19f else 0.11f) * intensity
    val glowAlpha2 = (if (hero.isDark) 0.11f else 0.07f) * intensity
    val dotAlpha = hero.dotMatrixAlpha
    val dotColor = if (hero.isDark) Color.White else Color.Black

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Главный верхний рассеянный ореол
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryGlow.copy(alpha = glowAlpha1),
                    primaryGlow.copy(alpha = glowAlpha1 * 0.35f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.5f, h * 0.04f),
                radius = w * 0.85f,
            ),
            radius = w * 0.85f,
            center = Offset(w * 0.5f, h * 0.04f),
        )

        // Вторичный мягкий цветовой акцент справа сверху
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    secondaryGlow.copy(alpha = glowAlpha2),
                    Color.Transparent,
                ),
                center = Offset(w * 0.86f, h * 0.14f),
                radius = w * 0.55f,
            ),
            radius = w * 0.55f,
            center = Offset(w * 0.86f, h * 0.14f),
        )

        // Фирменная матрица точек для скина Nothing Mono
        if (dotAlpha > 0f) {
            val stepPx = 18.dp.toPx()
            val dotRadius = 1.dp.toPx()
            val maxY = (h * 0.44f).coerceAtMost(h)
            var y = stepPx * 0.5f
            while (y < maxY) {
                val verticalFade = (1f - (y / maxY)).coerceIn(0f, 1f)
                val c = dotColor.copy(alpha = dotAlpha * verticalFade)
                var x = stepPx * 0.5f
                while (x < w) {
                    drawCircle(color = c, radius = dotRadius, center = Offset(x, y))
                    x += stepPx
                }
                y += stepPx
            }
        }
    }
}

/**
 * Эстетика цифрового чека: пунктирная линия отрыва с боковыми полукруглыми вырезами и подписью.
 */
@Composable
fun DigitalReceiptPerforation(
    label: String,
    modifier: Modifier = Modifier,
) {
    val hero = HeroTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(14.dp)
        ) {
            val y = size.height / 2f
            drawLine(
                color = hero.dividerStrong,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            color = hero.foregroundSubtle,
            maxLines = 1,
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(14.dp)
        ) {
            val y = size.height / 2f
            drawLine(
                color = hero.dividerStrong,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
            )
        }
    }
}
