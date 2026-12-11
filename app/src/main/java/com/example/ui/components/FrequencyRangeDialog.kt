package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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

data class FreqRangeOption(
    val title: String,
    val minHz: Float,
    val maxHz: Float,
    val badge: String? = null,
    val description: String
)

val STANDARD_FREQ_RANGES = listOf(
    FreqRangeOption(
        title = "20 Гц – 20 кГц",
        minHz = 20f,
        maxHz = 20000f,
        badge = "Hi-Fi Стандарт",
        description = "Классический слышимый диапазон человека. Идеален для музыки без инфразвука и ультразвуковых помех."
    ),
    FreqRangeOption(
        title = "1 Гц – 32 кГц",
        minHz = 1f,
        maxHz = 32000f,
        badge = "Полный охват",
        description = "Максимальный студийный спектр: глубокий суб-инфра бас и ультразвуковой воздух."
    ),
    FreqRangeOption(
        title = "10 Гц – 24 кГц",
        minHz = 10f,
        maxHz = 24000f,
        badge = "Hi-Res Audio",
        description = "Расширенный диапазон для качественной акустики и Hi-Res наушников."
    ),
    FreqRangeOption(
        title = "30 Гц – 18 кГц",
        minHz = 30f,
        maxHz = 18000f,
        badge = "Клубный / Монитор",
        description = "Концентрированный плотный бас и чистый верх без паразитных низов."
    ),
    FreqRangeOption(
        title = "40 Гц – 16 кГц",
        minHz = 40f,
        maxHz = 16000f,
        badge = "Портативный",
        description = "Оптимизирован для динамиков телефона, Bluetooth-гарнитур и портативных колонок."
    )
)

val AVAILABLE_MIN_FREQS = listOf(1f, 5f, 10f, 20f, 30f, 40f, 50f, 63f, 80f, 100f)
val AVAILABLE_MAX_FREQS = listOf(8000f, 10000f, 12000f, 14000f, 16000f, 18000f, 20000f, 24000f, 32000f)

@Composable
fun FrequencyRangeDialog(
    currentMinHz: Float,
    currentMaxHz: Float,
    onApplyRange: (minHz: Float, maxHz: Float) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedMin by remember { mutableFloatStateOf(currentMinHz) }
    var selectedMax by remember { mutableFloatStateOf(currentMaxHz) }
    var isCustomMode by remember {
        mutableStateOf(STANDARD_FREQ_RANGES.none { it.minHz == currentMinHz && it.maxHz == currentMaxHz })
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(20.dp))
                .background(StudioBackground)
                .border(1.dp, StudioCardBorder, RoundedCornerShape(20.dp))
                .testTag("frequency_range_dialog"),
            color = StudioBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(NeonCyan.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column {
                            Text(
                                text = "Диапазон частот",
                                color = TextPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Выберите от каких до каких частот регулировать",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(StudioSurfaceVariant)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Закрыть",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Active Range Banner
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioSurface)
                        .border(1.dp, NeonCyan.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Выбранный спектр",
                            color = TextTertiary,
                            fontSize = 11.sp
                        )
                        Text(
                            text = "${formatHz(selectedMin)}  →  ${formatHz(selectedMax)}",
                            color = NeonCyan,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioGreen.copy(alpha = 0.15f))
                            .border(1.dp, StudioGreen.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "АКТИВНО",
                            color = StudioGreen,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text(
                    text = "ГОТОВЫЕ ПРОФИЛИ СПЕКТРА",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )

                // Standard Presets List
                STANDARD_FREQ_RANGES.forEach { option ->
                    val isSelected = !isCustomMode && selectedMin == option.minHz && selectedMax == option.maxHz

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) StudioSurfaceHighlight else StudioSurface)
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) NeonCyan else StudioCardBorder,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                selectedMin = option.minHz
                                selectedMax = option.maxHz
                                isCustomMode = false
                            }
                            .padding(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f, fill = false),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .border(
                                                2.dp,
                                                if (isSelected) NeonCyan else TextDisabled,
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(NeonCyan)
                                            )
                                        }
                                    }

                                    Text(
                                        text = option.title,
                                        color = if (isSelected) TextPrimary else TextSecondary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }

                                option.badge?.let { badgeText ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(
                                                if (isSelected) NeonCyan.copy(alpha = 0.2f)
                                                else StudioSurfaceVariant
                                            )
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = badgeText,
                                            color = if (isSelected) NeonCyan else TextSecondary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            Text(
                                text = option.description,
                                color = TextTertiary,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                modifier = Modifier.padding(start = 24.dp)
                            )
                        }
                    }
                }

                // Custom Selection Section
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isCustomMode) StudioSurfaceHighlight else StudioSurface)
                        .border(
                            width = if (isCustomMode) 1.5.dp else 1.dp,
                            color = if (isCustomMode) StudioAmber else StudioCardBorder,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { isCustomMode = true }
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f, fill = false),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .border(
                                            2.dp,
                                            if (isCustomMode) StudioAmber else TextDisabled,
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isCustomMode) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(StudioAmber)
                                        )
                                    }
                                }

                                Text(
                                    text = "Пользовательский диапазон",
                                    color = if (isCustomMode) TextPrimary else TextSecondary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (isCustomMode) StudioAmber.copy(alpha = 0.2f)
                                        else StudioSurfaceVariant
                                    )
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "Настроить вручную",
                                    color = if (isCustomMode) StudioAmber else TextTertiary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        if (isCustomMode) {
                            Column(
                                modifier = Modifier.padding(start = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Min Frequency Row
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "От частоты (Нижняя граница):",
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AVAILABLE_MIN_FREQS.forEach { freq ->
                                            val isFreqSelected = selectedMin == freq
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(
                                                        if (isFreqSelected) StudioAmber
                                                        else StudioSurfaceVariant
                                                    )
                                                    .clickable { selectedMin = freq }
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = formatHz(freq),
                                                    color = if (isFreqSelected) StudioBackground else TextPrimary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                // Max Frequency Row
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "До частоты (Верхняя граница):",
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AVAILABLE_MAX_FREQS.forEach { freq ->
                                            val isFreqSelected = selectedMax == freq
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(
                                                        if (isFreqSelected) StudioAmber
                                                        else StudioSurfaceVariant
                                                    )
                                                    .clickable { selectedMax = freq }
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = formatHz(freq),
                                                    color = if (isFreqSelected) StudioBackground else TextPrimary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Action Buttons: Reset, Cancel, Apply
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary)
                    ) {
                        Text("Отмена", fontSize = 13.sp)
                    }

                    Button(
                        onClick = {
                            onApplyRange(selectedMin, selectedMax)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1.3f).height(46.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCyan,
                            contentColor = StudioBackground
                        )
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Применить", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

private fun formatHz(freq: Float): String {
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
