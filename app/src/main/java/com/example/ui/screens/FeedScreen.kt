package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.geo.LatLon
import com.example.data.geo.OblastPolygonsData
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.ThreatType
import com.example.data.telegram.TargetGeoParser
import com.example.ui.RadarUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RadarBorderBright
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.RadarSurfaceHighlight
import com.example.ui.theme.TacticalPanelBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatUavAmber
import com.example.ui.util.formatTimeHms

private val FeedFilterChips = listOf(
    null to "Усі",
    ThreatType.UAV to "БпЛА",
    ThreatType.CRUISE_MISSILE to "Ракети",
    ThreatType.BALLISTIC to "Балістика",
    ThreatType.CAB_GLIDE_BOMB to "КАБ",
    ThreatType.AIR_ALERT to "Тривога",
    ThreatType.ALL_CLEAR to "Відбій"
)

@Composable
fun FeedScreen(
    uiState: RadarUiState,
    onRefresh: () -> Unit,
    onLocateOnRadar: (LatLon) -> Unit,
    modifier: Modifier = Modifier
) {
    val home = uiState.homeLocation
    var searchQuery by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf<ThreatType?>(null) }
    var mySectorOnly by remember(home.isConfigured) { mutableStateOf(home.isConfigured) }

    val oblastNamesById = remember {
        OblastPolygonsData.oblasts.associate { it.id to it.nameUk }
    }

    val filtered = remember(uiState.parsedMessages, searchQuery, selectedType, mySectorOnly, home) {
        val q = searchQuery.trim().lowercase()
        uiState.parsedMessages.filter { msg ->
            val matchesScope = !mySectorOnly || !home.isConfigured || TargetGeoParser.isMessageRelevantToHome(msg, home)
            val matchesType = selectedType == null || msg.threatType == selectedType
            val matchesQuery = q.isEmpty() ||
                msg.rawText.lowercase().contains(q) ||
                msg.channelUsername.lowercase().contains(q) ||
                msg.channelTitle.lowercase().contains(q) ||
                msg.matchedKeywords.any { it.lowercase().contains(q) } ||
                (msg.cityNameRu?.lowercase()?.contains(q) == true)
            matchesScope && matchesType && matchesQuery
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(RadarCyan.copy(alpha = 0.09f), Color.Transparent),
                        center = Offset(size.width * 0.85f, 0f),
                        radius = size.width * 0.85f
                    )
                )
            }
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        // Header + Refresh
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Стрічка перехоплень",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Text(
                    text = "Автономний моніторинг та фільтрація шуму",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Surface(
                color = RadarSurfaceHighlight,
                shape = CircleShape,
                border = BorderStroke(1.dp, RadarBorderBright.copy(alpha = 0.7f))
            ) {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("feed_refresh_button")
                ) {
                    if (uiState.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = RadarCyan,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.action_refresh),
                            tint = RadarCyan
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Compact Telemetry Summary Strip
        Surface(
            color = TacticalPanelBg,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, RadarBorderSubtle),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FeedStatPill(label = "Перехоплень", value = "${filtered.size}", accent = RadarCyan)
                FeedStatPill(label = "Шум відсіяно", value = "${uiState.filterStats.filteredNoiseCount}", accent = TextSecondary)
                FeedStatPill(label = "Потік", value = uiState.autoSyncHealth.labelUk, accent = RadarGreen)
            }
        }

        if (home.isConfigured) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FeedScopePill(
                    label = "Мій сектор: ${home.displayLabel}",
                    icon = Icons.Default.Home,
                    selected = mySectorOnly,
                    accent = RadarGreen,
                    modifier = Modifier.weight(1f),
                    onClick = { mySectorOnly = true }
                )
                FeedScopePill(
                    label = "Вся Україна",
                    icon = Icons.Default.Public,
                    selected = !mySectorOnly,
                    accent = RadarCyan,
                    modifier = Modifier.weight(1f),
                    onClick = { mySectorOnly = false }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Пошук по місту, району чи тексту...", color = TextMuted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = RadarCyan) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = RadarSurface,
                unfocusedContainerColor = RadarSurface,
                focusedBorderColor = RadarCyan,
                unfocusedBorderColor = RadarBorderSubtle,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("feed_search_input")
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FeedFilterChips.forEach { (type, label) ->
                val isSelected = selectedType == type
                val accent = type?.color ?: RadarCyan
                Surface(
                    color = if (isSelected) accent.copy(alpha = 0.22f) else RadarSurface,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, if (isSelected) accent else RadarBorderSubtle),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { selectedType = if (isSelected) null else type }
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) TextPrimary else TextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            BoxEmptyFeed(
                hasHomeScope = mySectorOnly && home.isConfigured,
                homeLabel = home.displayLabel,
                onShowAllUkraine = { mySectorOnly = false }
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { msg ->
                    val oblastName = msg.oblastId?.let { oblastNamesById[it] }
                    FeedMessageCard(
                        message = msg,
                        oblastName = oblastName,
                        onLocate = { msg.coordinate?.let(onLocateOnRadar) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedStatPill(label: String, value: String, accent: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = JetBrainsMonoFontFamily
            ),
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun FeedScopePill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.16f) else RadarSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (selected) accent else RadarBorderSubtle),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else TextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FeedMessageCard(
    message: ParsedTelegramMessage,
    oblastName: String?,
    onLocate: () -> Unit
) {
    val timeStr = remember(message.timestampMillis) { formatTimeHms(message.timestampMillis) }
    val accent = if (message.threatType != ThreatType.INFO) message.threatType.color else RadarBorderSubtle

    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accent)
            )
            Column(modifier = Modifier.padding(12.dp).weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            color = message.threatType.color.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (message.quantity > 1) "${message.threatType.shortCode} ×${message.quantity}" else message.threatType.shortCode,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = message.threatType.color,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "@${message.channelUsername}",
                            style = MaterialTheme.typography.labelLarge,
                            color = RadarCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (message.isSimulated) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("[ДЕМО]", style = MaterialTheme.typography.labelSmall, color = ThreatUavAmber)
                        }
                    }
                    Text(
                        text = timeStr,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = TextMuted
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = message.rawText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )

                if (message.launchOriginLabel != null || message.isReactiveUav || message.isHighSpeed) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (message.launchOriginLabel != null) {
                            Text(
                                text = "Пуск з: ${message.launchOriginLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = com.example.ui.theme.ThreatBallisticRed
                            )
                        }
                        if (message.isReactiveUav) {
                            Text(
                                text = "Реактивний БпЛА",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ThreatUavAmber
                            )
                        } else if (message.isHighSpeed && message.launchOriginLabel == null) {
                            Text(
                                text = "Високошвидкісна ціль",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = com.example.ui.theme.ThreatBallisticRed
                            )
                        }
                    }
                }

                if (message.matchedKeywords.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Ключові слова: ${message.matchedKeywords.joinToString(" • ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ThreatUavAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (message.cityNameRu != null || oblastName != null || message.coordinate != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val geoLabel = listOfNotNull(
                            message.cityNameRu ?: oblastName,
                            message.headingLabel
                        ).joinToString(" • ")
                        Text(
                            text = geoLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (message.coordinate != null) {
                            Surface(
                                color = RadarCyan.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(onClick = onLocate)
                                    .testTag("locate_msg_${message.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MyLocation,
                                        contentDescription = stringResource(R.string.action_locate_on_map),
                                        modifier = Modifier.size(14.dp),
                                        tint = RadarCyan
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("На радар", style = MaterialTheme.typography.labelMedium, color = RadarCyan)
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
private fun BoxEmptyFeed(
    hasHomeScope: Boolean,
    homeLabel: String,
    onShowAllUkraine: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Outlined.Forum,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = if (hasHomeScope) "Для сектора «$homeLabel» загроз немає" else "Стрічка поки порожня",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasHomeScope) {
                "По вашому місту та напрямку до вас перехоплень немає. Інші регіони приховано."
            } else {
                "Натисніть «Оновити» для завантаження свіжих даних із підключених каналів."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
        if (hasHomeScope) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onShowAllUkraine) {
                Text("Показати всю Україну", color = RadarCyan)
            }
        }
    }
}
