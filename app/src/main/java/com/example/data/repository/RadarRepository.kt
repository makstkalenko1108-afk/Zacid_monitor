package com.example.data.repository

import android.content.Context
import com.example.data.geo.LatLon
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.local.CachedPostEntity
import com.example.data.local.ChannelSyncStatUpdate
import com.example.data.local.DisputedMessageEntity
import com.example.data.local.HistoricalEventEntity
import com.example.data.local.ManualTargetEntity
import com.example.data.local.PersistedAlertEntity
import com.example.data.local.RadarDatabase
import com.example.data.local.RadarSettingsStore
import com.example.data.local.TelegramChannelEntity
import com.example.data.local.WatchlistEntity
import com.example.data.model.AppLanguage
import com.example.data.model.ChannelCategory
import com.example.data.model.ChannelExportDto
import com.example.data.model.ChannelSyncStatus
import com.example.data.model.DisputeResolutionStatus
import com.example.data.model.DisputedMessageItem
import com.example.data.model.LiveRegionAlert
import com.example.data.model.MapLayersConfig
import com.example.data.model.MapThemeMode
import com.example.data.model.MotionCue
import com.example.data.model.AdminTrackMutation
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.RadarSettings
import com.example.data.model.RadarTarget
import com.example.data.model.ReviewDecisionRecord
import com.example.data.model.ReviewStatus
import com.example.data.model.SavedPlace
import com.example.data.model.TacticalEventKind
import com.example.data.model.TacticalEventMarker
import com.example.data.model.TargetSourceKind
import com.example.data.model.TelegramChannelInfo
import com.example.data.model.ThreatType
import com.example.data.geo.CityGazetteerData
import com.example.data.telegram.AutonomousFilterBatchResult
import com.example.data.telegram.AutonomousTelegramFilterEngine
import com.example.data.telegram.DefaultChannelsCatalog
import com.example.data.telegram.TargetGeoParser
import com.example.data.telegram.TelegramChannelScraper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class RadarRepository(context: Context) {

    private val db = RadarDatabase.getInstance(context)
    private val channelDao = db.channelDao()
    private val watchlistDao = db.watchlistDao()
    private val postDao = db.cachedPostDao()
    private val persistedAlertDao = db.persistedAlertDao()
    private val manualTargetDao = db.manualTargetDao()
    private val disputedMessageDao = db.disputedMessageDao()
    private val historicalEventDao = db.historicalEventDao()
    private val sourcePrefs = context.applicationContext.getSharedPreferences("abk_source_prefs", Context.MODE_PRIVATE)
    private val scraper = TelegramChannelScraper()
    private val settingsStore = RadarSettingsStore(context)
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    val liveAlertsFlow: Flow<List<LiveRegionAlert>> = persistedAlertDao.observeActive().map { rows ->
        rows.map { it.toLiveRegionAlert() }
    }

    suspend fun getActiveLiveAlertsOnce(): List<LiveRegionAlert> {
        return persistedAlertDao.getActiveOnce().map { it.toLiveRegionAlert() }
    }

    val settingsFlow: Flow<RadarSettings> = settingsStore.settingsFlow

    val channelsFlow: Flow<List<TelegramChannelInfo>> = channelDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val watchlistFlow: Flow<List<WatchlistEntity>> = watchlistDao.observeAll()

    val cachedPostsFlow: Flow<List<CachedPostEntity>> = postDao.observeRecent()

    val manualTargetsFlow: Flow<List<RadarTarget>> = manualTargetDao.observeActive().map { rows ->
        rows.map { it.toRadarTarget() }
    }

    val disputedMessagesFlow: Flow<List<DisputedMessageItem>> = disputedMessageDao.observeAll().map { rows ->
        rows.map { it.toDomain() }
    }

    val historicalEvents7dFlow: Flow<List<HistoricalEventEntity>> =
        historicalEventDao.observeSince(0L)

    val adminTrackMutationsFlow: Flow<List<AdminTrackMutation>> =
        settingsStore.adminTrackMutationsFlow

    val reviewDecisionsFlow: Flow<Map<String, ReviewDecisionRecord>> =
        settingsStore.reviewDecisionsFlow

    val softDeletedTrackIdsFlow: Flow<Set<String>> =
        settingsStore.softDeletedTrackIdsFlow

    val mapErrorReportsFlow: Flow<List<com.example.data.model.MapErrorReport>> =
        settingsStore.mapErrorReportsFlow

    suspend fun addMapErrorReport(report: com.example.data.model.MapErrorReport) =
        settingsStore.addMapErrorReport(report)

    suspend fun updateMapErrorReportStatus(reportId: String, status: String) =
        settingsStore.updateMapErrorReportStatus(reportId, status)

    suspend fun getManualTargetsOnce(): List<RadarTarget> {
        return manualTargetDao.getActiveOnce().map { it.toRadarTarget() }
    }

    suspend fun getResolvedDisputesOnce(): Map<String, DisputeResolutionStatus> {
        return disputedMessageDao.getResolvedOnce().associate {
            it.id to runCatching { DisputeResolutionStatus.valueOf(it.status) }.getOrDefault(DisputeResolutionStatus.PENDING)
        }
    }

    suspend fun ensureInitialized() {
        withContext(Dispatchers.Default) {
            // Warm up gazetteer & Voronoi raion polygons off the main thread before UI first-frame composition
            OblastPolygonsData.oblasts.size
            RaionBoundariesData.raions.size
            CityGazetteerData.cities.size
        }
        channelDao.insertAllIgnore(DefaultChannelsCatalog.builtInChannels)
        settingsStore.ensureOsmCartoDefaultMigration()
        if (!sourcePrefs.getBoolean("zaxidmonitoring_only_v1", false)) {
            val allExisting = channelDao.getAllOnce()
            for (ch in allExisting) {
                if (!ch.username.equals("zaxidmonitoring", ignoreCase = true)) {
                    channelDao.setEnabled(ch.username, false)
                }
            }
            DefaultChannelsCatalog.builtInChannels
                .firstOrNull { it.username == "zaxidmonitoring" }
                ?.let { channelDao.upsert(it) }
            channelDao.setEnabled("zaxidmonitoring", true)
            persistedAlertDao.clearAll()
            sourcePrefs.edit().putBoolean("zaxidmonitoring_only_v1", true).apply()
        }
        val needsRebuild = !sourcePrefs.getBoolean("persisted_alerts_zaxid_v1", false)
        if (needsRebuild || persistedAlertDao.countAll() == 0) {
            if (needsRebuild) {
                persistedAlertDao.clearAll()
            }
            val cachedAuth = postDao.getByChannelChronological("zaxidmonitoring")
            if (cachedAuth.isNotEmpty()) {
                foldPersistedRegionAlerts(cachedAuth, System.currentTimeMillis())
            }
            if (needsRebuild) {
                sourcePrefs.edit().putBoolean("persisted_alerts_zaxid_v1", true).apply()
            }
        }
    }

    suspend fun syncEnabledChannels(): SyncSummary = coroutineScope {
        ensureInitialized()
        val enabled = channelDao.getEnabledChannels()
            .filter { it.username.equals("zaxidmonitoring", ignoreCase = true) }
            .map { it.toDomain() }
        val results = if (enabled.isEmpty()) emptyList() else scraper.scrapeChannels(enabled)

        val now = System.currentTimeMillis()
        val allNewPosts = mutableListOf<CachedPostEntity>()
        val statUpdates = ArrayList<ChannelSyncStatUpdate>(results.size)
        var onlineCount = 0

        for (result in results) {
            if (result.status == ChannelSyncStatus.ONLINE || result.status == ChannelSyncStatus.QUIET) {
                onlineCount++
            }
            val latestPost = result.posts.maxOfOrNull { it.timestampMillis } ?: 0L
            statUpdates.add(
                ChannelSyncStatUpdate(
                    username = result.username,
                    status = result.status.name,
                    syncMillis = now,
                    postMillis = latestPost,
                    count = result.posts.size,
                    latency = result.latencyMs
                )
            )
            result.posts.forEach { post ->
                allNewPosts.add(
                    CachedPostEntity(
                        id = post.id,
                        channelUsername = post.channelUsername,
                        channelTitle = post.channelTitle,
                        rawText = post.text,
                        timestampMillis = post.timestampMillis,
                        replyToPostId = post.replyToPostId
                    )
                )
            }
        }

        if (statUpdates.isNotEmpty()) {
            channelDao.updateSyncStatsBatch(statUpdates)
        }
        if (allNewPosts.isNotEmpty()) {
            postDao.insertAll(allNewPosts)
        }
        val authPosts = allNewPosts.filter { it.channelUsername.equals("zaxidmonitoring", ignoreCase = true) }
        if (authPosts.isNotEmpty()) {
            foldPersistedRegionAlerts(authPosts, now)
        }
        // Keep last 36h of cached posts while active region alerts persist until explicit all-clear
        postDao.pruneOlderThan(now - 36 * 60 * 60_000L)
        val activeAlertsCount = persistedAlertDao.getActiveOnce().size

        SyncSummary(
            totalChannels = enabled.size,
            onlineChannels = onlineCount,
            fetchedPosts = allNewPosts.size,
            liveAlertsCount = activeAlertsCount
        )
    }

    private suspend fun foldPersistedRegionAlerts(posts: List<CachedPostEntity>, nowMillis: Long) {
        val stateMap = persistedAlertDao.getAllOnce().associateBy { it.key }.toMutableMap()
        val sorted = posts.sortedBy { it.timestampMillis }
        val channelMeta = DefaultChannelsCatalog.builtInChannels.firstOrNull {
            it.username.equals("zaxidmonitoring", ignoreCase = true)
        }

        for (post in sorted) {
            val parsed = TargetGeoParser.parseMessage(
                id = post.id,
                channelUsername = post.channelUsername,
                channelTitle = post.channelTitle.ifBlank { channelMeta?.title ?: "@zaxidmonitoring" },
                regionHint = channelMeta?.regionHint,
                rawText = post.rawText,
                timestampMillis = post.timestampMillis
            )
            val ts = parsed.timestampMillis
            val isRegionalAlert = parsed.threatType == ThreatType.AIR_ALERT || parsed.isAirAlertNotice
            if (isRegionalAlert) {
                val effectiveThreat = if (parsed.threatType == ThreatType.INFO || parsed.threatType == ThreatType.ALL_CLEAR) {
                    ThreatType.AIR_ALERT
                } else {
                    parsed.threatType
                }
                if (parsed.mentionedRaionIds.isNotEmpty()) {
                    for (rid in parsed.mentionedRaionIds) {
                        val raion = RaionBoundariesData.findRaionById(rid) ?: continue
                        val key = "raion:$rid"
                        val existing = stateMap[key]
                        if (existing == null || ts >= existing.lastEventMillis) {
                            stateMap[key] = PersistedAlertEntity(
                                key = key,
                                raionId = rid,
                                oblastId = raion.oblastId,
                                regionName = raion.nameUk,
                                threatType = effectiveThreat.name,
                                isActive = true,
                                startedAtMillis = if (existing?.isActive == true) existing.startedAtMillis else ts,
                                lastEventMillis = ts
                            )
                        }
                    }
                } else {
                    for (oid in parsed.mentionedOblastIds) {
                        val oblast = OblastPolygonsData.findOblastById(oid) ?: continue
                        val key = "oblast:$oid"
                        val existing = stateMap[key]
                        if (existing == null || ts >= existing.lastEventMillis) {
                            stateMap[key] = PersistedAlertEntity(
                                key = key,
                                raionId = null,
                                oblastId = oid,
                                regionName = oblast.nameUk,
                                threatType = effectiveThreat.name,
                                isActive = true,
                                startedAtMillis = if (existing?.isActive == true) existing.startedAtMillis else ts,
                                lastEventMillis = ts
                            )
                        }
                    }
                }
            } else if (parsed.threatType == ThreatType.ALL_CLEAR) {
                if (parsed.mentionedRaionIds.isNotEmpty()) {
                    for (rid in parsed.mentionedRaionIds) {
                        val raion = RaionBoundariesData.findRaionById(rid) ?: continue
                        val key = "raion:$rid"
                        val existing = stateMap[key]
                        if (existing == null || ts >= existing.lastEventMillis) {
                            stateMap[key] = PersistedAlertEntity(
                                key = key,
                                raionId = rid,
                                oblastId = raion.oblastId,
                                regionName = raion.nameUk,
                                threatType = ThreatType.AIR_ALERT.name,
                                isActive = false,
                                startedAtMillis = existing?.startedAtMillis ?: ts,
                                lastEventMillis = ts
                            )
                        }
                        // If parent oblast was broadly alerted earlier, split remaining raions before closing oblast row
                        val obKey = "oblast:${raion.oblastId}"
                        val obExisting = stateMap[obKey]
                        if (obExisting != null && obExisting.isActive && obExisting.lastEventMillis < ts) {
                            RaionBoundariesData.raions
                                .filter { it.oblastId == raion.oblastId && it.id != rid }
                                .forEach { sibling ->
                                    val sibKey = "raion:${sibling.id}"
                                    val sibPrev = stateMap[sibKey]
                                    if (sibPrev == null || sibPrev.lastEventMillis < obExisting.startedAtMillis) {
                                        stateMap[sibKey] = PersistedAlertEntity(
                                            key = sibKey,
                                            raionId = sibling.id,
                                            oblastId = sibling.oblastId,
                                            regionName = sibling.nameUk,
                                            threatType = ThreatType.AIR_ALERT.name,
                                            isActive = true,
                                            startedAtMillis = obExisting.startedAtMillis,
                                            lastEventMillis = obExisting.lastEventMillis
                                        )
                                    }
                                }
                            stateMap[obKey] = obExisting.copy(isActive = false, lastEventMillis = ts)
                        }
                    }
                } else {
                    for (oid in parsed.mentionedOblastIds) {
                        val oblast = OblastPolygonsData.findOblastById(oid) ?: continue
                        val obKey = "oblast:$oid"
                        val obExisting = stateMap[obKey]
                        if (obExisting == null || ts >= obExisting.lastEventMillis) {
                            stateMap[obKey] = PersistedAlertEntity(
                                key = obKey,
                                raionId = null,
                                oblastId = oid,
                                regionName = oblast.nameUk,
                                threatType = ThreatType.AIR_ALERT.name,
                                isActive = false,
                                startedAtMillis = obExisting?.startedAtMillis ?: ts,
                                lastEventMillis = ts
                            )
                        }
                        stateMap.entries.toList().forEach { (k, v) ->
                            if (v.oblastId == oid && v.isActive && v.lastEventMillis <= ts) {
                                stateMap[k] = v.copy(isActive = false, lastEventMillis = ts)
                            }
                        }
                    }
                }
            }
        }

        if (stateMap.isNotEmpty()) {
            persistedAlertDao.upsertAll(stateMap.values.toList())
        }
        // Safety bound: only prune events older than 7 days
        persistedAlertDao.pruneOlderThan(nowMillis - 7L * 24 * 60 * 60_000L)
    }

    private fun PersistedAlertEntity.toLiveRegionAlert(): LiveRegionAlert {
        val parsedThreat = runCatching { ThreatType.valueOf(threatType) }.getOrDefault(ThreatType.AIR_ALERT)
        return LiveRegionAlert(
            raionId = raionId,
            oblastId = oblastId,
            regionName = regionName,
            startedAtMillis = startedAtMillis,
            threatType = parsedThreat
        )
    }

    suspend fun addCustomChannel(rawInput: String, customTitle: String? = null): Result<TelegramChannelInfo> {
        val clean = rawInput.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("t.me/s/")
            .removePrefix("t.me/")
            .removePrefix("@")
            .substringBefore("/")
            .substringBefore("?")
            .lowercase()

        if (clean.length < 3 || !clean.matches(Regex("^[a-z0-9_]{3,40}$"))) {
            return Result.failure(IllegalArgumentException("Некоректний формат каналу. Приклад: @zaxidmonitoring або t.me/zaxidmonitoring"))
        }

        val probe = TelegramChannelInfo(
            username = clean,
            title = customTitle?.takeIf { it.isNotBlank() } ?: "@$clean",
            category = ChannelCategory.CUSTOM,
            isBuiltIn = false
        )
        val result = scraper.scrapeSingle(probe)
        val resolvedTitle = result.posts.firstOrNull()?.channelTitle ?: probe.title
        val entity = TelegramChannelEntity(
            username = clean,
            title = resolvedTitle,
            category = ChannelCategory.CUSTOM.name,
            regionHint = null,
            reliabilityWeight = 1.15f,
            isEnabled = true,
            isBuiltIn = false,
            syncStatus = result.status.name,
            lastSyncMillis = System.currentTimeMillis(),
            lastPostMillis = result.posts.maxOfOrNull { it.timestampMillis } ?: 0L,
            parsedMessagesCount = result.posts.size,
            latencyMs = result.latencyMs
        )
        channelDao.upsert(entity)
        if (result.posts.isNotEmpty()) {
            postDao.insertAll(
                result.posts.map { p ->
                    CachedPostEntity(
                        id = p.id,
                        channelUsername = p.channelUsername,
                        channelTitle = p.channelTitle,
                        rawText = p.text,
                        timestampMillis = p.timestampMillis,
                        replyToPostId = p.replyToPostId
                    )
                }
            )
        }
        return Result.success(entity.toDomain())
    }

    suspend fun toggleChannel(username: String, enabled: Boolean) {
        channelDao.setEnabled(username, enabled)
    }

    suspend fun enableAllPopularChannels() {
        ensureInitialized()
        for (username in AutonomousTelegramFilterEngine.popularChannelUsernames) {
            channelDao.setEnabled(username, true)
        }
    }

    suspend fun removeCustomChannel(username: String) {
        channelDao.deleteCustom(username)
    }

    suspend fun toggleWatchlist(kind: String, refId: String, displayName: String, currentlyInList: Boolean) {
        val key = "$kind:$refId"
        if (currentlyInList) {
            watchlistDao.deleteByKey(key)
        } else {
            watchlistDao.insert(
                WatchlistEntity(
                    key = key,
                    kind = kind,
                    refId = refId,
                    displayName = displayName,
                    addedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun exportChannelsJson(): String {
        val all = channelDao.getAllOnce().map {
            ChannelExportDto(
                username = it.username,
                title = it.title,
                category = it.category,
                regionHint = it.regionHint,
                isEnabled = it.isEnabled
            )
        }
        return json.encodeToString(all)
    }

    suspend fun importChannelsJson(rawJson: String): Result<Int> {
        return runCatching {
            val dtos = json.decodeFromString<List<ChannelExportDto>>(rawJson)
            var imported = 0
            for (dto in dtos) {
                val clean = dto.username.lowercase().removePrefix("@").trim()
                if (clean.length >= 3) {
                    channelDao.upsert(
                        TelegramChannelEntity(
                            username = clean,
                            title = dto.title.ifBlank { "@$clean" },
                            category = dto.category,
                            regionHint = dto.regionHint,
                            reliabilityWeight = 1.1f,
                            isEnabled = dto.isEnabled,
                            isBuiltIn = false,
                            syncStatus = ChannelSyncStatus.IDLE.name,
                            lastSyncMillis = 0L,
                            lastPostMillis = 0L,
                            parsedMessagesCount = 0,
                            latencyMs = 0L
                        )
                    )
                    imported++
                }
            }
            imported
        }
    }

    suspend fun saveManualTarget(
        target: RadarTarget,
        notes: String = "",
        isExplosion: Boolean = false,
        isAirDefense: Boolean = false,
        adminName: String = "Адмін"
    ) {
        val now = System.currentTimeMillis()
        val existing = manualTargetDao.getById(target.id)
        val mergedWaypoints = if (existing != null) {
            val prevWps = decodeWaypoints(existing.waypointsEncoded).toMutableList()
            val last = prevWps.lastOrNull()?.first
            if (last == null || com.example.data.geo.GeoMath.distanceKm(last, target.coordinate) >= 0.8) {
                prevWps.add(Triple(target.coordinate, target.locationLabel, now))
            }
            prevWps
        } else if (target.waypoints.isNotEmpty()) {
            target.waypoints.mapIndexed { idx, pt ->
                Triple(
                    pt,
                    target.waypointLabels.getOrNull(idx) ?: target.locationLabel,
                    target.waypointTimestampsMillis.getOrNull(idx) ?: now
                )
            }
        } else {
            listOf(Triple(target.coordinate, target.locationLabel, now))
        }

        val entity = ManualTargetEntity(
            id = target.id,
            threatType = target.threatType.name,
            quantity = target.quantity.coerceIn(1, 50),
            cityId = target.cityId,
            raionId = target.raionId,
            oblastId = target.oblastId,
            locationLabel = target.locationLabel,
            lat = target.coordinate.lat,
            lon = target.coordinate.lon,
            destinationCityId = target.targetCityId,
            destinationLabel = target.destinationLabel,
            headingDegrees = target.headingDegrees,
            altitudeMeters = target.altitudeMeters,
            speedKmh = target.calculatedSpeedKmh,
            notes = notes.ifBlank { target.latestSummary },
            isDowned = target.isDowned,
            isFalling = target.isFalling,
            isExplosion = isExplosion,
            isAirDefense = isAirDefense,
            motionCue = target.motionCue.name,
            waypointsEncoded = encodeWaypoints(mergedWaypoints),
            adminName = adminName,
            createdAtMillis = existing?.createdAtMillis ?: target.firstSeenMillis,
            updatedAtMillis = now,
            isActive = true
        )
        manualTargetDao.upsert(entity)

        // Immediately persist tactical event / track into history too
        val histRows = mutableListOf(
            HistoricalEventEntity(
                id = "adm_trk_${entity.id}_$now",
                trackId = entity.id,
                threatType = entity.threatType,
                eventKind = "TRACK",
                quantity = entity.quantity,
                lat = entity.lat,
                lon = entity.lon,
                headingDegrees = entity.headingDegrees,
                speedKmh = entity.speedKmh,
                altitudeMeters = entity.altitudeMeters ?: target.effectiveAltitudeMeters,
                oblastId = entity.oblastId,
                raionId = entity.raionId,
                cityId = entity.cityId,
                locationLabel = entity.locationLabel,
                destinationLabel = entity.destinationLabel,
                sourceChannel = adminName,
                sourceKind = TargetSourceKind.ADMIN_HUMAN.name,
                summary = entity.notes,
                timestampMillis = now
            )
        )
        val specialKind = when {
            isExplosion -> TacticalEventKind.EXPLOSION_IMPACT
            isAirDefense -> TacticalEventKind.AIR_DEFENSE_WORK
            target.isFalling -> TacticalEventKind.FALLING_IMPACT
            target.isDowned -> TacticalEventKind.DOWNED
            else -> null
        }
        if (specialKind != null) {
            histRows.add(
                HistoricalEventEntity(
                    id = "adm_evt_${specialKind.name}_${entity.id}_$now",
                    trackId = entity.id,
                    threatType = entity.threatType,
                    eventKind = specialKind.name,
                    quantity = entity.quantity,
                    lat = entity.lat,
                    lon = entity.lon,
                    headingDegrees = entity.headingDegrees,
                    speedKmh = entity.speedKmh,
                    altitudeMeters = entity.altitudeMeters ?: target.effectiveAltitudeMeters,
                    oblastId = entity.oblastId,
                    raionId = entity.raionId,
                    cityId = entity.cityId,
                    locationLabel = entity.locationLabel,
                    destinationLabel = entity.destinationLabel,
                    sourceChannel = adminName,
                    sourceKind = TargetSourceKind.ADMIN_HUMAN.name,
                    summary = "${specialKind.labelUk} • ${entity.locationLabel}",
                    timestampMillis = now
                )
            )
        }
        historicalEventDao.insertIgnore(histRows)
    }

    suspend fun deleteManualTarget(id: String) {
        manualTargetDao.deactivate(id, System.currentTimeMillis())
    }

    suspend fun resolveDispute(disputeId: String, status: DisputeResolutionStatus) {
        disputedMessageDao.updateStatus(disputeId, status.name)
    }

    suspend fun appendWaypointToTrack(
        targetTrackId: String,
        cityId: String,
        destinationCityId: String? = null,
        altitudeMeters: Int? = null,
        notes: String = "",
        adminName: String = "Адмін"
    ) {
        val now = System.currentTimeMillis()
        settingsStore.addAdminTrackMutation(
            AdminTrackMutation(
                id = "mut_wp_${targetTrackId}_$now",
                kind = "APPEND_WAYPOINT",
                targetTrackId = targetTrackId,
                cityId = cityId,
                destinationCityId = destinationCityId,
                altitudeMeters = altitudeMeters,
                notes = notes,
                createdAtMillis = now,
                adminName = adminName
            )
        )
    }

    suspend fun mergeTracks(
        primaryTrackId: String,
        secondaryTrackId: String,
        adminName: String = "Адмін"
    ) {
        val now = System.currentTimeMillis()
        settingsStore.addAdminTrackMutation(
            AdminTrackMutation(
                id = "mut_merge_${primaryTrackId}_${secondaryTrackId}_$now",
                kind = "MERGE_TRACKS",
                targetTrackId = primaryTrackId,
                secondaryTrackId = secondaryTrackId,
                createdAtMillis = now,
                adminName = adminName
            )
        )
    }

    suspend fun splitTrack(
        trackId: String,
        splitIndex: Int? = null,
        adminName: String = "Адмін"
    ) {
        val now = System.currentTimeMillis()
        settingsStore.addAdminTrackMutation(
            AdminTrackMutation(
                id = "mut_split_${trackId}_$now",
                kind = "SPLIT_TRACK",
                targetTrackId = trackId,
                splitIndex = splitIndex,
                createdAtMillis = now,
                adminName = adminName
            )
        )
    }

    suspend fun softDeleteTrack(trackId: String) = settingsStore.softDeleteTrackId(trackId)
    suspend fun restoreTrack(trackId: String) = settingsStore.restoreTrackId(trackId)

    suspend fun resolveNeedsReview(
        messageId: String,
        status: ReviewStatus,
        cityId: String? = null,
        attachToTrackId: String? = null,
        threatType: ThreatType? = null
    ) {
        settingsStore.saveReviewDecision(
            ReviewDecisionRecord(
                messageId = messageId,
                status = status.name,
                cityId = cityId,
                attachToTrackId = attachToTrackId,
                threatType = threatType?.name,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun recordFusionHistoryAndDisputes(
        targets: List<RadarTarget>,
        events: List<TacticalEventMarker>,
        disputes: List<DisputedMessageItem>,
        nowMillis: Long
    ) {
        val histRows = mutableListOf<HistoricalEventEntity>()
        targets.filter { !it.isSimulated }.forEach { t ->
            val bucket = t.lastSeenMillis / 60_000L
            histRows.add(
                HistoricalEventEntity(
                    id = "trk_${t.id}_$bucket",
                    trackId = t.id,
                    threatType = t.threatType.name,
                    eventKind = "TRACK",
                    quantity = t.quantity,
                    lat = t.coordinate.lat,
                    lon = t.coordinate.lon,
                    headingDegrees = t.headingDegrees,
                    speedKmh = t.calculatedSpeedKmh,
                    altitudeMeters = t.effectiveAltitudeMeters,
                    oblastId = t.oblastId,
                    raionId = t.raionId,
                    cityId = t.cityId,
                    locationLabel = t.locationLabel,
                    destinationLabel = t.destinationLabel,
                    sourceChannel = t.corroboratingChannels.firstOrNull() ?: "abk_monitor",
                    sourceKind = t.sourceKind.name,
                    summary = t.latestSummary,
                    timestampMillis = t.lastSeenMillis
                )
            )
        }
        events.forEach { ev ->
            histRows.add(
                HistoricalEventEntity(
                    id = ev.id,
                    trackId = ev.id,
                    threatType = ThreatType.UAV.name,
                    eventKind = ev.kind.name,
                    quantity = 1,
                    lat = ev.coordinate.lat,
                    lon = ev.coordinate.lon,
                    headingDegrees = null,
                    speedKmh = 0,
                    altitudeMeters = 0,
                    oblastId = ev.oblastId,
                    raionId = ev.raionId,
                    cityId = null,
                    locationLabel = ev.locationLabel,
                    destinationLabel = null,
                    sourceChannel = ev.sourceChannel,
                    sourceKind = ev.sourceKind.name,
                    summary = ev.summary,
                    timestampMillis = ev.timestampMillis
                )
            )
        }
        if (histRows.isNotEmpty()) {
            historicalEventDao.insertIgnore(histRows)
        }
        if (disputes.isNotEmpty()) {
            disputedMessageDao.insertIgnore(
                disputes.map { d ->
                    DisputedMessageEntity(
                        id = d.id,
                        primaryMessageId = d.primaryMessageId,
                        conflictingMessageId = d.conflictingMessageId,
                        channelA = d.channelA,
                        channelB = d.channelB,
                        threatTypeA = d.threatTypeA.name,
                        threatTypeB = d.threatTypeB.name,
                        cityNameA = d.cityNameA,
                        cityNameB = d.cityNameB,
                        summaryA = d.summaryA,
                        summaryB = d.summaryB,
                        oblastId = d.oblastId,
                        raionId = d.raionId,
                        lat = d.coordinate?.lat,
                        lon = d.coordinate?.lon,
                        timestampMillis = d.timestampMillis,
                        status = d.status.name
                    )
                }
            )
        }
        val sevenDaysAgo = nowMillis - 7L * 24 * 60 * 60_000L
        historicalEventDao.pruneOlderThan(sevenDaysAgo)
        disputedMessageDao.pruneOlderThan(nowMillis - 24L * 60 * 60_000L)
        manualTargetDao.pruneInactiveOlderThan(nowMillis - 48L * 60 * 60_000L)
    }

    private fun encodeWaypoints(list: List<Triple<LatLon, String, Long>>): String {
        return list.joinToString("|") { (pt, lbl, ts) ->
            "${pt.lat},${pt.lon},${lbl.replace("|", " ").replace(",", " ")},$ts"
        }
    }

    private fun decodeWaypoints(encoded: String): List<Triple<LatLon, String, Long>> {
        if (encoded.isBlank()) return emptyList()
        return encoded.split('|').mapNotNull { seg ->
            val p = seg.split(',')
            if (p.size < 4) return@mapNotNull null
            val lat = p[0].toDoubleOrNull() ?: return@mapNotNull null
            val lon = p[1].toDoubleOrNull() ?: return@mapNotNull null
            val lbl = p[2]
            val ts = p[3].toLongOrNull() ?: 0L
            Triple(LatLon(lat, lon), lbl, ts)
        }
    }

    private fun ManualTargetEntity.toRadarTarget(): RadarTarget {
        val threat = runCatching { ThreatType.valueOf(threatType) }.getOrDefault(ThreatType.UAV)
        val cue = runCatching { MotionCue.valueOf(motionCue) }.getOrDefault(
            if (isFalling) MotionCue.FALLING else MotionCue.STATIC
        )
        val wps = decodeWaypoints(waypointsEncoded)
        return RadarTarget(
            id = id,
            threatType = threat,
            quantity = quantity,
            coordinate = LatLon(lat, lon),
            oblastId = oblastId,
            raionId = raionId,
            cityId = cityId,
            targetCityId = destinationCityId,
            locationLabel = locationLabel,
            destinationLabel = destinationLabel,
            headingDegrees = headingDegrees,
            headingLabel = destinationLabel?.let { "→ $it" },
            waypoints = wps.map { it.first }.ifEmpty { listOf(LatLon(lat, lon)) },
            waypointLabels = wps.map { it.second }.filter { it.isNotBlank() }.distinct(),
            waypointTimestampsMillis = wps.map { it.third },
            firstSeenMillis = createdAtMillis,
            lastSeenMillis = updatedAtMillis,
            confidence = 0.99f,
            corroboratingChannels = listOf(adminName),
            latestSummary = notes.ifBlank { "Внесено адміном ($locationLabel)" },
            isDowned = isDowned,
            downedAtMillis = if (isDowned) updatedAtMillis else null,
            calculatedSpeedKmh = speedKmh,
            sourceKind = TargetSourceKind.ADMIN_HUMAN,
            altitudeMeters = altitudeMeters,
            isFalling = isFalling,
            fallingAtMillis = if (isFalling) updatedAtMillis else null,
            motionCue = cue,
            editedByAdminAtMillis = updatedAtMillis,
            editedByAdminName = adminName
        )
    }

    private fun DisputedMessageEntity.toDomain(): DisputedMessageItem {
        return DisputedMessageItem(
            id = id,
            primaryMessageId = primaryMessageId,
            conflictingMessageId = conflictingMessageId,
            channelA = channelA,
            channelB = channelB,
            threatTypeA = runCatching { ThreatType.valueOf(threatTypeA) }.getOrDefault(ThreatType.UAV),
            threatTypeB = runCatching { ThreatType.valueOf(threatTypeB) }.getOrDefault(ThreatType.UAV),
            cityNameA = cityNameA,
            cityNameB = cityNameB,
            summaryA = summaryA,
            summaryB = summaryB,
            oblastId = oblastId,
            raionId = raionId,
            coordinate = if (lat != null && lon != null) LatLon(lat, lon) else null,
            timestampMillis = timestampMillis,
            status = runCatching { DisputeResolutionStatus.valueOf(status) }.getOrDefault(DisputeResolutionStatus.PENDING)
        )
    }

    suspend fun updateTitle(title: String) = settingsStore.updateTitle(title)
    suspend fun updateChatNickname(nickname: String) = settingsStore.updateChatNickname(nickname)
    suspend fun updateRefreshInterval(sec: Int) = settingsStore.updateRefreshInterval(sec)
    suspend fun updateRetentionMinutes(min: Int) = settingsStore.updateRetentionMinutes(min)
    suspend fun updateVibrateWatchlist(enabled: Boolean) = settingsStore.updateVibrateWatchlist(enabled)
    suspend fun updateHudCollapsed(collapsed: Boolean) = settingsStore.updateHudCollapsed(collapsed)
    suspend fun updateTargetScale(scale: Float) = settingsStore.updateTargetScale(scale)
    suspend fun updateAnimateTargetMotion(enabled: Boolean) = settingsStore.updateAnimateTargetMotion(enabled)
    suspend fun updateCustomAlertRadiusKm(radiusKm: Int) = settingsStore.updateCustomAlertRadiusKm(radiusKm)
    suspend fun addOrUpdateSavedPlace(place: SavedPlace) = settingsStore.addOrUpdateSavedPlace(place)
    suspend fun removeSavedPlace(placeId: String) = settingsStore.removeSavedPlace(placeId)
    suspend fun updateMapThemeMode(mode: MapThemeMode) = settingsStore.updateMapThemeMode(mode)
    suspend fun updateAppLanguage(language: AppLanguage) = settingsStore.updateAppLanguage(language)
    suspend fun updateEconomyMode(enabled: Boolean) = settingsStore.updateEconomyMode(enabled)
    suspend fun recordSafeCheckIn(ts: Long = System.currentTimeMillis()) = settingsStore.recordSafeCheckIn(ts)
    suspend fun markChangelogSeen(version: Int) = settingsStore.markChangelogSeen(version)
    suspend fun updateLightAppTheme(isLight: Boolean) = settingsStore.updateLightAppTheme(isLight)
    suspend fun updateColorblindMode(enabled: Boolean) = settingsStore.updateColorblindMode(enabled)
    suspend fun markOnboardingCompleted() = settingsStore.markOnboardingCompleted()
    suspend fun updateMapTilerApiKey(apiKey: String) = settingsStore.updateMapTilerApiKey(apiKey)
    suspend fun updateAnimationQuality(quality: com.example.data.model.AnimationQuality) =
        settingsStore.updateAnimationQuality(quality)
    suspend fun updateIconSetVariant(variant: com.example.data.model.IconSetVariant) =
        settingsStore.updateIconSetVariant(variant)
    suspend fun updateReactiveTriggerWords(words: List<String>) =
        settingsStore.updateReactiveTriggerWords(words)
    suspend fun updateTargetSpeedsByType(speeds: Map<String, Int>) =
        settingsStore.updateTargetSpeedsByType(speeds)
    val adminConfigHistoryFlow: Flow<List<com.example.data.model.AdminConfigHistoryEntry>> =
        settingsStore.adminConfigHistoryFlow
    val unrecognizedWordsFlow: Flow<List<com.example.data.model.UnrecognizedWordItem>> =
        settingsStore.unrecognizedWordsFlow
    suspend fun saveAdminTargetConfig(
        config: com.example.data.model.AdminTargetConfig,
        historyEntry: com.example.data.model.AdminConfigHistoryEntry? = null
    ) = settingsStore.saveAdminTargetConfig(config, historyEntry)
    suspend fun setUnrecognizedWords(items: List<com.example.data.model.UnrecognizedWordItem>) =
        settingsStore.setUnrecognizedWords(items)
    suspend fun setOnlyMyRegionsFilter(enabled: Boolean) =
        settingsStore.setOnlyMyRegionsFilter(enabled)
    suspend fun updateHomeLocation(home: com.example.data.model.HomeLocation, autoScope: Boolean = true) =
        settingsStore.updateHomeLocation(home, autoScope)
    suspend fun updateLayers(transform: (MapLayersConfig) -> MapLayersConfig) = settingsStore.updateLayers(transform)
    suspend fun updateShowWeeklyHeatmap(enabled: Boolean) =
        settingsStore.updateLayers { it.copy(showWeeklyHeatmap = enabled) }
    suspend fun updateAlertSettings(transform: (com.example.data.model.AlertSettings) -> com.example.data.model.AlertSettings) =
        settingsStore.updateAlertSettings(transform)

    fun filterCachedPosts(
        posts: List<CachedPostEntity>,
        channels: List<TelegramChannelInfo>
    ): AutonomousFilterBatchResult {
        val soleSourcePosts = posts.filter { it.channelUsername.equals("zaxidmonitoring", ignoreCase = true) }
        return AutonomousTelegramFilterEngine.processBatch(
            posts = soleSourcePosts,
            channels = channels,
            referenceNowMillis = System.currentTimeMillis()
        )
    }

    fun parseCachedPosts(
        posts: List<CachedPostEntity>,
        channels: List<TelegramChannelInfo>
    ): List<ParsedTelegramMessage> {
        return filterCachedPosts(posts, channels).parsedMessages
    }
}

data class SyncSummary(
    val totalChannels: Int,
    val onlineChannels: Int,
    val fetchedPosts: Int,
    val liveAlertsCount: Int = 0
)
