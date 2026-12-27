package com.example.ui.components

import android.content.Intent
import android.media.audiofx.AudioEffect
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioCardBorder
import com.example.ui.theme.StudioGreen
import com.example.ui.theme.StudioRed
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHighlight
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TextDisabled
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MasterControlCard(
    isEnabled: Boolean,
    masterGainDb: Float,
    onTogglePower: (Boolean) -> Unit,
    onMasterGainChanged: (Float) -> Unit,
    onNudgeMasterGain: (Float) -> Unit,
    onResetMasterGain: () -> Unit,
    attachedApps: List<String> = emptyList(),
    activeEngineLabel: String = "",
    hasGlobalControl: Boolean = true,
    isOverlayEnabled: Boolean = false,
    isLocked: Boolean = false,
    onToggleOverlay: (Boolean) -> Unit = {},
    onRebindSessions: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val canEditGain = isEnabled && !isLocked
    val powerButtonBorderColor by animateColorAsState(
        targetValue = if (isEnabled) StudioGreen else StudioCardBorder,
        label = "powerBorder"
    )

    val powerButtonBgColor by animateColorAsState(
        targetValue = if (isEnabled) StudioGreen.copy(alpha = 0.15f) else StudioSurfaceVariant,
        label = "powerBg"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(StudioSurface)
            .border(1.dp, StudioCardBorder, RoundedCornerShape(16.dp))
            .padding(16.dp)
            .testTag("master_control_card"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Prominent Power ON / OFF Button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(powerButtonBgColor)
                .border(1.5.dp, powerButtonBorderColor, RoundedCornerShape(14.dp))
                .clickable { onTogglePower(!isEnabled) }
                .padding(vertical = 12.dp, horizontal = 16.dp)
                .testTag("main_power_toggle_button")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (isEnabled) StudioGreen else StudioSurfaceHighlight)
                            .border(1.dp, if (isEnabled) Color.White.copy(alpha = 0.3f) else StudioCardBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PowerSettingsNew,
                            contentDescription = if (isEnabled) "Выключить эквалайзер" else "Включить эквалайзер",
                            tint = if (isEnabled) StudioBackground else TextSecondary,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    Column {
                        Text(
                            text = if (isEnabled) "ЭКВАЛАЙЗЕР ВКЛЮЧЕН" else "ЭКВАЛАЙЗЕР ВЫКЛЮЧЕН",
                            color = if (isEnabled) StudioGreen else TextSecondary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            maxLines = 1
                        )
                        Text(
                            text = if (isEnabled) "Системная обработка активна" else "Прямой звук без эффектов (Bypass)",
                            color = if (isEnabled) TextPrimary.copy(alpha = 0.9f) else TextTertiary,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }

                // Status pill - guaranteed horizontal single-line, no vertical stretching
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isEnabled) StudioGreen.copy(alpha = 0.2f) else StudioSurfaceHighlight)
                        .border(1.dp, if (isEnabled) StudioGreen else StudioCardBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isEnabled) StudioGreen else TextDisabled)
                        )
                        Text(
                            text = if (isEnabled) "ВКЛ" else "ВЫКЛ",
                            color = if (isEnabled) StudioGreen else TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // 2. Master Volume / Gain Slider in Decibels (-24 dB to +20 dB)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(StudioBackground)
                .border(1.dp, StudioCardBorder, RoundedCornerShape(12.dp))
                .padding(14.dp)
        ) {
            // Header Row: Title & dB Readout Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (masterGainDb >= 0f) Icons.Default.VolumeUp else Icons.Default.VolumeDown,
                        contentDescription = null,
                        tint = when {
                            !isEnabled -> TextDisabled
                            masterGainDb > 6f -> StudioRed
                            masterGainDb > 0f -> StudioAmber
                            masterGainDb == 0f -> NeonCyan
                            else -> TextSecondary
                        },
                        modifier = Modifier.size(20.dp)
                    )

                    Column {
                        Text(
                            text = "Общая громкость (Gain dB)",
                            color = if (isEnabled) TextPrimary else TextDisabled,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = when {
                                masterGainDb > 0f -> "Увеличение децибел (+dB Boost)"
                                masterGainDb < 0f -> "Уменьшение громкости (-dB Cut)"
                                else -> "Номинальный уровень (0 dB)"
                            },
                            color = when {
                                !isEnabled -> TextDisabled
                                masterGainDb > 0f -> StudioAmber
                                else -> TextTertiary
                            },
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                }

                // Large dB Badge (Tap to reset to 0 dB) - guaranteed single line, never wraps
                val formattedGain = when {
                    masterGainDb > 0f -> "+${((masterGainDb * 10f).roundToInt() / 10f)} dB"
                    masterGainDb == 0f || masterGainDb == -0f -> "0 dB"
                    else -> "${((masterGainDb * 10f).roundToInt() / 10f)} dB"
                }

                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            when {
                                !isEnabled -> StudioSurfaceVariant
                                masterGainDb > 6f -> StudioRed.copy(alpha = 0.25f)
                                masterGainDb > 0f -> StudioAmber.copy(alpha = 0.25f)
                                else -> NeonCyan.copy(alpha = 0.15f)
                            }
                        )
                        .border(
                            1.dp,
                            when {
                                !isEnabled -> StudioCardBorder
                                masterGainDb > 6f -> StudioRed
                                masterGainDb > 0f -> StudioAmber
                                else -> NeonCyan
                            },
                            RoundedCornerShape(8.dp)
                        )
                        .clickable(enabled = canEditGain) { onResetMasterGain() }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = formattedGain,
                        color = when {
                            !isEnabled -> TextDisabled
                            masterGainDb > 6f -> StudioRed
                            masterGainDb > 0f -> StudioAmber
                            else -> NeonCyan
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Master Gain Slider (-24 dB to +20 dB)
            Slider(
                value = masterGainDb,
                onValueChange = {
                    val rounded = (it * 10f).roundToInt() / 10f
                    onMasterGainChanged(rounded)
                },
                valueRange = -24f..20f,
                enabled = canEditGain,
                colors = SliderDefaults.colors(
                    thumbColor = when {
                        !isEnabled -> TextDisabled
                        masterGainDb > 6f -> StudioRed
                        masterGainDb > 0f -> StudioAmber
                        else -> NeonCyan
                    },
                    activeTrackColor = when {
                        !isEnabled -> StudioSurfaceHighlight
                        masterGainDb > 6f -> StudioRed
                        masterGainDb > 0f -> StudioAmber
                        else -> NeonCyan
                    },
                    inactiveTrackColor = StudioSurfaceVariant,
                    disabledThumbColor = when {
                        !isEnabled -> TextDisabled
                        masterGainDb > 6f -> StudioRed.copy(alpha = 0.7f)
                        masterGainDb > 0f -> StudioAmber.copy(alpha = 0.7f)
                        else -> NeonCyan.copy(alpha = 0.7f)
                    },
                    disabledActiveTrackColor = when {
                        !isEnabled -> StudioSurfaceHighlight
                        masterGainDb > 6f -> StudioRed.copy(alpha = 0.65f)
                        masterGainDb > 0f -> StudioAmber.copy(alpha = 0.65f)
                        else -> NeonCyan.copy(alpha = 0.65f)
                    },
                    disabledInactiveTrackColor = StudioSurfaceVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("master_gain_slider")
            )

            // Scale Markings: -24dB | -12dB | 0dB | +6dB | +12dB | +20dB
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = "-24 dB", color = TextTertiary, fontSize = 9.sp)
                Text(text = "-12 dB", color = TextTertiary, fontSize = 9.sp)
                Text(
                    text = "0 dB",
                    color = if (masterGainDb == 0f && isEnabled) NeonCyan else TextTertiary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(text = "+6 dB", color = TextTertiary, fontSize = 9.sp)
                Text(text = "+12 dB", color = TextTertiary, fontSize = 9.sp)
                Text(text = "+20 dB", color = TextTertiary, fontSize = 9.sp)
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Quick Precision Step Buttons: [-3] [-1 dB] [0 dB] [+1 dB] [+3]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // -3 dB
                MasterStepButton(
                    label = "-3",
                    enabled = canEditGain,
                    onClick = { onNudgeMasterGain(-3f) },
                    testTag = "master_minus_3"
                )

                // -1 dB (Core requirement)
                MasterStepButton(
                    label = "-1 dB",
                    enabled = canEditGain,
                    isPrimary = true,
                    onClick = { onNudgeMasterGain(-1f) },
                    testTag = "master_minus_1"
                )

                // 0 dB Reset
                MasterStepButton(
                    label = "0 dB",
                    enabled = canEditGain,
                    isReset = true,
                    onClick = { onResetMasterGain() },
                    testTag = "master_reset_0"
                )

                // +1 dB (Core requirement)
                MasterStepButton(
                    label = "+1 dB",
                    enabled = canEditGain,
                    isPrimary = true,
                    isBoost = true,
                    onClick = { onNudgeMasterGain(+1f) },
                    testTag = "master_plus_1"
                )

                // +3 dB
                MasterStepButton(
                    label = "+3",
                    enabled = canEditGain,
                    isBoost = true,
                    onClick = { onNudgeMasterGain(+3f) },
                    testTag = "master_plus_3"
                )
            }
        }

        // 2b. Floating Mini Volume Window Over All Apps (SYSTEM_ALERT_WINDOW)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isOverlayEnabled) NeonCyan.copy(alpha = 0.12f) else StudioBackground)
                .border(
                    width = 1.dp,
                    color = if (isOverlayEnabled) NeonCyan.copy(alpha = 0.7f) else StudioCardBorder,
                    shape = RoundedCornerShape(12.dp)
                )
                .clickable { onToggleOverlay(!isOverlayEnabled) }
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("floating_overlay_toggle_button"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PictureInPictureAlt,
                    contentDescription = "Мини-окно громкости поверх приложений",
                    tint = if (isOverlayEnabled) NeonCyan else TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Окно поверх всех приложений",
                        color = if (isOverlayEnabled) NeonCyan else TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = "Ползунок громкости и ±1 dB над TikTok / YouTube",
                        color = TextTertiary,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isOverlayEnabled) NeonCyan.copy(alpha = 0.22f) else StudioSurfaceVariant)
                    .border(
                        width = 1.dp,
                        color = if (isOverlayEnabled) NeonCyan else StudioCardBorder,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isOverlayEnabled) "ВКЛ" else "ВЫКЛ",
                    color = if (isOverlayEnabled) NeonCyan else TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // 3. Audio Routing & Stream Interception Status (TikTok, YouTube, Spotify, AIMP, System)
        var showHelpTips by remember { mutableStateOf(false) }
        val context = LocalContext.current

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(StudioBackground)
                .border(
                    1.dp,
                    if (!hasGlobalControl && isEnabled) StudioAmber.copy(alpha = 0.7f) else StudioCardBorder,
                    RoundedCornerShape(12.dp)
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (!hasGlobalControl && isEnabled) Icons.Default.Warning else Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = when {
                            !isEnabled -> TextDisabled
                            !hasGlobalControl -> StudioAmber
                            else -> StudioGreen
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Перехват аудиопотоков",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioSurfaceVariant)
                            .clickable { showHelpTips = !showHelpTips }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                            .testTag("audio_routing_tips_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (showHelpTips) "Скрыть" else "Подсказка",
                            color = NeonCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioSurfaceVariant)
                            .clickable { onRebindSessions() }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                            .testTag("rebind_audio_sessions_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Переподключить глобальный эквалайзер",
                            tint = TextPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            // Engine Status Badge Row (e.g. DynamicsProcessing 16-пол.)
            if (activeEngineLabel.isNotBlank()) {
                val engineTint = when {
                    !isEnabled -> TextDisabled
                    !hasGlobalControl -> StudioAmber
                    else -> NeonCyan
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Движок:",
                        color = TextTertiary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(engineTint.copy(alpha = 0.14f))
                            .border(1.dp, engineTint.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("active_engine_badge")
                    ) {
                        Text(
                            text = activeEngineLabel,
                            color = engineTint,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Stream Chips (FlowRow prevents vertical wrapping of long labels on narrow screens)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val activeStreams = if (attachedApps.isEmpty()) listOf("Система (Global)") else attachedApps
                activeStreams.forEach { appName ->
                    val isHighlighted = appName.contains("Spotify", ignoreCase = true) ||
                        appName.contains("AIMP", ignoreCase = true) ||
                        appName.contains("YouTube", ignoreCase = true) ||
                        appName.contains("TikTok", ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isHighlighted) StudioGreen.copy(alpha = 0.18f) else StudioSurfaceVariant)
                            .border(1.dp, if (isHighlighted) StudioGreen.copy(alpha = 0.8f) else StudioCardBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(if (isEnabled) StudioGreen else TextDisabled, CircleShape)
                            )
                            Text(
                                text = appName,
                                color = if (isHighlighted && isEnabled) StudioGreen else TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Conflict Warning when OEM enhancer (Dolby Atmos / SoundAlive / Mi Sound) stole session 0 control
            if (!hasGlobalControl) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioAmber.copy(alpha = 0.12f))
                        .border(1.dp, StudioAmber.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                        .testTag("audio_control_conflict_banner"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Встроенный эквалайзер телефона (например, Dolby Atmos, SoundAlive или Mi Sound) перехватил управление звуком. Отключите его в настройках звука и нажмите «Переподключить».",
                        color = StudioAmber,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(StudioSurfaceHighlight)
                                .border(1.dp, StudioAmber.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                .clickable {
                                    openSystemSoundSettings(context)
                                }
                                .padding(horizontal = 8.dp)
                                .testTag("open_sound_settings_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = null,
                                    tint = StudioAmber,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Настройки звука",
                                    color = StudioAmber,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(StudioSurfaceHighlight)
                                .border(1.dp, NeonCyan.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                .clickable { onRebindSessions() }
                                .padding(horizontal = 8.dp)
                                .testTag("retry_rebind_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Переподключить",
                                color = NeonCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            if (showHelpTips) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioSurfaceVariant)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "• TikTok / YouTube / Браузеры / Игры: обрабатываются через глобальный движок DynamicsProcessing (Session 0) — сразу после запуска видео.",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "• Если звук не меняется: отключите встроенные улучшайзеры (Dolby Atmos, SoundAlive, Mi Sound / Dirac) в настройках звука телефона и нажмите значок обновления ↻ выше.",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "• Spotify: Настройки ➜ Качество звучания ➜ Эквалайзер (выбрать EQPineapple).",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "• AIMP: Меню (☰) ➜ Звуковые эффекты ➜ Эквалайзер ➜ Системный эквалайзер.",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(StudioSurfaceHighlight)
                                .border(1.dp, StudioGreen.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                .clickable {
                                    try {
                                        val intent = context.packageManager.getLaunchIntentForPackage("com.spotify.music")
                                        if (intent != null) context.startActivity(intent)
                                    } catch (_: Throwable) {}
                                }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Spotify",
                                color = StudioGreen,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(StudioSurfaceHighlight)
                                .border(1.dp, NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                .clickable {
                                    try {
                                        val intent = context.packageManager.getLaunchIntentForPackage("com.aimp.player")
                                        if (intent != null) context.startActivity(intent)
                                    } catch (_: Throwable) {}
                                }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "AIMP",
                                color = NeonCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(StudioSurfaceHighlight)
                                .border(1.dp, StudioAmber.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                .clickable {
                                    openSystemSoundSettings(context)
                                }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Звук",
                                color = StudioAmber,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun openSystemSoundSettings(context: android.content.Context) {
    try {
        val effectPanel = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (effectPanel.resolveActivity(context.packageManager) != null) {
            context.startActivity(effectPanel)
            return
        }
    } catch (_: Throwable) {}
    try {
        val soundSettings = Intent(Settings.ACTION_SOUND_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(soundSettings)
    } catch (_: Throwable) {}
}

@Composable
private fun MasterStepButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
    isBoost: Boolean = false,
    isReset: Boolean = false,
    testTag: String = ""
) {
    val highlightColor = if (isBoost) StudioAmber else NeonCyan

    Box(
        modifier = modifier
            .size(width = 58.dp, height = 48.dp) // Touch target >= 48dp!
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    !enabled -> StudioBackground
                    isPrimary -> highlightColor.copy(alpha = 0.2f)
                    isReset -> StudioSurfaceHighlight
                    else -> StudioSurfaceVariant
                }
            )
            .border(
                1.dp,
                when {
                    !enabled -> Color.Transparent
                    isPrimary -> highlightColor.copy(alpha = 0.7f)
                    isReset -> StudioCardBorder
                    else -> StudioCardBorder
                },
                RoundedCornerShape(10.dp)
            )
            .clickable(enabled = enabled) { onClick() }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = when {
                !enabled -> TextDisabled
                isPrimary -> highlightColor
                isReset -> TextPrimary
                else -> TextSecondary
            },
            fontSize = if (isPrimary) 13.sp else 12.sp,
            fontWeight = if (isPrimary || isReset) FontWeight.Bold else FontWeight.Medium
        )
    }
}
