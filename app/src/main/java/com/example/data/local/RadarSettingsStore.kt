package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.geo.CityGazetteerData
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.model.AlertScopeMode
import com.example.data.model.AlertSettings
import com.example.data.model.AlertSoundProfile
import com.example.data.model.AnimationQuality
import com.example.data.model.AppLanguage
import com.example.data.model.DEFAULT_REACTIVE_TRIGGER_WORDS
import com.example.data.model.HomeLocation
import com.example.data.model.IconSetVariant
import com.example.data.model.AdminTrackMutation
import com.example.data.model.MapErrorReport
import com.example.data.model.MapLayersConfig
import com.example.data.model.MapThemeMode
import com.example.data.model.RadarSettings
import com.example.data.model.ReviewDecisionRecord
import com.example.data.model.SavedPlace
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class LocalChatModerationRecord(
    val senderId: String,
    val senderName: String = "",
    val banned: Boolean = false,
    val mutedUntilMillis: Long = 0L,
    val reason: String = "",
    val moderatorName: String = "",
    val updatedAtMillis: Long = 0L
)

private val Context.radarDataStore by preferencesDataStore(name = "skyradar_settings")

class RadarSettingsStore(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val RADAR_TITLE = stringPreferencesKey("radar_title")
        val CHAT_NICKNAME = stringPreferencesKey("chat_nickname")
        val REFRESH_INTERVAL = intPreferencesKey("refresh_interval_sec")
        val RETENTION_MINUTES = intPreferencesKey("retention_minutes")
        val VIBRATE_WATCHLIST = booleanPreferencesKey("vibrate_watchlist")
        val TARGET_SCALE = floatPreferencesKey("target_scale")
        val ANIMATE_TARGET_MOTION = booleanPreferencesKey("animate_target_motion")
        val HUD_COLLAPSED = booleanPreferencesKey("hud_collapsed")

        val HOME_CITY_ID = stringPreferencesKey("home_city_id")
        val HOME_RAION_ID = stringPreferencesKey("home_raion_id")
        val HOME_OBLAST_ID = stringPreferencesKey("home_oblast_id")
        val HOME_DISPLAY_LABEL = stringPreferencesKey("home_display_label")

        val CUSTOM_ALERT_RADIUS_KM = intPreferencesKey("custom_alert_radius_km")
        val SAVED_PLACES_JSON = stringPreferencesKey("saved_places_json")
        val MAP_THEME_MODE = stringPreferencesKey("map_theme_mode")
        val LAYER_ALERT_RADIUS_RING = booleanPreferencesKey("layer_alert_radius_ring")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val ECONOMY_MODE = booleanPreferencesKey("economy_mode")
        val LAST_SAFE_CHECKIN_MILLIS = longPreferencesKey("last_safe_checkin_millis")
        val LAST_SEEN_CHANGELOG_VERSION = intPreferencesKey("last_seen_changelog_version")
        val SOFT_DELETED_TRACK_IDS_JSON = stringPreferencesKey("soft_deleted_track_ids_json")

        val LAYER_OSM_BASEMAP = booleanPreferencesKey("layer_osm_basemap")
        val LAYER_NATIONAL = booleanPreferencesKey("layer_national_border")
        val LAYER_OBLASTS = booleanPreferencesKey("layer_oblasts")
        val LAYER_RAIONS = booleanPreferencesKey("layer_raions")
        val LAYER_CITY_BORDERS = booleanPreferencesKey("layer_city_borders")
        val LAYER_CITY_LABELS = booleanPreferencesKey("layer_city_labels")
        val LAYER_RIVERS_GRID = booleanPreferencesKey("layer_rivers_grid")
        val LAYER_HIGHWAYS = booleanPreferencesKey("layer_highways")
        val LAYER_APPROACH_CORRIDORS = booleanPreferencesKey("layer_approach_corridors")
        val LAYER_VECTORS = booleanPreferencesKey("layer_vectors")
        val LAYER_ALERT_FILLS = booleanPreferencesKey("layer_alert_fills")
        val LAYER_PREDICTION_CONES = booleanPreferencesKey("layer_prediction_cones")
        val LAYER_LIGHT_MAP_THEME = booleanPreferencesKey("layer_light_map_theme")
        val MIGRATED_OSM_CARTO_V2 = booleanPreferencesKey("migrated_osm_carto_v2")
        val LAYER_VIRAZH_MODE = booleanPreferencesKey("layer_virazh_mode")
        val LAYER_VIRAZH_FORMULAS = booleanPreferencesKey("layer_virazh_formulas")
        val MIGRATED_VIRAZH_V3 = booleanPreferencesKey("migrated_virazh_v3")
        val MIGRATED_NO_ALERT_FILLS_V4 = booleanPreferencesKey("migrated_no_alert_fills_v4")
        val MIGRATED_GREEN_FAST_V5 = booleanPreferencesKey("migrated_green_fast_v5")
        val LAYER_WEEKLY_HEATMAP = booleanPreferencesKey("layer_weekly_heatmap")
        val LAYER_SHELTERS = booleanPreferencesKey("layer_shelters")
        val LAYER_SATELLITE_BASE = booleanPreferencesKey("layer_satellite_base")
        val IS_LIGHT_APP_THEME = booleanPreferencesKey("is_light_app_theme")
        val COLORBLIND_MODE = booleanPreferencesKey("colorblind_mode")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed_v1")
        val MIGRATED_CLEAN_REDESIGN_V6 = booleanPreferencesKey("migrated_clean_redesign_v6")
        val MIGRATED_BORDERS_ONLY_V7 = booleanPreferencesKey("migrated_borders_only_v7")
        val MIGRATED_REALISTIC_WHITE_V8 = booleanPreferencesKey("migrated_realistic_white_v8")
        val MAPTILER_API_KEY = stringPreferencesKey("maptiler_api_key")
        val ANIMATION_QUALITY = stringPreferencesKey("animation_quality")
        val ICON_SET_VARIANT = stringPreferencesKey("icon_set_variant")
        val REACTIVE_TRIGGER_WORDS_JSON = stringPreferencesKey("reactive_trigger_words_json")
        val TARGET_SPEEDS_JSON = stringPreferencesKey("target_speeds_by_type_json")

        val ALERT_SOUND_ENABLED = booleanPreferencesKey("alert_sound_enabled")
        val ALERT_VOICE_ENABLED = booleanPreferencesKey("alert_voice_enabled")
        val ALERT_BG_MONITOR_ENABLED = booleanPreferencesKey("alert_bg_monitor_enabled")
        val ALERT_SOUND_PROFILE = stringPreferencesKey("alert_sound_profile")
        val ALERT_VOLUME_PCT = intPreferencesKey("alert_volume_pct")
        val ALERT_NOTIF_ENABLED = booleanPreferencesKey("alert_notif_enabled")
        val ALERT_SCOPE_MODE = stringPreferencesKey("alert_scope_mode")
        val ALERT_WATCHLIST_ONLY = booleanPreferencesKey("alert_watchlist_only")
        val ALERT_BALLISTIC_MISSILE = booleanPreferencesKey("alert_ballistic_missile")
        val ALERT_UAV_CAB = booleanPreferencesKey("alert_uav_cab")
        val ALERT_ALL_CLEAR = booleanPreferencesKey("alert_all_clear")
        val ALERT_RESPECT_SILENT = booleanPreferencesKey("alert_respect_silent")
        val ALERT_QUIET_HOURS_ENABLED = booleanPreferencesKey("alert_quiet_hours_enabled")
        val ALERT_QUIET_START_HOUR = intPreferencesKey("alert_quiet_start_hour")
        val ALERT_QUIET_END_HOUR = intPreferencesKey("alert_quiet_end_hour")
        val ALERT_QUIET_ALLOW_CRITICAL = booleanPreferencesKey("alert_quiet_allow_critical")
        val ADMIN_TRACK_MUTATIONS_JSON = stringPreferencesKey("admin_track_mutations_json")
        val REVIEW_DECISIONS_JSON = stringPreferencesKey("review_decisions_json")
        val MAP_ERROR_REPORTS_JSON = stringPreferencesKey("map_error_reports_json")
        val CHAT_HIDDEN_MESSAGES_JSON = stringPreferencesKey("chat_hidden_messages_json")
        val CHAT_LOCAL_MODERATIONS_JSON = stringPreferencesKey("chat_local_moderations_json")
        val ADMIN_TARGET_CONFIG_JSON = stringPreferencesKey("admin_target_config_json")
        val ADMIN_CONFIG_HISTORY_JSON = stringPreferencesKey("admin_config_history_json")
        val UNRECOGNIZED_WORDS_JSON = stringPreferencesKey("unrecognized_words_json")
        val ONLY_MY_REGIONS_FILTER = booleanPreferencesKey("only_my_regions_filter")
    }

    val settingsFlow: Flow<RadarSettings> = context.radarDataStore.data.map { prefs ->
        val profile = prefs[Keys.ALERT_SOUND_PROFILE]?.let { raw ->
            runCatching { AlertSoundProfile.valueOf(raw) }.getOrNull()
        } ?: AlertSoundProfile.SOFT_CHIME

        val savedCityId = prefs[Keys.HOME_CITY_ID]?.takeIf { it.isNotBlank() }
        val savedRaionId = prefs[Keys.HOME_RAION_ID]?.takeIf { it.isNotBlank() }
        val savedOblastId = prefs[Keys.HOME_OBLAST_ID]?.takeIf { it.isNotBlank() }
        val resolvedHomeLabel = savedCityId?.let { CityGazetteerData.findCityById(it)?.nameUk }
            ?: savedRaionId?.let { RaionBoundariesData.findRaionById(it)?.nameUk }
            ?: savedOblastId?.let { OblastPolygonsData.findOblastById(it)?.nameUk }
            ?: prefs[Keys.HOME_DISPLAY_LABEL].orEmpty()

        val homeLocation = HomeLocation(
            cityId = savedCityId,
            raionId = savedRaionId,
            oblastId = savedOblastId,
            displayLabel = resolvedHomeLabel
        )

        val legacyWatchlistOnly = prefs[Keys.ALERT_WATCHLIST_ONLY] ?: false
        val scopeMode = prefs[Keys.ALERT_SCOPE_MODE]?.let { raw ->
            runCatching { AlertScopeMode.valueOf(raw) }.getOrNull()
        } ?: when {
            legacyWatchlistOnly -> AlertScopeMode.WATCHLIST_ONLY
            homeLocation.isConfigured -> AlertScopeMode.MY_LOCATION_AND_CORRIDOR
            else -> AlertScopeMode.ALL_UKRAINE
        }

        val storedTitle = prefs[Keys.RADAR_TITLE]?.takeIf { it.isNotBlank() && it != "SKYRADAR" } ?: "ABK_MONITOR"
        val themeMode = prefs[Keys.MAP_THEME_MODE]?.let { raw ->
            runCatching { MapThemeMode.valueOf(raw) }.getOrNull()
        } ?: MapThemeMode.VIRAZH_GREEN
        val appLanguage = prefs[Keys.APP_LANGUAGE]?.let { raw ->
            runCatching { AppLanguage.valueOf(raw) }.getOrNull()
        } ?: AppLanguage.UK
        val savedPlaces = prefs[Keys.SAVED_PLACES_JSON].orEmpty().let { raw ->
            if (raw.isBlank()) emptyList()
            else runCatching { json.decodeFromString<List<SavedPlace>>(raw) }.getOrDefault(emptyList())
        }

        val isLightAppTheme = prefs[Keys.IS_LIGHT_APP_THEME] ?: false
        val bordersOnlyV7 = prefs[Keys.MIGRATED_BORDERS_ONLY_V7] == true
        val animQuality = prefs[Keys.ANIMATION_QUALITY]?.let { raw ->
            runCatching { AnimationQuality.valueOf(raw) }.getOrNull()
        } ?: AnimationQuality.FULL
        val realisticWhiteV8 = prefs[Keys.MIGRATED_REALISTIC_WHITE_V8] == true
        val iconSetVariant = if (realisticWhiteV8) {
            prefs[Keys.ICON_SET_VARIANT]?.let { raw ->
                runCatching { IconSetVariant.valueOf(raw) }.getOrNull()
            } ?: IconSetVariant.REALISTIC_WHITE
        } else {
            IconSetVariant.REALISTIC_WHITE
        }
        val reactiveWords = prefs[Keys.REACTIVE_TRIGGER_WORDS_JSON].orEmpty().let { raw ->
            if (raw.isBlank()) DEFAULT_REACTIVE_TRIGGER_WORDS
            else runCatching { json.decodeFromString<List<String>>(raw) }
                .getOrDefault(DEFAULT_REACTIVE_TRIGGER_WORDS)
                .filter { it.isNotBlank() }
                .ifEmpty { DEFAULT_REACTIVE_TRIGGER_WORDS }
        }
        val targetSpeeds = prefs[Keys.TARGET_SPEEDS_JSON].orEmpty().let { raw ->
            if (raw.isBlank()) emptyMap()
            else runCatching { json.decodeFromString<Map<String, Int>>(raw) }.getOrDefault(emptyMap())
        }
        val mapTilerKey = prefs[Keys.MAPTILER_API_KEY].orEmpty().trim()
        RadarSettings(
            radarTitle = storedTitle,
            chatNickname = prefs[Keys.CHAT_NICKNAME].orEmpty(),
            refreshIntervalSeconds = if (prefs[Keys.MIGRATED_GREEN_FAST_V5] == true) {
                prefs[Keys.REFRESH_INTERVAL] ?: 6
            } else {
                6
            },
            targetRetentionMinutes = if (realisticWhiteV8) (prefs[Keys.RETENTION_MINUTES] ?: 60) else 60,
            vibrateOnWatchlistThreat = prefs[Keys.VIBRATE_WATCHLIST] ?: true,
            targetScale = (prefs[Keys.TARGET_SCALE] ?: 1.25f).coerceIn(0.8f, 2.2f),
            animateTargetMotion = prefs[Keys.ANIMATE_TARGET_MOTION] ?: true,
            homeLocation = homeLocation,
            customAlertRadiusKm = (prefs[Keys.CUSTOM_ALERT_RADIUS_KM] ?: 35).coerceIn(10, 120),
            savedPlaces = savedPlaces,
            appLanguage = appLanguage,
            economyModeEnabled = prefs[Keys.ECONOMY_MODE] ?: false,
            isHudCollapsed = if (bordersOnlyV7) (prefs[Keys.HUD_COLLAPSED] ?: false) else false,
            isLightAppTheme = isLightAppTheme,
            colorblindMode = prefs[Keys.COLORBLIND_MODE] ?: false,
            hasCompletedOnboarding = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            lastSafeCheckInMillis = prefs[Keys.LAST_SAFE_CHECKIN_MILLIS]?.takeIf { it > 0L },
            lastSeenChangelogVersion = prefs[Keys.LAST_SEEN_CHANGELOG_VERSION] ?: 0,
            mapTilerApiKey = mapTilerKey,
            animationQuality = animQuality,
            iconSetVariant = iconSetVariant,
            reactiveTriggerWords = reactiveWords,
            targetSpeedsByType = targetSpeeds,
            adminTargetConfig = prefs[Keys.ADMIN_TARGET_CONFIG_JSON]?.let { raw ->
                runCatching { json.decodeFromString<com.example.data.model.AdminTargetConfig>(raw) }.getOrNull()
            } ?: com.example.data.model.AdminTargetConfig(),
            onlyMyRegionsFilter = prefs[Keys.ONLY_MY_REGIONS_FILTER] ?: false,
            layers = MapLayersConfig(
                showOsmBaseMap = if (bordersOnlyV7) (prefs[Keys.LAYER_OSM_BASEMAP] ?: false) else false,
                showSatelliteBase = false,
                showNationalBorder = prefs[Keys.LAYER_NATIONAL] ?: true,
                showOblastBorders = prefs[Keys.LAYER_OBLASTS] ?: true,
                showRaionBorders = prefs[Keys.LAYER_RAIONS] ?: true,
                showCityBoundaries = false,
                showCityLabels = prefs[Keys.LAYER_CITY_LABELS] ?: true,
                showRiversAndGrid = false,
                showHighways = false,
                showApproachCorridors = false,
                showTrajectoryVectors = prefs[Keys.LAYER_VECTORS] ?: true,
                showAlertFills = prefs[Keys.LAYER_ALERT_FILLS] ?: false,
                showPredictionCones = prefs[Keys.LAYER_PREDICTION_CONES] ?: true,
                isLightMapTheme = isLightAppTheme,
                isVirazhMode = false,
                showVirazhFormulas = false,
                showWeeklyHeatmap = false,
                themeMode = if (isLightAppTheme) MapThemeMode.DARK_TACTICAL else MapThemeMode.DARK_TACTICAL,
                showAlertRadiusRing = prefs[Keys.LAYER_ALERT_RADIUS_RING] ?: true,
                showShelters = prefs[Keys.LAYER_SHELTERS] ?: false
            ),
            alerts = AlertSettings(
                soundAlertsEnabled = prefs[Keys.ALERT_SOUND_ENABLED] ?: true,
                voiceAlertsEnabled = prefs[Keys.ALERT_VOICE_ENABLED] ?: true,
                backgroundMonitoringEnabled = prefs[Keys.ALERT_BG_MONITOR_ENABLED] ?: true,
                soundProfile = profile,
                alertVolumePercent = (prefs[Keys.ALERT_VOLUME_PCT] ?: 80).coerceIn(20, 100),
                notificationsEnabled = prefs[Keys.ALERT_NOTIF_ENABLED] ?: true,
                scopeMode = scopeMode,
                notifyScopeWatchlistOnly = scopeMode == AlertScopeMode.WATCHLIST_ONLY,
                notifyOnBallisticAndMissiles = prefs[Keys.ALERT_BALLISTIC_MISSILE] ?: true,
                notifyOnUavAndCab = prefs[Keys.ALERT_UAV_CAB] ?: true,
                notifyOnAllClear = prefs[Keys.ALERT_ALL_CLEAR] ?: true,
                respectSilentMode = prefs[Keys.ALERT_RESPECT_SILENT] ?: true,
                quietHoursEnabled = prefs[Keys.ALERT_QUIET_HOURS_ENABLED] ?: false,
                quietHoursStartHour = (prefs[Keys.ALERT_QUIET_START_HOUR] ?: 23).coerceIn(0, 23),
                quietHoursEndHour = (prefs[Keys.ALERT_QUIET_END_HOUR] ?: 7).coerceIn(0, 23),
                quietHoursAllowCritical = prefs[Keys.ALERT_QUIET_ALLOW_CRITICAL] ?: true
            )
        )
    }

    val softDeletedTrackIdsFlow: Flow<Set<String>> = context.radarDataStore.data.map { prefs ->
        val raw = prefs[Keys.SOFT_DELETED_TRACK_IDS_JSON].orEmpty()
        if (raw.isBlank()) emptySet()
        else runCatching { json.decodeFromString<List<String>>(raw).toSet() }.getOrDefault(emptySet())
    }

    val adminTrackMutationsFlow: Flow<List<AdminTrackMutation>> = context.radarDataStore.data.map { prefs ->
        val raw = prefs[Keys.ADMIN_TRACK_MUTATIONS_JSON].orEmpty()
        if (raw.isBlank()) emptyList()
        else runCatching { json.decodeFromString<List<AdminTrackMutation>>(raw) }.getOrDefault(emptyList())
    }

    val reviewDecisionsFlow: Flow<Map<String, ReviewDecisionRecord>> = context.radarDataStore.data.map { prefs ->
        val raw = prefs[Keys.REVIEW_DECISIONS_JSON].orEmpty()
        if (raw.isBlank()) emptyMap()
        else runCatching {
            json.decodeFromString<List<ReviewDecisionRecord>>(raw).associateBy { it.messageId }
        }.getOrDefault(emptyMap())
    }

    suspend fun softDeleteTrackId(trackId: String) {
        context.radarDataStore.edit { prefs ->
            val current = prefs[Keys.SOFT_DELETED_TRACK_IDS_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
            }
            val next = (current.filter { it != trackId } + trackId).takeLast(120)
            prefs[Keys.SOFT_DELETED_TRACK_IDS_JSON] = json.encodeToString(next)
        }
    }

    suspend fun restoreTrackId(trackId: String) {
        context.radarDataStore.edit { prefs ->
            val current = prefs[Keys.SOFT_DELETED_TRACK_IDS_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
            }
            val next = current.filter { it != trackId }
            prefs[Keys.SOFT_DELETED_TRACK_IDS_JSON] = json.encodeToString(next)
        }
    }

    suspend fun addAdminTrackMutation(mutation: AdminTrackMutation) {
        context.radarDataStore.edit { prefs ->
            val current = prefs[Keys.ADMIN_TRACK_MUTATIONS_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { json.decodeFromString<List<AdminTrackMutation>>(raw) }.getOrDefault(emptyList())
            }
            val cutoff = System.currentTimeMillis() - 12 * 60 * 60_000L
            val next = (current.filter { it.createdAtMillis >= cutoff } + mutation).takeLast(120)
            prefs[Keys.ADMIN_TRACK_MUTATIONS_JSON] = json.encodeToString(next)
        }
    }

    suspend fun saveReviewDecision(record: ReviewDecisionRecord) {
        context.radarDataStore.edit { prefs ->
            val current = prefs[Keys.REVIEW_DECISIONS_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { json.decodeFromString<List<ReviewDecisionRecord>>(raw) }.getOrDefault(emptyList())
            }
            val cutoff = System.currentTimeMillis() - 12 * 60 * 60_000L
            val next = (current.filter { it.updatedAtMillis >= cutoff && it.messageId != record.messageId } + record).takeLast(200)
            prefs[Keys.REVIEW_DECISIONS_JSON] = json.encodeToString(next)
        }
    }

    val mapErrorReportsFlow: Flow<List<MapErrorReport>> = context.radarDataStore.data.map { prefs ->
        val raw = prefs[Keys.MAP_ERROR_REPORTS_JSON].orEmpty()
        if (raw.isBlank()) emptyList()
        else runCatching {
            json.decodeFromString<List<MapErrorReport>>(raw).sortedByDescending { it.createdAtMillis }
        }.getOrDefault(emptyList())
    }

    val hiddenChatMessagesFlow: Flow<Map<String, String>> = context.radarDataStore.data.map { prefs ->
        val raw = prefs[Keys.CHAT_HIDDEN_MESSAGES_JSON].orEmpty()
        if (raw.isBlank()) emptyMap()
        else runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
    }

    val localChatModerationsFlow: Flow<List<LocalChatModerationRecord>> = context.radarDataStore.data.map { prefs ->
        val raw = prefs[Keys.CHAT_LOCAL_MODERATIONS_JSON].orEmpty()
        if (raw.isBlank()) emptyList()
        else runCatching { json.decodeFromString<List<LocalChatModerationRecord>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun addMapErrorReport(report: MapErrorReport) {
        context.radarDataStore.edit { prefs ->
            val current = prefs[Keys.MAP_ERROR_REPORTS_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { json.decodeFromString<List<MapErrorReport>>(raw) }.getOrDefault(emptyList())
            }
            val next = (listOf(report) + current.filter { it.id != report.id }).take(80)
            prefs[Keys.MAP_ERROR_REPORTS_JSON] = json.encodeToString(next)
        }
    }

    suspend fun updateMapErrorReportStatus(reportId: String, status: String) {
        context.radarDataStore.edit { prefs ->
            val current = prefs[Keys.MAP_ERROR_REPORTS_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { json.decodeFromString<List<MapErrorReport>>(raw) }.getOrDefault(emptyList())
            }
            val next = current.map { if (it.id == reportId) it.copy(status = status) else it }
            prefs[Keys.MAP_ERROR_REPORTS_JSON] = json.encodeToString(next)
        }
    }

    suspend fun hideChatMessage(messageId: String, deletedBy: String) {
        context.radarDataStore.edit { prefs ->
            val current = prefs[Keys.CHAT_HIDDEN_MESSAGES_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyMap()
                else runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
            }
            val next = (current + (messageId to deletedBy.ifBlank { "Модератор" }))
            val trimmed = if (next.size > 300) next.entries.drop(next.size - 300).associate { it.toPair() } else next
            prefs[Keys.CHAT_HIDDEN_MESSAGES_JSON] = json.encodeToString(trimmed)
        }
    }

    suspend fun upsertChatModeration(record: LocalChatModerationRecord) {
        context.radarDataStore.edit { prefs ->
            val current = prefs[Keys.CHAT_LOCAL_MODERATIONS_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { json.decodeFromString<List<LocalChatModerationRecord>>(raw) }.getOrDefault(emptyList())
            }
            val next = (current.filter { it.senderId != record.senderId } + record).takeLast(120)
            prefs[Keys.CHAT_LOCAL_MODERATIONS_JSON] = json.encodeToString(next)
        }
    }

    suspend fun removeChatModeration(senderId: String) {
        context.radarDataStore.edit { prefs ->
            val current = prefs[Keys.CHAT_LOCAL_MODERATIONS_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { json.decodeFromString<List<LocalChatModerationRecord>>(raw) }.getOrDefault(emptyList())
            }
            prefs[Keys.CHAT_LOCAL_MODERATIONS_JSON] = json.encodeToString(current.filter { it.senderId != senderId })
        }
    }

    suspend fun updateTitle(title: String) {
        context.radarDataStore.edit { it[Keys.RADAR_TITLE] = title.trim().ifBlank { "ABK_MONITOR" } }
    }

    suspend fun updateChatNickname(nickname: String) {
        val clean = nickname.trim().replace(Regex("\\s+"), " ").take(40)
        context.radarDataStore.edit { it[Keys.CHAT_NICKNAME] = clean }
    }

    suspend fun updateRefreshInterval(seconds: Int) {
        context.radarDataStore.edit { it[Keys.REFRESH_INTERVAL] = seconds }
    }

    suspend fun updateRetentionMinutes(minutes: Int) {
        context.radarDataStore.edit { it[Keys.RETENTION_MINUTES] = minutes }
    }

    suspend fun updateVibrateWatchlist(enabled: Boolean) {
        context.radarDataStore.edit { it[Keys.VIBRATE_WATCHLIST] = enabled }
    }

    suspend fun updateHudCollapsed(collapsed: Boolean) {
        context.radarDataStore.edit { it[Keys.HUD_COLLAPSED] = collapsed }
    }

    suspend fun updateTargetScale(scale: Float) {
        context.radarDataStore.edit { it[Keys.TARGET_SCALE] = scale.coerceIn(0.8f, 2.2f) }
    }

    suspend fun updateAnimateTargetMotion(enabled: Boolean) {
        context.radarDataStore.edit { it[Keys.ANIMATE_TARGET_MOTION] = enabled }
    }

    suspend fun updateCustomAlertRadiusKm(radiusKm: Int) {
        context.radarDataStore.edit { it[Keys.CUSTOM_ALERT_RADIUS_KM] = radiusKm.coerceIn(10, 120) }
    }

    suspend fun addOrUpdateSavedPlace(place: SavedPlace) {
        context.radarDataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_PLACES_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { json.decodeFromString<List<SavedPlace>>(raw) }.getOrDefault(emptyList())
            }
            val next = (current.filter { it.id != place.id } + place).take(12)
            prefs[Keys.SAVED_PLACES_JSON] = json.encodeToString(next)
        }
    }

    suspend fun removeSavedPlace(placeId: String) {
        context.radarDataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_PLACES_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { json.decodeFromString<List<SavedPlace>>(raw) }.getOrDefault(emptyList())
            }
            prefs[Keys.SAVED_PLACES_JSON] = json.encodeToString(current.filter { it.id != placeId })
        }
    }

    suspend fun updateMapThemeMode(mode: MapThemeMode) {
        context.radarDataStore.edit { it[Keys.MAP_THEME_MODE] = mode.name }
    }

    suspend fun updateAppLanguage(language: AppLanguage) {
        context.radarDataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
    }

    suspend fun updateEconomyMode(enabled: Boolean) {
        context.radarDataStore.edit { prefs ->
            prefs[Keys.ECONOMY_MODE] = enabled
            if (enabled) {
                prefs[Keys.REFRESH_INTERVAL] = maxOf(prefs[Keys.REFRESH_INTERVAL] ?: 6, 15)
            }
        }
    }

    suspend fun recordSafeCheckIn(timestampMillis: Long = System.currentTimeMillis()) {
        context.radarDataStore.edit { it[Keys.LAST_SAFE_CHECKIN_MILLIS] = timestampMillis }
    }

    suspend fun markChangelogSeen(version: Int) {
        context.radarDataStore.edit { it[Keys.LAST_SEEN_CHANGELOG_VERSION] = version }
    }

    suspend fun updateLightAppTheme(isLight: Boolean) {
        context.radarDataStore.edit { prefs ->
            prefs[Keys.IS_LIGHT_APP_THEME] = isLight
            prefs[Keys.LAYER_LIGHT_MAP_THEME] = isLight
            prefs[Keys.MIGRATED_CLEAN_REDESIGN_V6] = true
        }
    }

    suspend fun updateColorblindMode(enabled: Boolean) {
        context.radarDataStore.edit { prefs ->
            prefs[Keys.COLORBLIND_MODE] = enabled
            prefs[Keys.MIGRATED_CLEAN_REDESIGN_V6] = true
        }
    }

    suspend fun markOnboardingCompleted() {
        context.radarDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = true
            prefs[Keys.MIGRATED_CLEAN_REDESIGN_V6] = true
            prefs[Keys.MIGRATED_BORDERS_ONLY_V7] = true
        }
    }

    suspend fun updateMapTilerApiKey(apiKey: String) {
        context.radarDataStore.edit { prefs ->
            val clean = apiKey.trim().take(128)
            prefs[Keys.MAPTILER_API_KEY] = clean
            if (clean.isNotEmpty()) {
                prefs[Keys.LAYER_OSM_BASEMAP] = true
            }
            prefs[Keys.MIGRATED_BORDERS_ONLY_V7] = true
        }
    }

    suspend fun updateAnimationQuality(quality: AnimationQuality) {
        context.radarDataStore.edit { prefs ->
            prefs[Keys.ANIMATION_QUALITY] = quality.name
            prefs[Keys.ANIMATE_TARGET_MOTION] = quality != AnimationQuality.OFF
        }
    }

    suspend fun updateIconSetVariant(variant: IconSetVariant) {
        context.radarDataStore.edit { prefs ->
            prefs[Keys.ICON_SET_VARIANT] = variant.name
            prefs[Keys.MIGRATED_REALISTIC_WHITE_V8] = true
        }
    }

    suspend fun updateReactiveTriggerWords(words: List<String>) {
        val cleaned = words.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(60)
        context.radarDataStore.edit { prefs ->
            prefs[Keys.REACTIVE_TRIGGER_WORDS_JSON] = json.encodeToString(
                cleaned.ifEmpty { DEFAULT_REACTIVE_TRIGGER_WORDS }
            )
        }
    }

    suspend fun updateTargetSpeedsByType(speeds: Map<String, Int>) {
        val sanitized = speeds.mapNotNull { (k, v) ->
            if (k.isBlank() || v !in 40..12000) null else k to v
        }.toMap()
        context.radarDataStore.edit { prefs ->
            prefs[Keys.TARGET_SPEEDS_JSON] = json.encodeToString(sanitized)
        }
    }

    suspend fun updateHomeLocation(home: HomeLocation, autoScope: Boolean = true) {
        context.radarDataStore.edit { prefs ->
            prefs[Keys.HOME_CITY_ID] = home.cityId.orEmpty()
            prefs[Keys.HOME_RAION_ID] = home.raionId.orEmpty()
            prefs[Keys.HOME_OBLAST_ID] = home.oblastId.orEmpty()
            prefs[Keys.HOME_DISPLAY_LABEL] = home.displayLabel
            if (autoScope) {
                val nextScope = if (home.isConfigured) {
                    AlertScopeMode.MY_LOCATION_AND_CORRIDOR
                } else {
                    AlertScopeMode.ALL_UKRAINE
                }
                prefs[Keys.ALERT_SCOPE_MODE] = nextScope.name
                prefs[Keys.ALERT_WATCHLIST_ONLY] = false
            }
        }
    }

    suspend fun updateLayers(transform: (MapLayersConfig) -> MapLayersConfig) {
        context.radarDataStore.edit { prefs ->
            val currentTheme = prefs[Keys.MAP_THEME_MODE]?.let { raw ->
                runCatching { MapThemeMode.valueOf(raw) }.getOrNull()
            } ?: MapThemeMode.DARK_TACTICAL
            val isLight = prefs[Keys.IS_LIGHT_APP_THEME] ?: false
            val current = MapLayersConfig(
                showOsmBaseMap = prefs[Keys.LAYER_OSM_BASEMAP] ?: true,
                showSatelliteBase = prefs[Keys.LAYER_SATELLITE_BASE] ?: false,
                showNationalBorder = prefs[Keys.LAYER_NATIONAL] ?: true,
                showOblastBorders = prefs[Keys.LAYER_OBLASTS] ?: true,
                showRaionBorders = prefs[Keys.LAYER_RAIONS] ?: true,
                showCityBoundaries = prefs[Keys.LAYER_CITY_BORDERS] ?: false,
                showCityLabels = prefs[Keys.LAYER_CITY_LABELS] ?: true,
                showRiversAndGrid = prefs[Keys.LAYER_RIVERS_GRID] ?: true,
                showHighways = prefs[Keys.LAYER_HIGHWAYS] ?: false,
                showApproachCorridors = prefs[Keys.LAYER_APPROACH_CORRIDORS] ?: false,
                showTrajectoryVectors = prefs[Keys.LAYER_VECTORS] ?: true,
                showAlertFills = prefs[Keys.LAYER_ALERT_FILLS] ?: false,
                showPredictionCones = prefs[Keys.LAYER_PREDICTION_CONES] ?: true,
                isLightMapTheme = isLight,
                isVirazhMode = false,
                showVirazhFormulas = false,
                showWeeklyHeatmap = prefs[Keys.LAYER_WEEKLY_HEATMAP] ?: false,
                themeMode = currentTheme,
                showAlertRadiusRing = prefs[Keys.LAYER_ALERT_RADIUS_RING] ?: true,
                showShelters = prefs[Keys.LAYER_SHELTERS] ?: false
            )
            val next = transform(current)
            prefs[Keys.LAYER_OSM_BASEMAP] = next.showOsmBaseMap
            prefs[Keys.LAYER_SATELLITE_BASE] = next.showSatelliteBase
            prefs[Keys.LAYER_NATIONAL] = next.showNationalBorder
            prefs[Keys.LAYER_OBLASTS] = next.showOblastBorders
            prefs[Keys.LAYER_RAIONS] = next.showRaionBorders
            prefs[Keys.LAYER_CITY_BORDERS] = next.showCityBoundaries
            prefs[Keys.LAYER_CITY_LABELS] = next.showCityLabels
            prefs[Keys.LAYER_RIVERS_GRID] = next.showRiversAndGrid
            prefs[Keys.LAYER_HIGHWAYS] = next.showHighways
            prefs[Keys.LAYER_APPROACH_CORRIDORS] = next.showApproachCorridors
            prefs[Keys.LAYER_VECTORS] = next.showTrajectoryVectors
            prefs[Keys.LAYER_ALERT_FILLS] = next.showAlertFills
            prefs[Keys.MIGRATED_NO_ALERT_FILLS_V4] = true
            prefs[Keys.LAYER_PREDICTION_CONES] = next.showPredictionCones
            prefs[Keys.LAYER_LIGHT_MAP_THEME] = next.isLightMapTheme
            prefs[Keys.IS_LIGHT_APP_THEME] = next.isLightMapTheme
            prefs[Keys.MIGRATED_OSM_CARTO_V2] = true
            prefs[Keys.LAYER_VIRAZH_MODE] = false
            prefs[Keys.LAYER_VIRAZH_FORMULAS] = false
            prefs[Keys.LAYER_WEEKLY_HEATMAP] = next.showWeeklyHeatmap
            prefs[Keys.MAP_THEME_MODE] = next.themeMode.name
            prefs[Keys.LAYER_ALERT_RADIUS_RING] = next.showAlertRadiusRing
            prefs[Keys.LAYER_SHELTERS] = next.showShelters
            prefs[Keys.MIGRATED_VIRAZH_V3] = true
            prefs[Keys.MIGRATED_GREEN_FAST_V5] = true
            prefs[Keys.MIGRATED_CLEAN_REDESIGN_V6] = true
        }
    }

    suspend fun ensureOsmCartoDefaultMigration() {
        context.radarDataStore.edit { prefs ->
            if (prefs[Keys.MIGRATED_GREEN_FAST_V5] != true) {
                prefs[Keys.LAYER_ALERT_FILLS] = false
                prefs[Keys.REFRESH_INTERVAL] = 6
                prefs[Keys.MIGRATED_OSM_CARTO_V2] = true
                prefs[Keys.MIGRATED_VIRAZH_V3] = true
                prefs[Keys.MIGRATED_NO_ALERT_FILLS_V4] = true
                prefs[Keys.MIGRATED_GREEN_FAST_V5] = true
            }
            if (prefs[Keys.MIGRATED_CLEAN_REDESIGN_V6] != true) {
                prefs[Keys.LAYER_VIRAZH_FORMULAS] = false
                prefs[Keys.LAYER_VIRAZH_MODE] = false
                prefs[Keys.MAP_THEME_MODE] = MapThemeMode.DARK_TACTICAL.name
                prefs[Keys.HUD_COLLAPSED] = false
                prefs[Keys.MIGRATED_CLEAN_REDESIGN_V6] = true
            }
            if (prefs[Keys.MIGRATED_BORDERS_ONLY_V7] != true) {
                prefs[Keys.LAYER_OSM_BASEMAP] = false
                prefs[Keys.LAYER_SATELLITE_BASE] = false
                prefs[Keys.LAYER_RIVERS_GRID] = false
                prefs[Keys.LAYER_HIGHWAYS] = false
                prefs[Keys.LAYER_WEEKLY_HEATMAP] = false
                prefs[Keys.LAYER_NATIONAL] = true
                prefs[Keys.LAYER_RAIONS] = true
                prefs[Keys.LAYER_OBLASTS] = true
                prefs[Keys.MIGRATED_BORDERS_ONLY_V7] = true
            }
            if (prefs[Keys.MIGRATED_REALISTIC_WHITE_V8] != true) {
                prefs[Keys.ICON_SET_VARIANT] = IconSetVariant.REALISTIC_WHITE.name
                prefs[Keys.RETENTION_MINUTES] = (prefs[Keys.RETENTION_MINUTES] ?: 60).coerceAtLeast(60)
                prefs[Keys.MIGRATED_REALISTIC_WHITE_V8] = true
            }
        }
    }

    suspend fun updateAlertSettings(transform: (AlertSettings) -> AlertSettings) {
        context.radarDataStore.edit { prefs ->
            val profile = prefs[Keys.ALERT_SOUND_PROFILE]?.let { raw ->
                runCatching { AlertSoundProfile.valueOf(raw) }.getOrNull()
            } ?: AlertSoundProfile.SOFT_CHIME
            val legacyWatchlist = prefs[Keys.ALERT_WATCHLIST_ONLY] ?: false
            val scope = prefs[Keys.ALERT_SCOPE_MODE]?.let { raw ->
                runCatching { AlertScopeMode.valueOf(raw) }.getOrNull()
            } ?: if (legacyWatchlist) AlertScopeMode.WATCHLIST_ONLY else AlertScopeMode.ALL_UKRAINE

            val current = AlertSettings(
                soundAlertsEnabled = prefs[Keys.ALERT_SOUND_ENABLED] ?: true,
                voiceAlertsEnabled = prefs[Keys.ALERT_VOICE_ENABLED] ?: true,
                backgroundMonitoringEnabled = prefs[Keys.ALERT_BG_MONITOR_ENABLED] ?: true,
                soundProfile = profile,
                alertVolumePercent = (prefs[Keys.ALERT_VOLUME_PCT] ?: 80).coerceIn(20, 100),
                notificationsEnabled = prefs[Keys.ALERT_NOTIF_ENABLED] ?: true,
                scopeMode = scope,
                notifyScopeWatchlistOnly = scope == AlertScopeMode.WATCHLIST_ONLY,
                notifyOnBallisticAndMissiles = prefs[Keys.ALERT_BALLISTIC_MISSILE] ?: true,
                notifyOnUavAndCab = prefs[Keys.ALERT_UAV_CAB] ?: true,
                notifyOnAllClear = prefs[Keys.ALERT_ALL_CLEAR] ?: true,
                respectSilentMode = prefs[Keys.ALERT_RESPECT_SILENT] ?: true,
                quietHoursEnabled = prefs[Keys.ALERT_QUIET_HOURS_ENABLED] ?: false,
                quietHoursStartHour = (prefs[Keys.ALERT_QUIET_START_HOUR] ?: 23).coerceIn(0, 23),
                quietHoursEndHour = (prefs[Keys.ALERT_QUIET_END_HOUR] ?: 7).coerceIn(0, 23),
                quietHoursAllowCritical = prefs[Keys.ALERT_QUIET_ALLOW_CRITICAL] ?: true
            )
            val next = transform(current)
            val resolvedScope = if (next.scopeMode != current.scopeMode) {
                next.scopeMode
            } else if (next.notifyScopeWatchlistOnly != current.notifyScopeWatchlistOnly) {
                if (next.notifyScopeWatchlistOnly) AlertScopeMode.WATCHLIST_ONLY else AlertScopeMode.ALL_UKRAINE
            } else {
                next.scopeMode
            }
            prefs[Keys.ALERT_SOUND_ENABLED] = next.soundAlertsEnabled
            prefs[Keys.ALERT_VOICE_ENABLED] = next.voiceAlertsEnabled
            prefs[Keys.ALERT_BG_MONITOR_ENABLED] = next.backgroundMonitoringEnabled
            prefs[Keys.ALERT_SOUND_PROFILE] = next.soundProfile.name
            prefs[Keys.ALERT_VOLUME_PCT] = next.alertVolumePercent.coerceIn(20, 100)
            prefs[Keys.ALERT_NOTIF_ENABLED] = next.notificationsEnabled
            prefs[Keys.ALERT_SCOPE_MODE] = resolvedScope.name
            prefs[Keys.ALERT_WATCHLIST_ONLY] = resolvedScope == AlertScopeMode.WATCHLIST_ONLY
            prefs[Keys.ALERT_BALLISTIC_MISSILE] = next.notifyOnBallisticAndMissiles
            prefs[Keys.ALERT_UAV_CAB] = next.notifyOnUavAndCab
            prefs[Keys.ALERT_ALL_CLEAR] = next.notifyOnAllClear
            prefs[Keys.ALERT_RESPECT_SILENT] = next.respectSilentMode
            prefs[Keys.ALERT_QUIET_HOURS_ENABLED] = next.quietHoursEnabled
            prefs[Keys.ALERT_QUIET_START_HOUR] = next.quietHoursStartHour.coerceIn(0, 23)
            prefs[Keys.ALERT_QUIET_END_HOUR] = next.quietHoursEndHour.coerceIn(0, 23)
            prefs[Keys.ALERT_QUIET_ALLOW_CRITICAL] = next.quietHoursAllowCritical
        }
    }

    val adminConfigHistoryFlow: Flow<List<com.example.data.model.AdminConfigHistoryEntry>> =
        context.radarDataStore.data.map { prefs ->
            prefs[Keys.ADMIN_CONFIG_HISTORY_JSON]?.let { raw ->
                runCatching {
                    json.decodeFromString<List<com.example.data.model.AdminConfigHistoryEntry>>(raw)
                }.getOrNull()
            } ?: emptyList()
        }

    val unrecognizedWordsFlow: Flow<List<com.example.data.model.UnrecognizedWordItem>> =
        context.radarDataStore.data.map { prefs ->
            prefs[Keys.UNRECOGNIZED_WORDS_JSON]?.let { raw ->
                runCatching {
                    json.decodeFromString<List<com.example.data.model.UnrecognizedWordItem>>(raw)
                }.getOrNull()
            } ?: emptyList()
        }

    suspend fun saveAdminTargetConfig(
        config: com.example.data.model.AdminTargetConfig,
        historyEntry: com.example.data.model.AdminConfigHistoryEntry? = null
    ) {
        context.radarDataStore.edit { prefs ->
            prefs[Keys.ADMIN_TARGET_CONFIG_JSON] = json.encodeToString(config)
            prefs[Keys.TARGET_SCALE] = config.iconScale.coerceIn(0.8f, 2.2f)
            prefs[Keys.ANIMATION_QUALITY] = config.animationQualityName
            val reactive = config.triggerDictionary[com.example.data.model.ThreatType.REACTIVE_UAV.name]
            if (!reactive.isNullOrEmpty()) {
                prefs[Keys.REACTIVE_TRIGGER_WORDS_JSON] = json.encodeToString(reactive)
            }
            val speedMap = config.typePhysics.mapValues { it.value.speedKmh }
            prefs[Keys.TARGET_SPEEDS_JSON] = json.encodeToString(speedMap)
            if (historyEntry != null) {
                val existing = prefs[Keys.ADMIN_CONFIG_HISTORY_JSON]?.let { raw ->
                    runCatching {
                        json.decodeFromString<List<com.example.data.model.AdminConfigHistoryEntry>>(raw)
                    }.getOrNull()
                } ?: emptyList()
                val updated = (listOf(historyEntry) + existing).take(30)
                prefs[Keys.ADMIN_CONFIG_HISTORY_JSON] = json.encodeToString(updated)
            }
        }
    }

    suspend fun setUnrecognizedWords(items: List<com.example.data.model.UnrecognizedWordItem>) {
        context.radarDataStore.edit { prefs ->
            prefs[Keys.UNRECOGNIZED_WORDS_JSON] = json.encodeToString(items.take(80))
        }
    }

    suspend fun setOnlyMyRegionsFilter(enabled: Boolean) {
        context.radarDataStore.edit { prefs ->
            prefs[Keys.ONLY_MY_REGIONS_FILTER] = enabled
        }
    }
}

