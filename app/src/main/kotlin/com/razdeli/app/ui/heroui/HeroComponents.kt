package com.razdeli.app.ui.heroui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.ui.theme.ManropeFontFamily

enum class HeroColor {
    DEFAULT,
    PRIMARY,
    SECONDARY,
    SUCCESS,
    WARNING,
    DANGER,
}

enum class HeroButtonVariant {
    SOLID,
    FLAT,
    BORDERED,
    SHADOW,
    LIGHT,
}

enum class HeroChipVariant {
    FLAT,
    SOLID,
    BORDERED,
    DOT,
}

@Composable
private fun HeroPalette.resolveSemantic(color: HeroColor): Triple<Color, Color, Color> = when (color) {
    HeroColor.DEFAULT -> Triple(default, defaultForeground, defaultFlat)
    HeroColor.PRIMARY -> Triple(primary, primaryForeground, primaryFlat)
    HeroColor.SECONDARY -> Triple(secondary, secondaryForeground, secondaryFlat)
    HeroColor.SUCCESS -> Triple(success, successForeground, successFlat)
    HeroColor.WARNING -> Triple(warning, warningForeground, warningFlat)
    HeroColor.DANGER -> Triple(danger, dangerForeground, dangerFlat)
}

/**
 * Фирменная карточка HeroUI Pro:
 * - в тёмной теме: глубокий Zinc-стеклянный слой с верхним зеркальным градиентным бликом `1dp`;
 * - в светлой теме: чистая левитирующая белая карточка с мягкой рассеянной тенью `shadow-large`
 *   и едва заметным контуром (без грубых серых рамок).
 */
@Composable
fun HeroCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(HeroRadius.Large),
    backgroundColor: Color = HeroTheme.colors.content1,
    borderColor: Color? = null,
    elevation: Dp = if (HeroTheme.colors.isDark) 0.dp else 10.dp,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val hero = HeroTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && pressed) 0.968f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "heroCardScale",
    )

    val borderBrush = if (borderColor != null) {
        androidx.compose.ui.graphics.SolidColor(borderColor)
    } else if (hero.isDark) {
        androidx.compose.ui.graphics.Brush.verticalGradient(
            listOf(
                hero.cardTopHighlight,
                hero.cardBottomBorder,
            )
        )
    } else {
        androidx.compose.ui.graphics.SolidColor(hero.divider)
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (elevation > 0.dp) {
                    Modifier.shadow(
                        elevation = elevation,
                        shape = shape,
                        ambientColor = Color(0xFF0F172A).copy(alpha = 0.08f),
                        spotColor = Color(0xFF0F172A).copy(alpha = 0.10f),
                    )
                } else Modifier
            )
            .clip(shape)
            .background(backgroundColor)
            .border(1.dp, borderBrush, shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onClick,
                    )
                } else Modifier
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content,
        )
    }
}

/**
 * Фирменная кнопка HeroUI с вариантами `SOLID`, `FLAT`, `BORDERED`, `SHADOW` (цветное свечение) и упругим нажатием `0.97f`.
 */
@Composable
fun HeroButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: HeroColor = HeroColor.PRIMARY,
    variant: HeroButtonVariant = HeroButtonVariant.SOLID,
    shape: Shape = RoundedCornerShape(HeroRadius.Medium),
    height: Dp = 44.dp,
    enabled: Boolean = true,
    loading: Boolean = false,
    haptic: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val hero = HeroTheme.colors
    val haptics = LocalHapticFeedback.current
    val (solid, solidFg, flat) = hero.resolveSemantic(color)

    val bg = when (variant) {
        HeroButtonVariant.SOLID, HeroButtonVariant.SHADOW -> solid
        HeroButtonVariant.FLAT -> flat
        HeroButtonVariant.BORDERED, HeroButtonVariant.LIGHT -> Color.Transparent
    }
    val fg = when (variant) {
        HeroButtonVariant.SOLID, HeroButtonVariant.SHADOW -> solidFg
        HeroButtonVariant.FLAT, HeroButtonVariant.BORDERED, HeroButtonVariant.LIGHT -> {
            if (color == HeroColor.DEFAULT) hero.foreground else solid
        }
    }
    val border = if (variant == HeroButtonVariant.BORDERED) {
        BorderStroke(1.5.dp, if (color == HeroColor.DEFAULT) hero.dividerStrong else solid.copy(alpha = 0.7f))
    } else null

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "heroBtnScale",
    )

    val glowModifier = if (variant == HeroButtonVariant.SHADOW && enabled) {
        Modifier.shadow(
            elevation = 14.dp,
            shape = shape,
            ambientColor = solid.copy(alpha = 0.55f),
            spotColor = solid.copy(alpha = 0.65f),
        )
    } else Modifier

    Surface(
        modifier = modifier
            .height(height)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.45f
            }
            .then(glowModifier),
        shape = shape,
        color = bg,
        contentColor = fg,
        border = border,
    ) {
        Row(
            modifier = Modifier
                .clickable(
                    enabled = enabled && !loading,
                    interactionSource = interaction,
                    indication = null,
                ) {
                    if (haptic) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
                .padding(contentPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (loading) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = fg,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            content()
        }
    }
}

/**
 * Компактная квадратная/круглая иконка-кнопка HeroUI (`isIconOnly`).
 */
@Composable
fun HeroIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: HeroColor = HeroColor.DEFAULT,
    variant: HeroButtonVariant = HeroButtonVariant.FLAT,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    shape: Shape = RoundedCornerShape(HeroRadius.Medium),
    enabled: Boolean = true,
) {
    HeroButton(
        onClick = onClick,
        modifier = modifier.size(size),
        color = color,
        variant = variant,
        shape = shape,
        height = size,
        enabled = enabled,
        contentPadding = PaddingValues(0.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Фирменный `Chip` HeroUI (`variant="flat"`, `"dot"`, `"bordered"`, `"solid"`).
 */
@Composable
fun HeroChip(
    text: String,
    modifier: Modifier = Modifier,
    color: HeroColor = HeroColor.DEFAULT,
    variant: HeroChipVariant = HeroChipVariant.FLAT,
    leadingIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    val hero = HeroTheme.colors
    val (solid, solidFg, flat) = hero.resolveSemantic(color)

    val bg = when (variant) {
        HeroChipVariant.SOLID -> solid
        HeroChipVariant.FLAT -> flat
        HeroChipVariant.DOT -> hero.content2
        HeroChipVariant.BORDERED -> Color.Transparent
    }
    val fg = when (variant) {
        HeroChipVariant.SOLID -> solidFg
        HeroChipVariant.FLAT, HeroChipVariant.BORDERED -> if (color == HeroColor.DEFAULT) hero.foreground else solid
        HeroChipVariant.DOT -> hero.foreground
    }
    val border = when (variant) {
        HeroChipVariant.BORDERED -> BorderStroke(1.dp, if (color == HeroColor.DEFAULT) hero.dividerStrong else solid)
        HeroChipVariant.DOT -> BorderStroke(1.dp, hero.divider)
        else -> null
    }

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = bg,
        contentColor = fg,
        border = border,
    ) {
        Row(
            modifier = Modifier
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (variant == HeroChipVariant.DOT) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(solid)
                )
            } else if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Знаковые `Tabs` HeroUI со скользящим пружинным курсором (`layoutId`-эффект на Compose).
 */
@Composable
fun HeroTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hero = HeroTheme.colors
    val haptics = LocalHapticFeedback.current
    val count = maxOf(1, tabs.size)
    val safeIndex = selectedIndex.coerceIn(0, count - 1)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(HeroRadius.Medium))
            .background(hero.content2)
            .border(1.dp, hero.divider, RoundedCornerShape(HeroRadius.Medium))
            .padding(4.dp)
    ) {
        val tabWidth = maxWidth / count
        val indicatorOffset by animateDpAsState(
            targetValue = tabWidth * safeIndex,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
            label = "heroTabSlide",
        )

        // Скользящий курсор HeroUI
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(tabWidth)
                .fillMaxHeight()
                .shadow(
                    elevation = if (hero.isDark) 2.dp else 3.dp,
                    shape = RoundedCornerShape(9.dp),
                    ambientColor = Color.Black.copy(alpha = 0.14f),
                    spotColor = Color.Black.copy(alpha = 0.18f),
                )
                .clip(RoundedCornerShape(9.dp))
                .background(if (hero.isDark) hero.content3 else hero.content1)
        )

        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            tabs.forEachIndexed { idx, label ->
                val selected = idx == safeIndex
                val textColor by animateColorAsState(
                    targetValue = if (selected) hero.foreground else hero.foregroundMuted,
                    animationSpec = tween(180),
                    label = "heroTabText",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(9.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (!selected) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(idx)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Фирменный `Switch` HeroUI (компактная пилюля со скользящей пружинной кнопкой).
 */
@Composable
fun HeroSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    color: HeroColor = HeroColor.PRIMARY,
) {
    val hero = HeroTheme.colors
    val haptics = LocalHapticFeedback.current
    val (activeColor, _, _) = hero.resolveSemantic(color)

    val trackColor by animateColorAsState(
        targetValue = if (checked) activeColor else hero.content3,
        animationSpec = tween(200),
        label = "heroSwitchTrack",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMedium),
        label = "heroSwitchThumb",
    )

    Box(
        modifier = modifier
            .width(48.dp)
            .height(28.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
            .padding(vertical = 2.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val thumbColor = if (checked && hero.isDark && color == HeroColor.PRIMARY && hero.isMonochrome) {
            Color(0xFF09090B)
        } else {
            Color.White
        }
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(24.dp)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}

/**
 * Фирменное поле ввода HeroUI (`variant="flat"`): заливка `content2`, плавная рамка фокуса `primary`.
 */
@Composable
fun HeroInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    textAlign: TextAlign = TextAlign.Start,
) {
    val hero = HeroTheme.colors
    var focused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = if (focused) hero.primary else hero.divider,
        animationSpec = tween(180),
        label = "heroInputBorder",
    )
    val bgColor by animateColorAsState(
        targetValue = if (focused) hero.content1 else hero.content2,
        animationSpec = tween(180),
        label = "heroInputBg",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(HeroRadius.Medium))
            .background(bgColor)
            .border(if (focused) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(HeroRadius.Medium))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (focused) hero.primary else hero.foregroundMuted,
                fontWeight = FontWeight.Medium,
            )
        }
        Box(modifier = Modifier.fillMaxWidth()) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = hero.foregroundSubtle,
                    textAlign = textAlign,
                    maxLines = if (singleLine) 1 else 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                keyboardOptions = keyboardOptions,
                textStyle = TextStyle(
                    fontFamily = ManropeFontFamily,
                    color = hero.foreground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    textAlign = textAlign,
                    fontFeatureSettings = "tnum",
                ),
                cursorBrush = SolidColor(hero.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
            )
        }
    }
}
