package com.example.data.geo

import com.example.data.model.LocationPrecisionLevel
import com.example.data.model.RadarTarget
import com.example.data.model.ThreatType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Unified accuracy, filtering, and tactical tracking engine:
 *  - #1 α-β (Kalman-style) smoothing over multi-message tracks
 *  - #2 Per-channel publication latency compensation
 *  - #3 Wording-based location precision levels & uncertainty radii
 *  - #4 Relative spatial offset ("північніше Борисполя", "на заході області")
 *  - #5 Retrospective trail refinement on higher-precision confirmation
 *  - #6 Outlier quarantine requiring corroborating confirmation
 *  - #7 Weekly speed auto-calibration by type & time-of-day
 *  - #8 Discrepancy error log (predicted vs confirmed km)
 *  - #9 Weighted channel conflict resolution with tie escalation to admin
 *  - #10 Unified UTC storage & Europe/Kyiv DST-aware formatting
 *  - #11 Orbit/circling detection & smooth orbital kinematics
 *  - #12 Group split/merge phrase detection
 *  - #13 "та сама ціль" / continuation phrase linking
 *  - #15 Launch / carrier takeoff event detection
 *  - #16 Anti-overlap icon de-confliction keeping real coordinate anchor
 *  - #17 Layer priority sorting (closest & highest danger drawn on top)
 *  - #19 Merge candidate detection for admin
 */
object TargetAccuracyEngine {

    private val kyivZone: ZoneId = ZoneId.of("Europe/Kyiv")
    private val kyivHmsFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.UK)
    private val kyivHmFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)
    private val kyivDateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM HH:mm:ss z", Locale.UK)

    // --- #10 Unified UTC -> Europe/Kyiv (DST-aware) formatting ---
    fun formatKyivHms(utcMillis: Long): String =
        Instant.ofEpochMilli(utcMillis).atZone(kyivZone).format(kyivHmsFormatter)

    fun formatKyivHm(utcMillis: Long): String =
        Instant.ofEpochMilli(utcMillis).atZone(kyivZone).format(kyivHmFormatter)

    fun formatKyivWithZone(utcMillis: Long): String =
        Instant.ofEpochMilli(utcMillis).atZone(kyivZone).format(kyivDateTimeFormatter)

    // --- #1 α-β (Kalman-style) smoothing ---
    data class SmoothedPoint(
        val coord: LatLon,
        val timestampMillis: Long,
        val speedKmh: Double,
        val headingDeg: Float?
    )

    fun smoothTrackPoints(
        rawPoints: List<LatLon>,
        timestampsMillis: List<Long>,
        alpha: Double = 0.62,
        beta: Double = 0.28
    ): List<SmoothedPoint> {
        if (rawPoints.isEmpty()) return emptyList()
        if (rawPoints.size == 1) {
            return listOf(SmoothedPoint(rawPoints[0], timestampsMillis.getOrElse(0) { 0L }, 0.0, null))
        }
        var estLat = rawPoints[0].lat
        var estLon = rawPoints[0].lon
        var velLatPerSec = 0.0
        var velLonPerSec = 0.0
        val out = ArrayList<SmoothedPoint>(rawPoints.size)
        out.add(SmoothedPoint(rawPoints[0], timestampsMillis.getOrElse(0) { 0L }, 0.0, null))

        for (i in 1 until rawPoints.size) {
            val prevT = timestampsMillis.getOrElse(i - 1) { (i - 1) * 60_000L }
            val currT = timestampsMillis.getOrElse(i) { prevT + 60_000L }
            val dtSec = ((currT - prevT).coerceAtLeast(1_000L)) / 1000.0
            val predLat = estLat + velLatPerSec * dtSec
            val predLon = estLon + velLonPerSec * dtSec
            val resLat = rawPoints[i].lat - predLat
            val resLon = rawPoints[i].lon - predLon
            estLat = predLat + alpha * resLat
            estLon = predLon + alpha * resLon
            velLatPerSec += (beta / dtSec) * resLat
            velLonPerSec += (beta / dtSec) * resLon

            val prevCoord = out.last().coord
            val currCoord = LatLon(estLat, estLon)
            val distKm = TargetFlightPhysics.greatCircleDistanceKm(prevCoord, currCoord)
            val speedKmh = (distKm / (dtSec / 3600.0)).coerceIn(0.0, 5600.0)
            val hdg = if (distKm > 0.05) TargetFlightPhysics.initialBearingDegrees(prevCoord, currCoord) else out.last().headingDeg
            out.add(SmoothedPoint(currCoord, currT, speedKmh, hdg))
        }
        return out
    }

    // --- #2 Per-channel publication latency tracker ---
    class ChannelLatencyTracker(private val maxSamplesPerChannel: Int = 25) {
        private val samplesByChannel = HashMap<String, ArrayDeque<Long>>()

        fun recordSample(channel: String, eventTimeMillis: Long, receivedTimeMillis: Long) {
            val lag = (receivedTimeMillis - eventTimeMillis).coerceIn(0L, 15 * 60_000L)
            val key = channel.lowercase(Locale.ROOT).trim()
            val q = samplesByChannel.getOrPut(key) { ArrayDeque() }
            if (q.size >= maxSamplesPerChannel) q.removeFirst()
            q.addLast(lag)
        }

        fun typicalDelayMs(channel: String): Long {
            val q = samplesByChannel[channel.lowercase(Locale.ROOT).trim()] ?: return 0L
            if (q.isEmpty()) return 0L
            val sorted = q.sorted()
            return sorted[sorted.size / 2]
        }

        fun compensateCoordinate(
            coord: LatLon,
            headingDeg: Float?,
            speedKmh: Int,
            channel: String
        ): LatLon {
            val delayMs = typicalDelayMs(channel)
            if (delayMs <= 5_000L || headingDeg == null || speedKmh <= 0) return coord
            val hours = delayMs / 3_600_000.0
            val distKm = (speedKmh * hours).coerceAtMost(28.0)
            return TargetFlightPhysics.destinationPoint(coord, headingDeg, distKm)
        }
    }

    // --- #3 Location precision level from wording ---
    fun parseLocationPrecision(lowerText: String, hasCityMatch: Boolean, hasOblastOnly: Boolean): LocationPrecisionLevel {
        val t = " $lowerText "
        return when {
            Regex("""[\s,.;:()\-](над|прямо\s+над|в\s+центрі|центр)\s+[а-яіїєґ]""").containsMatchIn(t) ->
                LocationPrecisionLevel.DIRECT_OVER
            Regex("""[\s,.;:()\-](біля|поблизу|возле|около|рядом\s+с|неподалік|під)\s+[а-яіїєґ]""").containsMatchIn(t) ->
                LocationPrecisionLevel.NEARBY
            Regex("""[\s,.;:()\-](в\s+районі|в\s+районе|р-н|району|районі)[\s,.;:()\-]""").containsMatchIn(t) ->
                LocationPrecisionLevel.IN_RAION
            hasOblastOnly || Regex("""[\s,.;:()\-](на\s+[а-яіїєґ]+щин[іие]|в\s+[а-яіїєґ]+ській\s+області|[а-яіїєґ]+ська\s+обл)""").containsMatchIn(t) ->
                LocationPrecisionLevel.IN_OBLAST
            hasCityMatch -> LocationPrecisionLevel.DIRECT_OVER
            else -> LocationPrecisionLevel.IN_RAION
        }
    }

    // --- #4 Relative spatial offset from cardinal/intercardinal modifiers ---
    data class RelativeOffset(val bearingDeg: Float, val distanceKm: Double)

    fun parseRelativeOffset(lowerText: String, isOblastLevel: Boolean = false): RelativeOffset? {
        val baseKm = if (isOblastLevel) 42.0 else 12.0
        return when {
            lowerText.contains("північно-схід") || lowerText.contains("северо-восток") || lowerText.contains("на північному сході") ->
                RelativeOffset(45f, baseKm)
            lowerText.contains("південно-схід") || lowerText.contains("юго-восток") || lowerText.contains("на південному сході") ->
                RelativeOffset(135f, baseKm)
            lowerText.contains("південно-захід") || lowerText.contains("юго-запад") || lowerText.contains("на південному заході") ->
                RelativeOffset(225f, baseKm)
            lowerText.contains("північно-захід") || lowerText.contains("северо-запад") || lowerText.contains("на північному заході") ->
                RelativeOffset(315f, baseKm)
            lowerText.contains("північніше") || lowerText.contains("севернее") || lowerText.contains("на півночі") || lowerText.contains("на севере") ->
                RelativeOffset(0f, baseKm)
            lowerText.contains("східніше") || lowerText.contains("восточнее") || lowerText.contains("на сході") || lowerText.contains("на востоке") ->
                RelativeOffset(90f, baseKm)
            lowerText.contains("південніше") || lowerText.contains("южнее") || lowerText.contains("на півдні") || lowerText.contains("на юге") ->
                RelativeOffset(180f, baseKm)
            lowerText.contains("західніше") || lowerText.contains("западнее") || lowerText.contains("на заході") || lowerText.contains("на западе") ->
                RelativeOffset(270f, baseKm)
            else -> null
        }
    }

    fun applyRelativeOffset(anchor: LatLon, offset: RelativeOffset?): LatLon {
        if (offset == null || offset.distanceKm <= 0.1) return anchor
        return TargetFlightPhysics.destinationPoint(anchor, offset.bearingDeg, offset.distanceKm)
    }

    // --- #5 Retrospective trail correction ---
    fun refineTrailRetrospectively(
        waypoints: List<LatLon>,
        confirmedCoord: LatLon,
        blendStrength: Double = 0.35
    ): List<LatLon> {
        if (waypoints.size < 2) return listOf(confirmedCoord)
        val last = waypoints.last()
        val deltaLat = confirmedCoord.lat - last.lat
        val deltaLon = confirmedCoord.lon - last.lon
        return waypoints.mapIndexed { idx, p ->
            val progress = idx.toDouble() / waypoints.lastIndex.coerceAtLeast(1)
            val w = progress * progress * blendStrength
            if (idx == waypoints.lastIndex) confirmedCoord
            else LatLon(p.lat + deltaLat * w, p.lon + deltaLon * w)
        }
    }

    // --- #6 Outlier quarantine requiring a 2nd corroborating report ---
    data class QuarantinedCandidate(val coord: LatLon, val channel: String, val timestampMillis: Long)

    class OutlierQuarantineTracker(private val windowMs: Long = 180_000L, private val confirmRadiusKm: Double = 28.0) {
        private val pendingByTrack = HashMap<String, QuarantinedCandidate>()

        /** Returns true if the point should be ACCEPTED (either plausible or corroborated by a 2nd report). */
        fun evaluate(
            trackKey: String,
            previousCoord: LatLon?,
            candidate: LatLon,
            elapsedMillis: Long,
            threatType: ThreatType,
            channel: String,
            nowMillis: Long
        ): Boolean {
            if (previousCoord == null) return true
            if (TargetFlightPhysics.isPlausibleStep(previousCoord, candidate, elapsedMillis, threatType)) {
                pendingByTrack.remove(trackKey)
                return true
            }
            val existing = pendingByTrack[trackKey]
            if (existing != null &&
                (nowMillis - existing.timestampMillis) <= windowMs &&
                TargetFlightPhysics.greatCircleDistanceKm(existing.coord, candidate) <= confirmRadiusKm
            ) {
                pendingByTrack.remove(trackKey)
                return true
            }
            pendingByTrack[trackKey] = QuarantinedCandidate(candidate, channel, nowMillis)
            return false
        }

        fun quarantinedCount(): Int = pendingByTrack.size
    }

    // --- #7 Auto-calibration of speeds by type and time-of-day (day/night) ---
    data class SpeedObservation(val threatType: ThreatType, val speedKmh: Int, val isNight: Boolean)

    fun autoCalibrateSpeeds(observations: List<SpeedObservation>): Map<String, Int> {
        return observations
            .filter { it.speedKmh in 60..6000 }
            .groupBy { it.threatType.name }
            .mapValues { (_, list) ->
                val sorted = list.map { it.speedKmh }.sorted()
                sorted[sorted.size / 2]
            }
    }

    // --- #8 Discrepancy log (admin QA metrics) ---
    data class DiscrepancyRecord(
        val trackId: String,
        val threatType: ThreatType,
        val predictedCoord: LatLon,
        val confirmedCoord: LatLon,
        val errorKm: Double,
        val recordedAtUtcMillis: Long
    )

    class DiscrepancyTracker(private val maxRecords: Int = 200) {
        private val records = ArrayDeque<DiscrepancyRecord>()

        fun record(trackId: String, threatType: ThreatType, predicted: LatLon, confirmed: LatLon, nowUtcMillis: Long) {
            val errKm = TargetFlightPhysics.greatCircleDistanceKm(predicted, confirmed)
            if (records.size >= maxRecords) records.removeFirst()
            records.addLast(DiscrepancyRecord(trackId, threatType, predicted, confirmed, errKm, nowUtcMillis))
        }

        fun averageErrorKmByType(): Map<ThreatType, Double> =
            records.groupBy { it.threatType }.mapValues { (_, list) -> list.map { it.errorKm }.average() }

        fun snapshot(): List<DiscrepancyRecord> = records.toList()
    }

    // --- #9 Weighted channel conflict resolution ---
    sealed class ConflictOutcome {
        data class Winner(val optionKey: String, val confidenceRatio: Double) : ConflictOutcome()
        data class NeedsAdminReview(val candidates: List<String>) : ConflictOutcome()
    }

    data class ChannelVote(val channel: String, val optionKey: String, val reliabilityWeight: Double, val timestampMillis: Long)

    fun resolveChannelConflict(votes: List<ChannelVote>, windowMillis: Long = 120_000L): ConflictOutcome {
        if (votes.isEmpty()) return ConflictOutcome.NeedsAdminReview(emptyList())
        val latest = votes.maxOf { it.timestampMillis }
        val inWindow = votes.filter { latest - it.timestampMillis <= windowMillis }
        val totals = inWindow.groupBy { it.optionKey }
            .mapValues { (_, list) -> list.sumOf { it.reliabilityWeight.coerceAtLeast(0.1) } }
            .entries.sortedByDescending { it.value }
        if (totals.size == 1) return ConflictOutcome.Winner(totals[0].key, 1.0)
        val top = totals[0]
        val second = totals[1]
        val sum = totals.sumOf { it.value }.coerceAtLeast(0.001)
        return if (abs(top.value - second.value) <= 0.15 * sum) {
            ConflictOutcome.NeedsAdminReview(totals.map { it.key })
        } else {
            ConflictOutcome.Winner(top.key, top.value / sum)
        }
    }

    // --- #11 Orbit / circling mode detection & kinematics ---
    private val circlingTokens = listOf(
        "кружляє", "кружит", "крутиться", "круги", "накручує", "маневрує", "маневрирует", "висить", "висячий", "баражує", "барражирует"
    )

    fun isCirclingOrManeuveringPhrase(lowerText: String): Boolean =
        circlingTokens.any { lowerText.contains(it) }

    data class OrbitState(val coord: LatLon, val tangentHeadingDeg: Float)

    fun computeOrbitState(
        center: LatLon,
        radiusKm: Double,
        nowMillis: Long,
        periodSeconds: Double = 36.0
    ): OrbitState {
        val omega = (2.0 * PI) / (periodSeconds * 1000.0)
        val angleRad = (nowMillis * omega) % (2.0 * PI)
        val bearingDeg = Math.toDegrees(angleRad).toFloat()
        val pos = TargetFlightPhysics.destinationPoint(center, bearingDeg, radiusKm.coerceIn(1.5, 18.0))
        val tangentHeading = TargetFlightPhysics.normalizeDegrees(bearingDeg + 90f)
        return OrbitState(pos, tangentHeading)
    }

    // --- #12 Group split / merge phrase detection ---
    enum class GroupAction { NONE, SPLIT, MERGE }

    fun detectGroupAction(lowerText: String): GroupAction = when {
        lowerText.contains("розділил") || lowerText.contains("разделил") || lowerText.contains("розбіг") -> GroupAction.SPLIT
        lowerText.contains("об'єднал") || lowerText.contains("объединил") || lowerText.contains("злилис") || lowerText.contains("слилис") -> GroupAction.MERGE
        else -> GroupAction.NONE
    }

    // --- #13 Track continuation ("та сама ціль", "продовжує рух") ---
    private val continuationTokens = listOf(
        "та сама ціль", "та же цель", "продовжує рух", "продолжает движение", "повторно", "на тому ж курсі", "на том же курсе", "та ж сама"
    )

    fun isSameTargetContinuationPhrase(lowerText: String): Boolean =
        continuationTokens.any { lowerText.contains(it) }

    // --- #15 Launch / takeoff event phrase detection ---
    private val launchTokens = listOf(
        "пуск", "пуски", "зліт", "взлёт", "взлет", "підняття", "піднялись", "злетів", "взлетел"
    )

    fun isLaunchOrTakeoffPhrase(lowerText: String): Boolean =
        launchTokens.any { lowerText.contains(it) }

    // --- #16 Anti-overlap screen de-confliction (keeps real geo coordinate!) ---
    fun resolveAntiOverlapPositions(
        xs: FloatArray,
        ys: FloatArray,
        count: Int,
        minSeparationPx: Float = 38f,
        iterations: Int = 3
    ) {
        if (count < 2) return
        val minSepSq = minSeparationPx * minSeparationPx
        repeat(iterations) {
            for (i in 0 until count) {
                for (j in i + 1 until count) {
                    val dx = xs[j] - xs[i]
                    val dy = ys[j] - ys[i]
                    val dSq = dx * dx + dy * dy
                    if (dSq < minSepSq) {
                        val d = if (dSq > 0.001f) hypot(dx, dy) else 0.01f
                        val push = (minSeparationPx - d) * 0.5f
                        val ux = if (dSq > 0.001f) dx / d else cos((i + j).toFloat())
                        val uy = if (dSq > 0.001f) dy / d else sin((i + j).toFloat())
                        xs[i] -= ux * push
                        ys[i] -= uy * push
                        xs[j] += ux * push
                        ys[j] += uy * push
                    }
                }
            }
        }
    }

    // --- #17 Layer priority sorting (lowest priority drawn first -> closest & highest danger on TOP) ---
    fun sortTargetsForLayerPriority(
        targets: List<RadarTarget>,
        homeCoord: LatLon?
    ): List<RadarTarget> {
        return targets.sortedWith(
            compareBy<RadarTarget> { it.threatType.priority }
                .thenByDescending { t ->
                    homeCoord?.let { TargetFlightPhysics.greatCircleDistanceKm(it, t.coordinate) } ?: 1000.0
                }
        )
    }

    // --- #19 Merge candidate detection for admin ---
    data class MergeCandidate(val idA: String, val idB: String, val distanceKm: Double, val headingDiffDeg: Float)

    fun detectMergeCandidates(
        targets: List<RadarTarget>,
        maxDistanceKm: Double = 14.0,
        maxHeadingDiffDeg: Float = 28f
    ): List<MergeCandidate> {
        val out = mutableListOf<MergeCandidate>()
        for (i in targets.indices) {
            for (j in i + 1 until targets.size) {
                val a = targets[i]
                val b = targets[j]
                if (a.threatType != b.threatType || a.isDowned || b.isDowned) continue
                val dist = TargetFlightPhysics.greatCircleDistanceKm(a.coordinate, b.coordinate)
                if (dist > maxDistanceKm) continue
                val ha = a.headingDegrees ?: continue
                val hb = b.headingDegrees ?: continue
                val hDiff = abs(TargetFlightPhysics.shortestAngleDelta(ha, hb))
                if (hDiff <= maxHeadingDiffDeg) {
                    out.add(MergeCandidate(a.id, b.id, dist, hDiff))
                }
            }
        }
        return out
    }
}
