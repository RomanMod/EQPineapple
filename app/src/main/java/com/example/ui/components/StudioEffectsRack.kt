package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.service.AudioEffectManager
import com.example.ui.theme.ElectricViolet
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun StudioEffectsRack(
    preampDb: Float,
    bassBoostPercent: Int,
    virtualizerPercent: Int,
    phaseShiftDeg: Int,
    isPhaseInverted: Boolean,
    isEnabled: Boolean,
    testAudioMode: AudioEffectManager.TestAudioMode,
    isTestPlaying: Boolean,
    onPreampChanged: (Float) -> Unit,
    onBassBoostChanged: (Int) -> Unit,
    onVirtualizerChanged: (Int) -> Unit,
    onPhaseShiftChanged: (Int) -> Unit,
    onPhaseInvertChanged: (Boolean) -> Unit,
    onToggleTestAudio: (AudioEffectManager.TestAudioMode) -> Unit,
    isLocked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val canEdit = isEnabled && !isLocked
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(StudioSurface)
            .border(1.dp, StudioCardBorder, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Section Header (Protected against squeezed vertical badge wrapping)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Студийные эффекты и тест звука",
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (isTestPlaying) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioGreen.copy(alpha = 0.15f))
                        .border(1.dp, StudioGreen.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(StudioGreen)
                        )
                        Text(
                            text = "Тест активен",
                            color = StudioGreen,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // 1. Preamp Gain
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.VolumeUp,
                        contentDescription = "Preamp",
                        tint = if (isEnabled) StudioAmber else TextDisabled,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Предусилитель (Preamp)",
                        color = if (isEnabled) TextPrimary else TextDisabled,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val formattedPreamp = when {
                    preampDb > 0f -> "+${((preampDb * 10f).roundToInt() / 10f)} dB"
                    preampDb == 0f || preampDb == -0f -> "0 dB"
                    else -> "${((preampDb * 10f).roundToInt() / 10f)} dB"
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Quick ±1 dB for Preamp
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioSurfaceVariant)
                            .clickable(enabled = canEdit) {
                                onPreampChanged((preampDb - 1f).coerceIn(-12f, 12f))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("-1", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Text(
                        text = formattedPreamp,
                        color = if (preampDb > 6f) StudioRed else if (preampDb > 0f) StudioAmber else TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioSurfaceVariant)
                            .clickable(enabled = canEdit) {
                                onPreampChanged((preampDb + 1f).coerceIn(-12f, 12f))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+1", color = StudioAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Slider(
                value = preampDb,
                onValueChange = { onPreampChanged((it * 10f).roundToInt() / 10f) },
                valueRange = -12f..12f,
                enabled = canEdit,
                colors = SliderDefaults.colors(
                    thumbColor = StudioAmber,
                    activeTrackColor = StudioAmber,
                    inactiveTrackColor = StudioBackground,
                    disabledThumbColor = if (isEnabled) StudioAmber.copy(alpha = 0.7f) else TextDisabled,
                    disabledActiveTrackColor = if (isEnabled) StudioAmber.copy(alpha = 0.65f) else StudioSurfaceHighlight,
                    disabledInactiveTrackColor = StudioBackground
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("preamp_slider")
            )
        }

        // 2. Dual Sliders: Bass Boost & 3D Virtualizer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Bass Boost
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Bass Boost",
                        color = if (isEnabled) TextPrimary else TextDisabled,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Text(
                        text = "$bassBoostPercent%",
                        color = if (isEnabled) NeonCyan else TextDisabled,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                Slider(
                    value = bassBoostPercent.toFloat(),
                    onValueChange = { onBassBoostChanged(it.roundToInt()) },
                    valueRange = 0f..100f,
                    enabled = canEdit,
                    colors = SliderDefaults.colors(
                        thumbColor = NeonCyan,
                        activeTrackColor = NeonCyan,
                        inactiveTrackColor = StudioBackground,
                        disabledThumbColor = if (isEnabled) NeonCyan.copy(alpha = 0.7f) else TextDisabled,
                        disabledActiveTrackColor = if (isEnabled) NeonCyan.copy(alpha = 0.65f) else StudioSurfaceHighlight,
                        disabledInactiveTrackColor = StudioBackground
                    ),
                    modifier = Modifier.testTag("bass_boost_slider")
                )
            }

            // 3D Virtualizer
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "3D Surround",
                        color = if (isEnabled) TextPrimary else TextDisabled,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Text(
                        text = "$virtualizerPercent%",
                        color = if (isEnabled) ElectricViolet else TextDisabled,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                Slider(
                    value = virtualizerPercent.toFloat(),
                    onValueChange = { onVirtualizerChanged(it.roundToInt()) },
                    valueRange = 0f..100f,
                    enabled = canEdit,
                    colors = SliderDefaults.colors(
                        thumbColor = ElectricViolet,
                        activeTrackColor = ElectricViolet,
                        inactiveTrackColor = StudioBackground,
                        disabledThumbColor = if (isEnabled) ElectricViolet.copy(alpha = 0.7f) else TextDisabled,
                        disabledActiveTrackColor = if (isEnabled) ElectricViolet.copy(alpha = 0.65f) else StudioSurfaceHighlight,
                        disabledInactiveTrackColor = StudioBackground
                    ),
                    modifier = Modifier.testTag("virtualizer_slider")
                )
            }
        }

        // 3. Second Speaker Phase Shift & Polarity (Смещение фазы второго динамика)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(StudioBackground)
                .border(1.dp, StudioCardBorder, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Phase Section Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Waves,
                        contentDescription = "Phase Shift",
                        tint = if (isEnabled) NeonCyan else TextDisabled,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Смещение фазы (2-й динамик / R)",
                        color = if (isEnabled) TextPrimary else TextDisabled,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val phaseStatus = when {
                    isPhaseInverted -> "180° Инверсия"
                    phaseShiftDeg == 0 -> "0° Норма"
                    phaseShiftDeg == 90 -> "90° Объем"
                    phaseShiftDeg == 180 -> "180° Противофаза"
                    else -> "$phaseShiftDeg°"
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isPhaseInverted) StudioRed.copy(alpha = 0.2f)
                            else if (phaseShiftDeg > 0) NeonCyan.copy(alpha = 0.2f)
                            else StudioSurfaceVariant
                        )
                        .border(
                            1.dp,
                            if (isPhaseInverted) StudioRed.copy(alpha = 0.6f)
                            else if (phaseShiftDeg > 0) NeonCyan.copy(alpha = 0.5f)
                            else StudioCardBorder,
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = phaseStatus,
                        color = if (isPhaseInverted) StudioRed else if (phaseShiftDeg > 0) NeonCyan else TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Visual Stereo Phase Correlation & Vector Monitor
            StereoPhaseVisualizer(
                phaseDeg = phaseShiftDeg,
                isPhaseInverted = isPhaseInverted,
                isEnabled = isEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            )

            // Slider & Nudge Buttons (-5°, -1°, +1°, +5°)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // -5°
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioSurfaceVariant)
                        .clickable(enabled = canEdit) {
                            onPhaseShiftChanged((phaseShiftDeg - 5).coerceIn(0, 180))
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("-5°", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                // -1°
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioSurfaceVariant)
                        .clickable(enabled = canEdit) {
                            onPhaseShiftChanged((phaseShiftDeg - 1).coerceIn(0, 180))
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("-1°", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                // Slider
                Slider(
                    value = phaseShiftDeg.toFloat(),
                    onValueChange = { onPhaseShiftChanged(it.roundToInt()) },
                    valueRange = 0f..180f,
                    enabled = canEdit,
                    colors = SliderDefaults.colors(
                        thumbColor = NeonCyan,
                        activeTrackColor = NeonCyan,
                        inactiveTrackColor = StudioSurfaceVariant,
                        disabledThumbColor = if (isEnabled) NeonCyan.copy(alpha = 0.7f) else TextDisabled,
                        disabledActiveTrackColor = if (isEnabled) NeonCyan.copy(alpha = 0.65f) else StudioSurfaceHighlight,
                        disabledInactiveTrackColor = StudioSurfaceVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("phase_shift_slider")
                )

                // +1°
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioSurfaceVariant)
                        .clickable(enabled = canEdit) {
                            onPhaseShiftChanged((phaseShiftDeg + 1).coerceIn(0, 180))
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("+1°", color = NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                // +5°
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioSurfaceVariant)
                        .clickable(enabled = canEdit) {
                            onPhaseShiftChanged((phaseShiftDeg + 5).coerceIn(0, 180))
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("+5°", color = NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Quick Phase Presets Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickPhaseChip(
                    title = "0° Норма",
                    isSelected = phaseShiftDeg == 0 && !isPhaseInverted,
                    onClick = {
                        if (canEdit) {
                            onPhaseShiftChanged(0)
                            if (isPhaseInverted) onPhaseInvertChanged(false)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                QuickPhaseChip(
                    title = "45° Стерео",
                    isSelected = phaseShiftDeg == 45,
                    onClick = { if (canEdit) onPhaseShiftChanged(45) },
                    modifier = Modifier.weight(1f)
                )
                QuickPhaseChip(
                    title = "90° 3D Сцена",
                    isSelected = phaseShiftDeg == 90,
                    onClick = { if (canEdit) onPhaseShiftChanged(90) },
                    modifier = Modifier.weight(1f)
                )
                QuickPhaseChip(
                    title = "180° Противоф.",
                    isSelected = phaseShiftDeg == 180 || isPhaseInverted,
                    onClick = { if (canEdit) onPhaseShiftChanged(180) },
                    modifier = Modifier.weight(1f)
                )
            }

            // Phase Invert Toggle (Polarity Switch 180°)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isPhaseInverted) StudioRed.copy(alpha = 0.12f) else StudioSurfaceVariant)
                    .border(
                        1.dp,
                        if (isPhaseInverted) StudioRed.copy(alpha = 0.5f) else StudioCardBorder,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable(enabled = canEdit) {
                        onPhaseInvertChanged(!isPhaseInverted)
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = null,
                        tint = if (isPhaseInverted) StudioRed else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = "Инвертировать фазу (180°)",
                            color = if (isPhaseInverted) StudioRed else TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = if (isPhaseInverted) "Полярность 2-го динамика развернута" else "Стандартная синфазная полярность",
                            color = TextTertiary,
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                    }
                }

                Switch(
                    checked = isPhaseInverted,
                    onCheckedChange = { onPhaseInvertChanged(it) },
                    enabled = canEdit,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = StudioRed,
                        checkedTrackColor = StudioRed.copy(alpha = 0.4f),
                        uncheckedThumbColor = TextDisabled,
                        uncheckedTrackColor = StudioBackground
                    ),
                    modifier = Modifier.testTag("phase_invert_switch")
                )
            }
        }

        // 4. Built-in Acoustic Tone Generator
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(StudioBackground)
                .border(1.dp, StudioCardBorder, RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Icon(
                        imageVector = Icons.Default.Hearing,
                        contentDescription = "Test Sound",
                        tint = NeonCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Тестовый звук (АЧХ и фаза)",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isTestPlaying) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioRed.copy(alpha = 0.2f))
                            .border(1.dp, StudioRed.copy(alpha = 0.8f), RoundedCornerShape(6.dp))
                            .clickable {
                                onToggleTestAudio(AudioEffectManager.TestAudioMode.OFF)
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = null,
                                tint = StudioRed,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Стоп",
                                color = StudioRed,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Test Mode Chips (Horizontal Scroll)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TestModeChip(
                    title = "Свип 20Гц-20кГц",
                    mode = AudioEffectManager.TestAudioMode.SWEEP_20_20K,
                    currentMode = testAudioMode,
                    onClick = { onToggleTestAudio(AudioEffectManager.TestAudioMode.SWEEP_20_20K) }
                )
                TestModeChip(
                    title = "Саб 60 Гц",
                    mode = AudioEffectManager.TestAudioMode.SUB_60HZ,
                    currentMode = testAudioMode,
                    onClick = { onToggleTestAudio(AudioEffectManager.TestAudioMode.SUB_60HZ) }
                )
                TestModeChip(
                    title = "СЧ 1 кГц",
                    mode = AudioEffectManager.TestAudioMode.MID_1KHZ,
                    currentMode = testAudioMode,
                    onClick = { onToggleTestAudio(AudioEffectManager.TestAudioMode.MID_1KHZ) }
                )
                TestModeChip(
                    title = "ВЧ 10 кГц",
                    mode = AudioEffectManager.TestAudioMode.TREBLE_10KHZ,
                    currentMode = testAudioMode,
                    onClick = { onToggleTestAudio(AudioEffectManager.TestAudioMode.TREBLE_10KHZ) }
                )
                TestModeChip(
                    title = "Розовый шум",
                    mode = AudioEffectManager.TestAudioMode.PINK_NOISE,
                    currentMode = testAudioMode,
                    onClick = { onToggleTestAudio(AudioEffectManager.TestAudioMode.PINK_NOISE) }
                )
            }
        }
    }
}

@Composable
private fun QuickPhaseChip(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (isSelected) NeonCyan.copy(alpha = 0.25f) else StudioSurfaceVariant)
            .border(
                1.dp,
                if (isSelected) NeonCyan else StudioCardBorder,
                RoundedCornerShape(6.dp)
            )
            .clickable { onClick() }
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = if (isSelected) NeonCyan else TextSecondary,
            fontSize = 10.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun StereoPhaseVisualizer(
    phaseDeg: Int,
    isPhaseInverted: Boolean,
    isEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(StudioSurfaceVariant)
            .border(1.dp, StudioCardBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val width = size.width
            val height = size.height
            val centerY = height / 2f

            // Baseline
            drawLine(
                color = StudioCardBorder,
                start = Offset(0f, centerY),
                end = Offset(width, centerY),
                strokeWidth = 1.dp.toPx()
            )

            val effectivePhaseDeg = if (isPhaseInverted) (phaseDeg + 180) % 360 else phaseDeg
            val phaseRad = effectivePhaseDeg * PI / 180.0

            val pointsCount = 60
            val lColor = if (isEnabled) NeonCyan else TextDisabled
            val rColor = if (isEnabled) {
                if (isPhaseInverted) StudioRed else StudioAmber
            } else TextDisabled

            // Draw Sine Wave for Speaker 1 (Left / reference 0°)
            var prevL: Offset? = null
            var prevR: Offset? = null

            for (i in 0..pointsCount) {
                val x = (i.toFloat() / pointsCount) * width
                val angle = (i.toFloat() / pointsCount) * 2.0 * PI
                val yL = centerY - (sin(angle) * (height * 0.38f)).toFloat()
                val yR = centerY - (sin(angle + phaseRad) * (height * 0.38f)).toFloat()

                val currentL = Offset(x, yL)
                val currentR = Offset(x, yR)

                if (prevL != null) {
                    drawLine(
                        color = lColor.copy(alpha = 0.5f),
                        start = prevL,
                        end = currentL,
                        strokeWidth = 1.8.dp.toPx()
                    )
                }
                if (prevR != null) {
                    drawLine(
                        color = rColor.copy(alpha = 0.9f),
                        start = prevR,
                        end = currentR,
                        strokeWidth = 2.2.dp.toPx(),
                        pathEffect = if (isPhaseInverted) PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f) else null
                    )
                }

                prevL = currentL
                prevR = currentR
            }
        }

        // Legend overlay
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(NeonCyan)
                )
                Text(
                    text = "L (1-й динамик / 0°)",
                    color = NeonCyan,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isPhaseInverted) StudioRed else StudioAmber)
                )
                Text(
                    text = "R (2-й: ${if (isPhaseInverted) "180° инверсия" else "$phaseDeg°"})",
                    color = if (isPhaseInverted) StudioRed else StudioAmber,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun TestModeChip(
    title: String,
    mode: AudioEffectManager.TestAudioMode,
    currentMode: AudioEffectManager.TestAudioMode,
    onClick: () -> Unit
) {
    val isSelected = currentMode == mode
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) NeonCyan.copy(alpha = 0.25f) else StudioSurfaceVariant)
            .border(
                1.dp,
                if (isSelected) NeonCyan else StudioCardBorder,
                RoundedCornerShape(8.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (isSelected) Icons.Default.Stop else Icons.Default.PlayArrow,
                contentDescription = null,
                tint = if (isSelected) NeonCyan else TextSecondary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = title,
                color = if (isSelected) NeonCyan else TextSecondary,
                fontSize = 11.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
