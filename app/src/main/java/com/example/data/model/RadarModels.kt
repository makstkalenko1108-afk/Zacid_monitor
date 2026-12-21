package com.example.data.model

import androidx.compose.ui.graphics.Color
import com.example.data.geo.LatLon
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatAviationPurple
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatCabBlue
import com.example.ui.theme.ThreatKh101Red
import com.example.ui.theme.ThreatReactiveOrange
import com.example.ui.theme.ThreatReconTeal
import com.example.ui.theme.ThreatUavGreen
import com.example.ui.theme.ThreatUnknownGray
import kotlinx.serialization.Serializable

enum class ThreatType(
    val labelRu: String,
    val shortCode: String,
    val estimatedSpeedKmh: Int,
    val color: Color,
    val priority: Int,
    val defaultAltitudeMeters: Int
) {
    BALLISTIC("Балістика", "БЛС", 3200, ThreatBallisticRed, 6, 42000),
    CRUISE_MISSILE("Крилата ракета", "КР", 850, ThreatKh101Red, 5, 140),
    AVIATION("Бойова авіація", "АВЦ", 1100, ThreatAviationPurple, 4, 11000),
    AIR_ALERT("Повітряна тривога", "ТРВ", 0, ThreatBallisticRed, 3, 0),
    CAB_GLIDE_BOMB("КАБ / УМПБ", "КАБ", 650, ThreatCabBlue, 3, 8500),
    REACTIVE_UAV("Реактивний БпЛА", "РБпЛА", 380, ThreatReactiveOrange, 3, 1250),
    UAV("Ударний БпЛА", "БпЛА", 185, ThreatUavGreen, 2, 280),
    HELICOPTER("Вертоліт", "ВРТ", 240, ThreatAviationPurple, 2, 350),
    RECON_DRONE("Розвід-БпЛА", "РЗВ", 120, ThreatReconTeal, 1, 1800),
    ALL_CLEAR("Відбій / Чисто", "ЧСТ", 0, RadarGreen, 0, 0),
    INFO("Невстановлений тип", "ІНФ", 0, ThreatUnknownGray, 0, 0)
}

enum class AnimationQuality(val labelUk: String) {
    FULL("Повна (60 fps)"),
    LITE("Полегшена"),
    OFF("Вимкнена")
}

enum class IconSetVariant(val labelUk: String) {
    REALISTIC_WHITE("Реалістичні білі"),
    CLASSIC_BLACK("Чорні (ракети кольорові)"),
    HIGH_CONTRAST_OUTLINE("Контурні"),
    TACTICAL_FILLED("Кольорові")
}

@Serializable
data class TargetTypeTuning(
    val speedKmh: Int,
    val turnRateDegPerSec: Float,
    val turnRadiusKm: Float,
    val trailLengthFactor: Float,
    val trailWidthPx: Float
)

val DEFAULT_REACTIVE_TRIGGER_WORDS: List<String> = listOf(
    "рбпла",
    "р-бпла",
    "реактивний бпла",
    "реактивні бпла",
    "реактивних бпла",
    "реактивный бпла",
    "реактивные бпла",
    "реактивний дрон",
    "реактивні дрони",
    "реактивних дронів",
    "реактивный дрон",
    "реактивний шахед",
    "реактивный шахед"
)

enum class TargetSourceKind(val labelUk: String, val badgeShort: String) {
    AUTO_ROBOT("Робот", "АВТО"),
    ADMIN_HUMAN("Адмін", "АДМІН")
}

enum class MotionCue {
    STATIC,
    NEXT_CITY_FLY_FIRST,
    TOWARD_ARROW_FIRST,
    FALLING
}

enum class TargetTurnTrend(val labelUk: String) {
    TURNING_TOWARD("Повернула до вас"),
    MOVING_AWAY("Віддаляється"),
    STEADY("Стійкий курс")
}

enum class TacticalEventKind(val labelUk: String) {
    FALLING_IMPACT("Падіння / Уламки"),
    DOWNED("Ціль збито"),
    AIR_DEFENSE_WORK("Працює ППО"),
    EXPLOSION_IMPACT("Вибух / Приліт"),
    LAUNCH_TAKEOFF("Пуск / Зліт носіїв")
}

enum class LocationPrecisionLevel(val labelUk: String, val defaultRadiusKm: Double) {
    EXACT_POINT("Точка", 2.0),
    DIRECT_OVER("Над пунктом", 3.5),
    NEARBY("Біля / поблизу", 9.0),
    IN_RAION("В районі", 20.0),
    IN_OBLAST("В межах області", 48.0)
}

enum class DisputeResolutionStatus {
    PENDING,
    APPROVED_A,
    APPROVED_B,
    DISMISSED
}

enum class TrackStatus(val labelUk: String) {
    ACTIVE("Активна"),
    STALE("Без оновлень"),
    FALLEN("Падає"),
    SHOT("Збита")
}

enum class ReviewStatus {
    PENDING,
    CONFIRMED,
    DISMISSED
}

enum class MapThemeMode(val labelUk: String) {
    VIRAZH_GREEN("Тактичний зелений"),
    DARK_TACTICAL("Темний планшет"),
    LOW_LIGHT("Нічний огляд"),
    TABLO_BIG_SCREEN("Режим «Табло»")
}

enum class AppLanguage(val code: String, val labelNative: String) {
    UK("uk", "УКР"),
    RU("ru", "РУС"),
    EN("en", "ENG")
}

@Serializable
data class SavedPlace(
    val id: String,
    val label: String,
    val cityId: String? = null,
    val raionId: String? = null,
    val oblastId: String? = null,
    val customRadiusKm: Int = 35
)

@Serializable
data class MapErrorReport(
    val id: String,
    val targetId: String? = null,
    val locationLabel: String,
    val comment: String,
    val reportedByUid: String = "",
    val reportedByName: String = "",
    val lat: Double? = null,
    val lon: Double? = null,
    val createdAtMillis: Long = 0L,
    val status: String = "PENDING"
)

enum class ConnectionStatusKind(val labelUk: String) {
    ONLINE("Онлайн"),
    RECONNECTING("Оновлення"),
    OFFLINE("Немає зв'язку")
}

data class ConnectionStatusInfo(
    val kind: ConnectionStatusKind = ConnectionStatusKind.ONLINE,
    val isNetworkAvailable: Boolean = true,
    val isCloudConnected: Boolean = false,
    val lastDataMillis: Long = 0L
)

data class NeedsReviewMessageItem(
    val id: String,
    val rawText: String,
    val channelUsername: String,
    val channelTitle: String,
    val threatType: ThreatType,
    val quantity: Int,
    val altitudeMeters: Int? = null,
    val headingLabel: String? = null,
    val timestampMillis: Long,
    val status: ReviewStatus = ReviewStatus.PENDING
)

data class RejectedMessageItem(
    val id: String,
    val channelUsername: String,
    val channelTitle: String,
    val rawText: String,
    val timestampMillis: Long,
    val reasonCode: String,
    val reasonLabelUk: String,
    val parsedCandidate: ParsedTelegramMessage? = null
)

@Serializable
data class ReviewDecisionRecord(
    val messageId: String,
    val status: String,
    val cityId: String? = null,
    val attachToTrackId: String? = null,
    val threatType: String? = null,
    val updatedAtMillis: Long = 0L
)

@Serializable
data class AdminTrackMutation(
    val id: String,
    val kind: String,
    val targetTrackId: String,
    val secondaryTrackId: String? = null,
    val cityId: String? = null,
    val destinationCityId: String? = null,
    val threatType: String? = null,
    val altitudeMeters: Int? = null,
    val splitIndex: Int? = null,
    val notes: String = "",
    val createdAtMillis: Long = 0L,
    val adminUid: String = "",
    val adminName: String = "",
    val expectedVersion: Long = 0L
)

enum class ChannelCategory(val labelRu: String) {
    NATIONAL("Національні"),
    UAV_MISSILE("БпЛА та Ракети"),
    REGIONAL("Регіональні"),
    CUSTOM("Мої канали")
}

enum class ChannelSyncStatus(val labelRu: String) {
    IDLE("Очікування"),
    ONLINE("Активний"),
    QUIET("Без загроз"),
    ERROR("Недоступний")
}

@Serializable
data class ChannelExportDto(
    val username: String,
    val title: String,
    val category: String,
    val regionHint: String? = null,
    val isEnabled: Boolean = true
)

data class TelegramChannelInfo(
    val username: String,
    val title: String,
    val category: ChannelCategory,
    val regionHint: String? = null,
    val reliabilityWeight: Float = 1.0f,
    val isEnabled: Boolean = true,
    val isBuiltIn: Boolean = true,
    val syncStatus: ChannelSyncStatus = ChannelSyncStatus.IDLE,
    val lastSyncMillis: Long = 0L,
    val lastPostMillis: Long = 0L,
    val parsedMessagesCount: Int = 0,
    val latencyMs: Long = 0L
)

data class ParsedTelegramMessage(
    val id: String,
    val channelUsername: String,
    val channelTitle: String,
    val rawText: String,
    val timestampMillis: Long,
    val threatType: ThreatType,
    val quantity: Int,
    val oblastId: String?,
    val raionId: String?,
    val mentionedRaionIds: List<String> = emptyList(),
    val mentionedOblastIds: List<String> = emptyList(),
    val cityId: String?,
    val cityNameRu: String?,
    val targetCityId: String?,
    val targetCityNameRu: String?,
    val coordinate: LatLon?,
    val headingDegrees: Float?,
    val headingLabel: String?,
    val routePoints: List<LatLon> = emptyList(),
    val routeLabels: List<String> = emptyList(),
    val matchedKeywords: List<String> = emptyList(),
    val launchOriginLabel: String? = null,
    val launchOriginCoord: LatLon? = null,
    val isReactiveUav: Boolean = false,
    val isHighSpeed: Boolean = false,
    val isAirAlertNotice: Boolean = false,
    val isSimulated: Boolean = false,
    val replyToPostId: String? = null,
    val isTakedownNotice: Boolean = false,
    val isFallingNotice: Boolean = false,
    val isAirDefenseActive: Boolean = false,
    val isExplosionOrImpact: Boolean = false,
    val parsedAltitudeMeters: Int? = null,
    val sourceKind: TargetSourceKind = TargetSourceKind.AUTO_ROBOT,
    val motionCue: MotionCue = MotionCue.STATIC,
    val precisionLevel: LocationPrecisionLevel = LocationPrecisionLevel.NEARBY,
    val precisionRadiusKm: Double = 9.0,
    val isCircling: Boolean = false,
    val isSameTargetRef: Boolean = false,
    val isLaunchOrTakeoffNotice: Boolean = false,
    val waveNumber: Int? = null,
    val isDirectionOnlyArrow: Boolean = false,
    val isSplitNotice: Boolean = false,
    val isMergeNotice: Boolean = false,
    val isAdditiveQuantity: Boolean = false
)

data class LiveRegionAlert(
    val raionId: String? = null,
    val oblastId: String? = null,
    val regionName: String,
    val startedAtMillis: Long = System.currentTimeMillis(),
    val threatType: ThreatType = ThreatType.AIR_ALERT
)

data class RadarTarget(
    val id: String,
    val threatType: ThreatType,
    val quantity: Int,
    val coordinate: LatLon,
    val oblastId: String?,
    val raionId: String?,
    val cityId: String?,
    val targetCityId: String? = null,
    val locationLabel: String,
    val destinationLabel: String?,
    val headingDegrees: Float?,
    val headingLabel: String?,
    val waypoints: List<LatLon> = emptyList(),
    val waypointLabels: List<String> = emptyList(),
    val waypointTimestampsMillis: List<Long> = emptyList(),
    val firstSeenMillis: Long = System.currentTimeMillis(),
    val lastSeenMillis: Long,
    val confidence: Float,
    val corroboratingChannels: List<String>,
    val latestSummary: String,
    val matchedKeywords: List<String> = emptyList(),
    val launchOriginLabel: String? = null,
    val launchOriginCoord: LatLon? = null,
    val isReactiveUav: Boolean = false,
    val isHighSpeed: Boolean = false,
    val nextApproachingEtaMinutes: Int? = null,
    val nextApproachingTimeMillis: Long? = null,
    val nextApproachingRegionLabel: String? = null,
    val isSimulated: Boolean = false,
    val isDowned: Boolean = false,
    val downedAtMillis: Long? = null,
    val calculatedSpeedKmh: Int = threatType.estimatedSpeedKmh,
    val messageIds: List<String> = emptyList(),
    val sourceKind: TargetSourceKind = TargetSourceKind.AUTO_ROBOT,
    val altitudeMeters: Int? = null,
    val isFalling: Boolean = false,
    val fallingAtMillis: Long? = null,
    val motionCue: MotionCue = MotionCue.STATIC,
    val turnTrend: TargetTurnTrend? = null,
    val previousHeadingDegrees: Float? = null,
    val status: TrackStatus = TrackStatus.ACTIVE,
    val editedByAdminAtMillis: Long? = null,
    val editedByAdminName: String? = null,
    val passedLocationLabels: List<String> = emptyList(),
    val predictedDestinations: List<String> = emptyList(),
    val cloudVersion: Long = 0L,
    val expiresAtMillis: Long? = null,
    val precisionLevel: LocationPrecisionLevel = LocationPrecisionLevel.NEARBY,
    val precisionRadiusKm: Double = 9.0,
    val isCircling: Boolean = false,
    val hasExitedUkraine: Boolean = false,
    val waveNumber: Int? = null,
    val isDirectionOnlyArrow: Boolean = false,
    val splitFromTrackId: String? = null,
    val isMergedGroup: Boolean = false,
    val formationCount: Int = 1,
    val formationIndex: Int = 0
) {
    val effectiveAltitudeMeters: Int
        get() = altitudeMeters ?: when {
            isReactiveUav -> 1250
            threatType == ThreatType.UAV -> 280
            else -> threatType.defaultAltitudeMeters
        }

    val isUnconfirmed: Boolean
        get() = sourceKind != TargetSourceKind.ADMIN_HUMAN &&
            corroboratingChannels.size < 2 &&
            !isSimulated

    val trackStateLabelUk: String
        get() = when {
            isDowned -> "Збита"
            isFalling -> "Падає"
            isDirectionOnlyArrow -> "Загальний напрямок"
            status == TrackStatus.STALE -> "Останнє відоме місце"
            hasExitedUkraine -> "Поза межами України"
            isCircling -> "Кружляє"
            isMergedGroup -> "Об'єднана група ($quantity)"
            quantity > 1 -> "Група ($quantity)"
            isUnconfirmed -> "Розрахункова"
            else -> "Летить • підтверджена"
        }
}

data class TacticalEventMarker(
    val id: String,
    val kind: TacticalEventKind,
    val coordinate: LatLon,
    val locationLabel: String,
    val raionId: String?,
    val oblastId: String?,
    val timestampMillis: Long,
    val expiresAtMillis: Long,
    val summary: String,
    val sourceChannel: String,
    val sourceKind: TargetSourceKind = TargetSourceKind.AUTO_ROBOT
)

data class DisputedMessageItem(
    val id: String,
    val primaryMessageId: String,
    val conflictingMessageId: String,
    val channelA: String,
    val channelB: String,
    val threatTypeA: ThreatType,
    val threatTypeB: ThreatType,
    val cityNameA: String,
    val cityNameB: String,
    val summaryA: String,
    val summaryB: String,
    val oblastId: String?,
    val raionId: String?,
    val coordinate: LatLon?,
    val timestampMillis: Long,
    val status: DisputeResolutionStatus = DisputeResolutionStatus.PENDING
)

data class FlashEffectEvent(
    val id: String,
    val kind: TacticalEventKind,
    val coordinate: LatLon,
    val locationLabel: String,
    val timestampMillis: Long
)

data class HeatmapPoint(
    val coordinate: LatLon,
    val intensity: Float,
    val count: Int,
    val label: String
)

data class RaionHitStat(
    val raionId: String,
    val raionName: String,
    val oblastName: String,
    val totalHits: Int,
    val explosionCount: Int,
    val ballisticCount: Int,
    val uavCount: Int,
    val center: LatLon
)

data class CorridorStat(
    val sectorLabel: String,
    val azimuthDegrees: Float,
    val count: Int,
    val sharePercent: Int
)

data class EndOfDaySummary(
    val totalDetections: Int = 0,
    val countsByType: Map<ThreatType, Int> = emptyMap(),
    val topOblasts: List<Pair<String, Int>> = emptyList(),
    val downedCount: Int = 0,
    val pvoWorkCount: Int = 0,
    val explosionCount: Int = 0,
    val exitedCount: Int = 0,
    val peakHour: Int? = null,
    val avgSpeedByType: Map<ThreatType, Int> = emptyMap(),
    val avgAltitudeByType: Map<ThreatType, Int> = emptyMap(),
    val nightTodayCount: Int = 0,
    val nightPrevCount: Int = 0,
    val nightOverNightDeltaPct: Int? = null
)

data class AnalyticsSnapshot(
    val heatmapPoints: List<HeatmapPoint> = emptyList(),
    val topRaions: List<RaionHitStat> = emptyList(),
    val kyivApproachCorridors: List<CorridorStat> = emptyList(),
    val dailySummary: EndOfDaySummary = EndOfDaySummary(),
    val timelineEventsCount24h: Int = 0,
    val hourlyHeatmap24h: List<Pair<Int, Int>> = emptyList(),
    val forecastAccuracyPct: Int? = null,
    val channelAvgLatencyMs: Map<String, Long> = emptyMap()
)

enum class AutoSyncHealth(val labelUk: String) {
    ACTIVE("Авто-монітор активний"),
    SYNCING("Авто-оновлення потоку"),
    RETRYING("Авто-повтор з'єднання"),
    MANUAL("Лише ручний режим")
}

data class AutonomousFilterStats(
    val scannedPostsCount: Int = 0,
    val acceptedTargetsCount: Int = 0,
    val filteredNoiseCount: Int = 0,
    val splitClausesCount: Int = 0,
    val activePopularChannelsCount: Int = 0,
    val topMatchedKeywords: List<String> = emptyList()
)

enum class RegionAlertState(val labelRu: String) {
    CLEAR("Чисто"),
    WATCH("Ймовірний проліт / Розвідка"),
    WARNING("Загроза БпЛА / КАБ"),
    CRITICAL("Повітряна / Ракетна тривога")
}

data class RegionStatus(
    val oblastId: String,
    val alertState: RegionAlertState,
    val activeTargetsCount: Int,
    val highestThreat: ThreatType?,
    val etaMinutes: Int? = null,
    val approachingThreat: ThreatType? = null,
    val lastUpdateMillis: Long = 0L
)

data class RaionStatus(
    val raionId: String,
    val oblastId: String,
    val alertState: RegionAlertState,
    val activeTargetsCount: Int,
    val highestThreat: ThreatType?,
    val etaMinutes: Int? = null,
    val approachingThreat: ThreatType? = null,
    val approachingFromLabel: String? = null,
    val lastUpdateMillis: Long = 0L
)

data class MapLayersConfig(
    val showOsmBaseMap: Boolean = false,
    val showSatelliteBase: Boolean = false,
    val showNationalBorder: Boolean = true,
    val showOblastBorders: Boolean = true,
    val showRaionBorders: Boolean = true,
    val showCityBoundaries: Boolean = false,
    val showCityLabels: Boolean = true,
    val showRiversAndGrid: Boolean = false,
    val showHighways: Boolean = false,
    val showApproachCorridors: Boolean = false,
    val showTrajectoryVectors: Boolean = true,
    val showAlertFills: Boolean = false,
    val showPredictionCones: Boolean = true,
    val isLightMapTheme: Boolean = false,
    val isVirazhMode: Boolean = false,
    val showVirazhFormulas: Boolean = false,
    val showWeeklyHeatmap: Boolean = false,
    val themeMode: MapThemeMode = MapThemeMode.DARK_TACTICAL,
    val showAlertRadiusRing: Boolean = true,
    val showShelters: Boolean = false
)

enum class AlertSoundProfile(val labelRu: String) {
    SOFT_CHIME("Спокійний тон"),
    TACTICAL_BEEP("Тактичний пінг"),
    AIR_SIREN("Сирена тривоги"),
    SYSTEM_ALARM("Системний звук"),
    SILENT("Без звуку")
}

enum class AlertScopeMode(val labelRu: String, val descriptionRu: String) {
    MY_LOCATION_AND_CORRIDOR(
        "Тільки моє місто / район",
        "Сповіщення та звук лише для вашого сектору та загроз, що летять у ваш бік"
    ),
    WATCHLIST_ONLY(
        "Тільки обране",
        "Цілі та тривоги лише для позначених зірочкою міст, районів та областей"
    ),
    ALL_UKRAINE(
        "Вся Україна",
        "Сповіщення про всі повітряні цілі та тривоги по всій країні"
    )
}

data class HomeLocation(
    val cityId: String? = null,
    val raionId: String? = null,
    val oblastId: String? = null,
    val displayLabel: String = ""
) {
    val isConfigured: Boolean
        get() = cityId != null || raionId != null || oblastId != null
}

data class HomeRelevance(
    val isRelevant: Boolean,
    val isDirectHit: Boolean,
    val etaMinutes: Int? = null,
    val reasonRu: String? = null
)

data class AlertSettings(
    val soundAlertsEnabled: Boolean = true,
    val voiceAlertsEnabled: Boolean = true,
    val backgroundMonitoringEnabled: Boolean = true,
    val soundProfile: AlertSoundProfile = AlertSoundProfile.SOFT_CHIME,
    val alertVolumePercent: Int = 80,
    val notificationsEnabled: Boolean = true,
    val scopeMode: AlertScopeMode = AlertScopeMode.ALL_UKRAINE,
    val notifyScopeWatchlistOnly: Boolean = false,
    val notifyOnBallisticAndMissiles: Boolean = true,
    val notifyOnUavAndCab: Boolean = true,
    val notifyOnAllClear: Boolean = true,
    val respectSilentMode: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStartHour: Int = 23,
    val quietHoursEndHour: Int = 7,
    val quietHoursAllowCritical: Boolean = true
)

data class RadarSettings(
    val radarTitle: String = "ABK_MONITOR",
    val chatNickname: String = "",
    val refreshIntervalSeconds: Int = 6,
    val targetRetentionMinutes: Int = 60,
    val vibrateOnWatchlistThreat: Boolean = true,
    val targetScale: Float = 1.25f,
    val animateTargetMotion: Boolean = true,
    val homeLocation: HomeLocation = HomeLocation(),
    val customAlertRadiusKm: Int = 35,
    val savedPlaces: List<SavedPlace> = emptyList(),
    val appLanguage: AppLanguage = AppLanguage.UK,
    val economyModeEnabled: Boolean = false,
    val isHudCollapsed: Boolean = false,
    val isLightAppTheme: Boolean = false,
    val colorblindMode: Boolean = false,
    val hasCompletedOnboarding: Boolean = false,
    val lastSafeCheckInMillis: Long? = null,
    val lastSeenChangelogVersion: Int = 0,
    val mapTilerApiKey: String = "",
    val animationQuality: AnimationQuality = AnimationQuality.FULL,
    val iconSetVariant: IconSetVariant = IconSetVariant.REALISTIC_WHITE,
    val reactiveTriggerWords: List<String> = DEFAULT_REACTIVE_TRIGGER_WORDS,
    val targetSpeedsByType: Map<String, Int> = emptyMap(),
    val adminTargetConfig: AdminTargetConfig = AdminTargetConfig(),
    val onlyMyRegionsFilter: Boolean = false,
    val layers: MapLayersConfig = MapLayersConfig(),
    val alerts: AlertSettings = AlertSettings()
)
