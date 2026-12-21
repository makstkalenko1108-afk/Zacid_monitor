package com.example.data.repository

import com.example.data.geo.CityGazetteerData
import com.example.data.geo.GeoMath
import com.example.data.geo.LatLon
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.local.HistoricalEventEntity
import com.example.data.model.AnalyticsSnapshot
import com.example.data.model.CorridorStat
import com.example.data.model.EndOfDaySummary
import com.example.data.model.HeatmapPoint
import com.example.data.model.MotionCue
import com.example.data.model.RadarTarget
import com.example.data.model.RaionHitStat
import com.example.data.model.TacticalEventKind
import com.example.data.model.TacticalEventMarker
import com.example.data.model.TargetSourceKind
import com.example.data.model.TelegramChannelInfo
import com.example.data.model.ThreatType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object AnalyticsEngine {

    private val kyivCenter = LatLon(50.4501, 30.5234)

    private val sectorNames = listOf(
        "Північ (0°)" to 0f,
        "Пн-Сх (45°)" to 45f,
        "Схід (90°)" to 90f,
        "Пд-Сх (135°)" to 135f,
        "Південь (180°)" to 180f,
        "Пд-Зх (225°)" to 225f,
        "Захід (270°)" to 270f,
        "Пн-Зх (315°)" to 315f
    )

    fun computeAnalyticsSnapshot(
        rawEvents: List<HistoricalEventEntity>,
        nowMillis: Long,
        channels: List<TelegramChannelInfo> = emptyList()
    ): AnalyticsSnapshot {
        val sevenDaysAgo = nowMillis - 7L * 24 * 60 * 60_000L
        val oneDayAgo = nowMillis - 24L * 60 * 60_000L

        val events7d = rawEvents.filter { it.timestampMillis >= sevenDaysAgo }
        val events24h = events7d.filter { it.timestampMillis >= oneDayAgo }

        // 1. 7-day thermal heatmap points (~24 km grid cells)
        data class HeatBucket(
            var weightedLatSum: Double = 0.0,
            var weightedLonSum: Double = 0.0,
            var count: Int = 0,
            var label: String = ""
        )

        val buckets = HashMap<Pair<Int, Int>, HeatBucket>()
        for (ev in events7d) {
            val weight = when (ev.eventKind) {
                TacticalEventKind.EXPLOSION_IMPACT.name -> 3
                TacticalEventKind.FALLING_IMPACT.name -> 2
                else -> ev.quantity.coerceIn(1, 5)
            }
            val latKey = (ev.lat * 4.2).roundToInt()
            val lonKey = (ev.lon * 3.0).roundToInt()
            val bucket = buckets.getOrPut(latKey to lonKey) {
                HeatBucket(label = ev.locationLabel)
            }
            bucket.weightedLatSum += ev.lat * weight
            bucket.weightedLonSum += ev.lon * weight
            bucket.count += weight
            if (bucket.label.isBlank() && ev.locationLabel.isNotBlank()) {
                bucket.label = ev.locationLabel
            }
        }
        val maxHeat = buckets.values.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
        val heatmapPoints = buckets.values
            .sortedByDescending { it.count }
            .take(80)
            .map { b ->
                HeatmapPoint(
                    coordinate = LatLon(b.weightedLatSum / b.count, b.weightedLonSum / b.count),
                    intensity = (b.count.toFloat() / maxHeat.toFloat()).coerceIn(0.18f, 1.0f),
                    count = b.count,
                    label = b.label
                )
            }

        // 2. Most frequently targeted raions over 7 days
        val raionGroups = events7d
            .filter { !it.raionId.isNullOrBlank() }
            .groupBy { it.raionId!! }

        val topRaions = raionGroups.entries
            .mapNotNull { (rid, list) ->
                val raion = RaionBoundariesData.findRaionById(rid) ?: return@mapNotNull null
                val oblast = OblastPolygonsData.findOblastById(raion.oblastId)
                val distinctTracks = list.distinctBy { "${it.trackId}_${it.eventKind}_${it.timestampMillis / 600_000L}" }
                val totalHits = distinctTracks.size.coerceAtLeast(1)
                val explosionCount = list.count {
                    it.eventKind == TacticalEventKind.EXPLOSION_IMPACT.name ||
                        it.eventKind == TacticalEventKind.FALLING_IMPACT.name
                }
                val ballisticCount = list.count { it.threatType == ThreatType.BALLISTIC.name }
                val uavCount = list.count { it.threatType == ThreatType.UAV.name || it.threatType == ThreatType.RECON_DRONE.name }
                RaionHitStat(
                    raionId = rid,
                    raionName = raion.nameUk,
                    oblastName = oblast?.nameUk ?: "",
                    totalHits = totalHits,
                    explosionCount = explosionCount,
                    ballisticCount = ballisticCount,
                    uavCount = uavCount,
                    center = raion.center
                )
            }
            .sortedWith(compareByDescending<RaionHitStat> { it.totalHits }.thenByDescending { it.explosionCount })
            .take(12)

        // 3. Frequent approach corridors toward Kyiv
        val kyivApproaches = events7d.filter { ev ->
            val pt = LatLon(ev.lat, ev.lon)
            val distKm = GeoMath.distanceKm(pt, kyivCenter)
            distKm in 6.0..145.0 && (
                ev.oblastId == "kyiv_oblast" ||
                    ev.oblastId == "kyiv_city" ||
                    ev.destinationLabel?.contains("Київ", ignoreCase = true) == true ||
                    distKm <= 85.0
                )
        }
        val sectorCounts = IntArray(8)
        for (ev in kyivApproaches) {
            val brng = GeoMath.bearingDegrees(kyivCenter, LatLon(ev.lat, ev.lon))
            val sectorIdx = (((brng + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)
            sectorCounts[sectorIdx] += 1
        }
        val totalKyivApproach = sectorCounts.sum().coerceAtLeast(1)
        val kyivCorridors = sectorNames.mapIndexed { idx, (label, az) ->
            val cnt = sectorCounts[idx]
            val pct = if (sectorCounts.sum() == 0) 0 else ((cnt * 100f) / totalKyivApproach).roundToInt()
            CorridorStat(
                sectorLabel = label,
                azimuthDegrees = az,
                count = cnt,
                sharePercent = pct
            )
        }.sortedByDescending { it.count }

        // 4. End-of-day (24h) summary by threat type & oblast
        val tracks24h = events24h.filter { it.eventKind == "TRACK" }
        val uniqueTracks24h = tracks24h.distinctBy { it.trackId }

        val countsByType = uniqueTracks24h
            .mapNotNull { runCatching { ThreatType.valueOf(it.threatType) }.getOrNull() }
            .groupingBy { it }
            .eachCount()

        val avgSpeedByType = tracks24h
            .filter { it.speedKmh > 0 }
            .mapNotNull { row ->
                runCatching { ThreatType.valueOf(row.threatType) }.getOrNull()?.let { it to row.speedKmh }
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, list) -> list.average().roundToInt() }

        val avgAltitudeByType = tracks24h
            .filter { it.altitudeMeters > 0 }
            .mapNotNull { row ->
                runCatching { ThreatType.valueOf(row.threatType) }.getOrNull()?.let { it to row.altitudeMeters }
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, list) -> list.average().roundToInt() }

        val topOblasts = events24h
            .filter { !it.oblastId.isNullOrBlank() }
            .groupBy { it.oblastId!! }
            .mapNotNull { (oid, rows) ->
                val name = OblastPolygonsData.findOblastById(oid)?.nameUk ?: return@mapNotNull null
                val cnt = rows.distinctBy { it.trackId }.size
                name to cnt
            }
            .sortedByDescending { it.second }
            .take(6)

        val cal = Calendar.getInstance()
        val hourCounts24h = HashMap<Int, Int>()
        for (ev in events24h) {
            cal.timeInMillis = ev.timestampMillis
            val hr = cal.get(Calendar.HOUR_OF_DAY)
            hourCounts24h[hr] = (hourCounts24h[hr] ?: 0) + 1
        }
        val peakHour = hourCounts24h.maxByOrNull { it.value }?.key

        // 7-day time-of-day heatmap (0..23h)
        val hourBins7d = IntArray(24)
        for (ev in events7d) {
            cal.timeInMillis = ev.timestampMillis
            val hr = cal.get(Calendar.HOUR_OF_DAY)
            if (hr in 0..23) hourBins7d[hr]++
        }
        val hourlyHeatmap = (0..23).map { hr -> hr to hourBins7d[hr] }

        // Night-over-night (00:00..06:00 today vs 00:00..06:00 yesterday)
        val todayStart = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val todaySix = todayStart + 6L * 3_600_000L
        val prevStart = todayStart - 24L * 3_600_000L
        val prevSix = prevStart + 6L * 3_600_000L

        val nightTodayTracks = events7d
            .filter { it.eventKind == "TRACK" && it.timestampMillis in todayStart..todaySix }
            .distinctBy { it.trackId }
            .size
        val nightPrevTracks = events7d
            .filter { it.eventKind == "TRACK" && it.timestampMillis in prevStart..prevSix }
            .distinctBy { it.trackId }
            .size
        val nightDeltaPct = if (nightPrevTracks > 0) {
            (((nightTodayTracks - nightPrevTracks) * 100f) / nightPrevTracks).roundToInt()
        } else null

        // Forecast accuracy %: tracks with >=2 fixes where heading aligned with subsequent movement (<38 deg)
        val multiPointTracks = tracks24h.groupBy { it.trackId }.values.filter { it.size >= 2 }
        var evalCount = 0
        var accurateCount = 0
        for (pts in multiPointTracks) {
            val sorted = pts.sortedBy { it.timestampMillis }
            for (i in 0 until sorted.lastIndex) {
                val a = sorted[i]
                val b = sorted[i + 1]
                val predHeading = a.headingDegrees ?: continue
                val pA = LatLon(a.lat, a.lon)
                val pB = LatLon(b.lat, b.lon)
                if (GeoMath.distanceKm(pA, pB) < 2.0) continue
                val actualHeading = GeoMath.bearingDegrees(pA, pB)
                evalCount++
                if (GeoMath.angularDifferenceDegrees(predHeading, actualHeading) <= 38f) {
                    accurateCount++
                }
            }
        }
        val forecastAccuracyPct = if (evalCount > 0) {
            ((accurateCount * 100f) / evalCount).roundToInt().coerceIn(0, 100)
        } else null

        val channelLatencies = channels
            .filter { it.latencyMs > 0L }
            .sortedBy { it.latencyMs }
            .take(10)
            .associate { it.username to it.latencyMs }

        val downedCount = events24h.count { it.eventKind == TacticalEventKind.DOWNED.name }
        val pvoCount = events24h.count { it.eventKind == TacticalEventKind.AIR_DEFENSE_WORK.name }
        val explosionCount = events24h.count {
            it.eventKind == TacticalEventKind.EXPLOSION_IMPACT.name ||
                it.eventKind == TacticalEventKind.FALLING_IMPACT.name
        }
        val exitedCount = (uniqueTracks24h.size - downedCount - explosionCount).coerceAtLeast(0)

        val summary = EndOfDaySummary(
            totalDetections = uniqueTracks24h.size,
            countsByType = countsByType,
            topOblasts = topOblasts,
            downedCount = downedCount,
            pvoWorkCount = pvoCount,
            explosionCount = explosionCount,
            exitedCount = exitedCount,
            peakHour = peakHour,
            avgSpeedByType = avgSpeedByType,
            avgAltitudeByType = avgAltitudeByType,
            nightTodayCount = nightTodayTracks,
            nightPrevCount = nightPrevTracks,
            nightOverNightDeltaPct = nightDeltaPct
        )

        return AnalyticsSnapshot(
            heatmapPoints = heatmapPoints,
            topRaions = topRaions,
            kyivApproachCorridors = kyivCorridors,
            dailySummary = summary,
            timelineEventsCount24h = events24h.size,
            hourlyHeatmap24h = hourlyHeatmap,
            forecastAccuracyPct = forecastAccuracyPct,
            channelAvgLatencyMs = channelLatencies
        )
    }

    fun exportAnalyticsCsv(
        snapshot: AnalyticsSnapshot,
        rawEvents24h: List<HistoricalEventEntity>,
        channels: List<TelegramChannelInfo>
    ): String {
        val sb = StringBuilder()
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        sb.appendLine("# ABK_MONITOR Analytics Export (${fmt.format(Date())})")
        sb.appendLine("section,metric,value")
        sb.appendLine("summary,total_detections_24h,${snapshot.dailySummary.totalDetections}")
        sb.appendLine("summary,downed_24h,${snapshot.dailySummary.downedCount}")
        sb.appendLine("summary,pvo_work_24h,${snapshot.dailySummary.pvoWorkCount}")
        sb.appendLine("summary,explosions_24h,${snapshot.dailySummary.explosionCount}")
        sb.appendLine("summary,exited_24h,${snapshot.dailySummary.exitedCount}")
        sb.appendLine("summary,night_today,${snapshot.dailySummary.nightTodayCount}")
        sb.appendLine("summary,night_prev,${snapshot.dailySummary.nightPrevCount}")
        sb.appendLine("summary,forecast_accuracy_pct,${snapshot.forecastAccuracyPct ?: -1}")
        snapshot.dailySummary.avgSpeedByType.forEach { (type, spd) ->
            sb.appendLine("avg_speed,${type.name},$spd")
        }
        snapshot.dailySummary.avgAltitudeByType.forEach { (type, alt) ->
            sb.appendLine("avg_altitude,${type.name},$alt")
        }
        snapshot.topRaions.forEach { r ->
            sb.appendLine("top_raion,\"${r.raionName.replace("\"", "'")}\",${r.totalHits}")
        }
        channels.filter { it.latencyMs > 0L }.forEach { ch ->
            sb.appendLine("channel_latency,@${ch.username},${ch.latencyMs}")
        }
        sb.appendLine()
        sb.appendLine("timestamp,track_id,event_kind,threat_type,quantity,location,destination,speed_kmh,altitude_m,channel")
        rawEvents24h.sortedByDescending { it.timestampMillis }.take(300).forEach { ev ->
            val loc = ev.locationLabel.replace("\"", "'")
            val dest = (ev.destinationLabel ?: "").replace("\"", "'")
            val ch = ev.sourceChannel.replace("\"", "'")
            sb.appendLine(
                "${fmt.format(Date(ev.timestampMillis))},${ev.trackId},${ev.eventKind},${ev.threatType},${ev.quantity},\"$loc\",\"$dest\",${ev.speedKmh},${ev.altitudeMeters},\"$ch\""
            )
        }
        return sb.toString()
    }

    fun reconstructTimelineAt(
        events24h: List<HistoricalEventEntity>,
        atMillis: Long
    ): Pair<List<RadarTarget>, List<TacticalEventMarker>> {
        val windowStart = atMillis - 20 * 60_000L
        val activeWindow = events24h
            .filter { it.timestampMillis in windowStart..atMillis }
            .sortedBy { it.timestampMillis }

        val groupedTracks = activeWindow
            .filter { it.eventKind == "TRACK" }
            .groupBy { it.trackId }

        val targets = groupedTracks.mapNotNull { (trackId, obs) ->
            if (obs.isEmpty()) return@mapNotNull null
            val sorted = obs.sortedBy { it.timestampMillis }
            val first = sorted.first()
            val last = sorted.last()
            val threat = runCatching { ThreatType.valueOf(last.threatType) }.getOrDefault(ThreatType.UAV)
            val source = runCatching { TargetSourceKind.valueOf(last.sourceKind) }.getOrDefault(TargetSourceKind.AUTO_ROBOT)
            val waypoints = sorted.map { LatLon(it.lat, it.lon) }
            val labels = sorted.map { it.locationLabel }.distinct()
            val timestamps = sorted.map { it.timestampMillis }

            RadarTarget(
                id = "hist_$trackId",
                threatType = threat,
                quantity = sorted.maxOf { it.quantity },
                coordinate = LatLon(last.lat, last.lon),
                oblastId = last.oblastId,
                raionId = last.raionId,
                cityId = last.cityId,
                locationLabel = last.locationLabel,
                destinationLabel = last.destinationLabel,
                headingDegrees = last.headingDegrees,
                headingLabel = last.destinationLabel?.let { "→ $it" },
                waypoints = waypoints,
                waypointLabels = labels,
                waypointTimestampsMillis = timestamps,
                firstSeenMillis = first.timestampMillis,
                lastSeenMillis = last.timestampMillis,
                confidence = 0.9f,
                corroboratingChannels = sorted.map { it.sourceChannel }.distinct(),
                latestSummary = last.summary,
                calculatedSpeedKmh = last.speedKmh,
                sourceKind = source,
                altitudeMeters = last.altitudeMeters,
                motionCue = if (waypoints.size >= 2) MotionCue.NEXT_CITY_FLY_FIRST else MotionCue.STATIC,
                passedLocationLabels = labels
            )
        }

        val markers = activeWindow
            .filter { it.eventKind != "TRACK" }
            .mapNotNull { ev ->
                val kind = runCatching { TacticalEventKind.valueOf(ev.eventKind) }.getOrNull() ?: return@mapNotNull null
                val ttl = if (kind == TacticalEventKind.EXPLOSION_IMPACT || kind == TacticalEventKind.FALLING_IMPACT) {
                    6 * 60_000L
                } else {
                    4 * 60_000L
                }
                val expiresAt = ev.timestampMillis + ttl
                if (atMillis > expiresAt) return@mapNotNull null
                val source = runCatching { TargetSourceKind.valueOf(ev.sourceKind) }.getOrDefault(TargetSourceKind.AUTO_ROBOT)
                TacticalEventMarker(
                    id = ev.id,
                    kind = kind,
                    coordinate = LatLon(ev.lat, ev.lon),
                    locationLabel = ev.locationLabel,
                    raionId = ev.raionId,
                    oblastId = ev.oblastId,
                    timestampMillis = ev.timestampMillis,
                    expiresAtMillis = expiresAt,
                    summary = ev.summary,
                    sourceChannel = ev.sourceChannel,
                    sourceKind = source
                )
            }

        return targets to markers
    }
}
