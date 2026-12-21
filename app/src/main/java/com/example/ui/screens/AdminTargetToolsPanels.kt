package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminConfigHistoryEntry
import com.example.data.model.AdminTargetConfig
import com.example.data.model.AnimationQuality
import com.example.data.model.BenchmarkSuiteResult
import com.example.data.model.DEFAULT_TYPE_PHYSICS
import com.example.data.model.ThreatType
import com.example.data.model.UnrecognizedWordItem
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RadarAmber
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.util.formatTimeHm
import kotlin.math.roundToInt

private val EDITABLE_THREAT_TYPES = listOf(
    ThreatType.UAV,
    ThreatType.REACTIVE_UAV,
    ThreatType.CRUISE_MISSILE,
    ThreatType.BALLISTIC,
    ThreatType.CAB_GLIDE_BOMB,
    ThreatType.AVIATION,
    ThreatType.HELICOPTER,
    ThreatType.RECON_DRONE
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdminDictionaryPanel(
    config: AdminTargetConfig,
    unrecognizedWords: List<UnrecognizedWordItem>,
    onAddWord: (ThreatType, String) -> Unit,
    onRemoveWord: (ThreatType, String) -> Unit,
    onAssignUnknown: (UnrecognizedWordItem, ThreatType) -> Unit,
    onDismissUnknown: (String) -> Unit
) {
    var selectedType by remember { mutableStateOf(ThreatType.UAV) }
    var newWord by remember { mutableStateOf("") }
    val words = config.triggerDictionary[selectedType.name].orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                color = RadarSurfaceElevated,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, RadarBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Словник типів і сленгу",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Зміни застосовуються миттєво без випуску нової версії.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EDITABLE_THREAT_TYPES.forEach { t ->
                            val isSelected = t == selectedType
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedType = t },
                                label = { Text(t.shortCode, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = t.color.copy(alpha = 0.22f),
                                    selectedLabelColor = TextPrimary
                                ),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newWord,
                            onValueChange = { newWord = it },
                            placeholder = { Text("Нове слово, напр. «газонокосарка»") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = RadarCyan,
                                unfocusedBorderColor = RadarBorderSubtle,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_dict_word_input")
                        )
                        Button(
                            onClick = {
                                if (newWord.isNotBlank()) {
                                    onAddWord(selectedType, newWord)
                                    newWord = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RadarCyan),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("admin_dict_add_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Додати слово", tint = RadarSurface)
                        }
                    }

                    Text(
                        text = "${selectedType.labelRu} (${words.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = selectedType.color
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        words.forEach { word ->
                            Surface(
                                color = selectedType.color.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, selectedType.color.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = word,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextPrimary
                                    )
                                    IconButton(
                                        onClick = { onRemoveWord(selectedType, word) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Видалити $word",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Нерозпізнані слова (${unrecognizedWords.size})",
                style = MaterialTheme.typography.titleSmall,
                color = RadarAmber
            )
        }
        if (unrecognizedWords.isEmpty()) {
            item {
                Surface(
                    color = RadarSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, RadarBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Нових невідомих слів із повідомлень зараз немає.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(unrecognizedWords, key = { it.word }) { item ->
                Surface(
                    color = RadarSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, RadarAmber.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "«${item.word}»",
                                style = MaterialTheme.typography.titleSmall,
                                color = RadarAmber,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                            IconButton(
                                onClick = { onDismissUnknown(item.word) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Приховати", tint = TextSecondary)
                            }
                        }
                        Text(
                            text = item.sampleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(ThreatType.UAV, ThreatType.REACTIVE_UAV, ThreatType.CRUISE_MISSILE, ThreatType.BALLISTIC, ThreatType.CAB_GLIDE_BOMB).forEach { targetType ->
                                OutlinedButton(
                                    onClick = { onAssignUnknown(item, targetType) },
                                    border = BorderStroke(1.dp, targetType.color.copy(alpha = 0.6f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(
                                        text = "+ ${targetType.shortCode}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = targetType.color
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AdminTuningAndHistoryPanel(
    config: AdminTargetConfig,
    history: List<AdminConfigHistoryEntry>,
    onUpdatePhysics: (ThreatType, Int, Float, Int) -> Unit,
    onUpdateVisuals: (Float, Int, Int, AnimationQuality) -> Unit,
    onRollback: (String) -> Unit
) {
    var selectedType by remember { mutableStateOf(ThreatType.UAV) }
    val curPhys = config.typePhysics[selectedType.name] ?: DEFAULT_TYPE_PHYSICS[selectedType.name]!!
    var speedDraft by remember(selectedType, config) { mutableFloatStateOf(curPhys.speedKmh.toFloat()) }
    var radiusDraft by remember(selectedType, config) { mutableFloatStateOf(curPhys.turnRadiusKm) }
    var ttlDraft by remember(selectedType, config) { mutableIntStateOf(curPhys.ttlMinutes) }

    var iconScaleDraft by remember(config) { mutableFloatStateOf(config.iconScale) }
    var lostTtlDraft by remember(config) { mutableIntStateOf(config.lostTargetTtlMinutes) }
    var eventTtlDraft by remember(config) { mutableIntStateOf(config.eventMarkerTtlMinutes) }
    var animDraft by remember(config) {
        mutableStateOf(runCatching { AnimationQuality.valueOf(config.animationQualityName) }.getOrDefault(AnimationQuality.FULL))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                color = RadarSurfaceElevated,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, RadarBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Tune, contentDescription = null, tint = RadarCyan, modifier = Modifier.size(18.dp))
                        Text("Параметри карти та часу життя", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }

                    Text("Розмір значків: ${"%.2f".format(iconScaleDraft)}x", style = MaterialTheme.typography.labelLarge, color = RadarCyan)
                    Slider(
                        value = iconScaleDraft,
                        onValueChange = { iconScaleDraft = it },
                        valueRange = 0.85f..2.0f,
                        colors = SliderDefaults.colors(thumbColor = RadarCyan, activeTrackColor = RadarCyan)
                    )

                    Text("Втрачена ціль (останнє місце): $lostTtlDraft хв", style = MaterialTheme.typography.labelLarge, color = RadarAmber)
                    Slider(
                        value = lostTtlDraft.toFloat(),
                        onValueChange = { lostTtlDraft = it.roundToInt() },
                        valueRange = 5f..60f
                    )

                    Text("Мітка події (падіння / приліт): $eventTtlDraft хв", style = MaterialTheme.typography.labelLarge, color = ThreatBallisticRed)
                    Slider(
                        value = eventTtlDraft.toFloat(),
                        onValueChange = { eventTtlDraft = it.roundToInt() },
                        valueRange = 2f..30f
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AnimationQuality.entries.forEach { q ->
                            FilterChip(
                                selected = animDraft == q,
                                onClick = { animDraft = q },
                                label = { Text(q.labelUk.substringBefore(" "), style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }

                    Button(
                        onClick = { onUpdateVisuals(iconScaleDraft, lostTtlDraft, eventTtlDraft, animDraft) },
                        colors = ButtonDefaults.buttonColors(containerColor = RadarCyan),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("admin_save_visuals_button")
                    ) {
                        Text("Зберегти параметри", color = RadarSurface, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Surface(
                color = RadarSurfaceElevated,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, RadarBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Швидкість, радіус розвороту, TTL", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EDITABLE_THREAT_TYPES.forEach { t ->
                            FilterChip(
                                selected = selectedType == t,
                                onClick = { selectedType = t },
                                label = { Text(t.shortCode, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }

                    Text("Швидкість: ${speedDraft.roundToInt()} км/год", style = MaterialTheme.typography.labelLarge, color = selectedType.color)
                    Slider(
                        value = speedDraft,
                        onValueChange = { speedDraft = it },
                        valueRange = 80f..4000f
                    )

                    Text("Радіус розвороту: ${"%.1f".format(radiusDraft)} км", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Slider(
                        value = radiusDraft,
                        onValueChange = { radiusDraft = it },
                        valueRange = 0.5f..20f
                    )

                    Text("Час життя цілі: $ttlDraft хв", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Slider(
                        value = ttlDraft.toFloat(),
                        onValueChange = { ttlDraft = it.roundToInt() },
                        valueRange = 5f..120f
                    )

                    Button(
                        onClick = { onUpdatePhysics(selectedType, speedDraft.roundToInt(), radiusDraft, ttlDraft) },
                        colors = ButtonDefaults.buttonColors(containerColor = selectedType.color),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Text("Застосувати для ${selectedType.shortCode}", color = RadarSurface, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.History, contentDescription = null, tint = RadarAmber, modifier = Modifier.size(16.dp))
                Text("Історія змін та відкат (${history.size})", style = MaterialTheme.typography.titleSmall, color = RadarAmber)
            }
        }
        if (history.isEmpty()) {
            item {
                Text("Змін ще не було.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        } else {
            items(history, key = { it.id }) { entry ->
                Surface(
                    color = RadarSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, RadarBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(entry.summary, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            Text(
                                "${formatTimeHm(entry.timestampMillis)} • ${entry.authorName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        OutlinedButton(
                            onClick = { onRollback(entry.id) },
                            border = BorderStroke(1.dp, RadarAmber.copy(alpha = 0.6f)),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = "Відкатити", tint = RadarAmber, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Відкат", style = MaterialTheme.typography.labelSmall, color = RadarAmber)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AdminBenchmarkPanel(
    onRunBenchmark: () -> BenchmarkSuiteResult
) {
    var result by remember { mutableStateOf<BenchmarkSuiteResult?>(null) }
    var showOnlyFailed by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                color = RadarSurfaceElevated,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Перевірка на 60 реальних повідомленнях", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        "Сленг, хвилі, стрілки напрямку, кружляння, падіння, прильоти, розділення/об'єднання та фільтр новин.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Button(
                        onClick = { result = onRunBenchmark() },
                        colors = ButtonDefaults.buttonColors(containerColor = RadarCyan),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("admin_run_benchmark_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = RadarSurface)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Запустити перевірку", color = RadarSurface, fontWeight = FontWeight.Bold)
                    }

                    result?.let { res ->
                        val ratio = if (res.totalCases > 0) res.passedCases.toFloat() / res.totalCases else 0f
                        val barColor = if (res.failedCases == 0) RadarGreen else RadarAmber
                        LinearProgressIndicator(
                            progress = { ratio },
                            color = barColor,
                            trackColor = RadarBorderSubtle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${res.passedCases}/${res.totalCases} успішно (${res.durationMs} мс)",
                                style = MaterialTheme.typography.labelLarge,
                                color = barColor
                            )
                            FilterChip(
                                selected = showOnlyFailed,
                                onClick = { showOnlyFailed = !showOnlyFailed },
                                label = { Text("Лише помилки (${res.failedCases})", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                }
            }
        }

        val itemsToShow = result?.results?.let { all ->
            if (showOnlyFailed) all.filterNot { it.passed } else all
        }.orEmpty()

        items(itemsToShow, key = { it.caseItem.id }) { row ->
            val accent = if (row.passed) RadarGreen else ThreatBallisticRed
            Surface(
                color = RadarSurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (row.passed) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(row.caseItem.text, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                        Text(
                            "${row.caseItem.category} • ${row.actualSummary}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}
