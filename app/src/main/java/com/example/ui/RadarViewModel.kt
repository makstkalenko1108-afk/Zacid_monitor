package com.example.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiMergeSuggestion
import com.example.ai.AiParsedMessageSuggestion
import com.example.ai.AiRadarAssistant
import com.example.ai.AiTextUiState
import com.example.data.firebase.CloudAdminRepository
import com.example.data.firebase.CloudSyncMeta
import com.example.data.firebase.UserRoleKind
import com.example.data.geo.CityBoundary
import com.example.data.geo.CityGazetteerData
import com.example.data.geo.GeoMath
import com.example.data.geo.LatLon
import com.example.data.geo.NearbySheltersClient
import com.example.data.geo.OblastBoundary
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.OsmShelterPoint
import com.example.data.geo.RaionBoundariesData
import com.example.data.geo.RaionBoundary
import com.example.data.local.HistoricalEventEntity
import com.example.data.local.WatchlistEntity
import com.example.data.model.AlertScopeMode
import com.example.data.model.AlertSettings
import com.example.data.model.AnalyticsSnapshot
import com.example.data.model.AppLanguage
import com.example.data.model.AutoSyncHealth
import com.example.data.model.AutonomousFilterStats
import com.example.data.model.ConnectionStatusInfo
import com.example.data.model.ConnectionStatusKind
import com.example.data.model.DisputeResolutionStatus
import com.example.data.model.DisputedMessageItem
import com.example.data.model.FlashEffectEvent
import com.example.data.model.HeatmapPoint
import com.example.data.model.HomeLocation
import com.example.data.model.LiveRegionAlert
import com.example.data.model.MapErrorReport
import com.example.data.model.MapLayersConfig
import com.example.data.model.MapThemeMode
import com.example.data.model.NeedsReviewMessageItem
import com.example.data.model.AdminTrackMutation
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.RadarSettings
import com.example.data.model.RadarTarget
import com.example.data.model.RaionStatus
import com.example.data.model.RegionAlertState
import com.example.data.model.RegionStatus
import com.example.data.model.RejectedMessageItem
import com.example.data.model.ReviewDecisionRecord
import com.example.data.model.ReviewStatus
import com.example.data.model.SavedPlace
import com.example.data.model.TacticalEventKind
import com.example.data.model.TacticalEventMarker
import com.example.data.model.TargetSourceKind
import com.example.data.model.TelegramChannelInfo
import com.example.data.model.ThreatType
import com.example.data.repository.AnalyticsEngine
import com.example.data.repository.SyncSummary
import com.example.data.telegram.TargetGeoParser
import com.example.service.RadarMonitorService
import com.example.service.RadarSyncCoordinator
import com.example.service.SyncUiMeta
import com.example.ui.auth.AdminIdentityGuard
import com.example.ui.auth.AuthSignInResult
import com.example.ui.auth.AuthUserSession
import com.example.ui.auth.GoogleAuthController
import com.example.ui.auth.isFirebaseConfigured
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class MapFocusRequest(
    val coordinate: LatLon,
    val zoom: Float,
    val nonce: Long = System.currentTimeMillis()
)

data class TimelinePlaybackState(
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis(),
    val windowStartMillis: Long = System.currentTimeMillis() - 24L * 60 * 60_000L,
    val windowEndMillis: Long = System.currentTimeMillis(),
    val speedMultiplier: Int = 5
)

sealed interface NearbySheltersUiState {
    data object Idle : NearbySheltersUiState
    data object Loading : NearbySheltersUiState
    data class Success(val shelters: List<OsmShelterPoint>, val centerLabel: String) : NearbySheltersUiState
    data class Error(val message: String) : NearbySheltersUiState
}

data class RadarUiState(
    val isSyncing: Boolean = false,
    val lastSyncMillis: Long = 0L,
    val syncSummary: SyncSummary = SyncSummary(0, 0, 0),
    val autoSyncHealth: AutoSyncHealth = AutoSyncHealth.ACTIVE,
    val filterStats: AutonomousFilterStats = AutonomousFilterStats(),
    val settings: RadarSettings = RadarSettings(),
    val channels: List<TelegramChannelInfo> = emptyList(),
    val watchlist: List<WatchlistEntity> = emptyList(),
    val watchlistKeys: Set<String> = emptySet(),
    val parsedMessages: List<ParsedTelegramMessage> = emptyList(),
    val allTargets: List<RadarTarget> = emptyList(),
    val filteredTargets: List<RadarTarget> = emptyList(),
    val tacticalEvents: List<TacticalEventMarker> = emptyList(),
    val disputedMessages: List<DisputedMessageItem> = emptyList(),
    val needsReviewMessages: List<NeedsReviewMessageItem> = emptyList(),
    val rejectedMessages: List<RejectedMessageItem> = emptyList(),
    val manualTargets: List<RadarTarget> = emptyList(),
    val softDeletedTrackIds: Set<String> = emptySet(),
    val lastDeletedTrackId: String? = null,
    val analyticsSnapshot: AnalyticsSnapshot = AnalyticsSnapshot(),
    val heatmapPoints: List<HeatmapPoint> = emptyList(),
    val targetCountsByType: Map<ThreatType, Int> = emptyMap(),
    val cityTargetCounts: Map<String, Int> = emptyMap(),
    val regionStatuses: Map<String, RegionStatus> = emptyMap(),
    val raionStatuses: Map<String, RaionStatus> = emptyMap(),
    val activeAlertRegionsCount: Int = 0,
    val activeAlertRaionsCount: Int = 0,
    val totalTargetUnits: Int = 0,
    val homeRelevantTargets: List<RadarTarget> = emptyList(),
    val homeSectorAlertState: RegionAlertState = RegionAlertState.CLEAR,
    val nextThreatToHomeEtaMinutes: Int? = null,
    val activeThreatFilter: ThreatType? = null,
    val selectedTarget: RadarTarget? = null,
    val selectedCity: CityBoundary? = null,
    val selectedRaion: RaionBoundary? = null,
    val selectedOblast: OblastBoundary? = null,
    val followedTargetId: String? = null,
    val flashEvent: FlashEffectEvent? = null,
    val timelineState: TimelinePlaybackState = TimelinePlaybackState(),
    val focusRequest: MapFocusRequest? = null,
    val statusBanner: String? = null,
    val currentUserRole: UserRoleKind = UserRoleKind.USER,
    val authSession: AuthUserSession? = null,
    val isAuthLoading: Boolean = false,
    val authError: String? = null,
    val connectionStatus: ConnectionStatusInfo = ConnectionStatusInfo(),
    val mapErrorReports: List<MapErrorReport> = emptyList(),
    val nightSummaryAiState: AiTextUiState = AiTextUiState.Idle,
    val aiMergeSuggestion: AiMergeSuggestion? = null,
    val aiParsedSuggestions: Map<String, AiParsedMessageSuggestion> = emptyMap(),
    val aiParsingMessageId: String? = null,
    val aiDestinationForecasts: Map<String, List<String>> = emptyMap(),
    val aiForecastingTargetId: String? = null,
    val nearbySheltersState: NearbySheltersUiState = NearbySheltersUiState.Idle,
    val viewportShelters: List<OsmShelterPoint> = emptyList(),
    val selectedShelter: OsmShelterPoint? = null,
    val isLoadingShelters: Boolean = false,
    val sheltersError: String? = null,
    val activeWavesCount: Int = 0,
    val adminConfigHistory: List<com.example.data.model.AdminConfigHistoryEntry> = emptyList(),
    val unrecognizedWords: List<com.example.data.model.UnrecognizedWordItem> = emptyList(),
    val benchmarkResult: com.example.data.model.BenchmarkSuiteResult? = null
) {
    val homeLocation: HomeLocation
        get() = settings.homeLocation

    val homeRaionStatus: RaionStatus?
        get() = settings.homeLocation.raionId?.let { raionStatuses[it] }

    val homeOblastStatus: RegionStatus?
        get() = settings.homeLocation.oblastId?.let { regionStatuses[it] }

    val pendingDisputesCount: Int
        get() = disputedMessages.count { it.status == DisputeResolutionStatus.PENDING }

    val pendingNeedsReviewCount: Int
        get() = needsReviewMessages.count { it.status == ReviewStatus.PENDING }

    val pendingMapReportsCount: Int
        get() = mapErrorReports.count { it.status == "PENDING" }
}

@OptIn(ExperimentalCoroutinesApi::class)
class RadarViewModel(application: Application) : AndroidViewModel(application) {

    private val coordinator = RadarSyncCoordinator.getInstance(application)
    private val repository = coordinator.repository
    private val alertEngine = coordinator.alertEngine
    private val authController = GoogleAuthController()
    private val cloudAdminRepo: CloudAdminRepository? = if (isFirebaseConfigured(application)) {
        runCatching { CloudAdminRepository(application) }.getOrNull()
    } else {
        null
    }

    private val syncState = coordinator.syncState
    private val flashFlow = coordinator.latestFlashEvent
    private val filterState = MutableStateFlow<ThreatType?>(null)
    private val selectionState = MutableStateFlow(MapSelection())
    private val followTargetState = MutableStateFlow<String?>(null)
    private val timelineFlow = MutableStateFlow(TimelinePlaybackState())
    private val focusState = MutableStateFlow<MapFocusRequest?>(null)
    private val bannerState = MutableStateFlow<String?>(null)
    private val lastDeletedTrackState = MutableStateFlow<String?>(null)

    private val nightSummaryAiStateFlow = MutableStateFlow<AiTextUiState>(AiTextUiState.Idle)
    private val aiMergeSuggestionFlow = MutableStateFlow<AiMergeSuggestion?>(null)
    private val aiParsedSuggestionsFlow = MutableStateFlow<Map<String, AiParsedMessageSuggestion>>(emptyMap())
    private val aiParsingMessageIdFlow = MutableStateFlow<String?>(null)
    private val aiDestinationForecastsFlow = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    private val aiForecastingTargetIdFlow = MutableStateFlow<String?>(null)
    private val nearbySheltersFlow = MutableStateFlow<NearbySheltersUiState>(NearbySheltersUiState.Idle)
    private val viewportSheltersFlow = MutableStateFlow<List<OsmShelterPoint>>(emptyList())
    private val isLoadingSheltersFlow = MutableStateFlow(false)
    private val sheltersErrorFlow = MutableStateFlow<String?>(null)

    private val isAuthLoadingFlow = MutableStateFlow(false)
    private val authErrorFlow = MutableStateFlow<String?>(null)
    private val networkAvailableFlow = MutableStateFlow(checkCurrentNetworkAvailable())
    private val sharedTargetsSyncMetaFlow = MutableStateFlow(CloudSyncMeta())
    private val benchmarkResultFlow = MutableStateFlow<com.example.data.model.BenchmarkSuiteResult?>(null)
    val adminConfigHistoryState: StateFlow<List<com.example.data.model.AdminConfigHistoryEntry>> =
        repository.adminConfigHistoryFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val unrecognizedWordsState: StateFlow<List<com.example.data.model.UnrecognizedWordItem>> =
        repository.unrecognizedWordsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    companion object {
        const val CURRENT_CHANGELOG_VERSION = 3
    }

    private data class ViewportBounds(
        val minLat: Double,
        val minLon: Double,
        val maxLat: Double,
        val maxLon: Double,
        val zoom: Float
    )

    private val latestViewportFlow = MutableStateFlow<ViewportBounds?>(null)
    private var fetchedShelterBox: ViewportBounds? = null
    private var viewportSheltersJob: Job? = null

    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var timelineTickerJob: Job? = null
    private var nightSummaryJob: Job? = null
    private var deepLinkConsumedKey: String? = null
    private val latestEvents24hRef = java.util.concurrent.atomic.AtomicReference<List<HistoricalEventEntity>>(emptyList())

    private fun checkCurrentNetworkAvailable(): Boolean {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private data class MapSelection(
        val targetId: String? = null,
        val cityId: String? = null,
        val raionId: String? = null,
        val oblastId: String? = null,
        val shelterId: String? = null
    )

    private data class SourcesBundle(
        val settings: RadarSettings,
        val channels: List<TelegramChannelInfo>,
        val watchlist: List<WatchlistEntity>,
        val cachedPosts: List<com.example.data.local.CachedPostEntity>,
        val liveAlerts: List<LiveRegionAlert>
    )

    private data class AdminAndHistoryBundle(
        val manualTargets: List<RadarTarget>,
        val disputes: List<DisputedMessageItem>,
        val historical7d: List<HistoricalEventEntity>,
        val trackMutations: List<AdminTrackMutation>,
        val reviewDecisions: Map<String, ReviewDecisionRecord>,
        val softDeletedIds: Set<String>
    )

    private data class CoreSnapshot(
        val settings: RadarSettings,
        val channels: List<TelegramChannelInfo>,
        val watchlist: List<WatchlistEntity>,
        val watchlistKeys: Set<String>,
        val parsedMessages: List<ParsedTelegramMessage>,
        val filterStats: AutonomousFilterStats,
        val targets: List<RadarTarget>,
        val tacticalEvents: List<TacticalEventMarker>,
        val disputedMessages: List<DisputedMessageItem>,
        val needsReviewMessages: List<NeedsReviewMessageItem>,
        val rejectedMessages: List<RejectedMessageItem>,
        val manualTargets: List<RadarTarget>,
        val softDeletedIds: Set<String>,
        val effectiveHistory7d: List<HistoricalEventEntity>,
        val analyticsSnapshot: AnalyticsSnapshot,
        val targetCountsByType: Map<ThreatType, Int>,
        val cityTargetCounts: Map<String, Int>,
        val regionStatuses: Map<String, RegionStatus>,
        val raionStatuses: Map<String, RaionStatus>,
        val activeAlertRegionsCount: Int,
        val activeAlertRaionsCount: Int,
        val totalTargetUnits: Int,
        val homeRelevantTargets: List<RadarTarget>,
        val homeSectorAlertState: RegionAlertState,
        val nextThreatToHomeEtaMinutes: Int?
    )

    private val authSessionFlow: StateFlow<AuthUserSession?> = authController
        .observeAuthSession(application)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val cloudRoleFlow: Flow<UserRoleKind?> = authSessionFlow.flatMapLatest { session ->
        val repo = cloudAdminRepo
        if (session == null || repo == null) {
            flowOf(null)
        } else {
            repo.observeMyRole(
                uid = session.uid,
                isSuperadminClaim = session.isSuperadminClaim
            )
        }
    }

    private val sharedAdminTargetsFlow: Flow<List<RadarTarget>> = cloudAdminRepo
        ?.observeSharedTargets()
        ?.map { (targets, meta) ->
            sharedTargetsSyncMetaFlow.value = meta
            targets
        }
        ?: flowOf(emptyList())

    private val myRoleFlow: StateFlow<UserRoleKind> = combine(
        authSessionFlow,
        cloudRoleFlow
    ) { session, cloudRole ->
        if (session != null && (session.isSuperadminClaim || cloudRole == UserRoleKind.SUPERADMIN)) {
            UserRoleKind.SUPERADMIN
        } else {
            UserRoleKind.USER
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, UserRoleKind.USER)

    private val mapErrorReportsFlow = repository.mapErrorReportsFlow

    private val connectionStatusFlow: Flow<ConnectionStatusInfo> = combine(
        networkAvailableFlow,
        syncState,
        sharedTargetsSyncMetaFlow
    ) { netAvailable, sync, targetsMeta ->
        val cloudConnected = !targetsMeta.isFromCache
        val lastDataMs = maxOf(sync.lastSyncMillis, targetsMeta.lastServerSyncMillis)
        when {
            !netAvailable -> ConnectionStatusInfo(
                kind = ConnectionStatusKind.OFFLINE,
                isNetworkAvailable = false,
                isCloudConnected = false,
                lastDataMillis = lastDataMs
            )
            sync.isSyncing -> ConnectionStatusInfo(
                kind = ConnectionStatusKind.RECONNECTING,
                isNetworkAvailable = true,
                isCloudConnected = cloudConnected,
                lastDataMillis = lastDataMs
            )
            !sync.hadSyncError && (lastDataMs > 0L || cloudConnected) -> ConnectionStatusInfo(
                kind = ConnectionStatusKind.ONLINE,
                isNetworkAvailable = true,
                isCloudConnected = cloudConnected || lastDataMs > 0L,
                lastDataMillis = lastDataMs
            )
            sync.hadSyncError && lastDataMs > 0L -> ConnectionStatusInfo(
                kind = ConnectionStatusKind.RECONNECTING,
                isNetworkAvailable = true,
                isCloudConnected = cloudConnected,
                lastDataMillis = lastDataMs
            )
            sync.hadSyncError -> ConnectionStatusInfo(
                kind = ConnectionStatusKind.OFFLINE,
                isNetworkAvailable = true,
                isCloudConnected = false,
                lastDataMillis = lastDataMs
            )
            else -> ConnectionStatusInfo(
                kind = ConnectionStatusKind.RECONNECTING,
                isNetworkAvailable = true,
                isCloudConnected = cloudConnected,
                lastDataMillis = lastDataMs
            )
        }
    }

    private data class AdminSnapshot(
        val role: UserRoleKind,
        val authSession: AuthUserSession?,
        val isAuthLoading: Boolean,
        val authError: String?,
        val connectionStatus: ConnectionStatusInfo,
        val mapReports: List<MapErrorReport>
    )

    private val adminAuthMetaFlow = combine(
        authSessionFlow,
        isAuthLoadingFlow,
        authErrorFlow,
        connectionStatusFlow
    ) { session, loading, err, conn ->
        QuadAuth(session, loading, err, conn)
    }

    private data class QuadAuth(
        val session: AuthUserSession?,
        val isLoading: Boolean,
        val error: String?,
        val conn: ConnectionStatusInfo
    )

    private val cloudSnapshotFlow = combine(
        myRoleFlow,
        adminAuthMetaFlow,
        mapErrorReportsFlow
    ) { role, authMeta, reports ->
        AdminSnapshot(
            role = role,
            authSession = authMeta.session,
            isAuthLoading = authMeta.isLoading,
            authError = authMeta.error,
            connectionStatus = authMeta.conn,
            mapReports = reports
        )
    }

    private data class AiAndSheltersBundle(
        val nightSummary: AiTextUiState,
        val mergeSuggestion: AiMergeSuggestion?,
        val parsedSuggestions: Map<String, AiParsedMessageSuggestion>,
        val parsingMsgId: String?,
        val destinationForecasts: Map<String, List<String>>,
        val forecastingTargetId: String?,
        val shelters: NearbySheltersUiState,
        val viewportShelters: List<OsmShelterPoint>,
        val isLoadingShelters: Boolean,
        val sheltersError: String?
    )

    private val aiPart1 = combine(
        nightSummaryAiStateFlow,
        aiMergeSuggestionFlow,
        aiParsedSuggestionsFlow,
        aiParsingMessageIdFlow
    ) { sum, merge, parsed, parsingId -> Pair(sum to merge, parsed to parsingId) }

    private val aiPart2 = combine(
        aiDestinationForecastsFlow,
        aiForecastingTargetIdFlow,
        nearbySheltersFlow,
        viewportSheltersFlow,
        isLoadingSheltersFlow
    ) { forecasts, forecastingId, shelters, vpShelters, vpLoading ->
        AiPart2(forecasts, forecastingId, shelters, vpShelters, vpLoading)
    }

    private data class AiPart2(
        val forecasts: Map<String, List<String>>,
        val forecastingId: String?,
        val shelters: NearbySheltersUiState,
        val vpShelters: List<OsmShelterPoint>,
        val vpLoading: Boolean
    )

    private val aiBundleFlow = combine(aiPart1, aiPart2, sheltersErrorFlow) { a1, a2, shErr ->
        AiAndSheltersBundle(
            nightSummary = a1.first.first,
            mergeSuggestion = a1.first.second,
            parsedSuggestions = a1.second.first,
            parsingMsgId = a1.second.second,
            destinationForecasts = a2.forecasts,
            forecastingTargetId = a2.forecastingId,
            shelters = a2.shelters,
            viewportShelters = a2.vpShelters,
            isLoadingShelters = a2.vpLoading,
            sheltersError = shErr
        )
    }

    private val sourcesBundleFlow = combine(
        repository.settingsFlow,
        repository.channelsFlow,
        repository.watchlistFlow,
        repository.cachedPostsFlow,
        repository.liveAlertsFlow
    ) { settings, channels, watchlist, cachedPosts, liveAlerts ->
        SourcesBundle(settings, channels, watchlist, cachedPosts, liveAlerts)
    }

    private val adminBaseBundleFlow = combine(
        repository.manualTargetsFlow,
        repository.disputedMessagesFlow,
        repository.historicalEvents7dFlow,
        repository.adminTrackMutationsFlow,
        repository.reviewDecisionsFlow
    ) { manualTargets, disputes, historical7d, trackMutations, reviewDecisions ->
        AdminAndHistoryBundle(
            manualTargets = manualTargets,
            disputes = disputes,
            historical7d = historical7d,
            trackMutations = trackMutations,
            reviewDecisions = reviewDecisions,
            softDeletedIds = emptySet()
        )
    }

    private val adminBundleFlow = combine(
        adminBaseBundleFlow,
        repository.softDeletedTrackIdsFlow,
        sharedAdminTargetsFlow
    ) { base, deletedIds, cloudTargets ->
        val mergedManual = if (cloudTargets.isEmpty()) {
            base.manualTargets
        } else {
            val cloudIds = cloudTargets.mapTo(HashSet(cloudTargets.size)) { it.id }
            cloudTargets + base.manualTargets.filterNot { it.id in cloudIds }
        }
        base.copy(
            manualTargets = mergedManual,
            softDeletedIds = deletedIds
        )
    }

    private val coreSnapshotFlow = combine(
        sourcesBundleFlow,
        adminBundleFlow
    ) { src, op ->
        val settings = src.settings
        val channels = src.channels
        val watchlist = src.watchlist
        val now = System.currentTimeMillis()
        val filterResult = repository.filterCachedPosts(src.cachedPosts, channels)
        val combinedMessages = filterResult.parsedMessages
        val weights = channels.associate { it.username to it.reliabilityWeight }
        val resolvedDisputes = op.disputes
            .filter { it.status != DisputeResolutionStatus.PENDING }
            .associate { it.id to it.status }

        val fusion = TargetGeoParser.fuseTargets(
            messages = combinedMessages,
            channelWeights = weights,
            nowMillis = now,
            retentionMinutes = settings.targetRetentionMinutes,
            liveAlerts = src.liveAlerts,
            alertAuthoritativeChannels = setOf("zaxidmonitoring"),
            manualTargets = op.manualTargets,
            resolvedDisputes = resolvedDisputes,
            homeLocation = settings.homeLocation,
            needsReviewCandidates = filterResult.needsReviewCandidates,
            reviewDecisions = op.reviewDecisions,
            adminTrackMutations = op.trackMutations,
            softDeletedTrackIds = op.softDeletedIds
        )

        val mergedDisputes = (op.disputes + fusion.disputedMessages)
            .distinctBy { it.id }
            .sortedByDescending { it.timestampMillis }

        val effectiveHistory = op.historical7d
        latestEvents24hRef.set(effectiveHistory.filter { it.timestampMillis >= now - 24L * 3_600_000L })
        val analyticsSnapshot = AnalyticsEngine.computeAnalyticsSnapshot(
            rawEvents = effectiveHistory,
            nowMillis = now,
            channels = channels
        )

        val home = settings.homeLocation
        val watchKeys = watchlist.mapTo(HashSet(watchlist.size)) { it.key }
        val countsByType = fusion.targets.groupingBy { it.threatType }.eachCount()
        val cityCounts = buildMap<String, Int> {
            fusion.targets.forEach { t ->
                val cid = t.cityId
                if (cid != null) put(cid, (get(cid) ?: 0) + t.quantity)
            }
        }
        val alertRegionsCount = fusion.oblastStatuses.values.count { it.alertState != RegionAlertState.CLEAR }
        val alertRaionsCount = fusion.raionStatuses.values.count {
            it.alertState == RegionAlertState.CRITICAL || it.alertState == RegionAlertState.WARNING
        }
        val totalUnits = fusion.targets.sumOf { it.quantity }

        val relevantTargets: List<RadarTarget>
        val nextHomeEta: Int?
        val homeAlertState: RegionAlertState
        if (!home.isConfigured) {
            relevantTargets = fusion.targets
            nextHomeEta = null
            homeAlertState = RegionAlertState.CLEAR
        } else {
            val relList = mutableListOf<RadarTarget>()
            var minEta: Int? = null
            for (t in fusion.targets) {
                val eval = TargetGeoParser.evaluateHomeRelevance(
                    target = t,
                    home = home,
                    customRadiusKm = settings.customAlertRadiusKm
                )
                if (eval.isRelevant) {
                    relList.add(t)
                    val e = eval.etaMinutes
                    if (e != null && (minEta == null || e < minEta)) {
                        minEta = e
                    }
                }
            }
            relevantTargets = relList
            val raionStatus = home.raionId?.let { fusion.raionStatuses[it] }
            val oblastStatus = home.oblastId?.let { fusion.oblastStatuses[it] }
            val raionEta = raionStatus?.etaMinutes
            nextHomeEta = listOfNotNull(minEta, raionEta).minOrNull()

            val targetMaxState = relList.maxByOrNull { it.threatType.priority }?.let { t ->
                TargetGeoParser.threatToAlertState(t.threatType)
            }
            val directState = when {
                home.raionId != null && raionStatus != null -> raionStatus.alertState
                oblastStatus != null -> oblastStatus.alertState
                else -> RegionAlertState.CLEAR
            }
            homeAlertState = if (targetMaxState != null && targetMaxState.ordinal > directState.ordinal) {
                targetMaxState
            } else {
                directState
            }
        }

        CoreSnapshot(
            settings = settings,
            channels = channels,
            watchlist = watchlist,
            watchlistKeys = watchKeys,
            parsedMessages = combinedMessages,
            filterStats = filterResult.stats,
            targets = fusion.targets,
            tacticalEvents = fusion.tacticalEvents,
            disputedMessages = mergedDisputes,
            needsReviewMessages = fusion.needsReviewMessages,
            rejectedMessages = filterResult.rejectedMessages,
            manualTargets = op.manualTargets,
            softDeletedIds = op.softDeletedIds,
            effectiveHistory7d = effectiveHistory,
            analyticsSnapshot = analyticsSnapshot,
            targetCountsByType = countsByType,
            cityTargetCounts = cityCounts,
            regionStatuses = fusion.oblastStatuses,
            raionStatuses = fusion.raionStatuses,
            activeAlertRegionsCount = alertRegionsCount,
            activeAlertRaionsCount = alertRaionsCount,
            totalTargetUnits = totalUnits,
            homeRelevantTargets = relevantTargets,
            homeSectorAlertState = homeAlertState,
            nextThreatToHomeEtaMinutes = nextHomeEta
        )
    }.flowOn(Dispatchers.Default).conflate()

    private val extrasBaseFlow = combine(
        syncState,
        filterState,
        selectionState,
        focusState,
        bannerState
    ) { sync, filter, selection, focus, banner ->
        ExtrasBase(sync, filter, selection, focus, banner)
    }

    private val extrasMidFlow = combine(
        extrasBaseFlow,
        followTargetState,
        timelineFlow,
        flashFlow
    ) { base, followedId, timeline, flash ->
        ExtrasSnapshot(base, followedId, timeline, flash, null)
    }

    private val extrasFlow = combine(
        extrasMidFlow,
        lastDeletedTrackState
    ) { mid, lastDeleted ->
        mid.copy(lastDeletedTrackId = lastDeleted)
    }

    private data class ExtrasBase(
        val sync: SyncUiMeta,
        val filter: ThreatType?,
        val selection: MapSelection,
        val focus: MapFocusRequest?,
        val banner: String?
    )

    private data class ExtrasSnapshot(
        val base: ExtrasBase,
        val followedTargetId: String?,
        val timeline: TimelinePlaybackState,
        val flash: FlashEffectEvent?,
        val lastDeletedTrackId: String?
    )

    val uiState: StateFlow<RadarUiState> = combine(
        coreSnapshotFlow,
        extrasFlow,
        cloudSnapshotFlow,
        aiBundleFlow
    ) { core, extras, cloud, ai ->
        val (displayTargets, displayEvents) = if (extras.timeline.isActive) {
            val events24h = core.effectiveHistory7d.filter {
                it.timestampMillis >= extras.timeline.windowStartMillis
            }
            AnalyticsEngine.reconstructTimelineAt(events24h, extras.timeline.timestampMillis)
        } else {
            core.targets to core.tacticalEvents
        }

        com.example.data.telegram.TargetRulesEngine.applyConfig(core.settings.adminTargetConfig)

        val homeCoordForSort = core.settings.homeLocation.let { hl ->
            hl.cityId?.let { CityGazetteerData.findCityById(it)?.center }
                ?: hl.raionId?.let { RaionBoundariesData.findRaionById(it)?.center }
                ?: hl.oblastId?.let { OblastPolygonsData.findOblastById(it)?.center }
        }
        val watchedOblasts = core.watchlist.mapNotNull { w ->
            if (w.kind.equals("oblast", ignoreCase = true)) w.refId else null
        }.toSet() + setOfNotNull(core.settings.homeLocation.oblastId)
        val watchedRaions = core.watchlist.mapNotNull { w ->
            if (w.kind.equals("raion", ignoreCase = true)) w.refId else null
        }.toSet() + setOfNotNull(core.settings.homeLocation.raionId)

        val regionScopedTargets = if (core.settings.onlyMyRegionsFilter && (watchedOblasts.isNotEmpty() || watchedRaions.isNotEmpty())) {
            displayTargets.filter { t ->
                (t.oblastId != null && t.oblastId in watchedOblasts) ||
                    (t.raionId != null && t.raionId in watchedRaions) ||
                    t.sourceKind == TargetSourceKind.ADMIN_HUMAN
            }
        } else {
            displayTargets
        }

        val typeFiltered = if (extras.base.filter == null) {
            regionScopedTargets
        } else {
            regionScopedTargets.filter { it.threatType == extras.base.filter }
        }
        val filtered = com.example.data.telegram.TargetRulesEngine.sortTargetsForDenseTraffic(
            targets = typeFiltered,
            focusCoord = homeCoordForSort
        )

        val resolvedTarget = extras.base.selection.targetId?.let { id ->
            displayTargets.find { it.id == id }
        }
        val resolvedCity = extras.base.selection.cityId?.let { CityGazetteerData.findCityById(it) }
        val resolvedRaion = extras.base.selection.raionId?.let { RaionBoundariesData.findRaionById(it) }
        val resolvedOblast = extras.base.selection.oblastId?.let { OblastPolygonsData.findOblastById(it) }
        val resolvedShelter = extras.base.selection.shelterId?.let { sid ->
            ai.viewportShelters.find { it.id == sid }
        }

        val activeFollowId = extras.followedTargetId?.takeIf { fid ->
            displayTargets.any { it.id == fid }
        }

        val health = when {
            extras.base.sync.isSyncing -> AutoSyncHealth.SYNCING
            core.settings.refreshIntervalSeconds <= 0 -> AutoSyncHealth.MANUAL
            extras.base.sync.hadSyncError -> AutoSyncHealth.RETRYING
            else -> AutoSyncHealth.ACTIVE
        }

        val activeCountsByType = if (extras.timeline.isActive) {
            displayTargets.groupingBy { it.threatType }.eachCount()
        } else {
            core.targetCountsByType
        }
        val activeUnits = if (extras.timeline.isActive) {
            displayTargets.sumOf { it.quantity }
        } else {
            core.totalTargetUnits
        }

        val forecastMergedTargets = filtered.map { t ->
            val aiForecast = ai.destinationForecasts[t.id]
            if (aiForecast != null && aiForecast.isNotEmpty()) {
                t.copy(predictedDestinations = aiForecast)
            } else {
                t
            }
        }

        RadarUiState(
            isSyncing = extras.base.sync.isSyncing,
            lastSyncMillis = extras.base.sync.lastSyncMillis,
            syncSummary = extras.base.sync.summary,
            autoSyncHealth = health,
            filterStats = core.filterStats,
            settings = core.settings,
            channels = core.channels,
            watchlist = core.watchlist,
            watchlistKeys = core.watchlistKeys,
            parsedMessages = core.parsedMessages,
            allTargets = displayTargets,
            filteredTargets = forecastMergedTargets,
            tacticalEvents = displayEvents,
            disputedMessages = core.disputedMessages,
            needsReviewMessages = core.needsReviewMessages,
            rejectedMessages = core.rejectedMessages,
            manualTargets = core.manualTargets,
            softDeletedTrackIds = core.softDeletedIds,
            lastDeletedTrackId = extras.lastDeletedTrackId,
            analyticsSnapshot = core.analyticsSnapshot,
            heatmapPoints = core.analyticsSnapshot.heatmapPoints,
            targetCountsByType = activeCountsByType,
            cityTargetCounts = core.cityTargetCounts,
            regionStatuses = core.regionStatuses,
            raionStatuses = core.raionStatuses,
            activeAlertRegionsCount = core.activeAlertRegionsCount,
            activeAlertRaionsCount = core.activeAlertRaionsCount,
            totalTargetUnits = activeUnits,
            activeWavesCount = displayTargets.mapNotNull { it.waveNumber }.distinct().size,
            homeRelevantTargets = core.homeRelevantTargets,
            homeSectorAlertState = core.homeSectorAlertState,
            nextThreatToHomeEtaMinutes = core.nextThreatToHomeEtaMinutes,
            activeThreatFilter = extras.base.filter,
            selectedTarget = resolvedTarget,
            selectedCity = resolvedCity,
            selectedRaion = resolvedRaion,
            selectedOblast = resolvedOblast,
            followedTargetId = activeFollowId,
            flashEvent = extras.flash,
            timelineState = extras.timeline,
            focusRequest = extras.base.focus,
            statusBanner = extras.base.banner,
            currentUserRole = cloud.role,
            authSession = cloud.authSession,
            isAuthLoading = cloud.isAuthLoading,
            authError = cloud.authError,
            connectionStatus = cloud.connectionStatus,
            mapErrorReports = cloud.mapReports,
            nightSummaryAiState = ai.nightSummary,
            aiMergeSuggestion = ai.mergeSuggestion,
            aiParsedSuggestions = ai.parsedSuggestions,
            aiParsingMessageId = ai.parsingMsgId,
            aiDestinationForecasts = ai.destinationForecasts,
            aiForecastingTargetId = ai.forecastingTargetId,
            nearbySheltersState = ai.shelters,
            viewportShelters = ai.viewportShelters,
            selectedShelter = resolvedShelter,
            isLoadingShelters = ai.isLoadingShelters,
            sheltersError = ai.sheltersError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = RadarUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
            refreshNow(silent = true)
            authController.attemptAutoSignIn(getApplication())
        }
        viewModelScope.launch {
            repository.settingsFlow
                .map { it.alerts.backgroundMonitoringEnabled to it.refreshIntervalSeconds }
                .distinctUntilChanged()
                .collectLatest { (bgEnabled, intervalSec) ->
                    RadarMonitorService.syncServiceState(
                        getApplication(),
                        shouldRun = bgEnabled && intervalSec > 0
                    )
                }
        }
        viewModelScope.launch {
            repository.settingsFlow
                .map { it.reactiveTriggerWords }
                .distinctUntilChanged()
                .collectLatest { words ->
                    TargetGeoParser.setReactiveTriggerWords(words)
                }
        }
        viewModelScope.launch {
            repository.settingsFlow
                .map { it.refreshIntervalSeconds to it.economyModeEnabled }
                .distinctUntilChanged()
                .collectLatest { (intervalSec, economyMode) ->
                    if (intervalSec <= 0) return@collectLatest
                    while (isActive) {
                        val effectiveIntervalSec = if (economyMode) {
                            maxOf(intervalSec * 2, 18)
                        } else {
                            intervalSec.coerceAtLeast(4)
                        }
                        val backoffSec = if (syncState.value.hadSyncError) 6 else effectiveIntervalSec
                        delay(backoffSec * 1000L)
                        val elapsedMs = System.currentTimeMillis() - syncState.value.lastSyncMillis
                        if (!syncState.value.isSyncing && elapsedMs >= (backoffSec * 1000L - 400L)) {
                            performSync(silent = true)
                        }
                    }
                }
        }
        registerNetworkRecoveryCallback()
    }

    private fun registerNetworkRecoveryCallback() {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = cm.getNetworkCapabilities(network)
                val hasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != false
                networkAvailableFlow.value = hasInternet
                if (hasInternet && uiState.value.settings.refreshIntervalSeconds > 0) {
                    val ageMs = System.currentTimeMillis() - syncState.value.lastSyncMillis
                    if (ageMs >= 3_500L && !syncState.value.isSyncing) {
                        refreshNow(silent = true)
                    }
                }
            }

            override fun onLost(network: Network) {
                networkAvailableFlow.value = checkCurrentNetworkAvailable()
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                networkAvailableFlow.value =
                    networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        }
    }

    override fun onCleared() {
        timelineTickerJob?.cancel()
        nightSummaryJob?.cancel()
        viewportSheltersJob?.cancel()
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        networkCallback?.let { cb ->
            runCatching { cm?.unregisterNetworkCallback(cb) }
        }
        networkCallback = null
        super.onCleared()
    }

    fun onForegroundResumed() {
        networkAvailableFlow.value = checkCurrentNetworkAvailable()
        val intervalSec = uiState.value.settings.refreshIntervalSeconds
        if (intervalSec <= 0) return
        val ageMs = System.currentTimeMillis() - syncState.value.lastSyncMillis
        if (ageMs >= 4_000L && !syncState.value.isSyncing) {
            refreshNow(silent = true)
        }
    }

    fun onAppBackgrounded() = Unit

    fun onActiveScreenChanged(screenName: String) = Unit

    fun signInWithGoogle(context: Context) {
        if (isAuthLoadingFlow.value) return
        isAuthLoadingFlow.value = true
        authErrorFlow.value = null
        viewModelScope.launch {
            when (val res = authController.signInWithGoogle(context)) {
                is AuthSignInResult.Success -> {
                    isAuthLoadingFlow.value = false
                    authErrorFlow.value = null
                    val label = res.session.displayName ?: res.session.email ?: "Google"
                    showBanner("Вхід виконано: $label")
                }
                AuthSignInResult.Cancelled -> {
                    isAuthLoadingFlow.value = false
                }
                AuthSignInResult.NoCredentials -> {
                    isAuthLoadingFlow.value = false
                    val msg = "На пристрої не знайдено Google-акаунта для входу"
                    authErrorFlow.value = msg
                    showBanner(msg)
                }
                is AuthSignInResult.Failure -> {
                    isAuthLoadingFlow.value = false
                    authErrorFlow.value = res.message
                    showBanner(res.message)
                }
            }
        }
    }

    fun signOutGoogle(context: Context) {
        if (isAuthLoadingFlow.value) return
        isAuthLoadingFlow.value = true
        viewModelScope.launch {
            authController.signOut(context)
            isAuthLoadingFlow.value = false
            authErrorFlow.value = null
            showBanner("Ви вийшли з хмарного акаунта")
        }
    }

    fun consumeDeepLink(lat: Double?, lon: Double?, zoom: Float?) {
        if (lat == null || lon == null) return
        if (lat !in 43.0..53.5 || lon !in 21.0..41.5) return
        val z = (zoom ?: 2.8f).coerceIn(0.8f, 10.0f)
        val key = String.format(Locale.US, "%.4f,%.4f,%.2f", lat, lon, z)
        if (deepLinkConsumedKey == key) return
        deepLinkConsumedKey = key
        focusOnCoordinate(LatLon(lat, lon), z)
        showBanner("Відкрито точку за посиланням")
    }

    fun buildShareViewUri(centerLat: Double? = null, centerLon: Double? = null, zoom: Float? = null): String {
        val sel = uiState.value.selectedTarget
        val coord = sel?.coordinate
            ?: if (centerLat != null && centerLon != null) LatLon(centerLat, centerLon)
            else TargetGeoParser.resolveHomeCoordinate(uiState.value.settings.homeLocation)
            ?: LatLon(48.65, 31.2)
        val z = zoom ?: if (sel != null) 2.8f else 1.5f
        return String.format(Locale.US, "abkmonitor://view?lat=%.4f&lon=%.4f&z=%.2f", coord.lat, coord.lon, z)
    }

    fun refreshNow(silent: Boolean = false) {
        if (syncState.value.isSyncing) return
        viewModelScope.launch {
            performSync(silent = silent)
        }
    }

    private suspend fun performSync(silent: Boolean) {
        val summary = coordinator.performSync()
        val isOnline = summary.onlineChannels > 0 || summary.liveAlertsCount > 0
        if (!silent) {
            val msg = if (isOnline) {
                "ABK_MONITOR: оновлено (${summary.onlineChannels}/${summary.totalChannels} кан., подій: ${summary.fetchedPosts})"
            } else {
                "Немає зв'язку з сервером — авто-повтор через 5 с"
            }
            showBanner(msg)
        }
    }

    fun setThreatFilter(type: ThreatType?) {
        filterState.value = if (filterState.value == type) null else type
    }

    fun selectTarget(target: RadarTarget?) {
        selectionState.value = MapSelection(targetId = target?.id)
    }

    fun selectCity(city: CityBoundary?) {
        selectionState.value = MapSelection(cityId = city?.id)
    }

    fun selectRaion(raion: RaionBoundary?) {
        selectionState.value = MapSelection(raionId = raion?.id)
    }

    fun selectOblast(oblast: OblastBoundary?) {
        selectionState.value = MapSelection(oblastId = oblast?.id)
    }

    fun selectShelter(shelter: OsmShelterPoint?) {
        selectionState.value = MapSelection(shelterId = shelter?.id)
    }

    fun clearSelection() {
        selectionState.value = MapSelection()
    }

    fun toggleFollowTarget(targetId: String?) {
        if (targetId == null || followTargetState.value == targetId) {
            followTargetState.value = null
            if (targetId != null) showBanner("Режим стеження за ціллю вимкнено")
        } else {
            followTargetState.value = targetId
            val tgt = uiState.value.allTargets.firstOrNull { it.id == targetId }
            if (tgt != null) {
                selectionState.value = MapSelection(targetId = tgt.id)
                showBanner("Стеження за ціллю: ${tgt.threatType.labelRu} • ${tgt.locationLabel}")
            }
        }
    }

    fun breakFollowMode() {
        if (followTargetState.value != null) {
            followTargetState.value = null
        }
    }

    // Superadmin-only CRUD & Moderation actions
    fun saveManualTarget(
        target: RadarTarget,
        notes: String = "",
        isExplosion: Boolean = false,
        isAirDefense: Boolean = false
    ) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        viewModelScope.launch {
            val adminName = resolveAdminActorName()
            val adminTarget = target.copy(
                sourceKind = TargetSourceKind.ADMIN_HUMAN,
                editedByAdminAtMillis = System.currentTimeMillis(),
                editedByAdminName = adminName
            )
            repository.saveManualTarget(
                target = adminTarget,
                notes = notes,
                isExplosion = isExplosion,
                isAirDefense = isAirDefense,
                adminName = adminName
            )
            if (isExplosion || adminTarget.isFalling) {
                val kind = if (isExplosion) TacticalEventKind.EXPLOSION_IMPACT else TacticalEventKind.FALLING_IMPACT
                coordinator.emitManualFlash(
                    FlashEffectEvent(
                        id = "adm_flash_${adminTarget.id}_${System.currentTimeMillis()}",
                        kind = kind,
                        coordinate = adminTarget.coordinate,
                        locationLabel = adminTarget.locationLabel,
                        timestampMillis = System.currentTimeMillis()
                    )
                )
            }
            val session = authSessionFlow.value
            val repo = cloudAdminRepo
            if (session != null && repo != null) {
                val syncRes = repo.upsertSharedTarget(
                    target = adminTarget,
                    adminUid = session.uid,
                    adminName = adminName,
                    notes = notes
                )
                if (syncRes.isFailure) {
                    showBanner("Збережено локально, але хмара відхилила запис: ${syncRes.exceptionOrNull()?.message ?: "permission-denied"}")
                    return@launch
                }
            }
            coordinator.evaluateAlertsFromLatestDb()
            showBanner(
                if (session != null && repo != null) {
                    "Адмін синхронізував ціль для всіх: ${adminTarget.threatType.labelRu} (${adminTarget.locationLabel})"
                } else {
                    "Адмін додав/оновив ціль: ${adminTarget.threatType.labelRu} (${adminTarget.locationLabel})"
                }
            )
        }
    }

    fun deleteManualTarget(id: String) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        viewModelScope.launch {
            repository.deleteManualTarget(id)
            val session = authSessionFlow.value
            val repo = cloudAdminRepo
            if (session != null && repo != null) {
                val delRes = repo.deleteSharedTarget(id, session.uid)
                if (delRes.isFailure) {
                    showBanner("Знято локально, але хмара відхилила видалення: ${delRes.exceptionOrNull()?.message ?: "permission-denied"}")
                    return@launch
                }
            }
            coordinator.evaluateAlertsFromLatestDb()
            showBanner("Ручну ціль знято")
        }
    }

    fun softDeleteTrack(trackId: String) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        viewModelScope.launch {
            repository.softDeleteTrack(trackId)
            lastDeletedTrackState.value = trackId
            if (selectionState.value.targetId == trackId) {
                selectionState.value = MapSelection()
            }
            showBanner("Ціль прибрано з мапи")
        }
    }

    fun undoSoftDeleteTrack() {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        val trackId = lastDeletedTrackState.value ?: return
        viewModelScope.launch {
            repository.restoreTrack(trackId)
            lastDeletedTrackState.value = null
            showBanner("Видалення цілі скасовано")
        }
    }

    fun clearLastDeletedUndoPrompt() {
        lastDeletedTrackState.value = null
    }

    fun markTargetAsNotTarget(target: RadarTarget) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        viewModelScope.launch {
            repository.softDeleteTrack(target.id)
            lastDeletedTrackState.value = target.id
            if (selectionState.value.targetId == target.id) {
                selectionState.value = MapSelection()
            }
            showBanner("Позначено як не-ціль і прибрано з мапи")
        }
    }

    fun resolveDispute(disputeId: String, status: DisputeResolutionStatus) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        viewModelScope.launch {
            repository.resolveDispute(disputeId, status)
            coordinator.evaluateAlertsFromLatestDb()
            val label = when (status) {
                DisputeResolutionStatus.APPROVED_A -> "Прийнято версію каналу А"
                DisputeResolutionStatus.APPROVED_B -> "Прийнято версію каналу Б"
                DisputeResolutionStatus.DISMISSED -> "Спір відхилено"
                DisputeResolutionStatus.PENDING -> "Оновлено"
            }
            showBanner("Модерація: $label")
        }
    }

    fun appendWaypointToTrack(
        targetTrackId: String,
        city: CityBoundary,
        destinationCity: CityBoundary?,
        altitudeMeters: Int?,
        notes: String
    ) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        viewModelScope.launch {
            val actor = resolveAdminActorName()
            repository.appendWaypointToTrack(
                targetTrackId = targetTrackId,
                cityId = city.id,
                destinationCityId = destinationCity?.id,
                altitudeMeters = altitudeMeters,
                notes = notes,
                adminName = actor
            )
            coordinator.evaluateAlertsFromLatestDb()
            showBanner("Точку «${city.nameUk}» додано до треку")
        }
    }

    fun mergeTracks(primaryTrackId: String, secondaryTrackId: String) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        if (primaryTrackId == secondaryTrackId) return
        viewModelScope.launch {
            val actor = resolveAdminActorName()
            repository.mergeTracks(primaryTrackId, secondaryTrackId, adminName = actor)
            aiMergeSuggestionFlow.value = null
            coordinator.evaluateAlertsFromLatestDb()
            showBanner("Треки об'єднано в один маршрут")
        }
    }

    fun splitTrack(trackId: String) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        viewModelScope.launch {
            val actor = resolveAdminActorName()
            repository.splitTrack(trackId, adminName = actor)
            coordinator.evaluateAlertsFromLatestDb()
            showBanner("Трек розділено на дві цілі")
        }
    }

    fun confirmNeedsReview(
        messageId: String,
        city: CityBoundary,
        attachToTrackId: String?,
        threatType: ThreatType?
    ) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        viewModelScope.launch {
            repository.resolveNeedsReview(
                messageId = messageId,
                status = ReviewStatus.CONFIRMED,
                cityId = city.id,
                attachToTrackId = attachToTrackId,
                threatType = threatType
            )
            coordinator.evaluateAlertsFromLatestDb()
            showBanner(
                if (attachToTrackId != null) "Додано до треку (${city.nameUk})"
                else "Підтверджено на мапу: ${city.nameUk}"
            )
        }
    }

    fun dismissNeedsReview(messageId: String) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        viewModelScope.launch {
            repository.resolveNeedsReview(
                messageId = messageId,
                status = ReviewStatus.DISMISSED
            )
            showBanner("Повідомлення відхилено")
        }
    }

    fun forcePromoteRejectedMessage(item: RejectedMessageItem) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        viewModelScope.launch {
            val parsed = item.parsedCandidate ?: TargetGeoParser.parseMessage(
                id = item.id,
                channelUsername = item.channelUsername,
                channelTitle = item.channelTitle,
                regionHint = null,
                rawText = item.rawText,
                timestampMillis = item.timestampMillis
            )
            val fallbackCity = CityGazetteerData.findCityById("kyiv")
                ?: CityGazetteerData.cities.firstOrNull()
            val resolvedCoord = parsed.coordinate ?: fallbackCity?.center ?: LatLon(50.4501, 30.5234)
            val resolvedCity = parsed.cityId?.let { CityGazetteerData.findCityById(it) }
                ?: CityGazetteerData.cities.minByOrNull { GeoMath.distanceKm(it.center, resolvedCoord) }
                ?: fallbackCity
            val resolvedThreat = parsed.threatType.takeIf {
                it != ThreatType.INFO && it != ThreatType.AIR_ALERT && it != ThreatType.ALL_CLEAR
            } ?: ThreatType.UAV
            val now = System.currentTimeMillis()
            val actor = resolveAdminActorName()
            val targetId = "promoted_${item.id}"
            val label = parsed.cityNameRu ?: resolvedCity?.nameUk ?: "Україна"
            val target = RadarTarget(
                id = targetId,
                threatType = resolvedThreat,
                quantity = parsed.quantity.coerceIn(1, 50),
                coordinate = resolvedCoord,
                oblastId = parsed.oblastId ?: resolvedCity?.oblastId,
                raionId = parsed.raionId ?: resolvedCity?.raionId,
                cityId = parsed.cityId ?: resolvedCity?.id,
                targetCityId = parsed.targetCityId,
                locationLabel = label,
                destinationLabel = parsed.targetCityNameRu,
                headingDegrees = parsed.headingDegrees,
                headingLabel = parsed.headingLabel,
                waypoints = listOf(resolvedCoord),
                waypointLabels = listOf(label),
                waypointTimestampsMillis = listOf(now),
                firstSeenMillis = item.timestampMillis,
                lastSeenMillis = now,
                confidence = 0.92f,
                corroboratingChannels = listOf(item.channelTitle.ifBlank { "@${item.channelUsername}" }, actor),
                latestSummary = item.rawText.take(180),
                calculatedSpeedKmh = resolvedThreat.estimatedSpeedKmh,
                sourceKind = TargetSourceKind.ADMIN_HUMAN,
                altitudeMeters = parsed.parsedAltitudeMeters ?: resolvedThreat.defaultAltitudeMeters,
                editedByAdminAtMillis = now,
                editedByAdminName = actor
            )
            repository.saveManualTarget(
                target = target,
                notes = item.rawText.take(180),
                adminName = actor
            )
            val session = authSessionFlow.value
            val repo = cloudAdminRepo
            if (session != null && repo != null) {
                repo.upsertSharedTarget(target, adminUid = session.uid, adminName = actor, notes = item.rawText.take(180))
            }
            coordinator.evaluateAlertsFromLatestDb()
            showBanner("Повідомлення повернуто на мапу: $label")
        }
    }

    // Community Map Error Reports & Nearby Shelters
    fun submitMapErrorReport(
        targetId: String?,
        locationLabel: String,
        comment: String,
        lat: Double? = null,
        lon: Double? = null
    ) {
        val cleanComment = comment.trim()
        if (cleanComment.isEmpty()) {
            showBanner("Опишіть неточність на карті")
            return
        }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val nick = uiState.value.settings.chatNickname.trim()
                .takeIf { it.isNotBlank() && !AdminIdentityGuard.isReservedMainAdminNickname(it) }
                ?: "Спостерігач"
            repository.addMapErrorReport(
                MapErrorReport(
                    id = "rep_$now",
                    targetId = targetId,
                    locationLabel = locationLabel,
                    comment = cleanComment.take(300),
                    lat = lat,
                    lon = lon,
                    reportedByUid = authSessionFlow.value?.uid ?: "local_user",
                    reportedByName = nick,
                    status = "PENDING",
                    createdAtMillis = now
                )
            )
            showBanner("Повідомлення про неточність передано в адмін-панель")
        }
    }

    fun resolveMapErrorReport(reportId: String, status: String) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        viewModelScope.launch {
            repository.updateMapErrorReportStatus(reportId, status)
            showBanner("Статус звернення оновлено")
        }
    }

    fun fetchNearbySheltersAroundHome() {
        val home = uiState.value.settings.homeLocation
        val center = TargetGeoParser.resolveHomeCoordinate(home) ?: LatLon(50.4501, 30.5234)
        val label = home.displayLabel.ifBlank { "Київ (центр)" }
        nearbySheltersFlow.value = NearbySheltersUiState.Loading
        viewModelScope.launch {
            val res = NearbySheltersClient.fetchNearbyShelters(center, radiusMeters = 3500)
            res.onSuccess { list ->
                nearbySheltersFlow.value = NearbySheltersUiState.Success(list, label)
                if (list.isNotEmpty() && viewportSheltersFlow.value.isEmpty()) {
                    viewportSheltersFlow.value = list
                }
            }.onFailure { err ->
                nearbySheltersFlow.value = NearbySheltersUiState.Error(
                    err.message ?: "Не вдалося завантажити укриття"
                )
            }
        }
    }

    fun dismissNearbyShelters() {
        nearbySheltersFlow.value = NearbySheltersUiState.Idle
    }

    fun toggleSheltersLayer(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateLayers { it.copy(showShelters = enabled) }
            if (enabled) {
                val vp = latestViewportFlow.value
                if (vp == null || vp.zoom < 1.40f) {
                    val home = uiState.value.settings.homeLocation
                    val focusCoord = TargetGeoParser.resolveHomeCoordinate(home) ?: LatLon(50.4501, 30.5234)
                    focusOnCoordinate(focusCoord, zoom = 2.8f)
                    showBanner("Шар укриттів увімкнено (наближено до сектору)")
                } else {
                    loadSheltersForViewport(vp, force = true)
                    showBanner("Шар укриттів увімкнено (Київ / Ірпінь / OSM)")
                }
            } else {
                viewportSheltersJob?.cancel()
                isLoadingSheltersFlow.value = false
                if (selectionState.value.shelterId != null) {
                    selectionState.value = MapSelection()
                }
                showBanner("Шар укриттів вимкнено")
            }
        }
    }

    fun onMapViewportChanged(
        minLat: Double,
        minLon: Double,
        maxLat: Double,
        maxLon: Double,
        zoom: Float
    ) {
        val vp = ViewportBounds(minLat, minLon, maxLat, maxLon, zoom)
        latestViewportFlow.value = vp
        if (!uiState.value.settings.layers.showShelters) return
        if (zoom < 1.40f) {
            isLoadingSheltersFlow.value = false
            return
        }
        val cachedBox = fetchedShelterBox
        val coveredByCache = cachedBox != null &&
            minLat >= cachedBox.minLat &&
            minLon >= cachedBox.minLon &&
            maxLat <= cachedBox.maxLat &&
            maxLon <= cachedBox.maxLon &&
            viewportSheltersFlow.value.isNotEmpty()
        if (!coveredByCache) {
            loadSheltersForViewport(vp, force = false)
        }
    }

    private fun loadSheltersForViewport(vp: ViewportBounds, force: Boolean) {
        if (!force && isLoadingSheltersFlow.value) return
        viewportSheltersJob?.cancel()
        val latPad = ((vp.maxLat - vp.minLat) * 0.22).coerceIn(0.02, 0.12)
        val lonPad = ((vp.maxLon - vp.minLon) * 0.22).coerceIn(0.03, 0.18)
        val qMinLat = vp.minLat - latPad
        val qMaxLat = vp.maxLat + latPad
        val qMinLon = vp.minLon - lonPad
        val qMaxLon = vp.maxLon + lonPad
        val center = LatLon((vp.minLat + vp.maxLat) * 0.5, (vp.minLon + vp.maxLon) * 0.5)

        isLoadingSheltersFlow.value = true
        sheltersErrorFlow.value = null
        viewportSheltersJob = viewModelScope.launch {
            val res = NearbySheltersClient.fetchSheltersInViewport(
                minLat = qMinLat,
                minLon = qMinLon,
                maxLat = qMaxLat,
                maxLon = qMaxLon,
                center = center,
                maxResults = 320
            )
            isLoadingSheltersFlow.value = false
            res.onSuccess { list ->
                fetchedShelterBox = ViewportBounds(qMinLat, qMinLon, qMaxLat, qMaxLon, vp.zoom)
                viewportSheltersFlow.value = list
                sheltersErrorFlow.value = null
            }.onFailure { err ->
                sheltersErrorFlow.value = err.message ?: "Не вдалося завантажити укриття"
            }
        }
    }

    // AI Radar Assistant (Firebase AI Logic)
    fun generateAiNightSummary() {
        nightSummaryJob?.cancel()
        val snap = uiState.value.analyticsSnapshot
        nightSummaryJob = viewModelScope.launch {
            AiRadarAssistant.streamNightSummary(snap).collect { st ->
                nightSummaryAiStateFlow.value = st
            }
        }
    }

    fun parseNeedsReviewWithAi(item: NeedsReviewMessageItem) {
        aiParsingMessageIdFlow.value = item.id
        viewModelScope.launch {
            val res = AiRadarAssistant.parseAmbiguousMessage(
                rawText = item.rawText,
                activeTracks = uiState.value.allTargets.filter { !it.isSimulated }
            )
            aiParsingMessageIdFlow.value = null
            res.onSuccess { suggestion ->
                aiParsedSuggestionsFlow.update { it + (item.id to suggestion) }
                showBanner("ІІ підказав локацію: ${suggestion.cityNameUk ?: "не визначено"}")
            }.onFailure { err ->
                showBanner(err.message ?: "ІІ-розбір недоступний")
            }
        }
    }

    fun checkAiMergeSuggestion() {
        val active = uiState.value.allTargets.filter { !it.isSimulated && !it.isDowned }
        viewModelScope.launch {
            val res = AiRadarAssistant.evaluateMergeCandidate(active)
            res.onSuccess { suggestion ->
                aiMergeSuggestionFlow.value = suggestion
                if (suggestion == null) {
                    showBanner("Схожих пар для об'єднання не виявлено")
                }
            }.onFailure { err ->
                showBanner(err.message ?: "Помилка ІІ-перевірки злиття")
            }
        }
    }

    fun dismissAiMergeSuggestion() {
        aiMergeSuggestionFlow.value = null
    }

    fun forecastTargetDestinationsWithAi(target: RadarTarget) {
        aiForecastingTargetIdFlow.value = target.id
        viewModelScope.launch {
            val res = AiRadarAssistant.forecastDestinations(target)
            aiForecastingTargetIdFlow.value = null
            res.onSuccess { towns ->
                if (towns.isNotEmpty()) {
                    aiDestinationForecastsFlow.update { it + (target.id to towns) }
                    showBanner("ІІ-курс: ${towns.joinToString(" → ")}")
                } else {
                    showBanner("ІІ не визначив додаткових міст попереду")
                }
            }.onFailure { err ->
                showBanner(err.message ?: "Помилка ІІ-прогнозу курсу")
            }
        }
    }

    private fun resolveAdminActorName(): String {
        return authSessionFlow.value?.displayName?.takeIf { it.isNotBlank() }
            ?: AdminIdentityGuard.MAIN_ADMIN_NICKNAME
    }

    // 7-day Heatmap + 24h Timeline Playback controls
    fun toggleWeeklyHeatmap(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateShowWeeklyHeatmap(enabled)
            if (enabled && uiState.value.heatmapPoints.isEmpty()) {
                showBanner("Теплову карту увімкнено (накопичується за 7 днів)")
            } else {
                showBanner(if (enabled) "Теплова карта за 7 днів увімкнена" else "Теплову карту вимкнено")
            }
        }
    }

    fun startTimelinePlayback() {
        val now = System.currentTimeMillis()
        val windowStart = now - 24L * 60 * 60_000L
        val startCursor = now - 6L * 60 * 60_000L
        timelineFlow.value = TimelinePlaybackState(
            isActive = true,
            isPlaying = true,
            timestampMillis = startCursor,
            windowStartMillis = windowStart,
            windowEndMillis = now,
            speedMultiplier = 5
        )
        restartTimelineTicker()
    }

    fun toggleTimelinePlaying() {
        val cur = timelineFlow.value
        if (!cur.isActive) {
            startTimelinePlayback()
            return
        }
        val nextPlaying = !cur.isPlaying
        val resetCursor = if (nextPlaying && cur.timestampMillis >= cur.windowEndMillis) {
            cur.windowStartMillis
        } else {
            cur.timestampMillis
        }
        timelineFlow.update { it.copy(isPlaying = nextPlaying, timestampMillis = resetCursor) }
        if (nextPlaying) restartTimelineTicker() else timelineTickerJob?.cancel()
    }

    fun seekTimeline(timestampMillis: Long) {
        timelineFlow.update { st ->
            st.copy(timestampMillis = timestampMillis.coerceIn(st.windowStartMillis, st.windowEndMillis))
        }
    }

    fun cycleTimelineSpeed() {
        timelineFlow.update { st ->
            val next = when (st.speedMultiplier) {
                1 -> 5
                5 -> 15
                else -> 1
            }
            st.copy(speedMultiplier = next)
        }
    }

    fun stopTimelinePlayback() {
        timelineTickerJob?.cancel()
        timelineTickerJob = null
        timelineFlow.update { it.copy(isActive = false, isPlaying = false) }
    }

    private fun restartTimelineTicker() {
        timelineTickerJob?.cancel()
        timelineTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(250L)
                val st = timelineFlow.value
                if (!st.isActive || !st.isPlaying) break
                val stepMs = st.speedMultiplier * 90_000L
                val nextTs = st.timestampMillis + stepMs
                if (nextTs >= st.windowEndMillis) {
                    timelineFlow.update { it.copy(timestampMillis = it.windowEndMillis, isPlaying = false) }
                    break
                } else {
                    timelineFlow.update { it.copy(timestampMillis = nextTs) }
                }
            }
        }
    }

    fun focusOnCoordinate(coord: LatLon, zoom: Float = 2.6f) {
        focusState.value = MapFocusRequest(coordinate = coord, zoom = zoom)
    }

    fun resetMapFocus() {
        focusState.value = MapFocusRequest(coordinate = LatLon(48.65, 31.2), zoom = 1.0f)
    }

    fun focusOnKyivDistricts() {
        focusState.value = MapFocusRequest(coordinate = LatLon(50.4501, 30.5234), zoom = 4.4f)
    }

    fun focusAndSelectCity(city: CityBoundary) {
        selectionState.value = MapSelection(cityId = city.id)
        val z = when (city.tier) {
            com.example.data.geo.CityTier.VILLAGE -> 3.5f
            com.example.data.geo.CityTier.DISTRICT_TOWN -> if (city.oblastId == "kyiv_city") 4.5f else 2.9f
            else -> 2.5f
        }
        focusOnCoordinate(city.center, z)
    }

    fun focusAndSelectRaion(raion: RaionBoundary) {
        selectionState.value = MapSelection(raionId = raion.id)
        val z = if (raion.oblastId == "kyiv_city") 4.5f else 2.5f
        focusOnCoordinate(raion.center, z)
    }

    fun focusAndSelectOblast(oblast: OblastBoundary) {
        selectionState.value = MapSelection(oblastId = oblast.id)
        focusOnCoordinate(oblast.center, if (oblast.id == "kyiv_city") 4.4f else 1.85f)
    }

    fun focusOnHomeLocation() {
        val coord = TargetGeoParser.resolveHomeCoordinate(uiState.value.settings.homeLocation)
        if (coord != null) {
            val home = uiState.value.settings.homeLocation
            val z = when {
                home.oblastId == "kyiv_city" -> 4.3f
                home.cityId != null -> 2.9f
                else -> 2.3f
            }
            focusOnCoordinate(coord, z)
        } else {
            resetMapFocus()
        }
    }

    fun setHomeCity(city: CityBoundary) {
        viewModelScope.launch {
            val home = HomeLocation(
                cityId = city.id,
                raionId = city.raionId,
                oblastId = city.oblastId,
                displayLabel = city.nameUk
            )
            repository.updateHomeLocation(home, autoScope = true)
            focusOnCoordinate(city.center, 2.7f)
            showBanner("Моє місто: ${city.nameUk}. Сповіщення налаштовано під ваш сектор")
        }
    }

    fun setHomeRaion(raion: RaionBoundary) {
        viewModelScope.launch {
            val home = HomeLocation(
                cityId = null,
                raionId = raion.id,
                oblastId = raion.oblastId,
                displayLabel = raion.nameUk
            )
            repository.updateHomeLocation(home, autoScope = true)
            focusOnCoordinate(raion.center, 2.4f)
            showBanner("Мій район: ${raion.nameUk}. Сповіщення налаштовано під ваш сектор")
        }
    }

    fun setHomeOblast(oblast: OblastBoundary) {
        viewModelScope.launch {
            val home = HomeLocation(
                cityId = null,
                raionId = null,
                oblastId = oblast.id,
                displayLabel = oblast.nameUk
            )
            repository.updateHomeLocation(home, autoScope = true)
            focusOnCoordinate(oblast.center, 1.9f)
            showBanner("Мій регіон: ${oblast.nameUk}. Сповіщення налаштовано під ваш сектор")
        }
    }

    fun clearHomeLocation() {
        viewModelScope.launch {
            repository.updateHomeLocation(HomeLocation(), autoScope = true)
            showBanner("Прив'язку до міста знято — показано всю Україну")
        }
    }

    // Multi-place manager & new user settings
    fun updateCustomAlertRadiusKm(radiusKm: Int) {
        viewModelScope.launch {
            repository.updateCustomAlertRadiusKm(radiusKm)
        }
    }

    fun addSavedPlace(place: SavedPlace) {
        viewModelScope.launch {
            repository.addOrUpdateSavedPlace(place)
            showBanner("Точку «${place.label}» збережено")
        }
    }

    fun removeSavedPlace(placeId: String) {
        viewModelScope.launch {
            repository.removeSavedPlace(placeId)
            showBanner("Збережену точку видалено")
        }
    }

    fun setMapThemeMode(mode: MapThemeMode) {
        viewModelScope.launch {
            repository.updateMapThemeMode(mode)
            showBanner("Тему карти змінено: ${mode.labelUk}")
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            repository.updateAppLanguage(language)
            showBanner("Мова інтерфейсу: ${language.labelNative}")
        }
    }

    fun toggleEconomyMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateEconomyMode(enabled)
            showBanner(
                if (enabled) "Режим економії заряду та трафіку увімкнено"
                else "Стандартний режим частоти оновлення"
            )
        }
    }

    fun markSafeCheckIn() {
        viewModelScope.launch {
            val ts = System.currentTimeMillis()
            repository.recordSafeCheckIn(ts)
            showBanner("Позначку «Я в безпеці» збережено")
        }
    }

    fun markChangelogSeen() {
        viewModelScope.launch {
            repository.markChangelogSeen(CURRENT_CHANGELOG_VERSION)
        }
    }

    fun setLightAppTheme(isLight: Boolean) {
        viewModelScope.launch {
            repository.updateLightAppTheme(isLight)
        }
    }

    fun setColorblindMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateColorblindMode(enabled)
            showBanner(
                if (enabled) "Режим для дальтоніків увімкнено (контрастні форми й кольори)"
                else "Стандартна палітра цілей"
            )
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            repository.markOnboardingCompleted()
        }
    }

    fun setMapTilerApiKey(apiKey: String) {
        viewModelScope.launch {
            repository.updateMapTilerApiKey(apiKey)
            showBanner(
                if (apiKey.trim().isNotEmpty()) "Ключ MapTiler збережено"
                else "Ключ MapTiler очищено (режим меж районів і країни)"
            )
        }
    }

    fun setAnimationQuality(quality: com.example.data.model.AnimationQuality) {
        viewModelScope.launch {
            repository.updateAnimationQuality(quality)
            showBanner("Якість анімації: ${quality.labelUk}")
        }
    }

    fun setIconSetVariant(variant: com.example.data.model.IconSetVariant) {
        viewModelScope.launch {
            repository.updateIconSetVariant(variant)
            showBanner("Набір значків: ${variant.labelUk}")
        }
    }

    fun updateReactiveTriggerWords(words: List<String>) {
        viewModelScope.launch {
            repository.updateReactiveTriggerWords(words)
            TargetGeoParser.setReactiveTriggerWords(words)
            showBanner("Слова-тригери РБпЛА оновлено (${words.size})")
        }
    }

    fun updateTargetSpeedsByType(speeds: Map<String, Int>) {
        viewModelScope.launch {
            repository.updateTargetSpeedsByType(speeds)
            showBanner("Швидкості типів цілей збережено")
        }
    }

    fun exportAnalyticsCsv(): String {
        return AnalyticsEngine.exportAnalyticsCsv(
            snapshot = uiState.value.analyticsSnapshot,
            rawEvents24h = latestEvents24hRef.get(),
            channels = uiState.value.channels
        )
    }

    fun setAlertScopeMode(mode: AlertScopeMode) {
        viewModelScope.launch {
            repository.updateAlertSettings {
                it.copy(
                    scopeMode = mode,
                    notifyScopeWatchlistOnly = mode == AlertScopeMode.WATCHLIST_ONLY
                )
            }
        }
    }

    fun toggleChannel(username: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleChannel(username, enabled)
            if (enabled) {
                refreshNow(silent = true)
            }
        }
    }

    fun enableAllPopularChannels() {
        viewModelScope.launch {
            repository.enableAllPopularChannels()
            showBanner("Увімкнено всі популярні Telegram-канали моніторингу")
            refreshNow(silent = true)
        }
    }

    fun addCustomChannel(input: String, title: String) {
        viewModelScope.launch {
            val res = repository.addCustomChannel(input, title)
            res.onSuccess { ch ->
                showBanner("Канал @${ch.username} додано (${ch.syncStatus.labelRu})")
            }.onFailure { err ->
                showBanner(err.message ?: "Помилка додавання каналу")
            }
        }
    }

    fun removeCustomChannel(username: String) {
        viewModelScope.launch {
            repository.removeCustomChannel(username)
            showBanner("Канал @$username видалено")
        }
    }

    fun toggleWatchlist(kind: String, refId: String, displayName: String) {
        viewModelScope.launch {
            val key = "$kind:$refId"
            val exists = uiState.value.watchlistKeys.contains(key)
            repository.toggleWatchlist(kind, refId, displayName, exists)
            showBanner(if (exists) "$displayName видалено зі спостереження" else "$displayName додано до спостереження")
        }
    }

    fun updateRadarTitle(title: String) {
        viewModelScope.launch { repository.updateTitle(title) }
    }

    fun updateChatNickname(nickname: String) {
        val clean = nickname.trim().replace(Regex("\\s+"), " ").take(40)
        val isMainAdmin = myRoleFlow.value == UserRoleKind.SUPERADMIN
        if (clean.isNotEmpty() && !isMainAdmin && AdminIdentityGuard.isReservedMainAdminNickname(clean)) {
            showBanner("Нік «узшник» зарезервовано виключно за головним адміном")
            return
        }
        viewModelScope.launch {
            repository.updateChatNickname(clean)
            showBanner(
                if (clean.isBlank()) "Нік у чаті скинуто до стандартного"
                else "Нік у чаті збережено: $clean"
            )
        }
    }

    fun updateRefreshInterval(seconds: Int) {
        viewModelScope.launch { repository.updateRefreshInterval(seconds) }
    }

    fun updateRetentionMinutes(minutes: Int) {
        viewModelScope.launch { repository.updateRetentionMinutes(minutes) }
    }

    fun updateVibrateWatchlist(enabled: Boolean) {
        viewModelScope.launch { repository.updateVibrateWatchlist(enabled) }
    }

    fun updateHudCollapsed(collapsed: Boolean) {
        viewModelScope.launch { repository.updateHudCollapsed(collapsed) }
    }

    fun updateTargetScale(scale: Float) {
        viewModelScope.launch { repository.updateTargetScale(scale) }
    }

    fun updateAnimateTargetMotion(enabled: Boolean) {
        viewModelScope.launch { repository.updateAnimateTargetMotion(enabled) }
    }

    fun updateLayers(transform: (MapLayersConfig) -> MapLayersConfig) {
        viewModelScope.launch { repository.updateLayers(transform) }
    }

    fun updateAlertSettings(transform: (AlertSettings) -> AlertSettings) {
        viewModelScope.launch { repository.updateAlertSettings(transform) }
    }

    fun toggleQuickAudioMute() {
        val alerts = uiState.value.settings.alerts
        val currentlyActive = alerts.soundAlertsEnabled || alerts.voiceAlertsEnabled
        val nextEnabled = !currentlyActive
        viewModelScope.launch {
            repository.updateAlertSettings {
                it.copy(
                    soundAlertsEnabled = nextEnabled,
                    voiceAlertsEnabled = nextEnabled
                )
            }
            showBanner(
                if (nextEnabled) "Звук і голосові сповіщення увімкнено"
                else "Звук і голосові сповіщення вимкнено"
            )
        }
    }

    fun testAudioAlert() {
        val alerts = uiState.value.settings.alerts
        alertEngine.playPreview(alerts.soundProfile, alerts.alertVolumePercent)
        showBanner("Тест звуку: ${alerts.soundProfile.labelRu} (${alerts.alertVolumePercent}%)")
    }

    fun previewVoice(phrase: String) {
        val alerts = uiState.value.settings.alerts
        alertEngine.previewVoicePhrase(phrase, alerts.alertVolumePercent)
        showBanner("Голосове сповіщення: $phrase")
    }

    fun testNotification() {
        if (!alertEngine.hasNotificationPermission()) {
            showBanner("Дозвольте сповіщення у системному запиті Android")
            return
        }
        alertEngine.sendTestNotification(
            radarTitle = uiState.value.settings.radarTitle,
            homeLabel = uiState.value.settings.homeLocation.displayLabel
        )
        showBanner("Тестове сповіщення надіслано")
    }

    fun hasNotificationPermission(): Boolean = alertEngine.hasNotificationPermission()

    suspend fun exportChannelsJson(): String = repository.exportChannelsJson()

    fun importChannelsJson(raw: String) {
        viewModelScope.launch {
            val res = repository.importChannelsJson(raw)
            res.onSuccess { count ->
                showBanner("Імпортовано каналів: $count")
                refreshNow(silent = true)
            }.onFailure {
                showBanner("Помилка формату JSON списку каналів")
            }
        }
    }

    fun dismissBanner() {
        bannerState.value = null
    }

    fun toggleOnlyMyRegionsFilter() {
        val next = !uiState.value.settings.onlyMyRegionsFilter
        viewModelScope.launch {
            repository.setOnlyMyRegionsFilter(next)
            showBanner(if (next) "Фільтр: тільки мої райони та області" else "Показано цілі по всій Україні")
        }
    }

    fun addTriggerWord(threatType: ThreatType, rawWord: String) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        val word = rawWord.trim().lowercase()
        if (word.length < 2) {
            showBanner("Слово занадто коротке")
            return
        }
        viewModelScope.launch {
            val current = uiState.value.settings.adminTargetConfig
            val updatedDict = current.triggerDictionary.toMutableMap()
            val list = (updatedDict[threatType.name] ?: emptyList()).toMutableList()
            if (word !in list) list.add(word)
            updatedDict[threatType.name] = list
            applyAndSaveAdminConfig(
                current.copy(triggerDictionary = updatedDict),
                "Додано слово «$word» → ${threatType.labelRu}"
            )
            refreshNow(silent = true)
        }
    }

    fun removeTriggerWord(threatType: ThreatType, word: String) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        viewModelScope.launch {
            val current = uiState.value.settings.adminTargetConfig
            val updatedDict = current.triggerDictionary.toMutableMap()
            val list = (updatedDict[threatType.name] ?: emptyList()).filterNot { it.equals(word, ignoreCase = true) }
            if (list.isEmpty()) {
                showBanner("Повинно залишитися хоча б 1 слово для ${threatType.labelRu}")
                return@launch
            }
            updatedDict[threatType.name] = list
            applyAndSaveAdminConfig(
                current.copy(triggerDictionary = updatedDict),
                "Видалено слово «$word» з ${threatType.labelRu}"
            )
            refreshNow(silent = true)
        }
    }

    fun assignUnrecognizedWord(item: com.example.data.model.UnrecognizedWordItem, threatType: ThreatType) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        addTriggerWord(threatType, item.word)
        dismissUnrecognizedWord(item.word)
    }

    fun dismissUnrecognizedWord(word: String) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        viewModelScope.launch {
            val remaining = unrecognizedWordsState.value.filterNot { it.word.equals(word, ignoreCase = true) }
            repository.setUnrecognizedWords(remaining)
        }
    }

    fun updateTypePhysics(threatType: ThreatType, speedKmh: Int, turnRadiusKm: Float, ttlMinutes: Int) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        viewModelScope.launch {
            val current = uiState.value.settings.adminTargetConfig
            val updatedPhysics = current.typePhysics.toMutableMap()
            updatedPhysics[threatType.name] = com.example.data.model.TargetTypePhysics(
                speedKmh = speedKmh.coerceIn(40, 12000),
                turnRadiusKm = turnRadiusKm.coerceIn(0.4f, 40f),
                ttlMinutes = ttlMinutes.coerceIn(3, 180)
            )
            applyAndSaveAdminConfig(
                current.copy(typePhysics = updatedPhysics),
                "Фізика ${threatType.labelRu}: $speedKmh км/год, R=${turnRadiusKm} км, TTL ${ttlMinutes} хв"
            )
        }
    }

    fun updateAdminVisualSettings(
        iconScale: Float,
        lostTargetTtlMinutes: Int,
        eventMarkerTtlMinutes: Int,
        animationQuality: com.example.data.model.AnimationQuality
    ) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        viewModelScope.launch {
            val current = uiState.value.settings.adminTargetConfig
            val next = current.copy(
                iconScale = iconScale.coerceIn(0.8f, 2.2f),
                lostTargetTtlMinutes = lostTargetTtlMinutes.coerceIn(5, 120),
                eventMarkerTtlMinutes = eventMarkerTtlMinutes.coerceIn(2, 60),
                animationQualityName = animationQuality.name
            )
            applyAndSaveAdminConfig(
                next,
                "Вигляд: значки ${"%.2f".format(Locale.US, next.iconScale)}x, втрачена ${next.lostTargetTtlMinutes} хв, події ${next.eventMarkerTtlMinutes} хв"
            )
        }
    }

    fun rollbackAdminConfig(entryId: String) {
        if (myRoleFlow.value != UserRoleKind.SUPERADMIN) return
        val entry = adminConfigHistoryState.value.firstOrNull { it.id == entryId } ?: return
        viewModelScope.launch {
            applyAndSaveAdminConfig(
                entry.snapshot,
                "Відкат до версії: ${entry.summary}"
            )
            refreshNow(silent = true)
        }
    }

    fun runRealWorldBenchmark(): com.example.data.model.BenchmarkSuiteResult {
        val result = com.example.data.telegram.TargetRulesEngine.runBenchmarkSuite()
        benchmarkResultFlow.value = result
        showBanner("Перевірка парсера: ${result.passedCases}/${result.totalCases} успішно (${result.durationMs} мс)")
        return result
    }

    private suspend fun applyAndSaveAdminConfig(
        next: com.example.data.model.AdminTargetConfig,
        summary: String
    ) {
        val now = System.currentTimeMillis()
        val author = resolveAdminActorName()
        val stamped = next.copy(
            updatedAtMillis = now,
            updatedByName = author,
            note = summary
        )
        val entry = com.example.data.model.AdminConfigHistoryEntry(
            id = "cfg_$now",
            timestampMillis = now,
            authorName = author,
            summary = summary,
            snapshot = uiState.value.settings.adminTargetConfig
        )
        com.example.data.telegram.TargetRulesEngine.applyConfig(stamped)
        repository.saveAdminTargetConfig(stamped, entry)
        showBanner(summary)
    }

    private fun showBanner(message: String) {
        bannerState.value = message
    }
}
