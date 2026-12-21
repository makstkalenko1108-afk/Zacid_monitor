package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.geo.CityBoundary
import com.example.data.geo.CityGazetteerData
import com.example.data.geo.CityTier
import com.example.data.geo.OblastBoundary
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.geo.RaionBoundary
import com.example.data.model.HomeLocation
import com.example.ui.theme.RadarBorderBright
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.RadarSurfaceHighlight
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private sealed interface PickerEntry {
    val key: String
    val title: String
    val subtitle: String
    val badge: String

    data class CityItem(val city: CityBoundary, val oblastName: String, val raionName: String) : PickerEntry {
        override val key: String get() = "city_${city.id}"
        override val title: String get() = if (city.tier == CityTier.VILLAGE) "с. ${city.nameUk}" else city.nameUk
        override val subtitle: String get() = "$raionName • $oblastName"
        override val badge: String get() = if (city.tier == CityTier.VILLAGE) "Село" else "Місто"
        val searchAliases: List<String> get() = city.aliases
    }

    data class RaionItem(val raion: RaionBoundary, val oblastName: String) : PickerEntry {
        override val key: String get() = "raion_${raion.id}"
        override val title: String get() = raion.nameUk
        override val subtitle: String get() = oblastName
        override val badge: String get() = if (raion.oblastId == "kyiv_city") "Р-н Києва" else "Район"
    }

    data class OblastItem(val oblast: OblastBoundary) : PickerEntry {
        override val key: String get() = "oblast_${oblast.id}"
        override val title: String get() = oblast.nameUk
        override val subtitle: String get() = "Центр: ${oblast.capitalName}"
        override val badge: String get() = "Область"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeLocationPickerSheet(
    currentHome: HomeLocation,
    onSelectCity: (CityBoundary) -> Unit,
    onSelectRaion: (RaionBoundary) -> Unit,
    onSelectOblast: (OblastBoundary) -> Unit,
    onClearHome: () -> Unit,
    onDismiss: () -> Unit,
    title: String = "Моє місто або район",
    subtitle: String = "Щоб отримувати тривоги лише по вашому сектору та курсу на вас",
    showCurrentHomeBanner: Boolean = true
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var categoryTab by remember { mutableIntStateOf(0) } // 0=All, 1=Cities, 2=Raions, 3=Oblasts

    val allEntries = remember {
        val cityEntries = CityGazetteerData.cities
            .sortedWith(compareBy<CityBoundary> { it.tier.ordinal }.thenBy { it.nameUk })
            .map { c ->
                PickerEntry.CityItem(
                    city = c,
                    oblastName = OblastPolygonsData.findOblastById(c.oblastId)?.nameUk.orEmpty(),
                    raionName = RaionBoundariesData.findRaionById(c.raionId)?.nameUk.orEmpty()
                )
            }
        val raionEntries = RaionBoundariesData.raions
            .sortedBy { it.nameUk }
            .map { r ->
                PickerEntry.RaionItem(
                    raion = r,
                    oblastName = OblastPolygonsData.findOblastById(r.oblastId)?.nameUk.orEmpty()
                )
            }
        val oblastEntries = OblastPolygonsData.oblasts
            .sortedBy { it.nameUk }
            .map { PickerEntry.OblastItem(it) }
        Triple(cityEntries, raionEntries, oblastEntries)
    }

    val filtered = remember(query, categoryTab, allEntries) {
        val q = query.trim().lowercase()
        val (cities, raions, oblasts) = allEntries
        val base = when (categoryTab) {
            1 -> cities
            2 -> raions
            3 -> oblasts
            else -> cities + raions + oblasts
        }
        if (q.isEmpty()) {
            base.take(90)
        } else {
            base.filter { entry ->
                entry.title.lowercase().contains(q) ||
                    entry.subtitle.lowercase().contains(q) ||
                    (entry is PickerEntry.CityItem && entry.searchAliases.any { it.contains(q) })
            }.take(120)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RadarSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.Close, contentDescription = "Закрити", tint = TextSecondary)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (showCurrentHomeBanner && currentHome.isConfigured) {
                Surface(
                    color = RadarSurfaceHighlight,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.MyLocation, contentDescription = null, tint = RadarGreen, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Обрано: ${currentHome.displayLabel}",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = {
                                onClearHome()
                                onDismiss()
                            },
                            modifier = Modifier.testTag("clear_home_location_button")
                        ) {
                            Text("Вся Україна", color = RadarCyan)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Введіть місто, село, район чи область...", color = TextMuted) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = RadarCyan) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = RadarSurfaceElevated,
                    unfocusedContainerColor = RadarSurfaceElevated,
                    focusedBorderColor = RadarCyan,
                    unfocusedBorderColor = RadarBorderSubtle,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_picker_search_input")
            )

            Spacer(modifier = Modifier.height(8.dp))

            val tabs = listOf("Усі", "Міста і села", "Райони", "Області")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabs.forEachIndexed { idx, label ->
                    FilterChip(
                        selected = categoryTab == idx,
                        onClick = { categoryTab = idx },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = RadarSurfaceElevated,
                            selectedContainerColor = RadarCyan.copy(alpha = 0.2f),
                            labelColor = TextSecondary,
                            selectedLabelColor = TextPrimary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = categoryTab == idx,
                            borderColor = RadarBorderSubtle,
                            selectedBorderColor = RadarCyan
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.key }) { entry ->
                    val isSelected = when (entry) {
                        is PickerEntry.CityItem -> currentHome.cityId == entry.city.id
                        is PickerEntry.RaionItem -> currentHome.cityId == null && currentHome.raionId == entry.raion.id
                        is PickerEntry.OblastItem -> currentHome.cityId == null && currentHome.raionId == null && currentHome.oblastId == entry.oblast.id
                    }
                    Surface(
                        color = if (isSelected) RadarSurfaceHighlight else RadarSurfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, if (isSelected) RadarGreen else RadarBorderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                when (entry) {
                                    is PickerEntry.CityItem -> onSelectCity(entry.city)
                                    is PickerEntry.RaionItem -> onSelectRaion(entry.raion)
                                    is PickerEntry.OblastItem -> onSelectOblast(entry.oblast)
                                }
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) RadarGreen.copy(alpha = 0.18f) else RadarBorderBright.copy(alpha = 0.35f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = when (entry) {
                                            is PickerEntry.CityItem -> Icons.Default.LocationCity
                                            is PickerEntry.RaionItem -> Icons.Default.MyLocation
                                            is PickerEntry.OblastItem -> Icons.Default.Public
                                        },
                                        contentDescription = null,
                                        tint = if (isSelected) RadarGreen else RadarCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = entry.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            if (isSelected) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "Обрано", tint = RadarGreen)
                            } else {
                                Surface(
                                    color = RadarCyan.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = entry.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RadarCyan,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
