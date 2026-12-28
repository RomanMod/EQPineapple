package com.example.ui.components

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EqMode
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

@Composable
fun HeaderBar(
    isEnabled: Boolean,
    mode: EqMode,
    activePresetName: String,
    rangeLabel: String = "1 Гц – 32 кГц",
    onTogglePower: (Boolean) -> Unit,
    onSwitchMode: (EqMode) -> Unit,
    onOpenPresets: () -> Unit,
    onOpenRangeSelector: () -> Unit = {},
    onResetFlat: () -> Unit,
    isLocked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val statusColor by animateColorAsState(
        targetValue = if (isEnabled) StudioGreen else TextDisabled,
        label = "statusColor"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(StudioSurface)
            .border(1.dp, StudioCardBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Row 1: App Title, Range Pill & Power Toggle Switch
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )

                Text(
                    text = "EQPineapple",
                    color = TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp,
                    maxLines = 1
                )

                // Interactive Frequency Range Selector Chip (primary range picker)
                val rangeTint = if (isLocked) TextDisabled else NeonCyan
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isLocked) StudioSurfaceVariant else NeonCyan.copy(alpha = 0.15f))
                        .border(
                            1.dp,
                            if (isLocked) StudioCardBorder else NeonCyan.copy(alpha = 0.55f),
                            RoundedCornerShape(6.dp)
                        )
                        .clickable(enabled = !isLocked) { onOpenRangeSelector() }
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                        .testTag("monitor_range_chip")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "$rangeLabel ▾",
                            color = rangeTint,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Power Switch (Touch target 48dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (isEnabled) "ВКЛ" else "БАЙПАС",
                    color = if (isEnabled) StudioGreen else TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Switch(
                    checked = isEnabled,
                    onCheckedChange = onTogglePower,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = StudioBackground,
                        checkedTrackColor = StudioGreen,
                        uncheckedThumbColor = TextDisabled,
                        uncheckedTrackColor = StudioSurfaceVariant
                    ),
                    modifier = Modifier.testTag("power_switch")
                )
            }
        }

        // Row 2: Mode Switcher (3 Полосы Simple ↔ 16 Полос Pro ↔ 40 Полос Ultra)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(StudioBackground)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Mode 1: 3-Band Simple
            ModeTab(
                title = "3 полосы",
                isSelected = mode == EqMode.SIMPLE_3_BAND,
                onClick = { onSwitchMode(EqMode.SIMPLE_3_BAND) },
                activeColor = ElectricViolet,
                modifier = Modifier.weight(1f),
                testTag = "tab_simple_mode"
            )

            // Mode 2: 16-Band Pro
            ModeTab(
                title = "16 полос",
                isSelected = mode == EqMode.PRO_16_BAND,
                onClick = { onSwitchMode(EqMode.PRO_16_BAND) },
                activeColor = NeonCyan,
                modifier = Modifier.weight(1f),
                testTag = "tab_pro_mode"
            )

            // Mode 3: 40-Band Ultra
            ModeTab(
                title = "40 полос",
                isSelected = mode == EqMode.ULTRA_40_BAND,
                onClick = { onSwitchMode(EqMode.ULTRA_40_BAND) },
                activeColor = com.example.ui.theme.StudioAmber,
                modifier = Modifier.weight(1f),
                testTag = "tab_ultra_mode"
            )
        }

        // Row 3: Preset Pill Button & Flat Reset Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Preset Button
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioSurfaceVariant)
                    .border(1.dp, StudioCardBorder, RoundedCornerShape(10.dp))
                    .clickable { onOpenPresets() }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("open_presets_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Bookmark,
                    contentDescription = null,
                    tint = NeonCyan,
                    modifier = Modifier.size(16.dp)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Пресет",
                        color = TextSecondary,
                        fontSize = 10.sp
                    )
                    Text(
                        text = activePresetName,
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = "Выбрать",
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Reset Flat Button
            Box(
                modifier = Modifier
                    .size(width = 76.dp, height = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioSurfaceVariant)
                    .border(1.dp, StudioCardBorder, RoundedCornerShape(10.dp))
                    .clickable(enabled = !isLocked) { onResetFlat() }
                    .testTag("reset_flat_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = "Сброс в Flat",
                        tint = if (isLocked) TextDisabled else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Flat",
                        color = if (isLocked) TextDisabled else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeTab(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    activeColor: Color,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) StudioSurfaceVariant else Color.Transparent,
        label = "tabBg"
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(
                1.dp,
                if (isSelected) activeColor.copy(alpha = 0.5f) else Color.Transparent,
                RoundedCornerShape(8.dp)
            )
            .clickable { onClick() }
            .padding(vertical = 10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = if (isSelected) activeColor else TextSecondary,
            fontSize = 13.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
