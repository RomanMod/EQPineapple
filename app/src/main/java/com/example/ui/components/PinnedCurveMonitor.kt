package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EqBand
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioCardBorder
import com.example.ui.theme.StudioRed
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHighlight
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TextDisabled
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import kotlin.math.ln
import kotlin.math.roundToInt

private const val MIN_MONITOR_HEIGHT_DP = 56f
private const val MAX_MONITOR_HEIGHT_DP = 240f
private const val DEFAULT_MONITOR_HEIGHT_DP = 130f

/**
 * Resizable and pinnable read-only curve monitor.
 * Users can unpin it so it scrolls with the screen, collapse/expand it via chevron,
 * or drag the bottom handle vertically to shrink/grow its height smoothly.
 */
@Composable
fun PinnedCurveMonitor(
    bands: List<EqBand>,
    isEnabled: Boolean,
    bandsCount: Int,
    minFreqHz: Float = 1f,
    maxFreqHz: Float = 32000f,
    rangeLabel: String = "1 Гц – 32 кГц",
    isPinned: Boolean = false,
    isCollapsed: Boolean = false,
    isLocked: Boolean = false,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    heightDp: Float = DEFAULT_MONITOR_HEIGHT_DP,
    masterGainDb: Float = 0f,
    onMasterGainChanged: ((Float) -> Unit)? = null,
    onNudgeMasterGain: ((Float) -> Unit)? = null,
    onResetMasterGain: (() -> Unit)? = null,
    onUndo: (() -> Unit)? = null,
    onRedo: (() -> Unit)? = null,
    onToggleLock: (() -> Unit)? = null,
    onTogglePin: (() -> Unit)? = null,
    onToggleCollapse: (() -> Unit)? = null,
    onHeightChanged: ((Float) -> Unit)? = null,
    onOpenRangeSelector: (() -> Unit)? = null,
    onOpenFullScreenEditor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    var isDraggingHandle by remember { mutableStateOf(false) }
    var dragHeightDp by remember(heightDp) { mutableFloatStateOf(heightDp) }
    val latestOnHeightChanged by rememberUpdatedState(onHeightChanged)

    val displayedHeightDp = if (isDraggingHandle) dragHeightDp else heightDp
    val isCompactHeight = displayedHeightDp < 84f

    val borderColor = when {
        isDraggingHandle -> NeonCyan.copy(alpha = 0.7f)
        isLocked -> StudioAmber.copy(alpha = 0.65f)
        else -> StudioCardBorder
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(StudioSurface)
            .border(
                width = 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(
                start = 10.dp,
                end = 10.dp,
                top = 6.dp,
                bottom = if (isCollapsed) 8.dp else 4.dp
            )
            .testTag("pinned_curve_monitor"),
        verticalArrangement = Arrangement.spacedBy(if (isCollapsed && onMasterGainChanged == null) 0.dp else 4.dp)
    ) {
        // Single Compact Icon Toolbar: [●] [↶] [↷]  ...  [✎] [📌] [▴]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Status dot + Undo/Redo icon-only buttons
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .padding(start = 2.dp, end = 6.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                !isEnabled -> TextDisabled
                                isLocked -> StudioAmber
                                else -> NeonCyan
                            }
                        )
                )

                if (onUndo != null) {
                    val undoEnabled = canUndo && !isLocked
                    MonitorIconButton(
                        icon = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Назад",
                        tint = if (undoEnabled) NeonCyan else TextDisabled,
                        containerColor = if (undoEnabled) NeonCyan.copy(alpha = 0.14f) else StudioSurfaceVariant,
                        borderColor = if (undoEnabled) NeonCyan.copy(alpha = 0.55f) else StudioCardBorder,
                        enabled = undoEnabled,
                        onClick = onUndo,
                        testTag = "undo_eq_button"
                    )
                }

                if (onRedo != null) {
                    val redoEnabled = canRedo && !isLocked
                    MonitorIconButton(
                        icon = Icons.AutoMirrored.Filled.Redo,
                        contentDescription = "Вперёд",
                        tint = if (redoEnabled) NeonCyan else TextDisabled,
                        containerColor = if (redoEnabled) NeonCyan.copy(alpha = 0.14f) else StudioSurfaceVariant,
                        borderColor = if (redoEnabled) NeonCyan.copy(alpha = 0.55f) else StudioCardBorder,
                        enabled = redoEnabled,
                        onClick = onRedo,
                        testTag = "redo_eq_button"
                    )
                }
            }

            // Right: Draw (icon-only), Pin, Collapse
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                MonitorIconButton(
                    icon = Icons.Default.Draw,
                    contentDescription = "Рисовать кривую",
                    tint = if (isLocked) TextDisabled else NeonCyan,
                    containerColor = if (isLocked) StudioSurfaceVariant else NeonCyan.copy(alpha = 0.16f),
                    borderColor = if (isLocked) StudioCardBorder else NeonCyan.copy(alpha = 0.75f),
                    enabled = !isLocked,
                    onClick = onOpenFullScreenEditor,
                    testTag = "open_fullscreen_curve_button"
                )

                if (onTogglePin != null) {
                    MonitorIconButton(
                        icon = if (isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (isPinned) "Открепить график (двигать при прокрутке)" else "Закрепить график сверху",
                        tint = if (isPinned) NeonCyan else TextSecondary,
                        containerColor = if (isPinned) NeonCyan.copy(alpha = 0.18f) else StudioSurfaceVariant,
                        borderColor = if (isPinned) NeonCyan.copy(alpha = 0.7f) else StudioCardBorder,
                        iconRotation = if (isPinned) 0f else 45f,
                        onClick = onTogglePin,
                        testTag = "toggle_monitor_pin_button"
                    )
                }

                if (onToggleCollapse != null) {
                    MonitorIconButton(
                        icon = if (isCollapsed) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                        contentDescription = if (isCollapsed) "Развернуть график" else "Свернуть график",
                        tint = TextSecondary,
                        containerColor = StudioSurfaceVariant,
                        borderColor = StudioCardBorder,
                        onClick = onToggleCollapse,
                        testTag = "toggle_monitor_collapse_button"
                    )
                }
            }
        }

        // Mini Master Volume Window (shown when curve monitor is collapsed)
        AnimatedVisibility(
            visible = isCollapsed && onMasterGainChanged != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            val canEditMini = isEnabled && !isLocked
            val accentColor = when {
                !isEnabled -> TextDisabled
                masterGainDb > 6f -> StudioRed
                masterGainDb > 0f -> StudioAmber
                else -> NeonCyan
            }
            val roundedGain = (masterGainDb * 10f).roundToInt() / 10f
            val formattedGain = when {
                roundedGain > 0f -> "+$roundedGain dB"
                roundedGain == 0f || roundedGain == -0f -> "0 dB"
                else -> "$roundedGain dB"
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioBackground)
                    .border(1.dp, accentColor.copy(alpha = if (isEnabled) 0.45f else 0.2f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("mini_master_volume_window"),
                verticalArrangement = Arrangement.spacedBy(2.dp)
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
                            imageVector = if (masterGainDb >= 0f) Icons.Default.VolumeUp else Icons.Default.VolumeDown,
                            contentDescription = "Общая громкость",
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isLocked) "Громкость (заперто)" else "Общая громкость",
                            color = if (isEnabled) TextPrimary else TextDisabled,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (onToggleLock != null) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { onToggleLock() }
                                    .testTag("toggle_controls_lock_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isLocked) StudioAmber.copy(alpha = 0.22f) else StudioSurfaceVariant)
                                        .border(
                                            1.dp,
                                            if (isLocked) StudioAmber else StudioCardBorder,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                        contentDescription = if (isLocked) "Разблокировать управление" else "Заблокировать управление",
                                        tint = if (isLocked) StudioAmber else TextSecondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isEnabled) accentColor.copy(alpha = 0.16f) else StudioSurfaceVariant)
                            .border(
                                width = 1.dp,
                                color = if (isEnabled) accentColor.copy(alpha = 0.7f) else StudioCardBorder,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .clickable(enabled = canEditMini) { onResetMasterGain?.invoke() }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("mini_master_gain_badge"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = formattedGain,
                            color = accentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(width = 36.dp, height = 32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (canEditMini) StudioSurfaceVariant else StudioSurface)
                            .border(1.dp, StudioCardBorder, RoundedCornerShape(8.dp))
                            .clickable(enabled = canEditMini) { onNudgeMasterGain?.invoke(-1f) }
                            .testTag("mini_master_minus_1"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "-1",
                            color = if (canEditMini) NeonCyan else TextDisabled,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Slider(
                        value = masterGainDb,
                        onValueChange = { raw ->
                            val rounded = (raw * 10f).roundToInt() / 10f
                            onMasterGainChanged?.invoke(rounded)
                        },
                        valueRange = -24f..20f,
                        enabled = canEditMini,
                        colors = SliderDefaults.colors(
                            thumbColor = accentColor,
                            activeTrackColor = if (isEnabled) accentColor else StudioSurfaceHighlight,
                            inactiveTrackColor = StudioSurfaceVariant,
                            disabledThumbColor = accentColor.copy(alpha = 0.7f),
                            disabledActiveTrackColor = accentColor.copy(alpha = 0.65f),
                            disabledInactiveTrackColor = StudioSurfaceVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mini_master_gain_slider")
                    )

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(width = 36.dp, height = 32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (canEditMini) StudioSurfaceVariant else StudioSurface)
                            .border(1.dp, StudioCardBorder, RoundedCornerShape(8.dp))
                            .clickable(enabled = canEditMini) { onNudgeMasterGain?.invoke(1f) }
                            .testTag("mini_master_plus_1"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+1",
                            color = if (canEditMini) StudioAmber else TextDisabled,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Collapsible & Resizable Curve Display + Resize Handle
        AnimatedVisibility(
            visible = !isCollapsed,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(displayedHeightDp.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioBackground)
                        .border(1.dp, StudioCardBorder, RoundedCornerShape(12.dp))
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = if (isCompactHeight) 4.dp else 6.dp)
                    ) {
                        val canvasWidth = size.width
                        val canvasHeight = size.height
                        val zeroY = canvasHeight / 2f

                        val dbSteps = if (isCompactHeight) listOf(0) else listOf(12, 0, -12)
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

                            if (!isCompactHeight) {
                                drawText(
                                    textMeasurer = textMeasurer,
                                    text = if (db > 0) "+$db" else "$db",
                                    topLeft = Offset(canvasWidth - 36f, y - 8f),
                                    style = TextStyle(color = TextTertiary, fontSize = 8.sp)
                                )
                            }
                        }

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
                            if (!isCompactHeight) {
                                drawText(
                                    textMeasurer = textMeasurer,
                                    text = label,
                                    topLeft = Offset((x - 12f).coerceIn(0f, canvasWidth - 28f), canvasHeight - 12f),
                                    style = TextStyle(color = TextTertiary, fontSize = 7.sp)
                                )
                            }
                        }

                        if (bands.isEmpty()) return@Canvas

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
                        drawPath(
                            path = curvePath,
                            color = activeColorPrimary,
                            style = Stroke(width = if (isEnabled) 2.5.dp.toPx() else 1.2.dp.toPx())
                        )
                    }

                    // Show live height badge while dragging resize handle
                    if (isDraggingHandle) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .clip(RoundedCornerShape(8.dp))
                                .background(StudioSurface.copy(alpha = 0.9f))
                                .border(1.dp, NeonCyan.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Высота: ${displayedHeightDp.roundToInt()} dp",
                                color = NeonCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else {
                        // Interactive Unified Lock Toggle Chip (compact visual with full 48dp touch area)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .minimumInteractiveComponentSize()
                                .clickable(enabled = onToggleLock != null) { onToggleLock?.invoke() }
                                .padding(horizontal = 6.dp, vertical = if (isCompactHeight) 2.dp else 6.dp)
                                .testTag("toggle_controls_lock_button"),
                            contentAlignment = Alignment.BottomStart
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (isLocked) StudioAmber.copy(alpha = 0.22f)
                                        else StudioSurface.copy(alpha = 0.9f)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isLocked) StudioAmber else StudioCardBorder,
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                        contentDescription = if (isLocked) "Разблокировать все ползунки и кнопки" else "Заблокировать все ползунки и кнопки от случайных касаний",
                                        tint = if (isLocked) StudioAmber else TextSecondary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = when {
                                            isLocked && isCompactHeight -> "Заперто"
                                            isLocked -> "Заблокировано"
                                            isCompactHeight -> "Замок"
                                            else -> "Защита от касаний"
                                        },
                                        color = if (isLocked) StudioAmber else TextSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = if (isLocked) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Resize Drag Handle (drag vertically to shrink/grow, double-tap to toggle compact/normal)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    val target = if (dragHeightDp > 90f) MIN_MONITOR_HEIGHT_DP else DEFAULT_MONITOR_HEIGHT_DP
                                    dragHeightDp = target
                                    latestOnHeightChanged?.invoke(target)
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    isDraggingHandle = true
                                },
                                onDragEnd = {
                                    isDraggingHandle = false
                                    latestOnHeightChanged?.invoke(dragHeightDp)
                                },
                                onDragCancel = {
                                    isDraggingHandle = false
                                    latestOnHeightChanged?.invoke(dragHeightDp)
                                },
                                onVerticalDrag = { change, dragAmountPx ->
                                    change.consume()
                                    val deltaDp = with(density) { dragAmountPx.toDp().value }
                                    dragHeightDp = (dragHeightDp + deltaDp)
                                        .coerceIn(MIN_MONITOR_HEIGHT_DP, MAX_MONITOR_HEIGHT_DP)
                                }
                            )
                        }
                        .testTag("monitor_resize_handle"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(if (isDraggingHandle) 56.dp else 40.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isDraggingHandle) NeonCyan else StudioSurfaceHighlight)
                            .border(
                                width = 0.5.dp,
                                color = if (isDraggingHandle) NeonCyan else StudioCardBorder,
                                shape = RoundedCornerShape(2.dp)
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun MonitorIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    containerColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true,
    iconRotation: Float = 0f
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled) { onClick() }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier
                .size(17.dp)
                .rotate(iconRotation)
        )
    }
}
