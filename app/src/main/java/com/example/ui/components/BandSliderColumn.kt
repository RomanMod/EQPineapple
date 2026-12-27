package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EqBand
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioCardBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHighlight
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TextDisabled
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import kotlin.math.roundToInt

@Composable
fun BandSliderColumn(
    band: EqBand,
    bandIndex: Int,
    isEnabled: Boolean,
    isLocked: Boolean = false,
    onGainChanged: (Float) -> Unit,
    onNudge: (deltaDb: Float) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val canEdit = isEnabled && !isLocked
    val categoryColor = Color(band.category.colorHex)
    val isBoosted = band.gainDb > 0.05f
    val isCut = band.gainDb < -0.05f

    val badgeBgColor by animateColorAsState(
        targetValue = when {
            !isEnabled -> StudioSurfaceVariant
            isBoosted -> categoryColor.copy(alpha = 0.25f)
            isCut -> StudioSurfaceHighlight
            else -> StudioSurfaceVariant
        },
        label = "badgeBg"
    )

    val badgeTextColor by animateColorAsState(
        targetValue = when {
            !isEnabled -> TextDisabled
            isBoosted -> categoryColor
            isCut -> TextSecondary
            else -> TextSecondary
        },
        label = "badgeText"
    )

    Column(
        modifier = modifier
            .width(68.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(StudioSurface)
            .border(1.dp, if (isBoosted && isEnabled) categoryColor.copy(alpha = 0.4f) else StudioCardBorder, RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag("band_column_$bandIndex"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Frequency Label
        Text(
            text = band.label,
            color = if (isEnabled) TextPrimary else TextDisabled,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            textAlign = TextAlign.Center
        )

        // Category Tag
        Text(
            text = band.category.titleRu,
            color = if (isEnabled) categoryColor else TextDisabled,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Gain readout badge (tappable to reset to 0 dB)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(badgeBgColor)
                .clickable(enabled = canEdit) { onReset() }
                .padding(vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isEnabled) band.gainDisplay else "0 dB",
                color = badgeTextColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // +1 dB Nudge Button (accessible touch target 48dp min)
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (canEdit) StudioSurfaceVariant else StudioBackground)
                .border(1.dp, if (canEdit) categoryColor.copy(alpha = 0.5f) else StudioCardBorder, CircleShape)
                .clickable(enabled = canEdit) {
                    onNudge(+1f)
                }
                .testTag("nudge_plus_band_$bandIndex"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "+1",
                color = if (canEdit) categoryColor else TextDisabled,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Precision Vertical Slider Bar
        CustomVerticalSlider(
            value = band.gainDb,
            min = band.minDb,
            max = band.maxDb,
            enabled = isEnabled,
            isInteractive = canEdit,
            activeColor = categoryColor,
            onValueChange = onGainChanged,
            onDoubleTap = onReset,
            modifier = Modifier
                .width(44.dp)
                .height(140.dp)
                .testTag("vertical_slider_$bandIndex")
        )

        Spacer(modifier = Modifier.height(6.dp))

        // -1 dB Nudge Button (accessible touch target 48dp min)
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (canEdit) StudioSurfaceVariant else StudioBackground)
                .border(1.dp, if (canEdit) StudioCardBorder else Color.Transparent, CircleShape)
                .clickable(enabled = canEdit) {
                    onNudge(-1f)
                }
                .testTag("nudge_minus_band_$bandIndex"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "-1",
                color = if (canEdit) TextSecondary else TextDisabled,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

/**
 * Professional tactile vertical slider with 0 dB center notch, gradient fill, and double-tap reset.
 */
@Composable
private fun CustomVerticalSlider(
    value: Float,
    min: Float,
    max: Float,
    enabled: Boolean,
    isInteractive: Boolean = enabled,
    activeColor: Color,
    onValueChange: (Float) -> Unit,
    onDoubleTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    var heightPx by remember { mutableStateOf(1f) }

    Box(
        modifier = modifier
            .onGloballyPositioned { heightPx = it.size.height.toFloat() }
            .pointerInput(isInteractive, min, max) {
                if (!isInteractive) return@pointerInput
                detectTapGestures(
                    onDoubleTap = { onDoubleTap() },
                    onTap = { offset ->
                        val ratio = (1f - (offset.y / heightPx)).coerceIn(0f, 1f)
                        val newValue = min + ratio * (max - min)
                        val rounded = (newValue * 10f).roundToInt() / 10f
                        onValueChange(rounded)
                    }
                )
            }
            .pointerInput(isInteractive, min, max) {
                if (!isInteractive) return@pointerInput
                detectVerticalDragGestures { change, _ ->
                    val ratio = (1f - (change.position.y / heightPx)).coerceIn(0f, 1f)
                    val newValue = min + ratio * (max - min)
                    val rounded = (newValue * 10f).roundToInt() / 10f
                    onValueChange(rounded)
                    change.consume()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Track Background
        Box(
            modifier = Modifier
                .width(8.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(4.dp))
                .background(StudioBackground)
                .border(1.dp, StudioCardBorder, RoundedCornerShape(4.dp))
        )

        // Center 0 dB Reference Line
        Box(
            modifier = Modifier
                .width(20.dp)
                .height(2.dp)
                .background(if (enabled) TextTertiary else TextDisabled)
        )

        // Normalized progress (0 to 1, where 0.5 is 0 dB)
        val progress = ((value - min) / (max - min)).coerceIn(0f, 1f)

        // Active fill from center (0.5) to current thumb position
        val fillHeightRatio = kotlin.math.abs(progress - 0.5f)
        val isAboveZero = progress >= 0.5f

        val fillColor = if (enabled) {
            if (isAboveZero) activeColor else StudioSurfaceHighlight
        } else TextDisabled

        Box(
            modifier = Modifier
                .width(6.dp)
                .fillMaxHeight(fillHeightRatio)
                .align(if (isAboveZero) Alignment.Center else Alignment.Center)
                .clip(RoundedCornerShape(3.dp))
                .background(fillColor)
        )

        // Slider Thumb Pill
        val thumbOffsetRatio = 1f - progress // 0 at top (max), 1 at bottom (min)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = (thumbOffsetRatio * (140.dp.value - 16.dp.value)).dp)
                .size(width = 34.dp, height = 14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(if (enabled) activeColor else TextDisabled)
                .border(1.dp, StudioBackground, RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center
        ) {
            // Little grip line in thumb
            Box(
                modifier = Modifier
                    .width(10.dp)
                    .height(2.dp)
                    .background(StudioBackground.copy(alpha = 0.8f))
            )
        }
    }
}
