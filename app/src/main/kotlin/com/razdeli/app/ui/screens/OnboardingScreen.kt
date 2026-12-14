package com.razdeli.app.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.RocketLaunch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.data.AvatarEmojiOptions
import com.razdeli.app.data.AvatarSpec
import com.razdeli.app.ui.components.MemberAvatar
import com.razdeli.app.ui.heroui.HeroButton
import com.razdeli.app.ui.heroui.HeroButtonVariant
import com.razdeli.app.ui.heroui.HeroCard
import com.razdeli.app.ui.heroui.HeroChip
import com.razdeli.app.ui.heroui.HeroChipVariant
import com.razdeli.app.ui.heroui.HeroColor
import com.razdeli.app.ui.heroui.HeroInput
import com.razdeli.app.ui.heroui.HeroRadius
import com.razdeli.app.ui.heroui.HeroTheme
import com.razdeli.app.ui.theme.AvatarPaletteHex

@Composable
fun OnboardingScreen(
    onStart: (displayName: String, colorHex: String, groupName: String, withDemo: Boolean) -> Unit,
    onJoinFriendRoom: (displayName: String, colorHex: String) -> Unit,
) {
    val hero = HeroTheme.colors
    var name by remember { mutableStateOf("") }
    var groupName by remember { mutableStateOf("Пятничная тусовка") }
    var selectedColor by remember { mutableStateOf(AvatarPaletteHex.first()) }
    var selectedEmoji by remember { mutableStateOf<String?>("🍕") }

    val encodedAvatar = remember(selectedColor, selectedEmoji) {
        AvatarSpec(selectedColor, selectedEmoji).encode()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(hero.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Крупный превью-аватар с HeroUI-кольцом
            MemberAvatar(
                name = name.ifBlank { "Я" },
                colorHex = encodedAvatar,
                size = 76.dp,
                bordered = true,
                ringColor = hero.primary,
                ringGapColor = hero.background,
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Весёлый перекус",
                    color = hero.foreground,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.9).sp,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "Общие чеки и честная очередь оплаты в компании друзей без серверов, аккаунтов и подписок.",
                    color = hero.foregroundMuted,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }

            // Три ключевые опоры продукта в виде аккуратных HeroUI-чипов
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroChip(text = "E2EE синк", color = HeroColor.DEFAULT, variant = HeroChipVariant.FLAT, leadingIcon = Icons.Rounded.Lock)
                HeroChip(text = "Офлайн ИИ", color = HeroColor.DEFAULT, variant = HeroChipVariant.FLAT, leadingIcon = Icons.Rounded.AutoAwesome)
                HeroChip(text = "QR и рядом", color = HeroColor.DEFAULT, variant = HeroChipVariant.FLAT, leadingIcon = Icons.Rounded.QrCodeScanner)
            }

            // Карточка настройки профиля и первой комнаты
            HeroCard(
                borderColor = hero.dividerStrong,
                contentPadding = PaddingValues(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    HeroInput(
                        value = name,
                        onValueChange = { name = it },
                        label = "Как вас зовут",
                        placeholder = "Например, Андрей",
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Персонаж на аватарке",
                            style = MaterialTheme.typography.labelMedium,
                            color = hero.foregroundMuted,
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val noEmoji = selectedEmoji == null
                            Surface(
                                shape = CircleShape,
                                color = if (noEmoji) hero.primary else hero.content2,
                                border = androidx.compose.foundation.BorderStroke(1.dp, if (noEmoji) hero.primary else hero.divider),
                                onClick = { selectedEmoji = null },
                            ) {
                                Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "АБ",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (noEmoji) hero.primaryForeground else hero.foregroundMuted,
                                    )
                                }
                            }
                            AvatarEmojiOptions.take(10).forEach { em ->
                                val active = selectedEmoji == em
                                Surface(
                                    shape = CircleShape,
                                    color = if (active) hero.content3 else hero.content2,
                                    border = androidx.compose.foundation.BorderStroke(
                                        width = if (active) 1.5.dp else 1.dp,
                                        color = if (active) hero.primary else hero.divider,
                                    ),
                                    onClick = { selectedEmoji = em },
                                ) {
                                    Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                        Text(text = em, fontSize = 19.sp)
                                    }
                                }
                            }
                        }
                    }

                    HeroInput(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = "Название первой комнаты",
                        placeholder = "Пятничная тусовка",
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HeroButton(
                    onClick = { onStart(name.ifBlank { "Андрей" }, encodedAvatar, groupName, true) },
                    color = HeroColor.PRIMARY,
                    variant = HeroButtonVariant.SOLID,
                    shape = CircleShape,
                    height = 52.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Попробовать с демо-чеками", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }

                HeroButton(
                    onClick = { onJoinFriendRoom(name.ifBlank { "Участник" }, encodedAvatar) },
                    color = HeroColor.DEFAULT,
                    variant = HeroButtonVariant.FLAT,
                    shape = CircleShape,
                    height = 50.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Войти в комнату друга (код, QR, рядом)", style = MaterialTheme.typography.labelLarge)
                }

                HeroButton(
                    onClick = { onStart(name.ifBlank { "Андрей" }, encodedAvatar, groupName, false) },
                    color = HeroColor.DEFAULT,
                    variant = HeroButtonVariant.BORDERED,
                    shape = CircleShape,
                    height = 48.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Начать с пустой комнаты", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
