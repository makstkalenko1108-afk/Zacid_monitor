package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.alerts.RadarAlertEngine
import com.example.data.firebase.UserRoleKind
import com.example.data.geo.CityBoundary
import com.example.data.geo.OblastBoundary
import com.example.data.geo.RaionBoundary
import com.example.data.model.AlertScopeMode
import com.example.data.model.AlertSettings
import com.example.data.model.AlertSoundProfile
import com.example.data.model.AppLanguage
import com.example.data.model.HomeLocation
import com.example.data.model.MapThemeMode
import com.example.data.model.SavedPlace
import com.example.ui.RadarUiState
import com.example.ui.auth.GoogleSignInAccountCard
import com.example.ui.auth.isMainAdminNickSpoof
import com.example.ui.components.HomeLocationPickerSheet
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RadarAmber
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.RadarSurfaceHighlight
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    uiState: RadarUiState,
    onSetHomeCity: (CityBoundary) -> Unit,
    onSetHomeRaion: (RaionBoundary) -> Unit,
    onSetHomeOblast: (OblastBoundary) -> Unit,
    onClearHomeLocation: () -> Unit,
    onSetAlertScopeMode: (AlertScopeMode) -> Unit,
    onUpdateChatNickname: (String) -> Unit,
    onUpdateTitle: (String) -> Unit,
    onUpdateRefreshInterval: (Int) -> Unit,
    onUpdateRetentionMinutes: (Int) -> Unit,
    onUpdateVibrateWatchlist: (Boolean) -> Unit,
    onUpdateTargetScale: (Float) -> Unit,
    onUpdateAnimateTargetMotion: (Boolean) -> Unit,
    onUpdateAlertSettings: ((AlertSettings) -> AlertSettings) -> Unit,
    onTestAudioAlert: () -> Unit,
    onPreviewVoicePhrase: (String) -> Unit,
    onTestNotification: () -> Unit,
    onExportChannelsJson: suspend () -> String,
    onImportChannelsJson: (String) -> Unit,
    onUpdateCustomAlertRadiusKm: (Int) -> Unit = {},
    onAddSavedPlace: (SavedPlace) -> Unit = {},
    onRemoveSavedPlace: (String) -> Unit = {},
    onSetMapThemeMode: (MapThemeMode) -> Unit = {},
    onToggleEconomyMode: (Boolean) -> Unit = {},
    onSetAppLanguage: (AppLanguage) -> Unit = {},
    onGoogleSignIn: () -> Unit = {},
    onGoogleSignOut: () -> Unit = {},
    onSetLightAppTheme: (Boolean) -> Unit = {},
    onSetColorblindMode: (Boolean) -> Unit = {},
    onSetMapTilerApiKey: (String) -> Unit = {},
    onSetAnimationQuality: (com.example.data.model.AnimationQuality) -> Unit = {},
    onSetIconSetVariant: (com.example.data.model.IconSetVariant) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val settings = uiState.settings
    val alerts = settings.alerts
    val home = settings.homeLocation
    val context = LocalContext.current
    var nicknameDraft by remember(settings.chatNickname) { mutableStateOf(settings.chatNickname) }
    var titleDraft by remember(settings.radarTitle) { mutableStateOf(settings.radarTitle) }
    var mapTilerKeyDraft by remember(settings.mapTilerApiKey) { mutableStateOf(settings.mapTilerApiKey) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf<String?>(null) }
    var showHomePicker by remember { mutableStateOf(false) }
    var showAddPlacePicker by remember { mutableStateOf(false) }
    var newPlaceCategoryLabel by remember { mutableStateOf("Дім") }

    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        if (granted) {
            onUpdateAlertSettings { it.copy(notificationsEnabled = true) }
        }
    }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val isMainAdmin = uiState.currentUserRole == UserRoleKind.SUPERADMIN
    val isNickSpoofed = isMainAdminNickSpoof(nicknameDraft, isMainAdmin)

    Column(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(RadarGreen.copy(alpha = 0.08f), Color.Transparent),
                        center = Offset(size.width * 0.15f, 0f),
                        radius = size.width * 0.75f
                    )
                )
            }
            .windowInsetsPadding(WindowInsets.statusBars)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Налаштування ABK_MONITOR", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
        Text(
            text = "Локація, мульти-точки фільтрації, тема мапи, мова та аудіо-профілі",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        GoogleSignInAccountCard(
            authSession = uiState.authSession,
            role = uiState.currentUserRole,
            isLoading = uiState.isAuthLoading,
            authError = uiState.authError,
            onSignIn = onGoogleSignIn,
            onSignOut = onGoogleSignOut
        )

        // 00. Chat Nickname Card (with strict main admin anti-spoofing guard)
        SettingsCard(
            title = "Нік у чаті (без авторизації)",
            icon = Icons.Default.Person
        ) {
            Text(
                text = "Вкажіть ім'я або позивний — чат працює одразу без входу в акаунт.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = nicknameDraft,
                onValueChange = { if (it.length <= 40) nicknameDraft = it },
                label = { Text("Мій нік у чаті") },
                placeholder = { Text("Напр.: Спостерігач Київ") },
                singleLine = true,
                isError = isNickSpoofed,
                supportingText = if (isNickSpoofed) {
                    {
                        Text(
                            text = "Нік «узшник» і схожі варіанти зарезервовано виключно за Головним адміном.",
                            color = ThreatBallisticRed
                        )
                    }
                } else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("chat_nickname_input")
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Зараз відображається: ${settings.chatNickname.trim().ifBlank { "Спостерігач (автоматичний)" }}",
                style = MaterialTheme.typography.labelSmall,
                color = RadarGreen
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { onUpdateChatNickname(nicknameDraft) },
                    enabled = !isNickSpoofed,
                    colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarDeepBg),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("save_nickname_button")
                ) {
                    Text("Зберегти нік", fontWeight = FontWeight.SemiBold)
                }
                if (settings.chatNickname.isNotBlank() || nicknameDraft.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            nicknameDraft = ""
                            onUpdateChatNickname("")
                        },
                        border = BorderStroke(1.dp, RadarBorderSubtle),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reset_nickname_button")
                    ) {
                        Text("Скинути", color = TextSecondary)
                    }
                }
            }
        }

        // 0. My Location & Corridor Alert Scope Card
        SettingsCard(
            title = "Моя локація та фільтрація загроз",
            icon = Icons.Default.Home
        ) {
            Surface(
                color = RadarSurfaceHighlight.copy(alpha = 0.78f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, if (home.isConfigured) RadarGreen.copy(alpha = 0.6f) else RadarCyan.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showHomePicker = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.Home,
                            contentDescription = null,
                            tint = if (home.isConfigured) RadarGreen else RadarCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (home.isConfigured) home.displayLabel else "Місто / район не обрано",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = if (home.isConfigured) {
                                    "Відсіює чужі цілі (напр., на Рівне), якщо ви в іншому місті"
                                } else {
                                    "Натисніть, щоб вказати ваше місто, село або район"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (home.isConfigured) "Змінити" else "Обрати",
                        style = MaterialTheme.typography.labelLarge,
                        color = RadarCyan
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Сповіщати та подавати звук:", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            AlertScopeMode.entries.forEach { mode ->
                val selected = alerts.scopeMode == mode
                Surface(
                    color = if (selected) RadarCyan.copy(alpha = 0.14f) else RadarSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (selected) RadarCyan else RadarBorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            if (mode == AlertScopeMode.MY_LOCATION_AND_CORRIDOR && !home.isConfigured) {
                                showHomePicker = true
                            } else {
                                onSetAlertScopeMode(mode)
                            }
                        }
                        .testTag("scope_mode_${mode.name}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mode.labelRu, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(mode.descriptionRu, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        if (selected) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = RadarCyan, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Власний радіус тривоги", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(
                    text = "${settings.customAlertRadiusKm} км",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = RadarCyan
                )
            }
            Slider(
                value = settings.customAlertRadiusKm.toFloat(),
                onValueChange = { onUpdateCustomAlertRadiusKm(it.roundToInt().coerceIn(10, 120)) },
                valueRange = 10f..120f,
                colors = SliderDefaults.colors(
                    thumbColor = RadarCyan,
                    activeTrackColor = RadarCyan,
                    inactiveTrackColor = RadarBorderSubtle
                ),
                modifier = Modifier.testTag("custom_alert_radius_slider")
            )

            HorizontalDivider(color = RadarBorderSubtle.copy(alpha = 0.45f))
            Spacer(modifier = Modifier.height(8.dp))
            Text("Збережені точки («Дім», «Робота», «Рідні»)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Дім", "Робота", "Рідні").forEach { preset ->
                    OutlinedButton(
                        onClick = {
                            newPlaceCategoryLabel = preset
                            showAddPlacePicker = true
                        },
                        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("add_saved_place_$preset")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = RadarCyan, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(preset, color = RadarCyan)
                    }
                }
            }
            if (settings.savedPlaces.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                settings.savedPlaces.forEach { place ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(place.label, style = MaterialTheme.typography.labelLarge, color = RadarGreen)
                            Text("Радіус сповіщень: ${place.customRadiusKm} км", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        IconButton(
                            onClick = { onRemoveSavedPlace(place.id) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("remove_saved_place_${place.id}")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Видалити точку", tint = ThreatBallisticRed)
                        }
                    }
                }
            }
        }

        // Theme, Economy & Language Card
        SettingsCard(
            title = "Тема мапи, економія та мова",
            icon = Icons.Default.Palette
        ) {
            Text("Вигляд мапи", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Залишено лише чисті межі районів і країни (без поділу Києва на райони). За бажанням додайте власний ключ MapTiler нижче.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = mapTilerKeyDraft,
                onValueChange = { mapTilerKeyDraft = it },
                label = { Text("API-ключ MapTiler (необов'язково)") },
                placeholder = { Text("Вставте ключ, обмежений по домену") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_maptiler_key_input"),
                supportingText = {
                    Text(
                        "Ключ зберігається локально. Обмежуйте його по HTTP referrer у кабінеті MapTiler. Attribution: © MapTiler © OpenStreetMap contributors.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onSetMapTilerApiKey(mapTilerKeyDraft) },
                    modifier = Modifier.testTag("settings_maptiler_save_btn")
                ) {
                    Text("Зберегти ключ")
                }
                if (settings.mapTilerApiKey.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            mapTilerKeyDraft = ""
                            onSetMapTilerApiKey("")
                        },
                        modifier = Modifier.testTag("settings_maptiler_clear_btn")
                    ) {
                        Text("Очистити")
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Набір значків цілей", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                com.example.data.model.IconSetVariant.entries.forEach { variant ->
                    FilterChip(
                        selected = settings.iconSetVariant == variant,
                        onClick = { onSetIconSetVariant(variant) },
                        label = { Text(variant.labelUk, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = RadarSurface,
                            selectedContainerColor = RadarCyan.copy(alpha = 0.22f),
                            labelColor = TextSecondary,
                            selectedLabelColor = TextPrimary
                        ),
                        modifier = Modifier.testTag("settings_icon_set_${variant.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Якість анімації польоту", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                com.example.data.model.AnimationQuality.entries.forEach { quality ->
                    FilterChip(
                        selected = settings.animationQuality == quality,
                        onClick = { onSetAnimationQuality(quality) },
                        label = { Text(quality.labelUk, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = RadarSurface,
                            selectedContainerColor = RadarGreen.copy(alpha = 0.22f),
                            labelColor = TextSecondary,
                            selectedLabelColor = TextPrimary
                        ),
                        modifier = Modifier.testTag("settings_anim_quality_${quality.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            AlertSwitchRow(
                title = "Світла тема (денний режим)",
                subtitle = "Висококонтрастна світла тема для яскравого освітлення. За замовчуванням — темна",
                checked = settings.isLightAppTheme,
                testTag = "settings_light_theme_switch"
            ) { checked ->
                onSetLightAppTheme(checked)
            }

            Spacer(modifier = Modifier.height(4.dp))
            AlertSwitchRow(
                title = "Режим для дальтоніків (Okabe-Ito)",
                subtitle = "Спеціальна палітра + унікальні внутрішні мітки всередині кожного значка цілі",
                checked = settings.colorblindMode,
                testTag = "settings_colorblind_mode_switch"
            ) { checked ->
                onSetColorblindMode(checked)
            }

            Spacer(modifier = Modifier.height(4.dp))
            AlertSwitchRow(
                title = "Економний режим батареї й трафіку",
                subtitle = "Рідший інтервал синхронізації та статичні індикатори без постійної пульсації",
                checked = settings.economyModeEnabled,
                testTag = "settings_economy_mode_switch"
            ) { checked ->
                onToggleEconomyMode(checked)
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Language, contentDescription = null, tint = RadarCyan, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Мова інтерфейсу", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = settings.appLanguage == lang,
                        onClick = { onSetAppLanguage(lang) },
                        label = { Text(lang.labelNative, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = RadarSurface,
                            selectedContainerColor = RadarGreen.copy(alpha = 0.22f),
                            labelColor = TextSecondary,
                            selectedLabelColor = TextPrimary
                        ),
                        modifier = Modifier.testTag("settings_language_${lang.code}")
                    )
                }
            }
        }

        // 0b. Target Size & Motion Display Card
        SettingsCard(
            title = "Відображення цілей на мапі",
            icon = Icons.Default.Radar
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Розмір маркерів цілей", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(
                    text = String.format(Locale.US, "%.1fx", settings.targetScale),
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = RadarCyan
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            val scalePresets = listOf(
                0.9f to "Малий",
                1.25f to "Середній",
                1.6f to "Великий"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                scalePresets.forEach { (value, label) ->
                    val isSelected = abs(settings.targetScale - value) < 0.08f
                    FilterChip(
                        selected = isSelected,
                        onClick = { onUpdateTargetScale(value) },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = RadarSurface,
                            selectedContainerColor = RadarCyan.copy(alpha = 0.22f),
                            labelColor = TextSecondary,
                            selectedLabelColor = TextPrimary
                        ),
                        modifier = Modifier.testTag("target_scale_preset_${value}")
                    )
                }
            }
            Slider(
                value = settings.targetScale,
                onValueChange = { onUpdateTargetScale(it) },
                valueRange = 0.8f..2.2f,
                colors = SliderDefaults.colors(
                    thumbColor = RadarCyan,
                    activeTrackColor = RadarCyan,
                    inactiveTrackColor = RadarBorderSubtle
                ),
                modifier = Modifier.testTag("target_scale_slider")
            )
            Spacer(modifier = Modifier.height(4.dp))
            AlertSwitchRow(
                title = "Живий рух цілей по точках",
                subtitle = "Плавне переміщення міток уздовж маршруту та векторів на мапі",
                checked = settings.animateTargetMotion,
                testTag = "animate_motion_switch"
            ) { checked ->
                onUpdateAnimateTargetMotion(checked)
            }
        }

        // 1. Audio Alerts & Notification Triggers
        SettingsCard(
            title = "Звукові сповіщення та пуші",
            icon = Icons.Default.NotificationsActive
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                Surface(
                    color = ThreatBallisticRed.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Потрібен дозвіл Android на показ сповіщень",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            colors = ButtonDefaults.buttonColors(containerColor = ThreatBallisticRed, contentColor = TextPrimary),
                            modifier = Modifier.testTag("request_notif_permission_button")
                        ) {
                            Text("Дозволити")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            AlertSwitchRow(
                title = "Системні push-сповіщення",
                subtitle = if (hasNotifPermission) "При загрозах вашому сектору та відбоях" else "Очікує дозволу Android",
                checked = alerts.notificationsEnabled,
                testTag = "notifications_enabled_switch"
            ) { checked ->
                if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                onUpdateAlertSettings { it.copy(notificationsEnabled = checked) }
            }

            Spacer(modifier = Modifier.height(8.dp))
            AlertSwitchRow(
                title = "Моніторинг у фоні 24/7",
                subtitle = "Перевіряти тривоги і Telegram-канали навіть коли додаток згорнуто",
                checked = alerts.backgroundMonitoringEnabled,
                testTag = "background_monitor_switch"
            ) { checked ->
                if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                onUpdateAlertSettings { it.copy(backgroundMonitoringEnabled = checked) }
            }

            Spacer(modifier = Modifier.height(8.dp))
            AlertSwitchRow(
                title = "Звуковий сигнал тривоги",
                subtitle = "Відтворювати звуковий профіль при новій загрозі",
                checked = alerts.soundAlertsEnabled,
                testTag = "sound_alerts_switch"
            ) { checked ->
                onUpdateAlertSettings { it.copy(soundAlertsEnabled = checked) }
            }

            Spacer(modifier = Modifier.height(8.dp))
            AlertSwitchRow(
                title = "Спокійне голосове озвучення",
                subtitle = "Голосові сповіщення про тривоги, пуски БР та «РБпЛА / Високошвидкісні» лише при курсі на ваше місто",
                checked = alerts.voiceAlertsEnabled,
                testTag = "voice_alerts_switch"
            ) { checked ->
                onUpdateAlertSettings { it.copy(voiceAlertsEnabled = checked) }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Звуковий профіль", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AlertSoundProfile.entries.forEach { profile ->
                    FilterChip(
                        selected = alerts.soundProfile == profile,
                        onClick = { onUpdateAlertSettings { it.copy(soundProfile = profile) } },
                        label = { Text(profile.labelRu, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = RadarSurface,
                            selectedContainerColor = RadarCyan.copy(alpha = 0.22f),
                            labelColor = TextSecondary,
                            selectedLabelColor = TextPrimary
                        ),
                        modifier = Modifier.testTag("sound_profile_${profile.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Гучність сигналу", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(
                    text = "${alerts.alertVolumePercent}%",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = RadarCyan
                )
            }
            Slider(
                value = alerts.alertVolumePercent.toFloat(),
                onValueChange = { vol ->
                    onUpdateAlertSettings { it.copy(alertVolumePercent = vol.toInt()) }
                },
                valueRange = 20f..100f,
                steps = 7,
                colors = SliderDefaults.colors(
                    thumbColor = RadarCyan,
                    activeTrackColor = RadarCyan,
                    inactiveTrackColor = RadarBorderSubtle
                ),
                modifier = Modifier.testTag("alert_volume_slider")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onTestAudioAlert,
                    border = BorderStroke(1.dp, RadarCyan),
                    modifier = Modifier.testTag("test_audio_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = RadarCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Тест звуку", color = RadarCyan)
                }
                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onTestNotification()
                        }
                    },
                    border = BorderStroke(1.dp, RadarGreen),
                    modifier = Modifier.testTag("test_notification_button")
                ) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = RadarGreen, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Тест пуша", color = RadarGreen)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onPreviewVoicePhrase(RadarAlertEngine.PHRASE_REACTIVE_UAV) },
                    border = BorderStroke(1.dp, ThreatUavAmber.copy(alpha = 0.7f)),
                    modifier = Modifier.testTag("preview_voice_reactive_uav")
                ) {
                    Text("Голос: РБпЛА", color = ThreatUavAmber)
                }
                OutlinedButton(
                    onClick = { onPreviewVoicePhrase(RadarAlertEngine.PHRASE_HIGH_SPEED) },
                    border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.75f)),
                    modifier = Modifier.testTag("preview_voice_high_speed")
                ) {
                    Text("Голос: Швидкісна", color = ThreatBallisticRed)
                }
                OutlinedButton(
                    onClick = {
                        val sector = if (home.isConfigured) home.displayLabel else "Київська область"
                        onPreviewVoicePhrase("Повітряна тривога, $sector. Пройдіть в укриття.")
                    },
                    border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.7f)),
                    modifier = Modifier.testTag("preview_voice_air_alert")
                ) {
                    Text("Голос: Тривога", color = RadarCyan)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("Типи загроз", style = MaterialTheme.typography.titleSmall, color = RadarCyan)
            Spacer(modifier = Modifier.height(6.dp))

            AlertSwitchRow(
                title = "Балістика, ракети та авіація",
                subtitle = "Екстрені високошвидкісні загрози",
                checked = alerts.notifyOnBallisticAndMissiles,
                testTag = "trigger_ballistic_switch"
            ) { checked ->
                onUpdateAlertSettings { it.copy(notifyOnBallisticAndMissiles = checked) }
            }
            AlertSwitchRow(
                title = "БпЛА, КАБ та розвіддрони",
                subtitle = "Нові ударні дрони та авіабомби",
                checked = alerts.notifyOnUavAndCab,
                testTag = "trigger_uav_switch"
            ) { checked ->
                onUpdateAlertSettings { it.copy(notifyOnUavAndCab = checked) }
            }
            AlertSwitchRow(
                title = "Сповіщати про відбій тривоги",
                subtitle = "Коли активний регіон повертається у «Чисто»",
                checked = alerts.notifyOnAllClear,
                testTag = "trigger_all_clear_switch"
            ) { checked ->
                onUpdateAlertSettings { it.copy(notifyOnAllClear = checked) }
            }
            AlertSwitchRow(
                title = "Враховувати беззвучний режим",
                subtitle = "Не відтворювати звук, якщо телефон на беззвучному",
                checked = alerts.respectSilentMode,
                testTag = "trigger_respect_silent_switch"
            ) { checked ->
                onUpdateAlertSettings { it.copy(respectSilentMode = checked) }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Тихі години", style = MaterialTheme.typography.titleSmall, color = RadarCyan)
            AlertSwitchRow(
                title = "Увімкнути тихі години",
                subtitle = String.format(
                    Locale.US,
                    "Приглушати звук та голос із %02d:00 до %02d:00",
                    alerts.quietHoursStartHour,
                    alerts.quietHoursEndHour
                ),
                checked = alerts.quietHoursEnabled,
                testTag = "quiet_hours_switch"
            ) { checked ->
                onUpdateAlertSettings { it.copy(quietHoursEnabled = checked) }
            }

            if (alerts.quietHoursEnabled) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = RadarSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RadarBorderSubtle),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    onUpdateAlertSettings {
                                        it.copy(quietHoursStartHour = (it.quietHoursStartHour + 23) % 24)
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("quiet_hours_start_minus")
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Раніше", tint = TextPrimary)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Початок", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text(
                                    text = String.format(Locale.US, "%02d:00", alerts.quietHoursStartHour),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = RadarCyan
                                )
                            }
                            IconButton(
                                onClick = {
                                    onUpdateAlertSettings {
                                        it.copy(quietHoursStartHour = (it.quietHoursStartHour + 1) % 24)
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("quiet_hours_start_plus")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Пізніше", tint = TextPrimary)
                            }
                        }
                    }

                    Surface(
                        color = RadarSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RadarBorderSubtle),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    onUpdateAlertSettings {
                                        it.copy(quietHoursEndHour = (it.quietHoursEndHour + 23) % 24)
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("quiet_hours_end_minus")
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Раніше", tint = TextPrimary)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Кінець", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text(
                                    text = String.format(Locale.US, "%02d:00", alerts.quietHoursEndHour),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = RadarCyan
                                )
                            }
                            IconButton(
                                onClick = {
                                    onUpdateAlertSettings {
                                        it.copy(quietHoursEndHour = (it.quietHoursEndHour + 1) % 24)
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("quiet_hours_end_plus")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Пізніше", tint = TextPrimary)
                            }
                        }
                    }
                }

                AlertSwitchRow(
                    title = "Пропускати балістику та тривоги",
                    subtitle = "Критичні загрози звучатимуть навіть у тихі години",
                    checked = alerts.quietHoursAllowCritical,
                    testTag = "quiet_hours_allow_critical_switch"
                ) { checked ->
                    onUpdateAlertSettings { it.copy(quietHoursAllowCritical = checked) }
                }
            }
        }

        // 2. Refresh & Retention
        SettingsCard(
            title = "Опитування каналів і час життя цілей",
            icon = Icons.Default.Tune
        ) {
            Text("Інтервал автооновлення", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            val intervals = listOf(5 to "5с", 10 to "10с", 15 to "15с", 30 to "30с", 60 to "60с", 0 to "Вручну")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                intervals.forEach { (sec, label) ->
                    FilterChip(
                        selected = settings.refreshIntervalSeconds == sec,
                        onClick = { onUpdateRefreshInterval(sec) },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = RadarSurface,
                            selectedContainerColor = RadarCyan.copy(alpha = 0.22f),
                            labelColor = TextSecondary,
                            selectedLabelColor = TextPrimary
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Утримувати цілі на мапі", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            val retentions = listOf(15 to "15 хв", 35 to "35 хв", 60 to "60 хв")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                retentions.forEach { (min, label) ->
                    FilterChip(
                        selected = settings.targetRetentionMinutes == min,
                        onClick = { onUpdateRetentionMinutes(min) },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = RadarSurface,
                            selectedContainerColor = RadarCyan.copy(alpha = 0.22f),
                            labelColor = TextSecondary,
                            selectedLabelColor = TextPrimary
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Вібрація при загрозі сектору", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Text("Сигнал при загрозі вашому місту чи обраним регіонам", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                Switch(
                    checked = settings.vibrateOnWatchlistThreat,
                    onCheckedChange = onUpdateVibrateWatchlist,
                    modifier = Modifier.testTag("vibrate_watchlist_switch")
                )
            }
        }

        // 3. HUD Branding
        SettingsCard(
            title = "Назва HUD",
            icon = Icons.Default.Settings
        ) {
            OutlinedTextField(
                value = titleDraft,
                onValueChange = { titleDraft = it },
                label = { Text("Назва радара на HUD") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("radar_title_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { onUpdateTitle(titleDraft) },
                colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarDeepBg),
                modifier = Modifier.testTag("save_title_button")
            ) {
                Text("Зберегти назву", fontWeight = FontWeight.SemiBold)
            }
        }

        // 4. Backup JSON
        SettingsCard(
            title = "Резервна копія каналів",
            icon = Icons.Default.Share
        ) {
            Text(
                text = "Переносьте список Telegram-каналів у JSON.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val exported = onExportChannelsJson()
                            clipboard.setText(AnnotatedString(exported))
                            showExportDialog = exported
                        }
                    },
                    border = BorderStroke(1.dp, RadarCyan),
                    modifier = Modifier.testTag("export_channels_button")
                ) {
                    Text("Експорт JSON", color = RadarCyan)
                }
                OutlinedButton(
                    onClick = { showImportDialog = true },
                    border = BorderStroke(1.dp, RadarBorderSubtle),
                    modifier = Modifier.testTag("import_channels_button")
                ) {
                    Text("Імпорт JSON", color = TextPrimary)
                }
            }
        }

        // 5. Disclaimer, Privacy & Attribution
        SettingsCard(
            title = "Інформація, конфіденційність та джерела",
            icon = Icons.Default.Shield
        ) {
            Text(
                text = "Важливе застереження: ABK_MONITOR є неофіційним OSINT-інструментом моніторингу. Дані можуть запізнюватися або містити похибку. Завжди керуйтеся офіційними сигналами Повітряних сил ЗСУ, ДСНС та додатком «Повітряна тривога».",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Джерела: публічні Telegram-канали моніторингу; межі населених пунктів та укриття © OpenStreetMap contributors (ODbL).",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Конфіденційність: обране місто, збережені точки та налаштування сповіщень зберігаються локально на пристрої у DataStore/Room. Повідомлення спільного чату синхронізуються через Firebase Firestore.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
    }

    if (showHomePicker) {
        HomeLocationPickerSheet(
            currentHome = home,
            onSelectCity = onSetHomeCity,
            onSelectRaion = onSetHomeRaion,
            onSelectOblast = onSetHomeOblast,
            onClearHome = onClearHomeLocation,
            onDismiss = { showHomePicker = false }
        )
    }

    if (showAddPlacePicker) {
        HomeLocationPickerSheet(
            currentHome = HomeLocation(),
            onSelectCity = { city ->
                onAddSavedPlace(
                    SavedPlace(
                        id = "${newPlaceCategoryLabel}_${city.id}",
                        label = "$newPlaceCategoryLabel: ${city.nameUk}",
                        cityId = city.id,
                        raionId = city.raionId,
                        oblastId = city.oblastId,
                        customRadiusKm = settings.customAlertRadiusKm
                    )
                )
            },
            onSelectRaion = { raion ->
                onAddSavedPlace(
                    SavedPlace(
                        id = "${newPlaceCategoryLabel}_${raion.id}",
                        label = "$newPlaceCategoryLabel: ${raion.nameUk}",
                        raionId = raion.id,
                        oblastId = raion.oblastId,
                        customRadiusKm = settings.customAlertRadiusKm
                    )
                )
            },
            onSelectOblast = { oblast ->
                onAddSavedPlace(
                    SavedPlace(
                        id = "${newPlaceCategoryLabel}_${oblast.id}",
                        label = "$newPlaceCategoryLabel: ${oblast.nameUk}",
                        oblastId = oblast.id,
                        customRadiusKm = settings.customAlertRadiusKm
                    )
                )
            },
            onClearHome = {},
            onDismiss = { showAddPlacePicker = false },
            title = "Додати точку: $newPlaceCategoryLabel",
            subtitle = "Оберіть місто, село або район для додаткового контролю",
            showCurrentHomeBanner = false
        )
    }

    if (showImportDialog) {
        var jsonInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = RadarSurfaceElevated,
            titleContentColor = TextPrimary,
            title = { Text("Імпорт списку каналів (JSON)") },
            text = {
                OutlinedTextField(
                    value = jsonInput,
                    onValueChange = { jsonInput = it },
                    label = { Text("Вставте JSON") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportChannelsJson(jsonInput)
                        showImportDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarDeepBg)
                ) {
                    Text("Імпортувати")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text("Скасувати", color = TextSecondary)
                }
            }
        )
    }

    if (showExportDialog != null) {
        AlertDialog(
            onDismissRequest = { showExportDialog = null },
            containerColor = RadarSurfaceElevated,
            titleContentColor = TextPrimary,
            title = { Text("JSON скопійовано до буфера") },
            text = {
                Text(
                    text = showExportDialog!!.take(600) + if (showExportDialog!!.length > 600) "\n..." else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { showExportDialog = null }) {
                    Text("Готово", color = RadarCyan)
                }
            }
        )
    }
}

@Composable
private fun AlertSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        color = RadarSurfaceElevated,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, RadarBorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = RadarCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = RadarCyan)
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}
