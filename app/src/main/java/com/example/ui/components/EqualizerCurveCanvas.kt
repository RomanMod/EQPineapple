package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EqBand
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioCardBorder
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import kotlin.math.ln
import kotlin.math.roundToInt

@Composable
fun EqualizerCurveCanvas(
    bands: List<EqBand>,
    isEnabled: Boolean,
    isTestPlaying: Boolean,
    onBandGainChanged: (bandIndex: Int, gainDb: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val currentBandsState = rememberUpdatedState(bands)
    val currentIsEnabledState = rememberUpdatedState(isEnabled)
    val currentOnBandGainChangedState = rememberUpdatedState(onBandGainChanged)

    // Subtle wave animation when test audio is playing
    val waveAnimation = remember { Animatable(0f) }
    LaunchedEffect(isTestPlaying) {
        if (isTestPlaying) {
            waveAnimation.animateTo(
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(2000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                )
            )
        } else {
            waveAnimation.snapTo(0f)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(200.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(StudioBackground)
            .testTag("eq_curve_canvas")
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!currentIsEnabledState.value) return@awaitEachGesture
                        down.consume()

                        fun updateForPos(pos: Offset) {
                            val width = size.width
                            val height = size.height
                            if (width <= 0f || height <= 0f) return
                            val minLog = ln(1.0)
                            val maxLog = ln(32000.0)

                            var closestIndex = -1
                            var minDist = Float.MAX_VALUE
                            currentBandsState.value.forEachIndexed { index, band ->
                                val bandLog = ln(band.freqHz.toDouble())
                                val x = (((bandLog - minLog) / (maxLog - minLog)) * width).toFloat()
                                val dist = kotlin.math.abs(x - pos.x)
                                if (dist < minDist) {
                                    minDist = dist
                                    closestIndex = index
                                }
                            }

                            if (closestIndex != -1 && minDist < 90f) {
                                val zeroY = height / 2f
                                val maxGain = 15f
                                val gain = ((zeroY - pos.y) / (height / 2f) * maxGain).coerceIn(-15f, 15f)
                                currentOnBandGainChangedState.value(closestIndex, (gain * 10f).roundToInt() / 10f)
                            }
                        }

                        updateForPos(down.position)

                        while (true) {
                            val event = awaitPointerEvent()
                            val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!pointer.pressed) break
                            updateForPos(pointer.position)
                            pointer.consume()
                        }
                    }
                }
        ) {
            val canvasWidth = size.width
            val canvasHeight = size.height
            val zeroY = canvasHeight / 2f

            // 1. Draw Grid lines and dB markers
            val dbSteps = listOf(12, 6, 0, -6, -12)
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

            dbSteps.forEach { db ->
                val y = zeroY - (db / 15f) * (canvasHeight / 2f)
                val isZero = db == 0
                val lineColor = if (isZero) StudioCardBorder else Color(0xFF19202F)
                val strokeWidth = if (isZero) 1.5f else 1f

                drawLine(
                    color = lineColor,
                    start = Offset(0f, y),
                    end = Offset(canvasWidth, y),
                    strokeWidth = strokeWidth,
                    pathEffect = if (isZero) null else dashEffect
                )

                // Label on the right
                val label = if (db > 0) "+$db" else "$db"
                drawText(
                    textMeasurer = textMeasurer,
                    text = label,
                    topLeft = Offset(canvasWidth - 32f, y - 12f),
                    style = TextStyle(
                        color = if (isZero) TextSecondary else TextTertiary,
                        fontSize = 9.sp
                    )
                )
            }

            // Frequency vertical grid lines (1Hz, 10Hz, 100Hz, 1kHz, 10kHz, 32kHz)
            val freqMarkers = listOf(
                1f to "1Hz",
                10f to "10Hz",
                100f to "100Hz",
                1000f to "1kHz",
                10000f to "10kHz",
                32000f to "32kHz"
            )
            val minLog = ln(1.0)
            val maxLog = ln(32000.0)

            freqMarkers.forEach { (freq, label) ->
                val fLog = ln(freq.toDouble())
                val x = (((fLog - minLog) / (maxLog - minLog)) * canvasWidth).toFloat()

                drawLine(
                    color = Color(0xFF161E2E),
                    start = Offset(x, 0f),
                    end = Offset(x, canvasHeight),
                    strokeWidth = 1f,
                    pathEffect = dashEffect
                )

                drawText(
                    textMeasurer = textMeasurer,
                    text = label,
                    topLeft = Offset((x - 14f).coerceAtLeast(0f), canvasHeight - 16f),
                    style = TextStyle(
                        color = TextTertiary,
                        fontSize = 8.sp
                    )
                )
            }

            if (bands.isEmpty()) return@Canvas

            // 2. Build spline curve path across the 16 bands
            val points = bands.map { band ->
                val bandLog = ln(band.freqHz.toDouble())
                val x = (((bandLog - minLog) / (maxLog - minLog)) * canvasWidth).toFloat()
                val gain = if (isEnabled) band.gainDb else 0f
                val y = zeroY - (gain / 15f) * (canvasHeight / 2f)
                Offset(x, y)
            }

            val curvePath = Path().apply {
                if (points.isNotEmpty()) {
                    moveTo(points[0].x, points[0].y)
                    for (i in 0 until points.size - 1) {
                        val p0 = if (i > 0) points[i - 1] else points[i]
                        val p1 = points[i]
                        val p2 = points[i + 1]
                        val p3 = if (i + 2 < points.size) points[i + 2] else p2

                        // Catmull-Rom to Cubic Bezier conversion
                        val cp1x = p1.x + (p2.x - p0.x) / 6f
                        val cp1y = p1.y + (p2.y - p0.y) / 6f
                        val cp2x = p2.x - (p3.x - p1.x) / 6f
                        val cp2y = p2.y - (p3.y - p1.y) / 6f

                        cubicTo(cp1x, cp1y, cp2x, cp2y, p2.x, p2.y)
                    }
                }
            }

            // Fill gradient under curve to zeroY
            val fillPath = Path().apply {
                addPath(curvePath)
                lineTo(points.last().x, zeroY)
                lineTo(points.first().x, zeroY)
                close()
            }

            val activeColorPrimary = if (isEnabled) NeonCyan else Color.Gray
            val activeColorSecondary = if (isEnabled) ElectricViolet else Color.DarkGray

            val gradientBrush = Brush.verticalGradient(
                colors = listOf(
                    activeColorPrimary.copy(alpha = if (isEnabled) 0.35f else 0.1f),
                    activeColorSecondary.copy(alpha = if (isEnabled) 0.15f else 0.05f),
                    Color.Transparent
                ),
                startY = 0f,
                endY = canvasHeight
            )

            drawPath(path = fillPath, brush = gradientBrush)

            // Draw glowing curve stroke
            drawPath(
                path = curvePath,
                color = activeColorPrimary,
                style = Stroke(width = if (isEnabled) 3.dp.toPx() else 1.5.dp.toPx())
            )

            // 3. Draw nodes for each band
            points.forEachIndexed { index, point ->
                val band = bands[index]
                val nodeColor = Color(band.category.colorHex)

                // Halo glow
                if (isEnabled && kotlin.math.abs(band.gainDb) > 0.1f) {
                    drawCircle(
                        color = nodeColor.copy(alpha = 0.35f),
                        radius = 8.dp.toPx(),
                        center = point
                    )
                }

                // Node center
                drawCircle(
                    color = if (isEnabled) nodeColor else Color.Gray,
                    radius = 4.dp.toPx(),
                    center = point
                )
                drawCircle(
                    color = StudioBackground,
                    radius = 1.8.dp.toPx(),
                    center = point
                )
            }
        }
    }
}
