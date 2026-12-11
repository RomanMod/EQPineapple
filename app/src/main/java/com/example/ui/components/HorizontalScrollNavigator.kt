package com.example.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.LastPage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioCardBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHighlight
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Ergonomic wide horizontal scroll strip for navigating 16 and 40 frequency bands
 * without accidentally touching or moving the sliders.
 * Smoothly drags all the way from 1 Hz to 32 kHz.
 */
@Composable
fun HorizontalScrollNavigator(
    scrollState: ScrollState,
    totalBandsCount: Int,
    minFreqHz: Float = 1f,
    maxFreqHz: Float = 32000f,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    val density = LocalDensity.current
    val thumbWidthDp = 64.dp
    val thumbWidthPx = with(density) { thumbWidthDp.toPx() }

    val maxScroll = scrollState.maxValue
    val currentScroll = scrollState.value
    val scrollFraction = if (maxScroll > 0) (currentScroll.toFloat() / maxScroll).coerceIn(0f, 1f) else 0f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(StudioSurface)
            .border(1.dp, StudioCardBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("horizontal_scroll_navigator"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Row 1: Header with hint and Left/Right navigation buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SwapHoriz,
                    contentDescription = null,
                    tint = NeonCyan,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Полоса навигации ($totalBandsCount полос)",
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Quick Arrow Step Buttons: [ |< ] [ < ] [ > ] [ >| ]
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Jump to Start (1 Hz)
                Box(
                    modifier = Modifier
                        .size(width = 30.dp, height = 28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioSurfaceVariant)
                        .clickable {
                            coroutineScope.launch {
                                scrollState.animateScrollTo(0)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.FirstPage,
                        contentDescription = "В начало (1 Гц)",
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                // Step Left
                Box(
                    modifier = Modifier
                        .size(width = 30.dp, height = 28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioSurfaceVariant)
                        .clickable {
                            coroutineScope.launch {
                                scrollState.animateScrollTo((scrollState.value - 260).coerceAtLeast(0))
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronLeft,
                        contentDescription = "Шаг влево",
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                // Step Right
                Box(
                    modifier = Modifier
                        .size(width = 30.dp, height = 28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioSurfaceVariant)
                        .clickable {
                            coroutineScope.launch {
                                scrollState.animateScrollTo((scrollState.value + 260).coerceAtMost(scrollState.maxValue))
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Шаг вправо",
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                // Jump to End (32 kHz)
                Box(
                    modifier = Modifier
                        .size(width = 30.dp, height = 28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioSurfaceVariant)
                        .clickable {
                            coroutineScope.launch {
                                scrollState.animateScrollTo(scrollState.maxValue)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.LastPage,
                        contentDescription = "В конец (32 кГц)",
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Row 2: Wide Interactive Drag Track with precision thumb mapping
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(StudioBackground)
                .border(1.dp, StudioCardBorder, RoundedCornerShape(17.dp))
                .onGloballyPositioned { trackWidthPx = it.size.width.toFloat() }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            if (trackWidthPx > thumbWidthPx && scrollState.maxValue > 0) {
                                val travelRangePx = trackWidthPx - thumbWidthPx
                                val targetX = (offset.x - thumbWidthPx / 2f).coerceIn(0f, travelRangePx)
                                val fraction = targetX / travelRangePx
                                val targetScroll = (fraction * scrollState.maxValue).roundToInt().coerceIn(0, scrollState.maxValue)
                                coroutineScope.launch {
                                    scrollState.scrollTo(targetScroll)
                                }
                            }
                        },
                        onDrag = { change, _ ->
                            if (trackWidthPx > thumbWidthPx && scrollState.maxValue > 0) {
                                val travelRangePx = trackWidthPx - thumbWidthPx
                                val targetX = (change.position.x - thumbWidthPx / 2f).coerceIn(0f, travelRangePx)
                                val fraction = targetX / travelRangePx
                                val targetScroll = (fraction * scrollState.maxValue).roundToInt().coerceIn(0, scrollState.maxValue)
                                coroutineScope.launch {
                                    scrollState.scrollTo(targetScroll)
                                }
                            }
                            change.consume()
                        }
                    )
                },
            contentAlignment = Alignment.CenterStart
        ) {
            val maxOffsetDp = (maxWidth - thumbWidthDp).coerceAtLeast(0.dp)
            val thumbOffsetDp = maxOffsetDp * scrollFraction

            // Center guide line inside track groove
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(2.dp)
                    .background(StudioSurfaceHighlight, RoundedCornerShape(1.dp))
            )

            // Wide Glowing Thumb Slider Pill - completely clear of text, smooth cyan glow
            Box(
                modifier = Modifier
                    .offset(x = thumbOffsetDp)
                    .width(thumbWidthDp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(NeonCyan)
                    .border(1.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(width = 3.dp, height = 12.dp).background(StudioBackground.copy(alpha = 0.8f), CircleShape))
                    Box(modifier = Modifier.size(width = 3.dp, height = 12.dp).background(StudioBackground.copy(alpha = 0.8f), CircleShape))
                    Box(modifier = Modifier.size(width = 3.dp, height = 12.dp).background(StudioBackground.copy(alpha = 0.8f), CircleShape))
                }
            }
        }

        // Dedicated Frequency Scale Row (Cleanly placed below the track, never overlapped)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = formatFreqShort(minFreqHz), color = TextTertiary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            Text(text = formatMidFreq(minFreqHz, maxFreqHz, 0.25f), color = TextTertiary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            Text(text = formatMidFreq(minFreqHz, maxFreqHz, 0.5f), color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Text(text = formatMidFreq(minFreqHz, maxFreqHz, 0.75f), color = TextTertiary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            Text(text = formatFreqShort(maxFreqHz), color = TextTertiary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
        }

        // Row 3: Quick Jump Pills by Category - Direct instant jump to any frequency zone
        // HORIZONTALLY SCROLLABLE: Never squishes pills into vertical text columns
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val categories = getCategoriesForRange(minFreqHz, maxFreqHz)

            categories.forEach { (title, fraction) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (fraction == 1.0f) NeonCyan.copy(alpha = 0.15f) else StudioSurfaceVariant)
                        .border(
                            1.dp,
                            if (fraction == 1.0f) NeonCyan.copy(alpha = 0.5f) else StudioCardBorder,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable {
                            coroutineScope.launch {
                                if (fraction >= 1.0f) {
                                    scrollState.animateScrollTo(scrollState.maxValue)
                                } else {
                                    scrollState.animateScrollTo((fraction * scrollState.maxValue).roundToInt())
                                }
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = if (fraction == 1.0f) NeonCyan else TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

private fun formatFreqShort(freq: Float): String {
    return when {
        freq < 1000f -> "${freq.toInt()} Гц"
        freq % 1000f == 0f -> "${(freq / 1000f).toInt()} кГц"
        else -> {
            val inK = freq / 1000f
            val formatted = Math.round(inK * 10f) / 10f
            "${formatted} кГц"
        }
    }
}

private fun formatMidFreq(minHz: Float, maxHz: Float, fraction: Float): String {
    val minLog = kotlin.math.ln(minHz.toDouble().coerceAtLeast(1.0))
    val maxLog = kotlin.math.ln(maxHz.toDouble().coerceAtLeast(minHz.toDouble() + 10.0))
    val midLog = minLog + fraction * (maxLog - minLog)
    val freq = kotlin.math.exp(midLog).toFloat()
    return formatFreqShort(freq)
}

private fun getCategoriesForRange(minHz: Float, maxHz: Float): List<Pair<String, Float>> {
    val result = mutableListOf<Pair<String, Float>>()

    val startLabel = if (minHz <= 5f) "Инфра (${minHz.toInt()}Hz)" else "Старт (${formatFreqShort(minHz)})"
    result.add(Pair(startLabel, 0.0f))

    if (minHz <= 40f && maxHz >= 80f) {
        result.add(Pair("Саб (60Hz)", 0.2f))
    }
    if (minHz <= 160f && maxHz >= 350f) {
        result.add(Pair("Бас (250Hz)", 0.4f))
    }
    if (minHz <= 600f && maxHz >= 1800f) {
        result.add(Pair("СЧ (1kHz)", 0.6f))
    }
    if (minHz <= 4000f && maxHz >= 10000f) {
        result.add(Pair("ВЧ (8kHz)", 0.8f))
    }

    result.add(Pair("${formatFreqShort(maxHz)} (End)", 1.0f))
    return result
}
