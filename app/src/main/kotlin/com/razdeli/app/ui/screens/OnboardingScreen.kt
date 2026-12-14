package com.razdeli.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.razdeli.app.ui.components.MemberAvatar
import com.razdeli.app.ui.components.parseHexColor
import com.razdeli.app.ui.theme.AvatarPaletteHex
import com.razdeli.app.ui.theme.LocalRazdeliColors

@Composable
fun OnboardingScreen(
    onStart: (displayName: String, colorHex: String, groupName: String, withDemo: Boolean) -> Unit,
    onJoinFriendRoom: (displayName: String, colorHex: String) -> Unit,
) {
    val colors = LocalRazdeliColors.current
    var name by remember { mutableStateOf("") }
    var groupName by remember { mutableStateOf("Пятничная тусовка") }
    var selectedColor by remember { mutableStateOf(AvatarPaletteHex.first()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(parseHexColor(selectedColor).copy(alpha = 0.22f), Color.Transparent)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            MemberAvatar(
                name = name.ifBlank { "Я" },
                colorHex = selectedColor,
                size = 64.dp,
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Razdeli",
                    color = colors.text,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1.1).sp,
                )
                Text(
                    text = "Общие чеки и очередь оплаты в компании друзей без серверов и регистраций.",
                    color = colors.text2,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.surface1)
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(24.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Как вас зовут", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        placeholder = { Text("Например, Андрей", color = colors.text3) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.hairlineStrong,
                            focusedContainerColor = colors.surface2,
                            unfocusedContainerColor = colors.surface2,
                            focusedTextColor = colors.text,
                            unfocusedTextColor = colors.text,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Цвет профиля", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AvatarPaletteHex.forEach { hex ->
                            val active = hex == selectedColor
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(hex))
                                    .then(
                                        if (active) Modifier.border(2.5.dp, colors.text, CircleShape) else Modifier
                                    )
                                    .clickable { selectedColor = hex }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Название первой группы", color = colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        placeholder = { Text("Пятничная тусовка", color = colors.text3) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.hairlineStrong,
                            focusedContainerColor = colors.surface2,
                            unfocusedContainerColor = colors.surface2,
                            focusedTextColor = colors.text,
                            unfocusedTextColor = colors.text,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.ctaBg)
                        .clickable {
                            onStart(name.ifBlank { "Андрей" }, selectedColor, groupName, true)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Попробовать с демо-чеками",
                        color = colors.ctaText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.accentSoft)
                        .border(0.8.dp, colors.accentRing, RoundedCornerShape(18.dp))
                        .clickable {
                            onJoinFriendRoom(name.ifBlank { "Участник" }, selectedColor)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Подключиться к комнате друга",
                        color = colors.accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.surface2)
                        .border(0.5.dp, colors.hairline, RoundedCornerShape(18.dp))
                        .clickable {
                            onStart(name.ifBlank { "Андрей" }, selectedColor, groupName, false)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Начать с пустой группы",
                        color = colors.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}
