package com.razdeli.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.ui.components.CelebrationPulseOverlay
import com.razdeli.app.ui.components.MemberAvatar
import com.razdeli.app.ui.heroui.HeroButton
import com.razdeli.app.ui.heroui.HeroButtonVariant
import com.razdeli.app.ui.heroui.HeroCard
import com.razdeli.app.ui.heroui.HeroColor
import com.razdeli.app.ui.heroui.HeroIconButton
import com.razdeli.app.ui.heroui.HeroTheme
import com.razdeli.domain.crdt.MemberState
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Физическая монохромная рулетка «Кто платит?» в стиле Nothing OS × Apple Watch:
 * - Тактильный щелчок хаптиком на каждом пересечении границы сектора во время замедления.
 * - Настоящие аватарки участников по кругу и выбор, кто участвует в розыгрыше.
 * - Мгновенное создание чека с подставленным победителем.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayerRouletteSheet(
    allMembers: List<MemberState>,
    initialSelectedIds: Set<String>,
    onDismiss: () -> Unit,
    onCreateReceiptForWinner: (winnerMemberId: String) -> Unit,
) {
    val hero = HeroTheme.colors
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var selectedIds by remember(allMembers, initialSelectedIds) {
        mutableStateOf(
            initialSelectedIds.filter { id -> allMembers.any { it.memberId == id } }
                .ifEmpty { allMembers.map { it.memberId } }
                .toSet()
        )
    }
    val pool = remember(allMembers, selectedIds) {
        allMembers.filter { it.memberId in selectedIds }
    }

    val rotationDeg = remember { Animatable(0f) }
    var spinning by remember { mutableStateOf(false) }
    var winner by remember { mutableStateOf<MemberState?>(null) }
    var celebrationKey by remember { mutableIntStateOf(0) }

    // Отслеживаем пересечение каждого сектора во время вращения для реального тактильного щелчка
    var lastSectorTick by remember { mutableIntStateOf(-1) }
    LaunchedEffect(rotationDeg.value, pool.size, spinning) {
        if (!spinning || pool.size < 2) return@LaunchedEffect
        val sectorAngle = 360f / pool.size
        val tick = floor(rotationDeg.value / sectorAngle).toInt()
        if (tick != lastSectorTick) {
            lastSectorTick = tick
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun spinWheel() {
        if (spinning || pool.size < 2) return
        spinning = true
        winner = null
        lastSectorTick = -1
        val chosenIdx = Random.nextInt(pool.size)
        val sectorAngle = 360f / pool.size
        // Сектор idx в положении 0° находится по центру угла: -90° + idx * sectorAngle + sectorAngle/2
        // Чтобы центр chosenIdx встал ровно под верхнюю стрелку (-90°), нужно повернуть колесо на:
        val targetCenterOffset = -(chosenIdx * sectorAngle + sectorAngle * 0.5f)
        val jitter = (Random.nextFloat() - 0.5f) * (sectorAngle * 0.52f)
        val normalizedTarget = ((targetCenterOffset + jitter) % 360f + 360f) % 360f
        val currentMod = ((rotationDeg.value % 360f) + 360f) % 360f
        val deltaToTarget = ((normalizedTarget - currentMod) + 360f) % 360f
        val fullTurns = 360f * (5 + Random.nextInt(3))
        val destination = rotationDeg.value + fullTurns + deltaToTarget

        scope.launch {
            rotationDeg.animateTo(
                targetValue = destination,
                animationSpec = tween(
                    durationMillis = 3600,
                    easing = CubicBezierEasing(0.12f, 0.88f, 0.16f, 1.0f),
                ),
            )
            spinning = false
            winner = pool[chosenIdx]
            celebrationKey++
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = hero.background,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Рулетка «Кто платит?»",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = hero.foreground,
                        )
                        Text(
                            text = "Честный выбор с тактильными щелчками",
                            style = MaterialTheme.typography.bodySmall,
                            color = hero.foregroundMuted,
                        )
                    }
                    HeroIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        onClick = onDismiss,
                        size = 36.dp,
                        iconSize = 18.dp,
                    )
                }

                // Выбор участников розыгрыша
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    allMembers.forEach { m ->
                        val picked = m.memberId in selectedIds
                        Surface(
                            shape = CircleShape,
                            color = if (picked) hero.primary else hero.content1,
                            border = BorderStroke(1.dp, if (picked) hero.primary else hero.divider),
                            onClick = {
                                if (spinning) return@Surface
                                winner = null
                                selectedIds = if (picked) {
                                    if (selectedIds.size > 2) selectedIds - m.memberId else selectedIds
                                } else {
                                    selectedIds + m.memberId
                                }
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 5.dp, end = 11.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                MemberAvatar(m.displayName, m.avatarColorHex, size = 22.dp, memberId = m.memberId)
                                Text(
                                    text = m.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (picked) hero.primaryForeground else hero.foreground,
                                )
                            }
                        }
                    }
                }

                // Колесо рулетки
                val wheelSizeDp = 276.dp
                val wheelRadiusPx = with(density) { (wheelSizeDp / 2).toPx() }
                val avatarSizeDp = if (pool.size > 6) 34.dp else 42.dp
                val avatarHalfPx = with(density) { (avatarSizeDp / 2).toPx() }
                val avatarOrbitPx = wheelRadiusPx * 0.64f

                Box(
                    modifier = Modifier
                        .size(wheelSizeDp + 22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // Вращающийся диск и аватарки
                    Box(
                        modifier = Modifier
                            .size(wheelSizeDp)
                            .graphicsLayer { rotationZ = rotationDeg.value },
                        contentAlignment = Alignment.Center,
                    ) {
                        val sectorColors = if (hero.isDark) {
                            listOf(Color(0xFF18181B), Color(0xFF27272A), Color(0xFF1E1E22))
                        } else {
                            listOf(Color(0xFFFFFFFF), Color(0xFFF1F1F4), Color(0xFFE7E7EC))
                        }
                        val dividerColor = hero.dividerStrong
                        val rimColor = hero.foreground

                        Canvas(modifier = Modifier.size(wheelSizeDp)) {
                            val count = pool.size.coerceAtLeast(1)
                            val sweep = 360f / count
                            for (i in 0 until count) {
                                drawArc(
                                    color = sectorColors[i % sectorColors.size],
                                    startAngle = -90f + i * sweep,
                                    sweepAngle = sweep,
                                    useCenter = true,
                                    size = Size(size.width, size.height),
                                )
                            }
                            // Радиальные разделители секторов
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val radius = size.minDimension / 2f
                            for (i in 0 until count) {
                                val rad = Math.toRadians((-90.0 + i * sweep))
                                drawLine(
                                    color = dividerColor,
                                    start = center,
                                    end = Offset(
                                        center.x + (radius * cos(rad)).toFloat(),
                                        center.y + (radius * sin(rad)).toFloat(),
                                    ),
                                    strokeWidth = 2.dp.toPx(),
                                )
                            }
                            // Внешнее кольцо
                            drawCircle(
                                color = rimColor.copy(alpha = 0.25f),
                                radius = radius - 1.5.dp.toPx(),
                                style = Stroke(width = 3.dp.toPx()),
                            )
                        }

                        // Аватарки в центрах секторов (контр-вращаем, чтобы лица оставались ровно!)
                        val count = pool.size.coerceAtLeast(1)
                        val sweep = 360f / count
                        pool.forEachIndexed { idx, member ->
                            val midAngleDeg = -90.0 + idx * sweep + sweep * 0.5
                            val rad = midAngleDeg * PI / 180.0
                            val dx = (avatarOrbitPx * cos(rad)).roundToInt()
                            val dy = (avatarOrbitPx * sin(rad)).roundToInt()
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(dx, dy) }
                                    .graphicsLayer { rotationZ = -rotationDeg.value },
                                contentAlignment = Alignment.Center,
                            ) {
                                MemberAvatar(
                                    name = member.displayName,
                                    colorHex = member.avatarColorHex,
                                    size = avatarSizeDp,
                                    memberId = member.memberId,
                                    bordered = winner?.memberId == member.memberId,
                                    ringColor = hero.success,
                                    ringGapColor = hero.background,
                                )
                            }
                        }

                        // Центральный кружок-кнопка
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(hero.primary)
                                .border(3.dp, hero.background, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Casino,
                                contentDescription = null,
                                tint = hero.primaryForeground,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    // Верхняя стрелка-указатель (фиксированная)
                    val pointerColor = hero.foreground
                    Canvas(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .size(width = 24.dp, height = 22.dp),
                    ) {
                        val p = Path().apply {
                            moveTo(size.width / 2f, size.height)
                            lineTo(0f, 0f)
                            lineTo(size.width, 0f)
                            close()
                        }
                        drawPath(p, color = pointerColor)
                    }
                }

                // Карточка победителя
                val chosen = winner
                AnimatedVisibility(
                    visible = chosen != null && !spinning,
                    enter = fadeIn() + scaleIn(initialScale = 0.92f),
                ) {
                    if (chosen != null) {
                        HeroCard(
                            backgroundColor = hero.successFlat,
                            borderColor = hero.success.copy(alpha = 0.45f),
                            elevation = 0.dp,
                            contentPadding = PaddingValues(16.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                MemberAvatar(
                                    name = chosen.displayName,
                                    colorHex = chosen.avatarColorHex,
                                    size = 46.dp,
                                    memberId = chosen.memberId,
                                    previewOnClick = true,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "ВЫПАЛ ПЛАТЕЛЬЩИК",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.7.sp,
                                        color = hero.success,
                                    )
                                    Text(
                                        text = chosen.displayName,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = hero.foreground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                if (pool.size < 2) {
                    Text(
                        text = "Для рулетки нужно минимум 2 участника в комнате.",
                        style = MaterialTheme.typography.bodySmall,
                        color = hero.foregroundMuted,
                        textAlign = TextAlign.Center,
                    )
                }

                // Кнопки действия
                if (chosen != null && !spinning) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HeroButton(
                            onClick = ::spinWheel,
                            color = HeroColor.DEFAULT,
                            variant = HeroButtonVariant.BORDERED,
                            shape = CircleShape,
                            height = 50.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ещё раз", fontWeight = FontWeight.SemiBold)
                        }
                        HeroButton(
                            onClick = { onCreateReceiptForWinner(chosen.memberId) },
                            color = HeroColor.PRIMARY,
                            variant = HeroButtonVariant.SOLID,
                            shape = CircleShape,
                            height = 50.dp,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Чек на ${chosen.displayName}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                } else {
                    HeroButton(
                        onClick = ::spinWheel,
                        enabled = !spinning && pool.size >= 2,
                        color = HeroColor.PRIMARY,
                        variant = HeroButtonVariant.SOLID,
                        shape = CircleShape,
                        height = 52.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (spinning) "Крутим барабан…" else "Крутить рулетку",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            CelebrationPulseOverlay(triggerKey = celebrationKey)
        }
    }
}
