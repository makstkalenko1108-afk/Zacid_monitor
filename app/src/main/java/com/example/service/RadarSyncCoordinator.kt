package com.example.service

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.alerts.RadarAlertEngine
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.local.WatchlistEntity
import com.example.data.model.AlertScopeMode
import com.example.data.model.FlashEffectEvent
import com.example.data.model.HomeLocation
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.RadarSettings
import com.example.data.model.RadarTarget
import com.example.data.model.RaionStatus
import com.example.data.model.RegionAlertState
import com.example.data.model.RegionStatus
import com.example.data.model.TacticalEventKind
import com.example.data.model.TacticalEventMarker
import com.example.data.model.TargetTurnTrend
import com.example.data.model.TelegramChannelInfo
import com.example.data.model.ThreatType
import com.example.data.repository.RadarRepository
import com.example.data.repository.SyncSummary
import com.example.data.telegram.TargetGeoParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class SyncUiMeta(
    val isSyncing: Boolean = false,
    val lastSyncMillis: Long = 0L,
    val summary: SyncSummary = SyncSummary(0, 0, 0),
    val hadSyncError: Boolean = false
)

/**
 * Process-wide singleton shared between [RadarViewModel] and [RadarMonitorService]
 * so foreground UI and background 24/7 monitoring never double-fetch or duplicate voice/push alerts.
 */
class RadarSyncCoordinator private constructor(private val appContext: Context) {

    val repository = RadarRepository(appContext)
    val alertEngine = RadarAlertEngine(appContext)

    private val syncMutex = Mutex()
    private val alertEvalMutex = Mutex()

    private val _syncState = MutableStateFlow(SyncUiMeta())
    val syncState: StateFlow<SyncUiMeta> = _syncState.asStateFlow()

    private val _latestFlashEvent = MutableStateFlow<FlashEffectEvent?>(null)
    val latestFlashEvent: StateFlow<FlashEffectEvent?> = _latestFlashEvent.asStateFlow()

    private val prefs = appContext.getSharedPreferences("abk_alert_dedup", Context.MODE_PRIVATE)
    private var hasBaselineSnapshot = prefs.getBoolean("has_baseline", false)
    private var previousTargetIds: Set<String> = prefs.getStringSet("prev_target_ids", emptySet())?.toSet() ?: emptySet()
    private var previousTargetsById: Map<String, RadarTarget> = emptyMap()
    private var seenEventIds: Set<String> = emptySet()
    private var lastVibratedTargetIds: Set<String> = emptySet()
    private var previousRegionStates: Map<String, RegionAlertState> = emptyMap()
    private var previousRaionStates: Map<String, RegionAlertState> = emptyMap()

    fun emitManualFlash(event: FlashEffectEvent) {
        _latestFlashEvent.value = event
    }

    suspend fun performSync(): SyncSummary {
        return syncMutex.withLock {
            _syncState.update { it.copy(isSyncing = true) }
            val summary = runCatching {
                withContext(Dispatchers.IO) {
                    repository.syncEnabledChannels()
                }
            }.getOrElse {
                SyncSummary(0, 0, 0, 0)
            }
            val isOnline = summary.onlineChannels > 0 || summary.liveAlertsCount > 0
            _syncState.update {
                it.copy(
                    isSyncing = false,
                    lastSyncMillis = System.currentTimeMillis(),
                    summary = summary,
                    hadSyncError = !isOnline
                )
            }

            // Immediately evaluate alerts right after sync so background service fires alerts instantly
            evaluateAlertsFromLatestDb()
            summary
        }
    }

    suspend fun evaluateAlertsFromLatestDb() {
        withContext(Dispatchers.Default) {
            val settings = repository.settingsFlow.first()
            val channels = repository.channelsFlow.first()
            val watchlist = repository.watchlistFlow.first()
            val cachedPosts = repository.cachedPostsFlow.first()
            val liveAlerts = repository.getActiveLiveAlertsOnce()
            val manualTargets = repository.getManualTargetsOnce()
            val resolvedDisputes = repository.getResolvedDisputesOnce()
            val reviewDecisions = repository.reviewDecisionsFlow.first()
            val adminMutations = repository.adminTrackMutationsFlow.first()
            val softDeletedIds = repository.softDeletedTrackIdsFlow.first()

            val now = System.currentTimeMillis()
            val filterResult = repository.filterCachedPosts(cachedPosts, channels)
            val combinedMessages = filterResult.parsedMessages
            val weights = channels.associate { it.username to it.reliabilityWeight }
            val fusion = TargetGeoParser.fuseTargets(
                messages = combinedMessages,
                channelWeights = weights,
                nowMillis = now,
                retentionMinutes = settings.targetRetentionMinutes,
                liveAlerts = liveAlerts,
                alertAuthoritativeChannels = setOf("zaxidmonitoring"),
                manualTargets = manualTargets,
                resolvedDisputes = resolvedDisputes,
                homeLocation = settings.homeLocation,
                needsReviewCandidates = filterResult.needsReviewCandidates,
                reviewDecisions = reviewDecisions,
                adminTrackMutations = adminMutations,
                softDeletedTrackIds = softDeletedIds
            )

            withContext(Dispatchers.IO) {
                runCatching {
                    repository.recordFusionHistoryAndDisputes(
                        targets = fusion.targets,
                        events = fusion.tacticalEvents,
                        disputes = fusion.disputedMessages,
                        nowMillis = now
                    )
                }
            }

            evaluateAlertsOnFusion(
                settings = settings,
                watchlist = watchlist,
                targets = fusion.targets,
                regionStatuses = fusion.oblastStatuses,
                raionStatuses = fusion.raionStatuses,
                tacticalEvents = fusion.tacticalEvents
            )
        }
    }

    suspend fun evaluateAlertsOnFusion(
        settings: RadarSettings,
        watchlist: List<WatchlistEntity>,
        targets: List<RadarTarget>,
        regionStatuses: Map<String, RegionStatus>,
        raionStatuses: Map<String, RaionStatus>,
        tacticalEvents: List<TacticalEventMarker> = emptyList()
    ) = alertEvalMutex.withLock {
        val currentIds = targets.map { it.id }.toSet()
        val currentById = targets.associateBy { it.id }
        val currentRegions = regionStatuses.mapValues { it.value.alertState }
        val currentRaions = raionStatuses.mapValues { it.value.alertState }
        val currentEventIds = tacticalEvents.map { it.id }.toSet()

        // Watchlist vibration
        if (settings.vibrateOnWatchlistThreat) {
            val home = settings.homeLocation
            val watchOblasts = watchlist.filter { it.kind == "oblast" }.map { it.refId }.toSet()
            val watchRaions = watchlist.filter { it.kind == "raion" }.map { it.refId }.toSet()
            val watchCities = watchlist.filter { it.kind == "city" }.map { it.refId }.toSet()

            if (home.isConfigured || watchlist.isNotEmpty()) {
                val matchingNew = targets.filter { t ->
                    t.id !in lastVibratedTargetIds && (
                        (home.isConfigured && TargetGeoParser.evaluateHomeRelevance(t, home, settings.customAlertRadiusKm).isRelevant) ||
                            (t.oblastId != null && t.oblastId in watchOblasts) ||
                            (t.raionId != null && t.raionId in watchRaions) ||
                            (t.cityId != null && t.cityId in watchCities)
                        )
                }
                if (matchingNew.isNotEmpty()) {
                    lastVibratedTargetIds = currentIds
                    triggerVibration()
                } else if (lastVibratedTargetIds.isEmpty() && targets.isNotEmpty()) {
                    lastVibratedTargetIds = currentIds
                }
            }
        }

        if (!hasBaselineSnapshot) {
            hasBaselineSnapshot = true
            previousTargetIds = currentIds
            previousTargetsById = currentById
            seenEventIds = currentEventIds
            previousRegionStates = currentRegions
            previousRaionStates = currentRaions
            persistDedupState(currentIds)
            return@withLock
        }

        // Handle region baseline on fresh app process launch with persisted target IDs
        val hasRegionBaseline = previousRegionStates.isNotEmpty() || previousRaionStates.isNotEmpty()

        val alertCfg = settings.alerts
        val home = settings.homeLocation
        val effectiveScope = when {
            alertCfg.scopeMode == AlertScopeMode.MY_LOCATION_AND_CORRIDOR && home.isConfigured ->
                AlertScopeMode.MY_LOCATION_AND_CORRIDOR
            alertCfg.scopeMode == AlertScopeMode.WATCHLIST_ONLY || alertCfg.notifyScopeWatchlistOnly ->
                AlertScopeMode.WATCHLIST_ONLY
            else -> AlertScopeMode.ALL_UKRAINE
        }

        val watchOblasts = watchlist.filter { it.kind == "oblast" }.map { it.refId }.toSet()
        val watchRaions = watchlist.filter { it.kind == "raion" }.map { it.refId }.toSet()
        val watchCities = watchlist.filter { it.kind == "city" }.map { it.refId }.toSet()

        val newTargets = targets.filter { target ->
            if (target.id in previousTargetIds) return@filter false
            val typeAllowed = when (target.threatType) {
                ThreatType.BALLISTIC, ThreatType.CRUISE_MISSILE, ThreatType.AVIATION ->
                    alertCfg.notifyOnBallisticAndMissiles
                ThreatType.UAV, ThreatType.REACTIVE_UAV, ThreatType.HELICOPTER, ThreatType.CAB_GLIDE_BOMB, ThreatType.RECON_DRONE ->
                    alertCfg.notifyOnUavAndCab
                else -> false
            }
            if (!typeAllowed) return@filter false

            when (effectiveScope) {
                AlertScopeMode.MY_LOCATION_AND_CORRIDOR ->
                    TargetGeoParser.evaluateHomeRelevance(target, home).isRelevant ||
                        TargetGeoParser.matchesExplicitHomeCityDestination(target, home)
                AlertScopeMode.WATCHLIST_ONLY ->
                    (target.oblastId != null && target.oblastId in watchOblasts) ||
                        (target.raionId != null && target.raionId in watchRaions) ||
                        (target.cityId != null && target.cityId in watchCities)
                AlertScopeMode.ALL_UKRAINE -> true
            }
        }

        // Detect tactical transitions: entering Home Raion, turning toward/away, exiting oblast, per-target clear & events
        val newEvents = tacticalEvents.filter { it.id !in seenEventIds }
        val flashTrigger = newEvents.firstOrNull {
            it.kind == TacticalEventKind.EXPLOSION_IMPACT || it.kind == TacticalEventKind.FALLING_IMPACT
        } ?: targets.firstOrNull { t ->
            t.isFalling && previousTargetsById[t.id]?.isFalling != true
        }?.let { t ->
            FlashEffectEvent(
                id = "fall_flash_${t.id}_${t.fallingAtMillis ?: t.lastSeenMillis}",
                kind = TacticalEventKind.FALLING_IMPACT,
                coordinate = t.coordinate,
                locationLabel = t.locationLabel,
                timestampMillis = t.fallingAtMillis ?: t.lastSeenMillis
            )
        }
        if (flashTrigger is TacticalEventMarker) {
            _latestFlashEvent.value = FlashEffectEvent(
                id = flashTrigger.id,
                kind = flashTrigger.kind,
                coordinate = flashTrigger.coordinate,
                locationLabel = flashTrigger.locationLabel,
                timestampMillis = flashTrigger.timestampMillis
            )
        } else if (flashTrigger is FlashEffectEvent) {
            _latestFlashEvent.value = flashTrigger
        }

        val raionEnteredTargets = if (home.raionId != null) {
            targets.filter { curr ->
                curr.raionId == home.raionId &&
                    (previousTargetsById[curr.id]?.raionId != home.raionId) &&
                    !curr.isDowned
            }
        } else emptyList()

        val turningTowardTargets = if (home.isConfigured && previousTargetsById.isNotEmpty()) {
            targets.filter { curr ->
                val prev = previousTargetsById[curr.id]
                prev != null &&
                    curr.turnTrend == TargetTurnTrend.TURNING_TOWARD &&
                    prev.turnTrend != TargetTurnTrend.TURNING_TOWARD &&
                    TargetGeoParser.evaluateHomeRelevance(curr, home).isRelevant
            }
        } else emptyList()

        val movingAwayTargets = if (home.isConfigured && previousTargetsById.isNotEmpty()) {
            targets.filter { curr ->
                val prev = previousTargetsById[curr.id]
                prev != null &&
                    curr.turnTrend == TargetTurnTrend.MOVING_AWAY &&
                    prev.turnTrend == TargetTurnTrend.TURNING_TOWARD
            }
        } else emptyList()

        val exitedOblastTargets = if (home.oblastId != null && previousTargetsById.isNotEmpty()) {
            targets.filter { curr ->
                val prev = previousTargetsById[curr.id]
                prev != null &&
                    prev.oblastId == home.oblastId &&
                    curr.oblastId != null &&
                    curr.oblastId != home.oblastId
            }
        } else emptyList()

        val clearedTargetLabels = if (alertCfg.notifyOnAllClear && previousTargetsById.isNotEmpty()) {
            previousTargetsById.values.filter { prev ->
                prev.id !in currentIds && (
                    !home.isConfigured ||
                        (home.raionId != null && prev.raionId == home.raionId) ||
                        (home.oblastId != null && prev.oblastId == home.oblastId) ||
                        TargetGeoParser.evaluateHomeRelevance(prev, home).isRelevant
                    )
            }.map { it.locationLabel }
        } else emptyList()

        // Detect air-raid alert transitions immediately once region baseline is captured
        val activatedHomeAlerts = mutableListOf<Pair<String, RegionAlertState>>()
        val clearedRegions = mutableListOf<String>()

        if (hasRegionBaseline) {
            if (home.isConfigured) {
                if (home.raionId != null) {
                    val prev = previousRaionStates[home.raionId] ?: RegionAlertState.CLEAR
                    val curr = currentRaions[home.raionId] ?: RegionAlertState.CLEAR
                    val becameAlert = (prev == RegionAlertState.CLEAR || prev == RegionAlertState.WATCH) &&
                        (curr == RegionAlertState.WARNING || curr == RegionAlertState.CRITICAL)
                    if (becameAlert && newTargets.none { it.raionId == home.raionId }) {
                        activatedHomeAlerts.add(home.displayLabel to curr)
                    }
                } else if (home.oblastId != null) {
                    val prev = previousRegionStates[home.oblastId] ?: RegionAlertState.CLEAR
                    val curr = currentRegions[home.oblastId] ?: RegionAlertState.CLEAR
                    val becameAlert = (prev == RegionAlertState.CLEAR || prev == RegionAlertState.WATCH) &&
                        (curr == RegionAlertState.WARNING || curr == RegionAlertState.CRITICAL)
                    if (becameAlert && newTargets.none { it.oblastId == home.oblastId }) {
                        activatedHomeAlerts.add(home.displayLabel to curr)
                    }
                }
            } else {
                // Global scope without HomeLocation: notify if an oblast enters CRITICAL air alert
                currentRegions.forEach { (oblastId, curr) ->
                    val prev = previousRegionStates[oblastId] ?: RegionAlertState.CLEAR
                    if ((prev == RegionAlertState.CLEAR || prev == RegionAlertState.WATCH) &&
                        curr == RegionAlertState.CRITICAL
                    ) {
                        val obName = OblastPolygonsData.findOblastById(oblastId)?.nameUk
                        if (obName != null && activatedHomeAlerts.size < 2) {
                            activatedHomeAlerts.add(obName to curr)
                        }
                    }
                }
            }

            if (alertCfg.notifyOnAllClear) {
                when (effectiveScope) {
                    AlertScopeMode.MY_LOCATION_AND_CORRIDOR -> {
                        val rid = home.raionId
                        val oid = home.oblastId
                        if (rid != null) {
                            val prev = previousRaionStates[rid]
                            val curr = currentRaions[rid]
                            val wasActive = prev == RegionAlertState.WARNING || prev == RegionAlertState.CRITICAL
                            if (wasActive && curr == RegionAlertState.CLEAR) clearedRegions.add(home.displayLabel)
                        } else if (oid != null) {
                            val prev = previousRegionStates[oid]
                            val curr = currentRegions[oid]
                            val wasActive = prev == RegionAlertState.WARNING || prev == RegionAlertState.CRITICAL
                            if (wasActive && curr == RegionAlertState.CLEAR) clearedRegions.add(home.displayLabel)
                        }
                    }
                    else -> {
                        val clearedRaions = currentRaions.entries.mapNotNull { (raionId, state) ->
                            val prev = previousRaionStates[raionId]
                            val wasActive = prev == RegionAlertState.WARNING || prev == RegionAlertState.CRITICAL
                            val raion = RaionBoundariesData.findRaionById(raionId)
                            val scopeOk = effectiveScope == AlertScopeMode.ALL_UKRAINE ||
                                raionId in watchRaions ||
                                (raion != null && raion.oblastId in watchOblasts)
                            if (wasActive && state == RegionAlertState.CLEAR && scopeOk) raion?.nameUk else null
                        }
                        if (clearedRaions.isNotEmpty()) {
                            clearedRegions.addAll(clearedRaions)
                        } else {
                            currentRegions.entries.mapNotNull { (oblastId, state) ->
                                val prev = previousRegionStates[oblastId]
                                val wasActive = prev == RegionAlertState.WARNING || prev == RegionAlertState.CRITICAL
                                val scopeOk = effectiveScope == AlertScopeMode.ALL_UKRAINE || oblastId in watchOblasts
                                if (wasActive && state == RegionAlertState.CLEAR && scopeOk) {
                                    OblastPolygonsData.findOblastById(oblastId)?.nameUk
                                } else null
                            }.let { clearedRegions.addAll(it) }
                        }
                    }
                }
            }
        }

        previousTargetIds = currentIds
        previousTargetsById = currentById
        seenEventIds = currentEventIds
        previousRegionStates = currentRegions
        previousRaionStates = currentRaions
        persistDedupState(currentIds)

        if (newTargets.isNotEmpty() || activatedHomeAlerts.isNotEmpty() || clearedRegions.isNotEmpty()) {
            alertEngine.dispatchTargetAlerts(
                newTargets = newTargets,
                activatedHomeAlerts = activatedHomeAlerts,
                clearedRegions = clearedRegions,
                settings = alertCfg,
                homeLocation = home,
                radarTitle = settings.radarTitle
            )
        }

        val scopedNewEvents = newEvents.filter { ev ->
            when (effectiveScope) {
                AlertScopeMode.ALL_UKRAINE -> true
                AlertScopeMode.MY_LOCATION_AND_CORRIDOR ->
                    (home.raionId != null && ev.raionId == home.raionId) ||
                        (home.oblastId != null && ev.oblastId == home.oblastId)
                AlertScopeMode.WATCHLIST_ONLY ->
                    (ev.raionId != null && ev.raionId in watchRaions) ||
                        (ev.oblastId != null && ev.oblastId in watchOblasts)
            }
        }

        if (raionEnteredTargets.isNotEmpty() ||
            turningTowardTargets.isNotEmpty() ||
            movingAwayTargets.isNotEmpty() ||
            exitedOblastTargets.isNotEmpty() ||
            clearedTargetLabels.isNotEmpty() ||
            scopedNewEvents.isNotEmpty()
        ) {
            alertEngine.dispatchTacticalTransitions(
                raionEnteredTargets = raionEnteredTargets,
                turningTowardTargets = turningTowardTargets,
                movingAwayTargets = movingAwayTargets,
                exitedOblastTargets = exitedOblastTargets,
                clearedTargetLabels = clearedTargetLabels,
                newTacticalEvents = scopedNewEvents,
                settings = alertCfg,
                homeLocation = home,
                radarTitle = settings.radarTitle
            )
        }
    }

    private fun persistDedupState(currentIds: Set<String>) {
        // Keep last 200 target IDs so baseline persists across app kills/restarts
        val trimmed = if (currentIds.size > 200) currentIds.take(200).toSet() else currentIds
        prefs.edit()
            .putBoolean("has_baseline", true)
            .putStringSet("prev_target_ids", trimmed)
            .apply()
    }

    @Suppress("DEPRECATION")
    private fun triggerVibration() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    vibrator.vibrate(180)
                }
            }
        } catch (_: Exception) {
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: RadarSyncCoordinator? = null

        fun getInstance(context: Context): RadarSyncCoordinator {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: RadarSyncCoordinator(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
