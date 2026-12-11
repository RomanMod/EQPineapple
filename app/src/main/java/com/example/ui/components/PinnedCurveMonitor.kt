package com.example.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EqBand
import com.example.ui.theme.ElectricViolet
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
import kotlin.math.ln

/**
 * Pinned read-only / touch-safe curve monitor that is fixed at the top of the screen.
 * Tapping and dragging on this monitor will NOT alter the curve, preventing accidental edits.
 * Dedicated "Рисовать волну (На весь экран)" button launches the full-screen interactive studio.
 */
@Composable
fun PinnedCurveMonitor(
    bands: List<EqBand>,
    isEnabled: Boolean,
    bandsCount: Int,
    minFreqHz: Float = 1f,
    maxFreqHz: Float = 32000f,
    rangeLabel: String = "1 Гц – 32 кГц",
    onOpenRangeSelector: (() -> Unit)? = null,
    onOpenFullScreenEditor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(StudioSurface)
            .border(1.dp, StudioCardBorder, RoundedCornerShape(16.dp))
            .padding(12.dp)
            .testTag("pinned_curve_monitor"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Top Toolbar: Status & Clean Single-Line Launch Button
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
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (isEnabled) NeonCyan else TextDisabled)
                )

                Text(
                    text = "АЧХ ЭКВАЛАЙЗЕРА",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    maxLines = 1
                )

                // Range chip
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(NeonCyan.copy(alpha = 0.12f))
                        .border(0.8.dp, NeonCyan.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                        .clickable { onOpenRangeSelector?.invoke() }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "$rangeLabel ▾",
                        color = NeonCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            // Compact, elegant Single-Line Action Button
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(NeonCyan.copy(alpha = 0.18f))
                    .border(1.dp, NeonCyan.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                    .clickable { onOpenFullScreenEditor() }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("open_fullscreen_curve_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Draw,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Рисовать ⛶",
                        color = NeonCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // The Frequency Curve Display (Completely touch-safe: read-only Canvas)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(StudioBackground)
                .border(1.dp, StudioCardBorder, RoundedCornerShape(12.dp))
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                val canvasWidth = size.width
                val canvasHeight = size.height
                val zeroY = canvasHeight / 2f

                // Grid lines (-12dB, 0dB, +12dB)
                val dbSteps = listOf(12, 0, -12)
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)

                dbSteps.forEach { db ->
                    val y = zeroY - (db / 15f) * (canvasHeight / 2f)
                    val isZero = db == 0
                    drawLine(
                        color = if (isZero) StudioCardBorder else Color(0xFF161E2E),
                        start = Offset(0f, y),
                        end = Offset(canvasWidth, y),
                        strokeWidth = if (isZero) 1.2f else 1f,
                        pathEffect = if (isZero) null else dashEffect
                    )

                    drawText(
                        textMeasurer = textMeasurer,
                        text = if (db > 0) "+$db" else "$db",
                        topLeft = Offset(canvasWidth - 36f, y - 8f),
                        style = TextStyle(color = TextTertiary, fontSize = 8.sp)
                    )
                }

                // Dynamic Vertical Frequency Grid
                val minLog = ln(minFreqHz.toDouble().coerceAtLeast(1.0))
                val maxLog = ln(maxFreqHz.toDouble().coerceAtLeast(minFreqHz.toDouble() + 10.0))

                val gridFractions = listOf(0.0f, 0.25f, 0.5f, 0.75f, 1.0f)
                gridFractions.forEach { fraction ->
                    val x = fraction * canvasWidth
                    val fLog = minLog + fraction * (maxLog - minLog)
                    val freq = kotlin.math.exp(fLog).toFloat()
                    val label = when {
                        freq < 1000f -> "${freq.toInt()}Hz"
                        freq % 1000f == 0f -> "${(freq / 1000f).toInt()}k"
                        else -> "${Math.round(freq / 100f) / 10f}k"
                    }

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
                        topLeft = Offset((x - 12f).coerceIn(0f, canvasWidth - 28f), canvasHeight - 12f),
                        style = TextStyle(color = TextTertiary, fontSize = 7.sp)
                    )
                }

                if (bands.isEmpty()) return@Canvas

                // Build Spline Curve Points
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

                            val cp1x = p1.x + (p2.x - p0.x) / 6f
                            val cp1y = p1.y + (p2.y - p0.y) / 6f
                            val cp2x = p2.x - (p3.x - p1.x) / 6f
                            val cp2y = p2.y - (p3.y - p1.y) / 6f

                            cubicTo(cp1x, cp1y, cp2x, cp2y, p2.x, p2.y)
                        }
                    }
                }

                // Fill gradient under curve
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
                        activeColorPrimary.copy(alpha = if (isEnabled) 0.35f else 0.08f),
                        activeColorSecondary.copy(alpha = if (isEnabled) 0.12f else 0.03f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = canvasHeight
                )

                drawPath(path = fillPath, brush = gradientBrush)

                // Glowing curve line
                drawPath(
                    path = curvePath,
                    color = activeColorPrimary,
                    style = Stroke(width = if (isEnabled) 2.5.dp.toPx() else 1.2.dp.toPx())
                )
            }

            // Subtle Touch-Protected overlay chip
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(StudioSurface.copy(alpha = 0.85f))
                    .border(0.5.dp, StudioCardBorder, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = TextTertiary,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = "Защита от касаний",
                        color = TextTertiary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
