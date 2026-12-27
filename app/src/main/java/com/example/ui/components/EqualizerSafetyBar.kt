package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCardBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TextDisabled
import com.example.ui.theme.TextSecondary

/**
 * Compact toolbar providing Undo/Redo history navigation and a Controls Lock toggle
 * so users can safely scroll up/down without accidentally nudging sliders or gain.
 */
@Composable
fun EqualizerSafetyBar(
    canUndo: Boolean,
    canRedo: Boolean,
    isLocked: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleLock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val barBorderColor by animateColorAsState(
        targetValue = if (isLocked) StudioAmber.copy(alpha = 0.75f) else StudioCardBorder,
        label = "safetyBarBorder"
    )
    val lockBgColor by animateColorAsState(
        targetValue = if (isLocked) StudioAmber.copy(alpha = 0.2f) else StudioSurfaceVariant,
        label = "lockBg"
    )
    val lockTint by animateColorAsState(
        targetValue = if (isLocked) StudioAmber else TextSecondary,
        label = "lockTint"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(StudioSurface)
            .border(1.dp, barBorderColor, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("equalizer_safety_bar"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // History Undo / Redo buttons
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HistoryActionButton(
                label = "Назад",
                icon = Icons.AutoMirrored.Filled.Undo,
                enabled = canUndo,
                onClick = onUndo,
                testTag = "undo_eq_button"
            )
            HistoryActionButton(
                label = "Вперёд",
                icon = Icons.AutoMirrored.Filled.Redo,
                enabled = canRedo,
                onClick = onRedo,
                testTag = "redo_eq_button"
            )
        }

        // Lock Toggle Pill
        Box(
            modifier = Modifier
                .heightIn(min = 42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(lockBgColor)
                .border(
                    width = 1.dp,
                    color = if (isLocked) StudioAmber else StudioCardBorder,
                    shape = RoundedCornerShape(10.dp)
                )
                .clickable { onToggleLock() }
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("toggle_controls_lock_button"),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                    contentDescription = if (isLocked) "Разблокировать ползунки" else "Заблокировать ползунки от случайных касаний",
                    tint = lockTint,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (isLocked) "Заблокировано" else "Замок",
                    color = lockTint,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun HistoryActionButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .heightIn(min = 42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) NeonCyan.copy(alpha = 0.14f) else StudioSurfaceVariant)
            .border(
                width = 1.dp,
                color = if (enabled) NeonCyan.copy(alpha = 0.6f) else StudioCardBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) NeonCyan else TextDisabled,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = if (enabled) NeonCyan else TextDisabled,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
