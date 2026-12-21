package com.example.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.geo.GeoMath
import com.example.data.geo.LatLon
import com.example.data.geo.UkrainianHighwaysData
import com.example.data.model.CorridorStat
import com.example.data.model.RadarTarget
import com.example.data.model.ThreatType
import com.example.data.model.TrackStatus
import com.example.data.telegram.TrackingConfig
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RadarAmber
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VirazhFormulaBg
import com.example.ui.theme.VirazhRingStroke
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal const val MERCATOR_HEIGHT_RATIO = 0.676f

internal fun toPlanarOffset(lat: Double, lon: Double): Offset {
    val (nx, ny) = GeoMath.projectNormalized(lat, lon)
    return Offset(nx, ny * MERCATOR_HEIGHT_RATIO)
}

internal fun buildPolygonPathAndBounds(pts: List<Offset>): Pair<Path, Rect> {
    val path = Path()
    if (pts.isEmpty()) return path to Rect.Zero
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    pts.forEachIndexed { idx, p ->
        if (idx == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        minX = min(minX, p.x)
        minY = min(minY, p.y)
        maxX = max(maxX, p.x)
        maxY = max(maxY, p.y)
    }
    path.close()
    return path to Rect(minX, minY, maxX, maxY)
}

internal fun buildMultiPolygonPathAndBounds(rings: List<List<Offset>>): Pair<Path, Rect> {
    val path = Path()
    if (rings.isEmpty()) return path to Rect.Zero
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    var hasPoints = false
    for (ring in rings) {
        if (ring.size < 3) continue
        ring.forEachIndexed { idx, p ->
            if (idx == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            minX = min(minX, p.x)
            minY = min(minY, p.y)
            maxX = max(maxX, p.x)
            maxY = max(maxY, p.y)
            hasPoints = true
        }
        path.close()
    }
    return if (hasPoints) path to Rect(minX, minY, maxX, maxY) else path to Rect.Zero
}

internal fun buildPolylinePath(pts: List<Offset>): Path {
    val path = Path()
    pts.forEachIndexed { idx, p ->
        if (idx == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    return path
}

internal fun buildSmoothRoutePath(pts: List<Offset>): Path {
    val path = Path()
    if (pts.isEmpty()) return path
    if (pts.size < 3) return buildPolylinePath(pts)
    path.moveTo(pts.first().x, pts.first().y)
    val subSteps = 10
    for (i in 0 until pts.lastIndex) {
        val p0 = pts[(i - 1).coerceAtLeast(0)]
        val p1 = pts[i]
        val p2 = pts[i + 1]
        val p3 = pts[(i + 2).coerceAtMost(pts.lastIndex)]
        for (s in 1..subSteps) {
            val t = s / subSteps.toFloat()
            val t2 = t * t
            val t3 = t2 * t
            val x = 0.5f * ((2f * p1.x) + (-p0.x + p2.x) * t +
                (2f * p0.x - 5f * p1.x + 4f * p2.x - p3.x) * t2 +
                (-p0.x + 3f * p1.x - 3f * p2.x + p3.x) * t3)
            val y = 0.5f * ((2f * p1.y) + (-p0.y + p2.y) * t +
                (2f * p0.y - 5f * p1.y + 4f * p2.y - p3.y) * t2 +
                (-p0.y + 3f * p1.y - 3f * p2.y + p3.y) * t3)
            path.lineTo(x, y)
        }
    }
    return path
}

internal data class CameraProjection(
    val totalScale: Float,
    val tx: Float,
    val ty: Float,
    val viewportPlanar: Rect
) {
    fun toScreen(planar: Offset): Offset = Offset(
        x = tx + planar.x * totalScale,
        y = ty + planar.y * totalScale
    )

    fun toPlanar(screen: Offset): Offset = Offset(
        x = (screen.x - tx) / totalScale,
        y = (screen.y - ty) / totalScale
    )
}

internal fun computeCameraProjection(
    size: Size,
    zoom: Float,
    panOffset: Offset
): CameraProjection {
    val baseScale = min(size.width, size.height * 1.18f).coerceAtLeast(1f)
    val mapH = baseScale * MERCATOR_HEIGHT_RATIO
    val originX = (size.width - baseScale) / 2f
    val originY = (size.height - mapH) / 2f
    val totalScale = baseScale * zoom
    val cx = size.width / 2f
    val cy = size.height / 2f
    val tx = cx + (originX - cx) * zoom + panOffset.x
    val ty = cy + (originY - cy) * zoom + panOffset.y
    val pad = 48f / totalScale
    val viewport = Rect(
        left = (0f - tx) / totalScale - pad,
        top = (0f - ty) / totalScale - pad,
        right = (size.width - tx) / totalScale + pad,
        bottom = (size.height - ty) / totalScale + pad
    )
    return CameraProjection(totalScale, tx, ty, viewport)
}

internal data class TargetMotionState(
    val coord: LatLon,
    val headingDeg: Float?,
    val opacity: Float,
    val isExtrapolated: Boolean = false,
    val isDashedExtrapolated: Boolean = false,
    val uncertaintyRadiusKm: Double = 0.0,
    val isUnknownPosition: Boolean = false,
    val exitedBorder: Boolean = false
)

internal fun projectCoordinate(origin: LatLon, headingDeg: Float, distanceKm: Double): LatLon {
    if (distanceKm <= 0.001) return origin
    val bearingRad = Math.toRadians(headingDeg.toDouble())
    val angularDist = distanceKm / 6371.0
    val lat1 = Math.toRadians(origin.lat)
    val lon1 = Math.toRadians(origin.lon)

    val sinLat1 = sin(lat1)
    val cosLat1 = cos(lat1)
    val sinAd = sin(angularDist)
    val cosAd = cos(angularDist)

    val lat2 = kotlin.math.asin((sinLat1 * cosAd + cosLat1 * sinAd * cos(bearingRad)).coerceIn(-1.0, 1.0))
    val lon2 = lon1 + atan2(
        sin(bearingRad) * sinAd * cosLat1,
        cosAd - sinLat1 * sin(lat2)
    )
    return LatLon(Math.toDegrees(lat2), Math.toDegrees(lon2))
}

internal fun computeTargetMotionState(
    target: RadarTarget,
    @Suppress("UNUSED_PARAMETER") globalMotionPhase: Float,
    animate: Boolean,
    nowMillis: Long = System.currentTimeMillis()
): TargetMotionState {
    val heading = target.headingDegrees
    if (!animate ||
        target.isDowned ||
        target.isFalling ||
        target.status == TrackStatus.STALE ||
        target.threatType == ThreatType.ALL_CLEAR ||
        target.threatType == ThreatType.AIR_ALERT ||
        target.threatType == ThreatType.INFO ||
        heading == null
    ) {
        return TargetMotionState(
            coord = target.coordinate,
            headingDeg = heading,
            opacity = 1f
        )
    }

    val elapsedMs = (nowMillis - target.lastSeenMillis).coerceAtLeast(0L)
    val uncertaintyKm = if (elapsedMs >= TrackingConfig.EXTRAPOLATION_START_AFTER_MS) {
        val cappedMinutes = min(elapsedMs, TrackingConfig.EXTRAPOLATION_MAX_AGE_MS) / 60_000.0
        TrackingConfig.UNCERTAINTY_BASE_KM + cappedMinutes * TrackingConfig.UNCERTAINTY_GROWTH_KM_PER_MIN
    } else {
        0.0
    }

    if (elapsedMs > TrackingConfig.EXTRAPOLATION_MAX_AGE_MS) {
        return TargetMotionState(
            coord = target.coordinate,
            headingDeg = heading,
            opacity = 1f,
            isExtrapolated = true,
            isDashedExtrapolated = true,
            uncertaintyRadiusKm = uncertaintyKm,
            isUnknownPosition = true
        )
    }

    if (elapsedMs < TrackingConfig.EXTRAPOLATION_START_AFTER_MS) {
        return TargetMotionState(coord = target.coordinate, headingDeg = heading, opacity = 1f)
    }

    val rawSpeed = if (target.calculatedSpeedKmh > 0) {
        target.calculatedSpeedKmh.toDouble()
    } else {
        TrackingConfig.defaultCruiseSpeedKmh(target.threatType, target.isReactiveUav).toDouble()
    }
    val speedKmh = rawSpeed.coerceAtMost(
        TrackingConfig.maxTrackSpeedKmh(target.threatType, target.isReactiveUav, target.isHighSpeed)
    )
    val extraHours = (elapsedMs - TrackingConfig.EXTRAPOLATION_START_AFTER_MS) / 3_600_000.0
    val rawDistanceKm = speedKmh * extraHours
    var candidate = projectCoordinate(target.coordinate, heading, rawDistanceKm)
    var exitedBorder = false
    if (!UkrainianHighwaysData.isInsideUkraineBounds(candidate)) {
        exitedBorder = true
        var lo = 0.0
        var hi = rawDistanceKm
        repeat(7) {
            val mid = (lo + hi) * 0.5
            val probe = projectCoordinate(target.coordinate, heading, mid)
            if (UkrainianHighwaysData.isInsideUkraineBounds(probe)) {
                lo = mid
            } else {
                hi = mid
            }
        }
        candidate = projectCoordinate(target.coordinate, heading, lo)
    }

    return TargetMotionState(
        coord = candidate,
        headingDeg = heading,
        opacity = 1f,
        isExtrapolated = true,
        isDashedExtrapolated = elapsedMs >= TrackingConfig.EXTRAPOLATION_DASHED_AFTER_MS,
        uncertaintyRadiusKm = uncertaintyKm,
        isUnknownPosition = false,
        exitedBorder = exitedBorder
    )
}

internal fun computeDisplayCoordinate(
    target: RadarTarget,
    motionPhase: Float,
    animate: Boolean
): LatLon = computeTargetMotionState(target, motionPhase, animate).coord

internal fun computeSegmentHeading(target: RadarTarget, motionPhase: Float): Float? =
    computeTargetMotionState(target, motionPhase, animate = false).headingDeg

internal class ScaleBarLayoutCache(textMeasurer: TextMeasurer) {
    val northLayout: TextLayoutResult = textMeasurer.measure(
        text = "N",
        style = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 8.sp,
            color = RadarGreen
        )
    )
    val candidatesKm = floatArrayOf(200f, 100f, 50f, 25f, 10f, 5f, 2f, 1f, 0.5f, 0.25f)
    val distanceLayouts: Map<Float, TextLayoutResult> = candidatesKm
        .associateWith { km ->
            val label = if (km >= 1f) "${km.toInt()} км" else "${(km * 1000f).toInt()} м"
            textMeasurer.measure(
                text = label,
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = TextPrimary
                )
            )
        }
}

internal class ClusterBadgeLayoutCache(textMeasurer: TextMeasurer) {
    private val style = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        color = TextPrimary
    )
    val countLayouts: Map<Int, TextLayoutResult> = (2..25).associateWith { n ->
        textMeasurer.measure(text = n.toString(), style = style)
    }
    val plusLayout: TextLayoutResult = textMeasurer.measure(text = "25+", style = style)

    fun layoutFor(count: Int): TextLayoutResult = countLayouts[count] ?: plusLayout
}

internal class VirazhGridLayoutCache(textMeasurer: TextMeasurer) {
    val ringKmValues = floatArrayOf(50f, 100f, 200f, 300f, 450f)
    val ringLayouts: Map<Float, TextLayoutResult> = ringKmValues.associateWith { km ->
        textMeasurer.measure(
            text = "${km.toInt()} км",
            style = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 8.sp,
                color = Color(0xBB34D399)
            )
        )
    }
    val azimuthAngles = intArrayOf(0, 30, 60, 90, 120, 150, 180, 210, 240, 270, 300, 330)
    val azimuthLayouts: Map<Int, TextLayoutResult> = azimuthAngles.associateWith { deg ->
        textMeasurer.measure(
            text = String.format(java.util.Locale.US, "%03d°", deg),
            style = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 8.sp,
                color = Color(0xCC2DD4BF)
            )
        )
    }
}

internal fun DrawScope.drawVirazhRadarGrid(
    cache: VirazhGridLayoutCache,
    origin: Offset,
    pxPerKm: Float,
    isVirazhBoard: Boolean
) {
    if (pxPerKm <= 0.05f || size.width < 120f) return
    val baseGreen = if (isVirazhBoard) Color(0xFF22C55E) else Color(0xFF0F766E)
    val ringStrokeBase = if (isVirazhBoard) VirazhRingStroke else Color(0x300F766E)
    val spokeOuterR = (300f * pxPerKm).coerceIn(90f, size.maxDimension * 0.92f)

    // Concentric geodesic range rings (50, 100, 200, 300, 450 km)
    for (km in cache.ringKmValues) {
        val r = km * pxPerKm
        if (r < 26f || r > size.maxDimension * 1.35f) continue
        val isMajor = km == 100f || km == 300f
        drawCircle(
            color = if (isMajor) baseGreen.copy(alpha = if (isVirazhBoard) 0.34f else 0.24f) else ringStrokeBase,
            radius = r,
            center = origin,
            style = Stroke(width = if (isMajor) 1.25f else 0.85f)
        )
        cache.ringLayouts[km]?.let { layout ->
            val lblPos = Offset(
                x = origin.x + 4f,
                y = origin.y - r - layout.size.height - 1f
            )
            if (isInsideCanvas(lblPos, size, margin = 10f)) {
                drawText(
                    textLayoutResult = layout,
                    color = if (isVirazhBoard) Color(0xCC34D399) else Color(0xCC0F766E),
                    topLeft = lblPos
                )
            }
        }
    }

    // 12 radial azimuth spokes (every 30 deg) + fine 10 deg degree ticks on spokeOuterR
    val innerHole = 18f
    for (deg in cache.azimuthAngles) {
        val rad = Math.toRadians((deg - 90).toDouble())
        val dx = cos(rad).toFloat()
        val dy = sin(rad).toFloat()
        val pStart = Offset(origin.x + dx * innerHole, origin.y + dy * innerHole)
        val pEnd = Offset(origin.x + dx * spokeOuterR, origin.y + dy * spokeOuterR)
        val isCardinal = deg % 90 == 0
        drawLine(
            color = baseGreen.copy(alpha = if (isCardinal) 0.28f else 0.14f),
            start = pStart,
            end = pEnd,
            strokeWidth = if (isCardinal) 1.05f else 0.75f
        )
        if (isCardinal || spokeOuterR >= 145f) {
            cache.azimuthLayouts[deg]?.let { layout ->
                val lblCenter = Offset(origin.x + dx * (spokeOuterR + 13f), origin.y + dy * (spokeOuterR + 13f))
                if (isInsideCanvas(lblCenter, size, margin = 20f)) {
                    drawPreMeasuredCenteredLabel(
                        layout = layout,
                        center = lblCenter,
                        color = if (isVirazhBoard) Color(0xCC2DD4BF) else Color(0xCC0F766E)
                    )
                }
            }
        }
    }

    if (spokeOuterR >= 110f) {
        for (d in 0 until 360 step 10) {
            if (d % 30 == 0) continue
            val rad = Math.toRadians((d - 90).toDouble())
            val dx = cos(rad).toFloat()
            val dy = sin(rad).toFloat()
            drawLine(
                color = baseGreen.copy(alpha = 0.25f),
                start = Offset(origin.x + dx * (spokeOuterR - 4f), origin.y + dy * (spokeOuterR - 4f)),
                end = Offset(origin.x + dx * spokeOuterR, origin.y + dy * spokeOuterR),
                strokeWidth = 0.9f
            )
        }
    }
}

/**
 * Draws a crisp Virazh-Planshet tactical callout box ("формуляр цілі") connected to the track symbol
 * via a thin angled leader line ("виноска"). Zero TextMeasurer calls during draw.
 */
internal fun DrawScope.drawVirazhTargetFormula(
    pos: Offset,
    layout: TextLayoutResult,
    accentColor: Color,
    slotIndex: Int,
    alpha: Float = 1f,
    isLightMap: Boolean = false
) {
    val a = alpha.coerceIn(0.25f, 1f)
    val padX = 5.5f
    val padY = 3.0f
    val boxW = layout.size.width + padX * 2f + 3f
    val boxH = layout.size.height + padY * 2f

    val dirX = if (slotIndex % 2 == 0) 1f else -1f
    val dirY = if ((slotIndex / 2) % 2 == 0) -1f else 1f
    val elbow = Offset(pos.x + dirX * 15f, pos.y + dirY * 14f)
    val boxLeft = if (dirX > 0) elbow.x + 4f else elbow.x - 4f - boxW
    val boxTop = elbow.y - boxH * 0.5f

    if (boxLeft < 4f || boxLeft + boxW > size.width - 4f || boxTop < 4f || boxTop + boxH > size.height - 4f) {
        return
    }

    val lineEnd = Offset(if (dirX > 0) boxLeft else boxLeft + boxW, elbow.y)
    val leaderColor = accentColor.copy(alpha = 0.78f * a)
    drawLine(color = leaderColor, start = pos, end = elbow, strokeWidth = 1.1f)
    drawLine(color = leaderColor, start = elbow, end = lineEnd, strokeWidth = 1.1f)

    val bgColor = if (isLightMap) Color(0xEB0F172A) else VirazhFormulaBg
    drawRoundRect(
        color = bgColor.copy(alpha = 0.90f * a),
        topLeft = Offset(boxLeft, boxTop),
        size = Size(boxW, boxH),
        cornerRadius = CornerRadius(4f, 4f)
    )
    drawRoundRect(
        color = accentColor.copy(alpha = 0.72f * a),
        topLeft = Offset(boxLeft, boxTop),
        size = Size(boxW, boxH),
        cornerRadius = CornerRadius(4f, 4f),
        style = Stroke(width = 1.0f)
    )
    // Left vertical color bar
    drawRect(
        color = accentColor.copy(alpha = 0.95f * a),
        topLeft = Offset(boxLeft, boxTop),
        size = Size(2.5f, boxH)
    )
    drawText(
        textLayoutResult = layout,
        color = TextPrimary.copy(alpha = 0.95f * a),
        topLeft = Offset(boxLeft + padX + 2.5f, boxTop + padY)
    )
}

internal fun DrawScope.drawVirazhTacticalRuler(
    pointA: Offset,
    pointB: Offset?,
    labelLayout: TextLayoutResult?
) {
    // Point A crosshair
    drawCircle(color = RadarCyan.copy(alpha = 0.25f), radius = 11f, center = pointA)
    drawCircle(color = RadarCyan, radius = 5f, center = pointA, style = Stroke(width = 1.8f))
    drawCircle(color = Color(0xFFFFFFFF), radius = 2.2f, center = pointA)

    if (pointB == null) return

    drawLine(
        color = RadarCyan.copy(alpha = 0.35f),
        start = pointA,
        end = pointB,
        strokeWidth = 5f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = RadarCyan,
        start = pointA,
        end = pointB,
        strokeWidth = 1.9f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))
    )

    // Point B crosshair
    drawCircle(color = RadarAmber.copy(alpha = 0.25f), radius = 11f, center = pointB)
    drawCircle(color = RadarAmber, radius = 5f, center = pointB, style = Stroke(width = 1.8f))
    drawCircle(color = Color(0xFFFFFFFF), radius = 2.2f, center = pointB)

    if (labelLayout != null) {
        val mid = Offset((pointA.x + pointB.x) * 0.5f, (pointA.y + pointB.y) * 0.5f)
        drawCachedPillTag(
            layout = labelLayout,
            anchor = mid + Offset(0f, -18f),
            accentColor = RadarCyan,
            scale = 0.95f
        )
    }
}

internal fun DrawScope.drawGeodesicScaleBarAndCompassCached(
    cache: ScaleBarLayoutCache,
    projection: CameraProjection
) {
    if (size.width < 100f || size.height < 200f) return
    val center = Offset(size.width / 2f, size.height / 2f)
    val planarCenter = projection.toPlanar(center)
    val normY = (planarCenter.y / MERCATOR_HEIGHT_RATIO).coerceIn(0f, 1f)
    val latCenter = (52.65 - normY * (52.65 - 44.10)).coerceIn(44.0, 53.0)
    val lonCenter = (21.85 + planarCenter.x * (40.50 - 21.85)).coerceIn(21.0, 41.0)
    val p1 = projection.toScreen(toPlanarOffset(latCenter, lonCenter))
    val p2 = projection.toScreen(toPlanarOffset(latCenter, lonCenter + 0.5))
    val kmDelta = GeoMath.distanceKm(LatLon(latCenter, lonCenter), LatLon(latCenter, lonCenter + 0.5))
    val pxPerKm = if (kmDelta > 0.1) hypot(p2.x - p1.x, p2.y - p1.y) / kmDelta.toFloat() else return
    if (pxPerKm <= 0.05f) return

    val targetPx = 68.dp.toPx()
    val chosenKm = cache.candidatesKm.minByOrNull { abs(it * pxPerKm - targetPx) } ?: 50f
    val barPx = (chosenKm * pxPerKm).coerceIn(34f, 128.dp.toPx())

    val startX = 74.dp.toPx()
    val baseY = size.height - 96.dp.toPx()
    val tickH = 4.dp.toPx()

    val compassWidth = 22.dp.toPx()
    val totalPillW = compassWidth + barPx + 18.dp.toPx()
    drawRoundRect(
        color = Color(0xD615171D),
        topLeft = Offset(startX - 6f, baseY - 22f),
        size = Size(totalPillW, 30f),
        cornerRadius = CornerRadius(10f, 10f)
    )
    drawRoundRect(
        color = Color(0x55474D5C),
        topLeft = Offset(startX - 6f, baseY - 22f),
        size = Size(totalPillW, 30f),
        cornerRadius = CornerRadius(10f, 10f),
        style = Stroke(width = 1f)
    )

    val compassX = startX + 7.dp.toPx()
    val compassY = baseY - 7f
    val arrow = Path().apply {
        moveTo(compassX, compassY - 8f)
        lineTo(compassX + 4f, compassY + 2.5f)
        lineTo(compassX, compassY + 0.5f)
        lineTo(compassX - 4f, compassY + 2.5f)
        close()
    }
    drawPath(arrow, color = RadarAmber)
    drawText(
        cache.northLayout,
        topLeft = Offset(compassX - cache.northLayout.size.width / 2f, compassY + 3f)
    )

    val barStartX = startX + compassWidth + 2.dp.toPx()
    drawLine(TextSecondary, Offset(barStartX, baseY), Offset(barStartX + barPx, baseY), strokeWidth = 1.8f)
    drawLine(TextSecondary, Offset(barStartX, baseY - tickH), Offset(barStartX, baseY + 1f), strokeWidth = 1.8f)
    drawLine(TextSecondary, Offset(barStartX + barPx, baseY - tickH), Offset(barStartX + barPx, baseY + 1f), strokeWidth = 1.8f)

    cache.distanceLayouts[chosenKm]?.let { layout ->
        drawText(
            textLayoutResult = layout,
            topLeft = Offset(barStartX + (barPx - layout.size.width) / 2f, baseY - layout.size.height - 3f)
        )
    }
}

/**
 * Draws a sleek curved Небосхил/єТривога-style directional trajectory wake behind the target
 * with smooth alpha fade and animated forward-rippling directional chevrons (`▸`).
 * Zero per-frame Path allocations.
 */
internal fun DrawScope.drawCurvedChevronTrail(
    head: Offset,
    headingDeg: Float,
    color: Color,
    lengthPx: Float,
    curveBendSign: Float = 1f,
    wavePhase: Float = 0f,
    isDashed: Boolean = false
) {
    val rad = Math.toRadians((headingDeg - 90f).toDouble())
    val dirX = cos(rad).toFloat()
    val dirY = sin(rad).toFloat()
    val tail = Offset(head.x - dirX * lengthPx, head.y - dirY * lengthPx)

    val perpX = -dirY
    val perpY = dirX
    val bend = lengthPx * 0.16f * curveBendSign
    val ctrl = Offset(
        x = (tail.x + head.x) * 0.5f + perpX * bend,
        y = (tail.y + head.y) * 0.5f + perpY * bend
    )

    val segments = 10
    var prev = tail
    for (i in 1..segments) {
        val t = i / segments.toFloat()
        val omt = 1f - t
        val next = Offset(
            x = omt * omt * tail.x + 2f * omt * t * ctrl.x + t * t * head.x,
            y = omt * omt * tail.y + 2f * omt * t * ctrl.y + t * t * head.y
        )
        if (isDashed && i % 2 == 0) {
            prev = next
            continue
        }
        val wave = 0.78f + 0.22f * sin(wavePhase * 6.28318f - t * 4.5f)
        val segAlpha = ((t * t) * 0.88f * wave).coerceIn(0f, 0.96f)
        if (!isDashed) {
            drawLine(
                color = color.copy(alpha = segAlpha * 0.32f),
                start = prev,
                end = next,
                strokeWidth = 5.4f,
                cap = StrokeCap.Round
            )
        }
        drawLine(
            color = color.copy(alpha = segAlpha),
            start = prev,
            end = next,
            strokeWidth = if (isDashed) 1.7f else 2.0f,
            cap = StrokeCap.Round
        )
        prev = next
    }

    val chevronTs = floatArrayOf(0.26f, 0.52f, 0.78f)
    for (t in chevronTs) {
        val omt = 1f - t
        val pt = Offset(
            x = omt * omt * tail.x + 2f * omt * t * ctrl.x + t * t * head.x,
            y = omt * omt * tail.y + 2f * omt * t * ctrl.y + t * t * head.y
        )
        val tx = 2f * omt * (ctrl.x - tail.x) + 2f * t * (head.x - ctrl.x)
        val ty = 2f * omt * (ctrl.y - tail.y) + 2f * t * (head.y - ctrl.y)
        val angle = atan2(ty.toDouble(), tx.toDouble())
        val wingLen = 5.6f
        val wingSpread = 0.56
        val leftWing = Offset(
            x = pt.x - (cos(angle - wingSpread) * wingLen).toFloat(),
            y = pt.y - (sin(angle - wingSpread) * wingLen).toFloat()
        )
        val rightWing = Offset(
            x = pt.x - (cos(angle + wingSpread) * wingLen).toFloat(),
            y = pt.y - (sin(angle + wingSpread) * wingLen).toFloat()
        )
        val waveBoost = (0.5f + 0.5f * sin(wavePhase * 6.28318f - t * 6.28318f))
        val chevAlpha = ((0.40f + t * 0.44f) + waveBoost * 0.16f).coerceIn(0f, 1.0f)
        drawLine(
            color = color.copy(alpha = chevAlpha),
            start = leftWing,
            end = pt,
            strokeWidth = 2.15f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color.copy(alpha = chevAlpha),
            start = rightWing,
            end = pt,
            strokeWidth = 2.15f,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Draws an animated parabolic ballistic launch trajectory arc from TEL origin (`from`)
 * to threat target zone (`to`) with a traveling luminous pulse bead.
 */
internal fun DrawScope.drawBallisticLaunchArc(
    from: Offset,
    to: Offset,
    color: Color,
    pulse: Float
) {
    val dx = to.x - from.x
    val dy = to.y - from.y
    val dist = hypot(dx, dy)
    if (dist < 10f) return

    // Arc bows upward (negative Y on screen) proportional to distance for true ballistic loft feel
    val lift = (dist * 0.24f).coerceIn(18f, 92f)
    val ctrl = Offset(
        x = (from.x + to.x) * 0.5f,
        y = min(from.y, to.y) - lift
    )

    val steps = 14
    var prev = from
    for (i in 1..steps) {
        val t = i / steps.toFloat()
        val omt = 1f - t
        val next = Offset(
            x = omt * omt * from.x + 2f * omt * t * ctrl.x + t * t * to.x,
            y = omt * omt * from.y + 2f * omt * t * ctrl.y + t * t * to.y
        )
        // Dashed look cleanly without PathEffect allocations
        if (i % 2 == 1) {
            drawLine(
                color = color.copy(alpha = 0.28f),
                start = prev,
                end = next,
                strokeWidth = 4.6f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = color.copy(alpha = 0.78f),
                start = prev,
                end = next,
                strokeWidth = 1.9f,
                cap = StrokeCap.Round
            )
        }
        prev = next
    }

    // Traveling ballistic pulse bead along arc
    val bt = pulse.coerceIn(0f, 1f)
    val omtB = 1f - bt
    val bead = Offset(
        x = omtB * omtB * from.x + 2f * omtB * bt * ctrl.x + bt * bt * to.x,
        y = omtB * omtB * from.y + 2f * omtB * bt * ctrl.y + bt * bt * to.y
    )
    drawCircle(color = color.copy(alpha = 0.35f), radius = 7.5f, center = bead)
    drawCircle(color = Color(0xFFFFD6DF), radius = 3.2f, center = bead)
}

/**
 * Draws a crisp tactical ballistic TEL (Iskander-style armored launcher vehicle) icon
 * at the launch origin coordinate with elevated missile rail & expanding launch shockwave.
 */
internal fun DrawScope.drawBallisticLauncherVehicle(
    center: Offset,
    headingDeg: Float,
    color: Color,
    pulse: Float,
    scale: Float = 1.0f
) {
    val s = scale.coerceIn(0.85f, 1.45f)
    // Shockwave launch rings
    val ring1R = (13f + pulse * 17f) * s
    drawCircle(
        color = color.copy(alpha = (1f - pulse) * 0.48f),
        radius = ring1R,
        center = center,
        style = Stroke(width = 1.8f)
    )
    drawCircle(
        color = Color(0xEB15171D),
        radius = 12.5f * s,
        center = center
    )
    drawCircle(
        color = color.copy(alpha = 0.85f),
        radius = 12.5f * s,
        center = center,
        style = Stroke(width = 1.5f)
    )

    // Face chassis left or right toward target bearing
    val facingRight = headingDeg in 0f..180f
    val dir = if (facingRight) 1f else -1f

    // Truck lower chassis + cab silhouette
    val cx = center.x
    val cy = center.y + 3.2f * s
    drawRoundRect(
        color = Color(0xFF94A3B8),
        topLeft = Offset(cx - 8.5f * s, cy - 3.2f * s),
        size = Size(17f * s, 4.0f * s),
        cornerRadius = CornerRadius(1.5f * s, 1.5f * s)
    )
    // Armored cab at front
    val cabX = if (facingRight) cx + 4.0f * s else cx - 8.5f * s
    drawRoundRect(
        color = Color(0xFFCBD5E1),
        topLeft = Offset(cabX, cy - 6.6f * s),
        size = Size(4.6f * s, 4.0f * s),
        cornerRadius = CornerRadius(1.2f * s, 1.2f * s)
    )
    // Four heavy axle wheels
    val wheelOffsets = floatArrayOf(-6.2f, -2.0f, 2.2f, 6.4f)
    for (wx in wheelOffsets) {
        drawCircle(
            color = Color(0xFF0B0D11),
            radius = 1.75f * s,
            center = Offset(cx + wx * s, cy + 1.6f * s)
        )
        drawCircle(
            color = Color(0xFF64748B),
            radius = 0.85f * s,
            center = Offset(cx + wx * s, cy + 1.6f * s)
        )
    }

    // Elevated tactical ballistic missile rail angled up at ~42 degrees toward firing direction
    val railBase = Offset(cx - 4.0f * dir * s, cy - 3.2f * s)
    val railTip = Offset(cx + 6.5f * dir * s, cy - 11.8f * s)
    drawLine(
        color = Color(0xFFE2E8F0),
        start = railBase,
        end = railTip,
        strokeWidth = 3.2f * s,
        cap = StrokeCap.Round
    )
    // Red warhead tip + launch flash
    drawCircle(
        color = color,
        radius = 2.4f * s,
        center = railTip
    )
    drawCircle(
        color = color.copy(alpha = 0.45f + 0.4f * sin(pulse * 6.28318f)),
        radius = 4.2f * s,
        center = railTip
    )
}

internal fun DrawScope.drawTrajectoryVector(
    origin: Offset,
    headingDeg: Float,
    color: Color,
    lengthPx: Float
) {
    val rad = Math.toRadians((headingDeg - 90f).toDouble())
    val end = Offset(
        origin.x + (cos(rad) * lengthPx).toFloat(),
        origin.y + (sin(rad) * lengthPx).toFloat()
    )
    drawLine(
        color = color.copy(alpha = 0.42f),
        start = origin,
        end = end,
        strokeWidth = 1.6f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
    )
    val headSize = 7.0f
    val left = Offset(
        end.x - (cos(rad - 0.48) * headSize).toFloat(),
        end.y - (sin(rad - 0.48) * headSize).toFloat()
    )
    val right = Offset(
        end.x - (cos(rad + 0.48) * headSize).toFloat(),
        end.y - (sin(rad + 0.48) * headSize).toFloat()
    )
    drawLine(color.copy(alpha = 0.72f), end, left, strokeWidth = 1.8f, cap = StrokeCap.Round)
    drawLine(color.copy(alpha = 0.72f), end, right, strokeWidth = 1.8f, cap = StrokeCap.Round)
}

/**
 * Draws a forward projected flight corridor & animated intercept pulse ahead of moving targets
 * without allocating any Path/PathEffect objects per frame.
 */
internal fun DrawScope.drawForwardInterceptBeam(
    origin: Offset,
    headingDeg: Float,
    color: Color,
    beamLenPx: Float,
    isFastThreat: Boolean,
    pulse: Float
) {
    val rad = Math.toRadians((headingDeg - 90f).toDouble())
    val dirX = cos(rad).toFloat()
    val dirY = sin(rad).toFloat()
    val end = Offset(origin.x + dirX * beamLenPx, origin.y + dirY * beamLenPx)

    // Subtle divergent intercept cone edges
    val spread = if (isFastThreat) 0.13 else 0.20
    val leftConeEnd = Offset(
        x = origin.x + (cos(rad - spread) * beamLenPx * 0.85f).toFloat(),
        y = origin.y + (sin(rad - spread) * beamLenPx * 0.85f).toFloat()
    )
    val rightConeEnd = Offset(
        x = origin.x + (cos(rad + spread) * beamLenPx * 0.85f).toFloat(),
        y = origin.y + (sin(rad + spread) * beamLenPx * 0.85f).toFloat()
    )
    drawLine(color = color.copy(alpha = 0.17f), start = origin, end = leftConeEnd, strokeWidth = 1.1f)
    drawLine(color = color.copy(alpha = 0.17f), start = origin, end = rightConeEnd, strokeWidth = 1.1f)

    // Dashed projected axis
    val segments = 8
    for (i in 0 until segments step 2) {
        val t0 = i / segments.toFloat()
        val t1 = ((i + 1.15f) / segments.toFloat()).coerceAtMost(1f)
        val p0 = Offset(origin.x + dirX * beamLenPx * t0, origin.y + dirY * beamLenPx * t0)
        val p1 = Offset(origin.x + dirX * beamLenPx * t1, origin.y + dirY * beamLenPx * t1)
        val alpha = ((1f - t0 * 0.62f) * 0.68f).coerceIn(0.20f, 0.74f)
        drawLine(color = color.copy(alpha = alpha), start = p0, end = p1, strokeWidth = 1.55f, cap = StrokeCap.Round)
    }

    // Animated traveling intercept bead + terminal dot
    val beadDist = beamLenPx * pulse.coerceIn(0.08f, 0.96f)
    val bead = Offset(origin.x + dirX * beadDist, origin.y + dirY * beadDist)
    drawCircle(color = color.copy(alpha = (1f - pulse) * 0.72f), radius = 2.6f, center = bead)
    drawCircle(color = color.copy(alpha = 0.52f), radius = 2.1f, center = end)
}

/**
 * Precision Swiss-watch optical targeting reticle around the tapped threat.
 */
internal fun DrawScope.drawSelectedTargetReticle(
    center: Offset,
    color: Color,
    pulse: Float,
    scale: Float = 1.0f
) {
    val r = (23f + sin(pulse * 6.28318f) * 2.2f) * scale.coerceIn(0.9f, 1.35f)
    val tick = 5.5f
    // Subtle dark backing ring + precision glowing reticle corners
    drawCircle(
        color = Color(0x660B0D12),
        radius = r,
        center = center,
        style = Stroke(width = 3.2f)
    )
    drawCircle(
        color = color.copy(alpha = 0.45f),
        radius = r,
        center = center,
        style = Stroke(width = 1.1f)
    )
    val b = r * 0.92f
    val seg = 7.5f
    val c = color.copy(alpha = 0.96f)
    // Top-Left corner bracket
    drawLine(c, Offset(center.x - b, center.y - b + seg), Offset(center.x - b, center.y - b), strokeWidth = 2.0f, cap = StrokeCap.Round)
    drawLine(c, Offset(center.x - b, center.y - b), Offset(center.x - b + seg, center.y - b), strokeWidth = 2.0f, cap = StrokeCap.Round)
    // Top-Right
    drawLine(c, Offset(center.x + b - seg, center.y - b), Offset(center.x + b, center.y - b), strokeWidth = 2.0f, cap = StrokeCap.Round)
    drawLine(c, Offset(center.x + b, center.y - b), Offset(center.x + b, center.y - b + seg), strokeWidth = 2.0f, cap = StrokeCap.Round)
    // Bottom-Left
    drawLine(c, Offset(center.x - b, center.y + b - seg), Offset(center.x - b, center.y + b), strokeWidth = 2.0f, cap = StrokeCap.Round)
    drawLine(c, Offset(center.x - b, center.y + b), Offset(center.x - b + seg, center.y + b), strokeWidth = 2.0f, cap = StrokeCap.Round)
    // Bottom-Right
    drawLine(c, Offset(center.x + b - seg, center.y + b), Offset(center.x + b, center.y + b), strokeWidth = 2.0f, cap = StrokeCap.Round)
    drawLine(c, Offset(center.x + b, center.y + b), Offset(center.x + b, center.y + b - seg), strokeWidth = 2.0f, cap = StrokeCap.Round)
    // Cardinal vernier ticks
    drawLine(c.copy(alpha = 0.72f), Offset(center.x, center.y - r - 3f), Offset(center.x, center.y - r + tick), strokeWidth = 1.4f)
    drawLine(c.copy(alpha = 0.72f), Offset(center.x, center.y + r - tick), Offset(center.x, center.y + r + 3f), strokeWidth = 1.4f)
    drawLine(c.copy(alpha = 0.72f), Offset(center.x - r - 3f, center.y), Offset(center.x - r + tick, center.y), strokeWidth = 1.4f)
    drawLine(c.copy(alpha = 0.72f), Offset(center.x + r - tick, center.y), Offset(center.x + r + 3f, center.y), strokeWidth = 1.4f)
}

/**
 * Draws crisp outlined target silhouettes (delta-wing Shahed drone,
 * swept-fin missile, CAB diamond) with optional light-map white contrast halo.
 */
internal fun DrawScope.drawTargetGlyph(
    center: Offset,
    threatType: ThreatType,
    headingDeg: Float,
    color: Color,
    scale: Float = 1.0f,
    alpha: Float = 1.0f,
    isLightMap: Boolean = false,
    isUnconfirmed: Boolean = false,
    dashedStrokeEffect: PathEffect? = null
) {
    val s = scale.coerceIn(0.85f, 2.1f)
    val a = alpha.coerceIn(0.15f, 1f)
    val outlineColor = Color(0xFF0E0F13).copy(alpha = a)
    val haloColor = Color(0xECFFFFFF).copy(alpha = a)
    val fillColor = if (isUnconfirmed) color.copy(alpha = a * 0.55f) else color.copy(alpha = a)

    if (isUnconfirmed && dashedStrokeEffect != null) {
        drawCircle(
            color = color.copy(alpha = a * 0.78f),
            radius = 15.5f * s,
            center = center,
            style = Stroke(width = 1.6f, pathEffect = dashedStrokeEffect)
        )
    }

    rotate(degrees = headingDeg, pivot = center) {
        when (threatType) {
            ThreatType.UAV, ThreatType.RECON_DRONE -> {
                val delta = Path().apply {
                    moveTo(center.x, center.y - 11.5f * s)
                    lineTo(center.x + 10.5f * s, center.y + 6.5f * s)
                    lineTo(center.x + 2.2f * s, center.y + 5.2f * s)
                    lineTo(center.x, center.y + 8.6f * s)
                    lineTo(center.x - 2.2f * s, center.y + 5.2f * s)
                    lineTo(center.x - 10.5f * s, center.y + 6.5f * s)
                    close()
                }
                if (isLightMap) {
                    drawPath(
                        path = delta,
                        color = haloColor,
                        style = Stroke(width = 5.4f * s, join = StrokeJoin.Round, cap = StrokeCap.Round)
                    )
                }
                drawPath(
                    path = delta,
                    color = outlineColor,
                    style = Stroke(width = 3.2f * s, join = StrokeJoin.Round, cap = StrokeCap.Round)
                )
                drawPath(path = delta, color = fillColor)
                if (isUnconfirmed && dashedStrokeEffect != null) {
                    drawPath(
                        path = delta,
                        color = color.copy(alpha = a),
                        style = Stroke(width = 1.8f, pathEffect = dashedStrokeEffect)
                    )
                }
                drawLine(
                    color = Color(0x8816171C).copy(alpha = a * 0.6f),
                    start = Offset(center.x, center.y - 7.5f * s),
                    end = Offset(center.x, center.y + 5.0f * s),
                    strokeWidth = 1.2f * s,
                    cap = StrokeCap.Round
                )
            }
            ThreatType.CRUISE_MISSILE, ThreatType.BALLISTIC -> {
                val missile = Path().apply {
                    moveTo(center.x, center.y - 13.0f * s)
                    lineTo(center.x + 3.2f * s, center.y - 6.0f * s)
                    lineTo(center.x + 3.5f * s, center.y + 3.2f * s)
                    lineTo(center.x + 7.2f * s, center.y + 8.2f * s)
                    lineTo(center.x + 2.5f * s, center.y + 7.2f * s)
                    lineTo(center.x + 1.8f * s, center.y + 10.2f * s)
                    lineTo(center.x - 1.8f * s, center.y + 10.2f * s)
                    lineTo(center.x - 2.5f * s, center.y + 7.2f * s)
                    lineTo(center.x - 7.2f * s, center.y + 8.2f * s)
                    lineTo(center.x - 3.5f * s, center.y + 3.2f * s)
                    lineTo(center.x - 3.2f * s, center.y - 6.0f * s)
                    close()
                }
                if (isLightMap) {
                    drawPath(
                        path = missile,
                        color = haloColor,
                        style = Stroke(width = 5.6f * s, join = StrokeJoin.Round, cap = StrokeCap.Round)
                    )
                }
                drawPath(
                    path = missile,
                    color = outlineColor,
                    style = Stroke(width = 3.4f * s, join = StrokeJoin.Round, cap = StrokeCap.Round)
                )
                drawPath(path = missile, color = fillColor)
                if (isUnconfirmed && dashedStrokeEffect != null) {
                    drawPath(
                        path = missile,
                        color = color.copy(alpha = a),
                        style = Stroke(width = 1.8f, pathEffect = dashedStrokeEffect)
                    )
                }
                drawLine(
                    color = Color(0xDDFFFFFF).copy(alpha = a * 0.9f),
                    start = Offset(center.x - 2.4f * s, center.y + 1.8f * s),
                    end = Offset(center.x + 2.4f * s, center.y + 1.8f * s),
                    strokeWidth = 1.5f * s
                )
                drawLine(
                    color = Color(0x99FFFFFF).copy(alpha = a * 0.7f),
                    start = Offset(center.x - 2.0f * s, center.y - 2.5f * s),
                    end = Offset(center.x + 2.0f * s, center.y - 2.5f * s),
                    strokeWidth = 1.1f * s
                )
            }
            ThreatType.CAB_GLIDE_BOMB -> {
                val cab = Path().apply {
                    moveTo(center.x, center.y - 9.5f * s)
                    lineTo(center.x + 8.5f * s, center.y)
                    lineTo(center.x, center.y + 9.5f * s)
                    lineTo(center.x - 8.5f * s, center.y)
                    close()
                }
                if (isLightMap) {
                    drawPath(
                        path = cab,
                        color = haloColor,
                        style = Stroke(width = 5.0f * s, join = StrokeJoin.Round)
                    )
                }
                drawPath(
                    path = cab,
                    color = outlineColor,
                    style = Stroke(width = 3.2f * s, join = StrokeJoin.Round)
                )
                drawPath(path = cab, color = fillColor)
            }
            else -> {
                if (isLightMap) {
                    drawCircle(color = haloColor, radius = 9.0f * s, center = center)
                }
                drawCircle(color = outlineColor, radius = 7.4f * s, center = center)
                drawCircle(color = fillColor, radius = 5.6f * s, center = center)
            }
        }
    }
}

internal fun DrawScope.drawSavedPlacePin(
    center: Offset,
    labelLayout: TextLayoutResult?,
    accent: Color = RadarCyan
) {
    drawCircle(color = RadarDeepBg.copy(alpha = 0.90f), radius = 6.2f, center = center)
    drawCircle(color = accent, radius = 6.2f, center = center, style = Stroke(width = 1.8f))
    drawCircle(color = accent, radius = 2.6f, center = center)
    if (labelLayout != null) {
        drawCachedPillTag(
            layout = labelLayout,
            anchor = center + Offset(0f, -15f),
            accentColor = accent,
            scale = 0.86f
        )
    }
}

internal fun DrawScope.drawClusterBadge(
    center: Offset,
    layout: TextLayoutResult,
    scale: Float = 1.0f
) {
    val r = 10.5f * scale.coerceIn(0.85f, 1.25f)
    drawCircle(color = Color(0xF5191B22), radius = r, center = center)
    drawCircle(
        color = Color(0xFF5D6372),
        radius = r,
        center = center,
        style = Stroke(width = 1.4f)
    )
    drawPreMeasuredCenteredLabel(layout = layout, center = center, color = TextPrimary)
}

internal fun DrawScope.drawPreMeasuredCenteredLabel(
    layout: TextLayoutResult,
    center: Offset,
    color: Color? = null
) {
    val topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f)
    if (color != null) {
        drawText(textLayoutResult = layout, color = color, topLeft = topLeft)
    } else {
        drawText(textLayoutResult = layout, topLeft = topLeft)
    }
}

internal fun DrawScope.drawCachedPillTag(
    layout: TextLayoutResult,
    anchor: Offset,
    accentColor: Color,
    scale: Float = 1.0f
) {
    val padH = 6.5f * scale
    val padV = 2.8f * scale
    val dotSpace = 7f * scale
    val w = layout.size.width + padH * 2 + dotSpace
    val h = layout.size.height + padV * 2
    val topLeft = Offset(anchor.x - w / 2f, anchor.y - h / 2f)
    drawRoundRect(
        color = Color(0xEB15171D),
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = CornerRadius(8f, 8f)
    )
    drawRoundRect(
        color = accentColor.copy(alpha = 0.78f),
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = CornerRadius(8f, 8f),
        style = Stroke(width = 1.15f)
    )
    drawCircle(
        color = accentColor,
        radius = 2.5f * scale,
        center = Offset(topLeft.x + padH + 1.5f * scale, topLeft.y + h / 2f)
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(topLeft.x + padH + dotSpace, topLeft.y + padV)
    )
}

/**
 * Draws a crisp 5-pointed gold/yellow star marking an oblast center (or Kyiv),
 * matching high-contrast black/white tactical monitoring cartography.
 */
internal fun DrawScope.drawGoldOblastStar(
    center: Offset,
    outerRadius: Float,
    starColor: Color
) {
    val innerRadius = outerRadius * 0.44f
    val path = Path()
    for (i in 0 until 10) {
        val angleRad = Math.toRadians((i * 36.0) - 90.0)
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val x = center.x + (kotlin.math.cos(angleRad) * r).toFloat()
        val y = center.y + (kotlin.math.sin(angleRad) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    // Subtle dark backing halo so the star pops over bright white border intersections
    drawPath(
        path = path,
        color = Color(0xCC000000),
        style = Stroke(width = 2.6f, join = StrokeJoin.Round)
    )
    drawPath(path = path, color = starColor)
}

internal fun containsPlanar(poly: List<Offset>, bounds: Rect, pt: Offset): Boolean {
    if (poly.size < 3 || !bounds.contains(pt)) return false
    var inside = false
    var j = poly.lastIndex
    for (i in poly.indices) {
        val pi = poly[i]
        val pj = poly[j]
        val intersect = ((pi.y > pt.y) != (pj.y > pt.y)) &&
            (pt.x < (pj.x - pi.x) * (pt.y - pi.y) / ((pj.y - pi.y) + 1e-6f) + pi.x)
        if (intersect) inside = !inside
        j = i
    }
    return inside
}

internal fun containsAnyPlanar(rings: List<List<Offset>>, bounds: Rect, pt: Offset): Boolean {
    if (rings.isEmpty() || !bounds.contains(pt)) return false
    return rings.any { ring ->
        if (ring.size < 3) return@any false
        var inside = false
        var j = ring.lastIndex
        for (i in ring.indices) {
            val pi = ring[i]
            val pj = ring[j]
            val intersect = ((pi.y > pt.y) != (pj.y > pt.y)) &&
                (pt.x < (pj.x - pi.x) * (pt.y - pi.y) / ((pj.y - pi.y) + 1e-6f) + pi.x)
            if (intersect) inside = !inside
            j = i
        }
        inside
    }
}

internal fun isInsideCanvas(pt: Offset, size: Size, margin: Float = 30f): Boolean {
    return pt.x in -margin..(size.width + margin) && pt.y in -margin..(size.height + margin)
}

internal fun speedToTrailColor(speedKmh: Int, fallbackColor: Color): Color = when {
    speedKmh <= 0 -> fallbackColor
    speedKmh < 160 -> Color(0xFF2DD4BF)
    speedKmh < 320 -> Color(0xFFF59E0B)
    speedKmh < 800 -> Color(0xFFFB7185)
    else -> Color(0xFFF43F5E)
}

internal fun lerpAngleDegrees(fromDeg: Float, toDeg: Float, t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    var diff = ((toDeg - fromDeg) % 360f + 540f) % 360f - 180f
    if (diff < -180f) diff += 360f
    return ((fromDeg + diff * c) % 360f + 360f) % 360f
}

internal fun easeOutCubic(t: Float): Float {
    val inv = 1f - t.coerceIn(0f, 1f)
    return 1f - inv * inv * inv
}

internal fun DrawScope.drawDashedLastSegment(
    prevPoint: Offset,
    latestPoint: Offset,
    color: Color,
    alpha: Float = 0.80f
) {
    val dist = hypot(latestPoint.x - prevPoint.x, latestPoint.y - prevPoint.y)
    if (dist < 6f) return
    val steps = (dist / 9f).toInt().coerceIn(4, 24)
    val a = alpha.coerceIn(0.15f, 1f)
    for (i in 0 until steps step 2) {
        val t0 = i / steps.toFloat()
        val t1 = ((i + 1f) / steps.toFloat()).coerceAtMost(1f)
        val p0 = Offset(
            prevPoint.x + (latestPoint.x - prevPoint.x) * t0,
            prevPoint.y + (latestPoint.y - prevPoint.y) * t0
        )
        val p1 = Offset(
            prevPoint.x + (latestPoint.x - prevPoint.x) * t1,
            prevPoint.y + (latestPoint.y - prevPoint.y) * t1
        )
        drawLine(
            color = color.copy(alpha = a),
            start = p0,
            end = p1,
            strokeWidth = 1.65f,
            cap = StrokeCap.Round
        )
    }
    // Small anchor node at previous reported coordinate
    drawCircle(color = RadarDeepBg.copy(alpha = a), radius = 3.0f, center = prevPoint)
    drawCircle(
        color = color.copy(alpha = a),
        radius = 3.0f,
        center = prevPoint,
        style = Stroke(width = 1.25f)
    )
}

internal fun DrawScope.drawLatestPointPulseRing(
    center: Offset,
    color: Color,
    pulse: Float,
    scale: Float = 1f,
    alpha: Float = 1f
) {
    val s = scale.coerceIn(0.85f, 1.4f)
    val a = alpha.coerceIn(0.15f, 1f)
    val r1 = (8f + pulse * 17f) * s
    val r2 = (6f + ((pulse + 0.5f) % 1f) * 14f) * s
    drawCircle(
        color = color.copy(alpha = (1f - pulse) * 0.62f * a),
        radius = r1,
        center = center,
        style = Stroke(width = 1.8f)
    )
    drawCircle(
        color = color.copy(alpha = (1f - ((pulse + 0.5f) % 1f)) * 0.36f * a),
        radius = r2,
        center = center,
        style = Stroke(width = 1.2f)
    )
}

internal fun DrawScope.drawDestinationArrivalPulse(
    destCenter: Offset,
    color: Color,
    revealT: Float
) {
    val t = revealT.coerceIn(0f, 1f)
    if (t <= 0.01f) return
    val r = (4f + t * 9f)
    drawCircle(
        color = color.copy(alpha = (1f - t * 0.65f) * 0.78f),
        radius = r,
        center = destCenter,
        style = Stroke(width = 1.7f)
    )
    drawCircle(
        color = color.copy(alpha = t * 0.92f),
        radius = 3.2f,
        center = destCenter
    )
}

internal fun DrawScope.drawGroupHalo(
    center: Offset,
    color: Color,
    scale: Float,
    pulse: Float,
    alpha: Float = 1f
) {
    val s = scale.coerceIn(0.85f, 1.45f)
    val a = alpha.coerceIn(0.2f, 1f)
    val outerR = (17.5f + sin(pulse * 6.28318f) * 1.6f) * s
    drawCircle(
        color = color.copy(alpha = 0.28f * a),
        radius = outerR,
        center = center,
        style = Stroke(width = 2.6f)
    )
    drawCircle(
        color = color.copy(alpha = 0.52f * a),
        radius = 13.8f * s,
        center = center,
        style = Stroke(width = 1.25f)
    )
}

internal fun DrawScope.drawFallingEmberEffect(
    center: Offset,
    pulse: Float,
    scale: Float,
    alpha: Float
) {
    val s = scale.coerceIn(0.85f, 1.4f)
    val a = alpha.coerceIn(0.2f, 1f)
    val phase = pulse % 1f
    val ember1 = Offset(center.x - 4f * s, center.y + (4f + phase * 10f) * s)
    val ember2 = Offset(center.x + 5f * s, center.y + (7f + ((phase + 0.4f) % 1f) * 11f) * s)
    drawLine(
        color = Color(0xFFFF6B35).copy(alpha = 0.85f * a),
        start = Offset(center.x, center.y - 3f * s),
        end = Offset(center.x, center.y + 13f * s),
        strokeWidth = 2.1f,
        cap = StrokeCap.Round
    )
    drawCircle(color = Color(0xFFFBBF24).copy(alpha = (1f - phase) * a), radius = 2.6f * s, center = ember1)
    drawCircle(color = Color(0xFFFB7185).copy(alpha = (1f - phase) * a), radius = 2.2f * s, center = ember2)
}

internal fun DrawScope.drawTacticalEventMarkerOnMap(
    center: Offset,
    kind: com.example.data.model.TacticalEventKind,
    lifeRatio: Float,
    pulse: Float,
    labelLayout: TextLayoutResult?
) {
    val fade = lifeRatio.coerceIn(0.12f, 1f)
    when (kind) {
        com.example.data.model.TacticalEventKind.DOWNED -> {
            val green = Color(0xFF34D399)
            val rot = pulse * 180f
            rotate(degrees = rot, pivot = center) {
                drawCircle(
                    color = green.copy(alpha = 0.52f * fade),
                    radius = 13.5f,
                    center = center,
                    style = Stroke(width = 1.5f)
                )
            }
            val cr = 7.2f
            drawLine(green.copy(alpha = 0.94f * fade), Offset(center.x - cr, center.y - cr), Offset(center.x + cr, center.y + cr), strokeWidth = 2.2f, cap = StrokeCap.Round)
            drawLine(green.copy(alpha = 0.94f * fade), Offset(center.x + cr, center.y - cr), Offset(center.x - cr, center.y + cr), strokeWidth = 2.2f, cap = StrokeCap.Round)
            if (labelLayout != null) {
                drawCachedPillTag(labelLayout, center + Offset(0f, -20f), green, scale = 0.82f)
            }
        }
        com.example.data.model.TacticalEventKind.AIR_DEFENSE_WORK -> {
            val cyan = Color(0xFF38BDF8)
            val waveR = 9f + pulse * 19f
            drawCircle(
                color = cyan.copy(alpha = (1f - pulse) * 0.72f * fade),
                radius = waveR,
                center = center,
                style = Stroke(width = 1.9f)
            )
            // Ascending AA tracer rays
            val angles = floatArrayOf(-120f, -90f, -60f)
            for (deg in angles) {
                val rad = Math.toRadians(deg.toDouble())
                val len = 10f + pulse * 14f
                val endPt = Offset(center.x + (cos(rad) * len).toFloat(), center.y + (sin(rad) * len).toFloat())
                drawLine(
                    color = cyan.copy(alpha = 0.88f * fade),
                    start = center,
                    end = endPt,
                    strokeWidth = 1.8f,
                    cap = StrokeCap.Round
                )
                drawCircle(color = Color(0xFFE0F2FE).copy(alpha = fade), radius = 1.8f, center = endPt)
            }
            drawCircle(color = cyan.copy(alpha = fade), radius = 3.5f, center = center)
            if (labelLayout != null) {
                drawCachedPillTag(labelLayout, center + Offset(0f, 21f), cyan, scale = 0.82f)
            }
        }
        com.example.data.model.TacticalEventKind.EXPLOSION_IMPACT -> {
            val hotRed = Color(0xFFF43F5E)
            val emberOrange = Color(0xFFFB923C)
            val rOuter = 11f + pulse * 24f
            drawCircle(
                color = hotRed.copy(alpha = (1f - pulse) * 0.78f * fade),
                radius = rOuter,
                center = center,
                style = Stroke(width = 2.4f)
            )
            drawCircle(
                color = emberOrange.copy(alpha = 0.42f * fade),
                radius = 12f,
                center = center
            )
            // 8 starburst spikes
            for (i in 0 until 8) {
                val rad = Math.toRadians((i * 45 + pulse * 22f).toDouble())
                val spike = Offset(center.x + (cos(rad) * 14f).toFloat(), center.y + (sin(rad) * 14f).toFloat())
                drawLine(
                    color = Color(0xFFFDE047).copy(alpha = 0.90f * fade),
                    start = center,
                    end = spike,
                    strokeWidth = 1.7f,
                    cap = StrokeCap.Round
                )
            }
            drawCircle(color = Color(0xFFFFFFFF).copy(alpha = 0.95f * fade), radius = 4.0f, center = center)
            if (labelLayout != null) {
                drawCachedPillTag(labelLayout, center + Offset(0f, -22f), hotRed, scale = 0.84f)
            }
        }
        com.example.data.model.TacticalEventKind.FALLING_IMPACT -> {
            val amber = Color(0xFFF59E0B)
            val rDrop = 8f + pulse * 15f
            drawCircle(
                color = amber.copy(alpha = (1f - pulse) * 0.65f * fade),
                radius = rDrop,
                center = center,
                style = Stroke(width = 1.7f)
            )
            drawLine(
                color = Color(0xFFFB7185).copy(alpha = 0.90f * fade),
                start = Offset(center.x - 5f, center.y - 12f),
                end = Offset(center.x + 2f, center.y + 4f),
                strokeWidth = 2.2f,
                cap = StrokeCap.Round
            )
            drawCircle(color = amber.copy(alpha = fade), radius = 4.2f, center = center)
            if (labelLayout != null) {
                drawCachedPillTag(labelLayout, center + Offset(0f, 20f), amber, scale = 0.82f)
            }
        }
        com.example.data.model.TacticalEventKind.LAUNCH_TAKEOFF -> {
            val flare = Color(0xFFFB923C)
            val r = 9f + pulse * 14f
            drawCircle(
                color = flare.copy(alpha = (1f - pulse) * 0.72f * fade),
                radius = r,
                center = center,
                style = Stroke(width = 1.8f)
            )
            drawLine(flare.copy(alpha = fade), Offset(center.x - 6f, center.y + 3f), Offset(center.x, center.y - 7f), strokeWidth = 2.4f, cap = StrokeCap.Round)
            drawLine(flare.copy(alpha = fade), Offset(center.x + 6f, center.y + 3f), Offset(center.x, center.y - 7f), strokeWidth = 2.4f, cap = StrokeCap.Round)
            drawCircle(color = Color.White.copy(alpha = fade), radius = 2.6f, center = center + Offset(0f, 3f))
            if (labelLayout != null) {
                drawCachedPillTag(labelLayout, center + Offset(0f, -20f), flare, scale = 0.80f)
            }
        }
    }
}

internal fun DrawScope.drawHeatmapOverlay(
    planarPoints: List<Pair<Offset, com.example.data.model.HeatmapPoint>>,
    invScale: Float
) {
    if (planarPoints.isEmpty()) return
    val baseRadius = 18f * invScale
    for ((center, hp) in planarPoints) {
        val t = hp.intensity.coerceIn(0.08f, 1.0f)
        val r = baseRadius * (0.65f + t * 1.15f)
        val coreColor = when {
            t >= 0.72f -> Color(0xFFEF4444).copy(alpha = 0.56f * t)
            t >= 0.42f -> Color(0xFFF59E0B).copy(alpha = 0.48f * t)
            else -> Color(0xFF10B981).copy(alpha = 0.36f * t)
        }
        val midColor = coreColor.copy(alpha = coreColor.alpha * 0.45f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(coreColor, midColor, Color.Transparent),
                center = center,
                radius = r
            ),
            radius = r,
            center = center
        )
    }
}

internal fun DrawScope.drawUncertaintyCircle(
    center: Offset,
    radiusPx: Float,
    color: Color,
    dashEffect: PathEffect,
    alpha: Float = 0.65f
) {
    if (radiusPx < 10f || radiusPx > size.maxDimension * 0.85f) return
    val a = alpha.coerceIn(0.15f, 0.9f)
    drawCircle(
        color = color.copy(alpha = 0.06f * a),
        radius = radiusPx,
        center = center
    )
    drawCircle(
        color = color.copy(alpha = 0.50f * a),
        radius = radiusPx,
        center = center,
        style = Stroke(width = 1.3f, pathEffect = dashEffect)
    )
}

internal fun DrawScope.drawHighwaysLayer(
    highwayPaths: List<Pair<String, Path>>,
    invScale: Float,
    isVirazh: Boolean
) {
    if (highwayPaths.isEmpty()) return
    val haloColor = if (isVirazh) Color(0x3D14532D) else Color(0x401E293B)
    val roadColor = if (isVirazh) Color(0x9E4ADE80) else Color(0x9E38BDF8)
    for ((_, roadPath) in highwayPaths) {
        drawPath(
            path = roadPath,
            color = haloColor,
            style = Stroke(width = 3.2f * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = roadPath,
            color = roadColor,
            style = Stroke(width = 1.35f * invScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

internal fun DrawScope.drawApproachCorridorsLayer(
    corridors: List<CorridorStat>,
    kyivScreen: Offset,
    pxPerKm: Float,
    isVirazh: Boolean,
    dashEffect: PathEffect,
    getLabelLayout: (String) -> TextLayoutResult
) {
    if (corridors.isEmpty() || pxPerKm <= 0.04f) return
    val maxShare = corridors.maxOfOrNull { it.sharePercent }?.coerceAtLeast(1) ?: 1
    val rayColor = if (isVirazh) Color(0xFF34D399) else Color(0xFFFB923C)
    for (stat in corridors.take(6)) {
        val ratio = (stat.sharePercent.toFloat() / maxShare.toFloat()).coerceIn(0.25f, 1f)
        val distKm = 65f + ratio * 95f
        val rad = Math.toRadians((stat.azimuthDegrees - 90f).toDouble())
        val startOffset = Offset(
            x = kyivScreen.x + (cos(rad) * (distKm * pxPerKm)).toFloat(),
            y = kyivScreen.y + (sin(rad) * (distKm * pxPerKm)).toFloat()
        )
        val endOffset = Offset(
            x = kyivScreen.x + (cos(rad) * (18f * pxPerKm)).toFloat(),
            y = kyivScreen.y + (sin(rad) * (18f * pxPerKm)).toFloat()
        )
        if (!isInsideCanvas(startOffset, size, 120f) && !isInsideCanvas(endOffset, size, 120f)) continue
        drawLine(
            color = rayColor.copy(alpha = 0.25f + ratio * 0.35f),
            start = startOffset,
            end = endOffset,
            strokeWidth = 2.0f + ratio * 2.5f,
            cap = StrokeCap.Round,
            pathEffect = dashEffect
        )
        val lbl = getLabelLayout("${stat.sectorLabel} ${stat.sharePercent}%")
        drawCachedPillTag(
            layout = lbl,
            anchor = startOffset,
            accentColor = rayColor,
            scale = 0.80f
        )
    }
}

internal fun DrawScope.drawShelterMarker(
    center: Offset,
    isSelected: Boolean,
    isOfficialSource: Boolean,
    scale: Float
) {
    val s = scale.coerceIn(0.8f, 1.35f)
    val baseRadius = (if (isSelected) 9.5f else 6.8f) * s
    val accent = if (isOfficialSource) RadarCyan else RadarGreen

    if (isSelected) {
        drawCircle(
            color = accent.copy(alpha = 0.24f),
            radius = baseRadius * 1.8f,
            center = center
        )
        drawCircle(
            color = RadarAmber,
            radius = baseRadius * 1.35f,
            center = center,
            style = Stroke(width = 1.8f)
        )
    }

    drawCircle(
        color = RadarDeepBg.copy(alpha = 0.94f),
        radius = baseRadius,
        center = center
    )
    drawCircle(
        color = accent,
        radius = baseRadius,
        center = center,
        style = Stroke(width = if (isSelected) 2.2f else 1.6f)
    )

    val r = baseRadius * 0.48f
    val roofPath = Path().apply {
        moveTo(center.x - r, center.y + r * 0.15f)
        lineTo(center.x, center.y - r * 0.78f)
        lineTo(center.x + r, center.y + r * 0.15f)
        lineTo(center.x + r * 0.7f, center.y + r * 0.72f)
        lineTo(center.x - r * 0.7f, center.y + r * 0.72f)
        close()
    }
    drawPath(
        path = roofPath,
        color = accent.copy(alpha = 0.92f)
    )
}

/**
 * Large crisp directional arrow drawn from an oblast edge inward for general-direction
 * reports (e.g. "У напрямку Київщини з півночі") instead of placing a fake city dot.
 */
internal fun DrawScope.drawDirectionOnlyArrow(
    center: Offset,
    headingDeg: Float,
    color: Color,
    pulse: Float,
    scale: Float
) {
    val s = scale.coerceIn(0.85f, 1.55f)
    val len = 34f * s
    val head = 13f * s
    val shift = (pulse * 6f - 3f) * s

    rotate(degrees = headingDeg, pivot = center) {
        val tailY = center.y + len * 0.55f - shift
        val tipY = center.y - len * 0.55f - shift

        // Soft outer contrast glow for night/light map readability
        drawLine(
            color = Color.Black.copy(alpha = 0.45f),
            start = Offset(center.x, tailY),
            end = Offset(center.x, tipY),
            strokeWidth = 7.5f * s,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color.copy(alpha = 0.94f),
            start = Offset(center.x, tailY),
            end = Offset(center.x, tipY),
            strokeWidth = 4.2f * s,
            cap = StrokeCap.Round
        )
        // Bold arrowhead chevron
        val arrowPath = Path().apply {
            moveTo(center.x - head, tipY + head * 1.15f)
            lineTo(center.x, tipY)
            lineTo(center.x + head, tipY + head * 1.15f)
        }
        drawPath(
            path = arrowPath,
            color = Color.Black.copy(alpha = 0.45f),
            style = Stroke(width = 7.5f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = arrowPath,
            color = Color.White.copy(alpha = 0.98f),
            style = Stroke(width = 3.8f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        // Secondary tail chevron for instant direction reading
        val tailChev = Path().apply {
            moveTo(center.x - head * 0.65f, tailY - head * 0.1f)
            lineTo(center.x, tailY - head * 0.95f)
            lineTo(center.x + head * 0.65f, tailY - head * 0.1f)
        }
        drawPath(
            path = tailChev,
            color = color.copy(alpha = 0.72f),
            style = Stroke(width = 2.6f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * Thin delicate ring indicating "last known position" for stale/lost targets while
 * keeping the target icon itself crisp bright white (never dimmed or faded).
 */
internal fun DrawScope.drawStaleLastKnownRing(
    center: Offset,
    color: Color,
    scale: Float
) {
    val r = 21.5f * scale.coerceIn(0.85f, 1.4f)
    drawCircle(
        color = Color.Black.copy(alpha = 0.40f),
        radius = r + 0.8f,
        center = center,
        style = Stroke(width = 2.2f)
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.88f),
        radius = r,
        center = center,
        style = Stroke(
            width = 1.4f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
        )
    )
    drawCircle(
        color = color.copy(alpha = 0.55f),
        radius = r + 3.2f,
        center = center,
        style = Stroke(width = 0.9f)
    )
}

/**
 * Computes subtle V-formation screen offsets for wingmen trailing behind a multi-unit group lead.
 */
internal fun computeFormationWingmenOffsets(
    headingDeg: Float,
    unitCount: Int,
    spacingPx: Float
): List<Offset> {
    val extra = (unitCount - 1).coerceIn(0, 3)
    if (extra == 0) return emptyList()
    val rad = Math.toRadians(headingDeg.toDouble())
    // Trailing vector (opposite heading) and perpendicular wing vector
    val backX = -kotlin.math.sin(rad).toFloat()
    val backY = kotlin.math.cos(rad).toFloat()
    val rightX = kotlin.math.cos(rad).toFloat()
    val rightY = kotlin.math.sin(rad).toFloat()

    val specs = listOf(
        Pair(-1f, 1f),   // left wing
        Pair(1f, 1f),    // right wing
        Pair(0f, 1.85f)  // trail center
    )
    return specs.take(extra).map { (side, backMul) ->
        Offset(
            x = (rightX * side * spacingPx * 0.85f) + (backX * backMul * spacingPx),
            y = (rightY * side * spacingPx * 0.85f) + (backY * backMul * spacingPx)
        )
    }
}
