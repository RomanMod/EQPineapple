package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.SimpleBandType
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioCardBorder
import com.example.ui.theme.StudioGreen
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHighlight
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TextDisabled
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import kotlin.math.roundToInt

@Composable
fun SimpleThreeBandView(
    bassGainDb: Float,
    midGainDb: Float,
    trebleGainDb: Float,
    isEnabled: Boolean,
    isLocked: Boolean = false,
    onGainChanged: (SimpleBandType, Float) -> Unit,
    onNudge: (SimpleBandType, Float) -> Unit,
    onReset: (SimpleBandType) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Bass Channel Card
        SimpleBandCard(
            type = SimpleBandType.BASS,
            icon = Icons.Default.Waves,
            gainDb = bassGainDb,
            isEnabled = isEnabled,
            isLocked = isLocked,
            onGainChanged = { onGainChanged(SimpleBandType.BASS, it) },
            onNudge = { onNudge(SimpleBandType.BASS, it) },
            onReset = { onReset(SimpleBandType.BASS) }
        )

        // Mid Channel Card
        SimpleBandCard(
            type = SimpleBandType.MID,
            icon = Icons.Default.MusicNote,
            gainDb = midGainDb,
            isEnabled = isEnabled,
            isLocked = isLocked,
            onGainChanged = { onGainChanged(SimpleBandType.MID, it) },
            onNudge = { onNudge(SimpleBandType.MID, it) },
            onReset = { onReset(SimpleBandType.MID) }
        )

        // Treble Channel Card
        SimpleBandCard(
            type = SimpleBandType.TREBLE,
            icon = Icons.Default.GraphicEq,
            gainDb = trebleGainDb,
            isEnabled = isEnabled,
            isLocked = isLocked,
            onGainChanged = { onGainChanged(SimpleBandType.TREBLE, it) },
            onNudge = { onNudge(SimpleBandType.TREBLE, it) },
            onReset = { onReset(SimpleBandType.TREBLE) }
        )
    }
}

@Composable
private fun SimpleBandCard(
    type: SimpleBandType,
    icon: ImageVector,
    gainDb: Float,
    isEnabled: Boolean,
    isLocked: Boolean = false,
    onGainChanged: (Float) -> Unit,
    onNudge: (Float) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val canEdit = isEnabled && !isLocked
    val bandColor = Color(type.colorHex)
    val formattedGain = when {
        gainDb > 0f -> "+${((gainDb * 10f).roundToInt() / 10f)} dB"
        gainDb == 0f || gainDb == -0f -> "0 dB"
        else -> "${((gainDb * 10f).roundToInt() / 10f)} dB"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(StudioSurface)
            .border(1.dp, if (isEnabled && kotlin.math.abs(gainDb) > 0.1f) bandColor.copy(alpha = 0.5f) else StudioCardBorder, RoundedCornerShape(16.dp))
            .padding(16.dp)
            .testTag("simple_band_${type.name}")
    ) {
        // Top Header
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
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(bandColor.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = type.titleRu,
                        tint = if (isEnabled) bandColor else TextDisabled,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = type.titleRu,
                        color = if (isEnabled) TextPrimary else TextDisabled,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${type.subtitleRu} • ${type.freqRangeRu}",
                        color = if (isEnabled) TextSecondary else TextDisabled,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }

            // Gain readout badge: guaranteed horizontal, never squished or vertically wrapped
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isEnabled) bandColor.copy(alpha = 0.2f) else StudioSurfaceVariant)
                    .border(1.dp, if (isEnabled) bandColor.copy(alpha = 0.4f) else StudioCardBorder, RoundedCornerShape(8.dp))
                    .clickable(enabled = canEdit) { onReset() }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (isEnabled) formattedGain else "0 dB",
                    color = if (isEnabled) bandColor else TextDisabled,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Horizontal Slider with center 0 dB
        Slider(
            value = gainDb,
            onValueChange = {
                val rounded = (it * 10f).roundToInt() / 10f
                onGainChanged(rounded)
            },
            valueRange = -15f..15f,
            enabled = canEdit,
            colors = SliderDefaults.colors(
                thumbColor = if (isEnabled) bandColor else TextDisabled,
                activeTrackColor = if (isEnabled) bandColor else StudioSurfaceHighlight,
                inactiveTrackColor = StudioBackground,
                disabledThumbColor = if (isEnabled) bandColor.copy(alpha = 0.7f) else TextDisabled,
                disabledActiveTrackColor = if (isEnabled) bandColor.copy(alpha = 0.65f) else StudioSurfaceHighlight,
                disabledInactiveTrackColor = StudioBackground
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("simple_slider_${type.name}")
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Quick Precision Nudge Controls: [-3] [-1 dB] [0 dB] [+1 dB] [+3]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // -3 dB
            QuickStepButton(
                label = "-3",
                enabled = canEdit,
                onClick = { onNudge(-3f) },
                testTag = "simple_nudge_minus3_${type.name}",
                modifier = Modifier.weight(1f)
            )

            // -1 dB (Core requirement)
            QuickStepButton(
                label = "-1 dB",
                enabled = canEdit,
                isPrimary = true,
                color = bandColor,
                onClick = { onNudge(-1f) },
                testTag = "simple_nudge_minus1_${type.name}",
                modifier = Modifier.weight(1.2f)
            )

            // 0 dB Reset
            QuickStepButton(
                label = "0 dB",
                enabled = canEdit,
                onClick = { onReset() },
                testTag = "simple_reset_${type.name}",
                modifier = Modifier.weight(1.1f)
            )

            // +1 dB (Core requirement)
            QuickStepButton(
                label = "+1 dB",
                enabled = canEdit,
                isPrimary = true,
                color = bandColor,
                onClick = { onNudge(+1f) },
                testTag = "simple_nudge_plus1_${type.name}",
                modifier = Modifier.weight(1.2f)
            )

            // +3 dB
            QuickStepButton(
                label = "+3",
                enabled = canEdit,
                onClick = { onNudge(+3f) },
                testTag = "simple_nudge_plus3_${type.name}",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun QuickStepButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
    color: Color = NeonCyan,
    testTag: String = ""
) {
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (enabled) {
                    if (isPrimary) color.copy(alpha = 0.2f) else StudioSurfaceVariant
                } else StudioBackground
            )
            .border(
                1.dp,
                if (enabled) {
                    if (isPrimary) color.copy(alpha = 0.6f) else StudioCardBorder
                } else Color.Transparent,
                RoundedCornerShape(10.dp)
            )
            .clickable(enabled = enabled) { onClick() }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) {
                if (isPrimary) color else TextSecondary
            } else TextDisabled,
            fontSize = if (isPrimary) 13.sp else 12.sp,
            fontWeight = if (isPrimary) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}
