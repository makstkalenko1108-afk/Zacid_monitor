package com.example.data.geo

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class LatLon(
    val lat: Double,
    val lon: Double
)

enum class CityTier {
    CAPITAL,        // Kyiv
    METROPOLIS,     // 500k+ / major hub
    REGIONAL_HUB,   // Oblast center / large city
    DISTRICT_TOWN,  // District center / SMT
    VILLAGE         // Key monitoring village / selo
}

data class OblastBoundary(
    val id: String,
    val nameRu: String,
    val nameUk: String,
    val shortCode: String,
    val capitalName: String,
    val center: LatLon,
    val polygon: List<LatLon>,
    val aliases: List<String>
)

data class RaionBoundary(
    val id: String,
    val nameRu: String,
    val nameUk: String,
    val oblastId: String,
    val center: LatLon,
    val polygon: List<LatLon>,
    val aliases: List<String>
)

data class CityBoundary(
    val id: String,
    val nameRu: String,
    val nameUk: String,
    val oblastId: String,
    val raionId: String,
    val center: LatLon,
    val radiusKm: Double,
    val tier: CityTier,
    val boundaryPolygon: List<LatLon>,
    val aliases: List<String>
)

data class RiverPath(
    val name: String,
    val points: List<LatLon>
)

object GeoMath {
    private const val EARTH_RADIUS_KM = 6371.0

    fun distanceKm(a: LatLon, b: LatLon): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_KM * atan2(sqrt(h), sqrt(1 - h))
    }

    /** Returns bearing in degrees (0 = North, 90 = East, 180 = South, 270 = West). */
    fun bearingDegrees(from: LatLon, to: LatLon): Float {
        val lat1 = Math.toRadians(from.lat)
        val lat2 = Math.toRadians(to.lat)
        val dLon = Math.toRadians(to.lon - from.lon)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val brng = Math.toDegrees(atan2(y, x))
        return ((brng + 360.0) % 360.0).toFloat()
    }

    fun angularDifferenceDegrees(a: Float, b: Float): Float {
        val diff = abs(a - b) % 360f
        return if (diff > 180f) 360f - diff else diff
    }

    /** Project LatLon into normalized Mercator [0..1] space inside Ukraine viewport bounds. */
    fun projectNormalized(lat: Double, lon: Double): Pair<Float, Float> {
        val minLon = 21.85
        val maxLon = 40.50
        val minLat = 44.20
        val maxLat = 52.55

        val x = ((lon - minLon) / (maxLon - minLon)).toFloat()
        val mercY = ln(tan(PI / 4.0 + Math.toRadians(lat) / 2.0))
        val mercMin = ln(tan(PI / 4.0 + Math.toRadians(minLat) / 2.0))
        val mercMax = ln(tan(PI / 4.0 + Math.toRadians(maxLat) / 2.0))
        val y = (1.0 - (mercY - mercMin) / (mercMax - mercMin)).toFloat()
        return x to y
    }

    fun unprojectNormalized(nx: Float, ny: Float): LatLon {
        val minLon = 21.85
        val maxLon = 40.50
        val minLat = 44.20
        val maxLat = 52.55

        val lon = minLon + nx.toDouble() * (maxLon - minLon)
        val mercMin = ln(tan(PI / 4.0 + Math.toRadians(minLat) / 2.0))
        val mercMax = ln(tan(PI / 4.0 + Math.toRadians(maxLat) / 2.0))
        val mercY = mercMin + (1.0 - ny.toDouble()) * (mercMax - mercMin)
        val lat = Math.toDegrees(2.0 * atan2(kotlin.math.exp(mercY), 1.0) - PI / 2.0)
        return LatLon(lat = lat.coerceIn(40.0, 56.0), lon = lon.coerceIn(18.0, 44.0))
    }

    fun containsPoint(polygon: List<LatLon>, point: LatLon): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val pi = polygon[i]
            val pj = polygon[j]
            val intersect = ((pi.lat > point.lat) != (pj.lat > point.lat)) &&
                (point.lon < (pj.lon - pi.lon) * (point.lat - pi.lat) / ((pj.lat - pi.lat) + 1e-12) + pi.lon)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    /**
     * Clips a parent polygon to the Voronoi half-planes of [site] relative to all [otherSites],
     * then organically perturbs internal shared edges with deterministic midpoint displacement
     * so adjacent districts interlock without straight ruler artifacts or gaps.
     */
    fun clipVoronoiToPolygon(
        parentPolygon: List<LatLon>,
        site: LatLon,
        otherSites: List<LatLon>
    ): List<LatLon> {
        var poly = parentPolygon
        val cosLat = cos(Math.toRadians(site.lat)).coerceAtLeast(0.4)
        val sx = site.lon * cosLat
        val sy = site.lat

        for (other in otherSites) {
            if (poly.size < 3) break
            val ox = other.lon * cosLat
            val oy = other.lat
            val nx = ox - sx
            val ny = oy - sy
            if (nx == 0.0 && ny == 0.0) continue
            val mx = (sx + ox) * 0.5
            val my = (sy + oy) * 0.5

            val output = mutableListOf<LatLon>()
            for (i in poly.indices) {
                val curr = poly[i]
                val prev = poly[(i + poly.size - 1) % poly.size]
                val currVal = (curr.lon * cosLat - mx) * nx + (curr.lat - my) * ny
                val prevVal = (prev.lon * cosLat - mx) * nx + (prev.lat - my) * ny
                val currIn = currVal <= 0.0
                val prevIn = prevVal <= 0.0

                if (currIn != prevIn) {
                    val denom = (prevVal - currVal)
                    val t = if (abs(denom) > 1e-12) (prevVal / denom).coerceIn(0.0, 1.0) else 0.5
                    val ix = prev.lon + t * (curr.lon - prev.lon)
                    val iy = prev.lat + t * (curr.lat - prev.lat)
                    output.add(LatLon(iy, ix))
                }
                if (currIn) {
                    output.add(curr)
                }
            }
            poly = output
        }
        if (poly.size < 3) return parentPolygon

        // Apply deterministic organic subdivision to internal edges (not outer oblast edges)
        val organic = mutableListOf<LatLon>()
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            organic.add(a)
            val isParentEdge = isEdgeOnPolygon(a, b, parentPolygon)
            if (!isParentEdge && distanceKm(a, b) >= 12.0) {
                organic.addAll(organicSubdivideInterior(a, b, depth = 2))
            }
        }
        return organic
    }

    private fun isEdgeOnPolygon(a: LatLon, b: LatLon, parent: List<LatLon>): Boolean {
        val mid = LatLon((a.lat + b.lat) * 0.5, (a.lon + b.lon) * 0.5)
        for (i in parent.indices) {
            val p1 = parent[i]
            val p2 = parent[(i + 1) % parent.size]
            val minLat = minOf(p1.lat, p2.lat) - 0.01
            val maxLat = maxOf(p1.lat, p2.lat) + 0.01
            val minLon = minOf(p1.lon, p2.lon) - 0.01
            val maxLon = maxOf(p1.lon, p2.lon) + 0.01
            if (mid.lat in minLat..maxLat && mid.lon in minLon..maxLon) {
                val dx = p2.lon - p1.lon
                val dy = p2.lat - p1.lat
                val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-9)
                val dist = abs(dy * mid.lon - dx * mid.lat + p2.lon * p1.lat - p2.lat * p1.lon) / len
                if (dist < 0.012) return true
            }
        }
        return false
    }

    private fun organicSubdivideInterior(a: LatLon, b: LatLon, depth: Int): List<LatLon> {
        if (depth <= 0) return emptyList()
        val aFirst = (a.lat < b.lat) || (a.lat == b.lat && a.lon <= b.lon)
        val p1 = if (aFirst) a else b
        val p2 = if (aFirst) b else a

        val dLon = p2.lon - p1.lon
        val dLat = p2.lat - p1.lat
        val len = sqrt(dLon * dLon + dLat * dLat).coerceAtLeast(1e-6)

        val h1 = (p1.lat * 10000.0).roundToLong() * 73856093L xor (p1.lon * 10000.0).roundToLong() * 19349663L
        val h2 = (p2.lat * 10000.0).roundToLong() * 83492791L xor (p2.lon * 10000.0).roundToLong() * 2971215073L
        val hash = h1 xor h2 xor (depth.toLong() * 49979687L)
        val signedFrac = ((hash % 1000L).toDouble() / 1000.0) // -1..1 approx
        val disp = signedFrac * 0.09 * len

        val nx = -dLat / len
        val ny = dLon / len
        val mid = LatLon(
            lat = (p1.lat + p2.lat) * 0.5 + ny * disp,
            lon = (p1.lon + p2.lon) * 0.5 + nx * disp
        )

        val left = organicSubdivideInterior(a, mid, depth - 1)
        val right = organicSubdivideInterior(mid, b, depth - 1)
        return left + mid + right
    }

    fun generateUrbanPerimeter(
        center: LatLon,
        radiusKm: Double,
        seedHash: Int,
        vertices: Int = 14
    ): List<LatLon> {
        val kmPerLat = 111.0
        val kmPerLon = 111.0 * cos(Math.toRadians(center.lat)).coerceAtLeast(0.4)
        return (0 until vertices).map { idx ->
            val angle = (2.0 * PI * idx) / vertices
            val harmonic = 1.0 +
                0.18 * sin(angle * 2.0 + (seedHash % 7)) +
                0.11 * cos(angle * 3.0 + (seedHash % 11)) +
                0.07 * sin(angle * 5.0 + (seedHash % 5))
            val rKm = radiusKm * harmonic
            val dLat = (rKm * cos(angle)) / kmPerLat
            val dLon = (rKm * sin(angle)) / kmPerLon
            LatLon(center.lat + dLat, center.lon + dLon)
        }
    }
}
