package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.EqBand
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioAmber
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
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun FullScreenCurveEditorDialog(
    initialBands: List<EqBand>,
    minFreqHz: Float = 1f,
    maxFreqHz: Float = 32000f,
    rangeLabel: String = "1 Гц – 32 кГц",
    onApply: (List<EqBand>) -> Unit,
    onDismiss: () -> Unit
) {
    var workingBands by remember { mutableStateOf(initialBands) }
    var touchPoint by remember { mutableStateOf<Offset?>(null) }
    var currentTouchFreqHz by remember { mutableStateOf<Float?>(null) }
    var currentTouchGainDb by remember { mutableStateOf<Float?>(null) }

    val currentBandsState = rememberUpdatedState(workingBands)
    val textMeasurer = rememberTextMeasurer()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(StudioBackground)
                .testTag("fullscreen_curve_editor_dialog"),
            color = StudioBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Top Action Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Студийный редактор волны АЧХ",
                            color = TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Диапазон: $rangeLabel • Ведите пальцем по экрану",
                            color = NeonCyan,
                            fontSize = 12.sp
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(StudioSurfaceVariant)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Закрыть",
                                tint = TextSecondary
                            )
                        }
                    }
                }

                // Status info bar under finger
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioSurface)
                        .border(1.dp, StudioCardBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val freqStr = currentTouchFreqHz?.let { f ->
                        if (f < 1000f) "${f.toInt()} Гц" else "${(Math.round(f / 100f) / 10f)} кГц"
                    } ?: "Ведите пальцем"

                    val gainStr = currentTouchGainDb?.let { g ->
                        val rounded = (g * 10f).roundToInt() / 10f
                        if (rounded > 0f) "+$rounded dB" else "$rounded dB"
                    } ?: "±0.0 dB"

                    Text(text = "Точка: $freqStr", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Усиление: $gainStr",
                        color = if ((currentTouchGainDb ?: 0f) > 0f) StudioAmber else NeonCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Giant Full-Screen Interactive Drawing Canvas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(StudioSurface)
                        .border(1.5.dp, StudioCardBorder, RoundedCornerShape(16.dp))
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    var inFlightBands = currentBandsState.value
                                    var prevPos = down.position
                                    touchPoint = prevPos

                                    inFlightBands = applyStrokeToBands(
                                        prev = prevPos,
                                        curr = prevPos,
                                        width = size.width.toFloat(),
                                        height = size.height.toFloat(),
                                        minFreqHz = minFreqHz,
                                        maxFreqHz = maxFreqHz,
                                        bands = inFlightBands,
                                        onInfoUpdate = { freq, gain ->
                                            currentTouchFreqHz = freq
                                            currentTouchGainDb = gain
                                        }
                                    )
                                    workingBands = inFlightBands

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!pointer.pressed) break

                                        val currentPos = pointer.position
                                        touchPoint = currentPos

                                        inFlightBands = applyStrokeToBands(
                                            prev = prevPos,
                                            curr = currentPos,
                                            width = size.width.toFloat(),
                                            height = size.height.toFloat(),
                                            minFreqHz = minFreqHz,
                                            maxFreqHz = maxFreqHz,
                                            bands = inFlightBands,
                                            onInfoUpdate = { freq, gain ->
                                                currentTouchFreqHz = freq
                                                currentTouchGainDb = gain
                                            }
                                        )
                                        workingBands = inFlightBands
                                        prevPos = currentPos
                                        pointer.consume()
                                    }

                                    touchPoint = null
                                }
                            }
                    ) {
                        val canvasWidth = size.width
                        val canvasHeight = size.height
                        val zeroY = canvasHeight / 2f
                        val minLog = ln(minFreqHz.toDouble().coerceAtLeast(1.0))
                        val maxLog = ln(maxFreqHz.toDouble().coerceAtLeast(minFreqHz.toDouble() + 10.0))

                        // Draw Grid lines (+15, +12, +9, +6, +3, 0, -3, -6, -9, -12, -15)
                        val dbSteps = listOf(15, 12, 9, 6, 3, 0, -3, -6, -9, -12, -15)
                        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                        dbSteps.forEach { db ->
                            val y = zeroY - (db / 15f) * (canvasHeight / 2f)
                            val isZero = db == 0
                            val lineColor = if (isZero) StudioCardBorder else Color(0xFF141C29)
                            drawLine(
                                color = lineColor,
                                start = Offset(0f, y),
                                end = Offset(canvasWidth, y),
                                strokeWidth = if (isZero) 1.5f else 1f,
                                pathEffect = if (isZero) null else dashEffect
                            )

                            drawText(
                                textMeasurer = textMeasurer,
                                text = if (db > 0) "+$db dB" else "$db dB",
                                topLeft = Offset(canvasWidth - 42f, y - 10f),
                                style = TextStyle(color = if (isZero) TextSecondary else TextTertiary, fontSize = 9.sp)
                            )
                        }

                        // Dynamic frequency markers according to selected range
                        val markerFractions = listOf(0.0f, 0.16f, 0.33f, 0.5f, 0.67f, 0.83f, 1.0f)
                        markerFractions.forEach { frac ->
                            val fLog = minLog + frac * (maxLog - minLog)
                            val freq = exp(fLog).toFloat()
                            val label = when {
                                freq < 1000f -> "${freq.toInt()} Hz"
                                freq % 1000f == 0f -> "${(freq / 1000f).toInt()}k"
                                else -> "${Math.round(freq / 100f) / 10f}k"
                            }
                            val x = frac * canvasWidth

                            drawLine(
                                color = Color(0xFF141C29),
                                start = Offset(x, 0f),
                                end = Offset(x, canvasHeight),
                                strokeWidth = 1f,
                                pathEffect = dashEffect
                            )

                            drawText(
                                textMeasurer = textMeasurer,
                                text = label,
                                topLeft = Offset((x - 14f).coerceIn(0f, canvasWidth - 36f), canvasHeight - 16f),
                                style = TextStyle(color = TextTertiary, fontSize = 9.sp)
                            )
                        }

                        // Spline Path
                        val points = workingBands.map { band ->
                            val bandLog = ln(band.freqHz.toDouble())
                            val x = (((bandLog - minLog) / (maxLog - minLog)) * canvasWidth).toFloat()
                            val y = zeroY - (band.gainDb / 15f) * (canvasHeight / 2f)
                            Offset(x, y)
                        }

                        if (points.isNotEmpty()) {
                            val curvePath = Path().apply {
                                moveTo(points[0].x, points[0].y)
                                for (i in 0 until points.size - 1) {
                                    val p0 = if (i > 0) points[i - 1] else points[i]
                                    val p1 = points[i]
                                    val p2 = points[i + 1]
                                    val p3 = if (i + 2 < points.size) points[i + 2] else p2

                                    val cp1x = p1.x + (p2.x - p0.x) / 6f
                                    val cp1y = p1.y + (p2.y - p0.y) / 6f
                                    val cp2x = p2.x - (p3.x - p1.x) / 6f
                                    val cp2y = p2.y - (p3.y - p1.y) / 6f

                                    cubicTo(cp1x, cp1y, cp2x, cp2y, p2.x, p2.y)
                                }
                            }

                            val fillPath = Path().apply {
                                addPath(curvePath)
                                lineTo(points.last().x, zeroY)
                                lineTo(points.first().x, zeroY)
                                close()
                            }

                            val gradientBrush = Brush.verticalGradient(
                                colors = listOf(
                                    NeonCyan.copy(alpha = 0.4f),
                                    ElectricViolet.copy(alpha = 0.15f),
                                    Color.Transparent
                                ),
                                startY = 0f,
                                endY = canvasHeight
                            )

                            drawPath(path = fillPath, brush = gradientBrush)
                            drawPath(path = curvePath, color = NeonCyan, style = Stroke(width = 3.5.dp.toPx()))

                            // Draw nodes
                            points.forEachIndexed { index, pt ->
                                val band = workingBands[index]
                                val nodeColor = Color(band.category.colorHex)
                                drawCircle(color = nodeColor, radius = 4.dp.toPx(), center = pt)
                            }
                        }

                        // Finger cursor indicator
                        touchPoint?.let { pt ->
                            drawCircle(
                                color = NeonCyan.copy(alpha = 0.3f),
                                radius = 24.dp.toPx(),
                                center = pt
                            )
                            drawCircle(
                                color = NeonCyan,
                                radius = 6.dp.toPx(),
                                center = pt
                            )
                        }
                    }
                }

                // Bottom Tools: Reset to Flat, Smooth Wave, Apply
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Reset Flat Button
                        OutlinedButton(
                            onClick = {
                                workingBands = workingBands.map { it.copy(gainDb = 0f) }
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("В 0 dB", fontSize = 12.sp)
                        }

                        // Smooth Button (moving average)
                        OutlinedButton(
                            onClick = {
                                workingBands = smoothBandsList(workingBands)
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Сгладить", fontSize = 12.sp)
                        }
                    }

                    // Apply Button
                    Button(
                        onClick = {
                            onApply(workingBands)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCyan,
                            contentColor = StudioBackground
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Применить волну", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

/**
 * Smooth continuous wave sculpting algorithm:
 * Directly maps finger drag motion across all frequency bands without skipping.
 * Linear interpolation ensures fast continuous strokes set every band traversed.
 */
private fun applyStrokeToBands(
    prev: Offset,
    curr: Offset,
    width: Float,
    height: Float,
    minFreqHz: Float = 1f,
    maxFreqHz: Float = 32000f,
    bands: List<EqBand>,
    onInfoUpdate: (Float, Float) -> Unit
): List<EqBand> {
    if (width <= 0f || height <= 0f || bands.isEmpty()) return bands

    val minLog = ln(minFreqHz.toDouble().coerceAtLeast(1.0))
    val maxLog = ln(maxFreqHz.toDouble().coerceAtLeast(minFreqHz.toDouble() + 10.0))
    val zeroY = height / 2f
    val halfHeight = height / 2f

    val clampedCurrX = curr.x.coerceIn(0f, width)
    val clampedCurrY = curr.y.coerceIn(0f, height)
    val clampedPrevX = prev.x.coerceIn(0f, width)
    val clampedPrevY = prev.y.coerceIn(0f, height)

    val touchLog = minLog + (clampedCurrX / width) * (maxLog - minLog)
    val touchFreqHz = exp(touchLog).toFloat()
    val touchGain = ((zeroY - clampedCurrY) / halfHeight * 15f).coerceIn(-15f, 15f)
    val roundedTouchGain = (touchGain * 10f).roundToInt() / 10f
    onInfoUpdate(touchFreqHz, roundedTouchGain)

    val minX = minOf(clampedPrevX, clampedCurrX)
    val maxX = maxOf(clampedPrevX, clampedCurrX)

    // Dynamic influence zone around band: proportional to band spacing
    val avgBandSpacingPx = width / bands.size.toFloat()
    val influencePx = (avgBandSpacingPx * 1.15f).coerceAtLeast(24f)

    return bands.map { band ->
        val bandLog = ln(band.freqHz.toDouble())
        val bandX = (((bandLog - minLog) / (maxLog - minLog)) * width).toFloat()

        if (bandX in minX..maxX) {
            // Finger swept directly over this band between prev and curr
            val t = if (maxX > minX) ((bandX - clampedPrevX) / (clampedCurrX - clampedPrevX)).coerceIn(0f, 1f) else 1f
            val segY = clampedPrevY + t * (clampedCurrY - clampedPrevY)
            val segGain = ((zeroY - segY) / halfHeight * 15f).coerceIn(-15f, 15f)
            val roundedGain = (segGain * 10f).roundToInt() / 10f
            band.copy(gainDb = roundedGain)
        } else {
            // Check distance to current and previous finger positions
            val distToCurr = abs(bandX - clampedCurrX)
            val distToPrev = abs(bandX - clampedPrevX)
            val minDist = minOf(distToCurr, distToPrev)

            if (minDist < influencePx) {
                val weight = (1f - (minDist / influencePx)).coerceIn(0f, 1f)
                val newGain = band.gainDb + weight * (roundedTouchGain - band.gainDb)
                val clamped = ((newGain * 10f).roundToInt() / 10f).coerceIn(-15f, 15f)
                band.copy(gainDb = clamped)
            } else {
                band
            }
        }
    }
}

/**
 * 3-point moving average filter to smooth any jagged bumps in the curve.
 */
private fun smoothBandsList(bands: List<EqBand>): List<EqBand> {
    if (bands.size < 3) return bands
    return bands.mapIndexed { index, band ->
        val smoothed = when (index) {
            0 -> (bands[0].gainDb * 2f + bands[1].gainDb) / 3f
            bands.size - 1 -> (bands[bands.size - 2].gainDb + bands[bands.size - 1].gainDb * 2f) / 3f
            else -> (bands[index - 1].gainDb + bands[index].gainDb * 2f + bands[index + 1].gainDb) / 4f
        }
        band.copy(gainDb = ((smoothed * 10f).roundToInt() / 10f).coerceIn(-15f, 15f))
    }
}
