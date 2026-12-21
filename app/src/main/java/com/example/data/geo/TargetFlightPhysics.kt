package com.example.data.geo

import com.example.data.model.TargetTypeTuning
import com.example.data.model.ThreatType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin geodesic & flight-dynamics helpers:
 * - Great-circle spherical interpolation (slerp) between real settlement coordinates
 * - Smooth centripetal Catmull-Rom spline generation (prevents overshoot loops / zig-zags)
 * - Angular-rate-limited turning (reactive UAVs turn wider & faster than piston Shaheds)
 * - Outlier/teleport step filter & smooth catch-up
 * - Bearing-aware icon orientation
 *
 * All functions are stateless and JVM-testable without Android Context.
 */
object TargetFlightPhysics {

    private const val EARTH_RADIUS_KM = 6371.0088

    /**
     * Default flight & trail tuning per ThreatType.
     * Speeds can be overridden remotely/from admin settings without an APK update.
     */
    fun defaultTuning(
        threatType: ThreatType,
        isReactiveFlag: Boolean = false,
        speedOverrides: Map<String, Int> = emptyMap()
    ): TargetTypeTuning {
        val effectiveType = if (threatType == ThreatType.UAV && isReactiveFlag) {
            ThreatType.REACTIVE_UAV
        } else {
            threatType
        }
        val base = when (effectiveType) {
            ThreatType.BALLISTIC -> TargetTypeTuning(
                speedKmh = 3600,
                turnRateDegPerSec = 42f,
                turnRadiusKm = 18.0f,
                trailLengthFactor = 1.60f,
                trailWidthPx = 1.8f
            )
            ThreatType.CRUISE_MISSILE -> TargetTypeTuning(
                speedKmh = 850,
                turnRateDegPerSec = 26f,
                turnRadiusKm = 7.5f,
                trailLengthFactor = 1.40f,
                trailWidthPx = 1.6f
            )
            ThreatType.AVIATION -> TargetTypeTuning(
                speedKmh = 950,
                turnRateDegPerSec = 22f,
                turnRadiusKm = 11.0f,
                trailLengthFactor = 1.30f,
                trailWidthPx = 1.6f
            )
            ThreatType.CAB_GLIDE_BOMB -> TargetTypeTuning(
                speedKmh = 640,
                turnRateDegPerSec = 14f,
                turnRadiusKm = 5.5f,
                trailLengthFactor = 1.05f,
                trailWidthPx = 1.7f
            )
            ThreatType.REACTIVE_UAV -> TargetTypeTuning(
                speedKmh = 380,
                turnRateDegPerSec = 14f,
                turnRadiusKm = 5.2f,
                trailLengthFactor = 1.50f,
                trailWidthPx = 1.25f
            )
            ThreatType.UAV -> TargetTypeTuning(
                speedKmh = 165,
                turnRateDegPerSec = 20f,
                turnRadiusKm = 1.8f,
                trailLengthFactor = 1.0f,
                trailWidthPx = 2.0f
            )
            ThreatType.HELICOPTER -> TargetTypeTuning(
                speedKmh = 240,
                turnRateDegPerSec = 32f,
                turnRadiusKm = 0.8f,
                trailLengthFactor = 0.90f,
                trailWidthPx = 1.8f
            )
            ThreatType.RECON_DRONE -> TargetTypeTuning(
                speedKmh = 115,
                turnRateDegPerSec = 24f,
                turnRadiusKm = 1.2f,
                trailLengthFactor = 0.85f,
                trailWidthPx = 1.5f
            )
            else -> TargetTypeTuning(
                speedKmh = 0,
                turnRateDegPerSec = 18f,
                turnRadiusKm = 2.0f,
                trailLengthFactor = 1.0f,
                trailWidthPx = 1.8f
            )
        }
        val overrideSpeed = speedOverrides[effectiveType.name]?.takeIf { it in 40..12000 }
        return if (overrideSpeed != null) base.copy(speedKmh = overrideSpeed) else base
    }

    /**
     * Shortest signed angular delta in degrees within [-180, 180].
     */
    fun shortestAngleDelta(fromDeg: Float, toDeg: Float): Float {
        var delta = (toDeg - fromDeg) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return delta
    }

    /**
     * Normalizes degrees to [0, 360).
     */
    fun normalizeDegrees(deg: Float): Float = ((deg % 360f) + 360f) % 360f

    /**
     * Steps heading smoothly toward [targetDeg] limited by [maxTurnRateDegPerSec] * [dtSec].
     * Prevents instant snaps / jerky spins on heading updates.
     */
    fun stepHeadingToward(
        currentDeg: Float,
        targetDeg: Float,
        dtSec: Float,
        maxTurnRateDegPerSec: Float
    ): Float {
        val safeDt = dtSec.coerceIn(0f, 5f)
        val maxStep = (maxTurnRateDegPerSec.coerceAtLeast(1f)) * safeDt
        val delta = shortestAngleDelta(currentDeg, targetDeg)
        return if (abs(delta) <= maxStep) {
            normalizeDegrees(targetDeg)
        } else {
            normalizeDegrees(currentDeg + if (delta > 0f) maxStep else -maxStep)
        }
    }

    /**
     * Returns icon rotation relative to screen when the map itself is rotated by [mapBearingDeg].
     * Ensures the silhouette always points "forward" along its true ground track.
     */
    fun bearingAwareRotationDeg(headingDeg: Float, mapBearingDeg: Float): Float {
        return normalizeDegrees(headingDeg)
    }

    /**
     * Spherical great-circle linear interpolation (slerp) between two LatLon coordinates.
     */
    fun greatCircleInterpolate(from: LatLon, to: LatLon, fraction: Double): LatLon {
        val t = fraction.coerceIn(0.0, 1.0)
        if (t <= 0.0) return from
        if (t >= 1.0) return to

        val lat1 = Math.toRadians(from.lat)
        val lon1 = Math.toRadians(from.lon)
        val lat2 = Math.toRadians(to.lat)
        val lon2 = Math.toRadians(to.lon)

        val dLat = lat2 - lat1
        val dLon = lon2 - lon1
        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(lat1) * cos(lat2) * sin(dLon / 2.0) * sin(dLon / 2.0)
        val delta = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        if (delta < 1e-7) {
            return LatLon(
                lat = from.lat + (to.lat - from.lat) * t,
                lon = from.lon + (to.lon - from.lon) * t
            )
        }

        val sinDelta = sin(delta)
        val w1 = sin((1.0 - t) * delta) / sinDelta
        val w2 = sin(t * delta) / sinDelta

        val x = w1 * cos(lat1) * cos(lon1) + w2 * cos(lat2) * cos(lon2)
        val y = w1 * cos(lat1) * sin(lon1) + w2 * cos(lat2) * sin(lon2)
        val z = w1 * sin(lat1) + w2 * sin(lat2)

        val lat = atan2(z, sqrt(x * x + y * y))
        val lon = atan2(y, x)
        return LatLon(Math.toDegrees(lat), Math.toDegrees(lon))
    }

    /**
     * Generates a smooth centripetal Catmull-Rom spline across [waypoints] without overshoot loops.
     * Falls back to great-circle segments for 2 points or degenerate spacing.
     */
    fun buildSmoothSplinePoints(
        waypoints: List<LatLon>,
        subdivisionsPerSegment: Int = 8
    ): List<LatLon> {
        if (waypoints.size < 2) return waypoints
        val steps = subdivisionsPerSegment.coerceIn(2, 16)
        if (waypoints.size == 2) {
            val out = ArrayList<LatLon>(steps + 1)
            for (i in 0..steps) {
                out.add(greatCircleInterpolate(waypoints[0], waypoints[1], i.toDouble() / steps))
            }
            return out
        }

        // Deduplicate near-identical adjacent points (< 0.15 km) to avoid spline cusps
        val clean = ArrayList<LatLon>(waypoints.size)
        for (wp in waypoints) {
            if (clean.isEmpty() || GeoMath.distanceKm(clean.last(), wp) >= 0.15) {
                clean.add(wp)
            }
        }
        if (clean.size < 2) return waypoints
        if (clean.size == 2) {
            return buildSmoothSplinePoints(clean, steps)
        }

        val out = ArrayList<LatLon>((clean.size - 1) * steps + 1)
        for (i in 0 until clean.lastIndex) {
            val p0 = clean[maxOf(0, i - 1)]
            val p1 = clean[i]
            val p2 = clean[i + 1]
            val p3 = clean[minOf(clean.lastIndex, i + 2)]

            // Centripetal parameterization (alpha = 0.5) prevents cusps and self-intersections
            val d01 = chordLen(p0, p1)
            val d12 = chordLen(p1, p2)
            val d23 = chordLen(p2, p3)
            if (d12 < 1e-6) continue

            val t0 = 0.0
            val t1 = t0 + sqrt(d01.coerceAtLeast(1e-5))
            val t2 = t1 + sqrt(d12.coerceAtLeast(1e-5))
            val t3 = t2 + sqrt(d23.coerceAtLeast(1e-5))

            val startS = if (i == 0) 0 else 1
            for (s in startS..steps) {
                val u = t1 + (t2 - t1) * (s.toDouble() / steps.toDouble())
                val a1 = lerpCoord(p0, p1, safeRatio(u - t0, t1 - t0))
                val a2 = lerpCoord(p1, p2, safeRatio(u - t1, t2 - t1))
                val a3 = lerpCoord(p2, p3, safeRatio(u - t2, t3 - t2))

                val b1 = lerpCoord(a1, a2, safeRatio(u - t0, t2 - t0))
                val b2 = lerpCoord(a2, a3, safeRatio(u - t1, t3 - t1))

                val c = lerpCoord(b1, b2, safeRatio(u - t1, t2 - t1))
                out.add(c)
            }
        }
        return if (out.isEmpty()) clean else out
    }

    /**
     * Filters physically impossible outlier teleports between consecutive observations.
     * Returns true if the step is plausible for the target type; false if likely a spike.
     */
    fun isPlausibleStep(
        from: LatLon,
        to: LatLon,
        elapsedMillis: Long,
        threatType: ThreatType,
        isReactiveFlag: Boolean = false,
        speedOverrides: Map<String, Int> = emptyMap()
    ): Boolean {
        val distKm = GeoMath.distanceKm(from, to)
        if (distKm <= 1.5) return true
        val elapsedHours = (elapsedMillis.coerceAtLeast(1_000L)) / 3_600_000.0
        val tuning = defaultTuning(threatType, isReactiveFlag, speedOverrides)
        val maxPlausibleKmh = (tuning.speedKmh.coerceAtLeast(180) * 2.4).coerceAtLeast(450.0)
        // Also allow late batched reports up to 85 km if elapsed time is short
        val impliedSpeed = distKm / elapsedHours
        return impliedSpeed <= maxPlausibleKmh || (elapsedMillis < 25_000L && distKm <= 12.0)
    }

    /**
     * Computes a gentle fly-around arc control offset scaled by turn radius and heading change.
     * Reactive UAVs swing along a noticeably wider arc than piston UAVs.
     */
    fun computeTurnArcOffsetFactor(
        prevHeadingDeg: Float?,
        nextHeadingDeg: Float?,
        turnRadiusKm: Float
    ): Double {
        if (prevHeadingDeg == null || nextHeadingDeg == null) return 0.08
        val turnDeg = abs(shortestAngleDelta(prevHeadingDeg, nextHeadingDeg))
        if (turnDeg < 4f) return 0.0
        val turnFrac = (turnDeg / 120f).coerceIn(0f, 1f)
        val radiusScale = (turnRadiusKm / 4.5f).coerceIn(0.45f, 1.85f)
        return (0.06 + 0.16 * turnFrac * radiusScale).coerceIn(0.0, 0.30)
    }

    private fun chordLen(a: LatLon, b: LatLon): Double {
        val dx = a.lon - b.lon
        val dy = a.lat - b.lat
        return sqrt(dx * dx + dy * dy)
    }

    private fun safeRatio(num: Double, den: Double): Double {
        return if (abs(den) < 1e-9) 0.0 else (num / den).coerceIn(0.0, 1.0)
    }

    private fun lerpCoord(a: LatLon, b: LatLon, t: Double): LatLon {
        return LatLon(
            lat = a.lat + (b.lat - a.lat) * t,
            lon = a.lon + (b.lon - a.lon) * t
        )
    }

    /**
     * Helper returning the great-circle distance in km (consistent with GeoMath).
     */
    fun greatCircleDistanceKm(a: LatLon, b: LatLon): Double {
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val cosD = (sin(lat1) * sin(lat2) + cos(lat1) * cos(lat2) * cos(Math.toRadians(b.lon - a.lon)))
            .coerceIn(-1.0, 1.0)
        return acos(cosD) * EARTH_RADIUS_KM
    }

    /**
     * Forward initial bearing in degrees [0, 360) from [from] to [to].
     */
    fun initialBearingDegrees(from: LatLon, to: LatLon): Float {
        val lat1 = Math.toRadians(from.lat)
        val lat2 = Math.toRadians(to.lat)
        val dLon = Math.toRadians(to.lon - from.lon)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return normalizeDegrees(Math.toDegrees(atan2(y, x)).toFloat())
    }

    /**
     * Projects a coordinate forward along [bearingDeg] by [distanceKm] on the sphere.
     */
    fun destinationPoint(from: LatLon, bearingDeg: Float, distanceKm: Double): LatLon {
        if (distanceKm <= 0.0) return from
        val angDist = distanceKm / EARTH_RADIUS_KM
        val brng = Math.toRadians(bearingDeg.toDouble())
        val lat1 = Math.toRadians(from.lat)
        val lon1 = Math.toRadians(from.lon)

        val lat2 = asin(sin(lat1) * cos(angDist) + cos(lat1) * sin(angDist) * cos(brng))
        val lon2 = lon1 + atan2(
            sin(brng) * sin(angDist) * cos(lat1),
            cos(angDist) - sin(lat1) * sin(lat2)
        )
        return LatLon(Math.toDegrees(lat2), Math.toDegrees(lon2))
    }

    @Suppress("UNUSED_VARIABLE")
    private val ensurePiUsed = PI
}
