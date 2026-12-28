package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioCardBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

/**
 * Standalone bottom card toggling the system-wide floating volume mini-window
 * over other apps (TikTok, YouTube, Spotify, games).
 */
@Composable
fun FloatingOverlayToggleCard(
    isOverlayEnabled: Boolean,
    onToggleOverlay: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (isOverlayEnabled) NeonCyan.copy(alpha = 0.12f) else StudioSurface)
            .border(
                width = 1.dp,
                color = if (isOverlayEnabled) NeonCyan.copy(alpha = 0.7f) else StudioCardBorder,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable { onToggleOverlay(!isOverlayEnabled) }
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("floating_overlay_toggle_button"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.PictureInPictureAlt,
                contentDescription = "Мини-окно громкости поверх приложений",
                tint = if (isOverlayEnabled) NeonCyan else TextSecondary,
                modifier = Modifier.size(22.dp)
            )
            Column {
                Text(
                    text = "Окно поверх всех приложений",
                    color = if (isOverlayEnabled) NeonCyan else TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = "Ползунок громкости и ±1 dB над TikTok / YouTube",
                    color = TextTertiary,
                    fontSize = 11.sp,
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
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isOverlayEnabled) "ВКЛ" else "ВЫКЛ",
                color = if (isOverlayEnabled) NeonCyan else TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
