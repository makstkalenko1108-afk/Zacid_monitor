package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.example.data.model.IconSetVariant
import com.example.data.model.ThreatType
import com.example.ui.theme.CbAviation
import com.example.ui.theme.CbBallistic
import com.example.ui.theme.CbCab
import com.example.ui.theme.CbCruiseMissile
import com.example.ui.theme.CbRecon
import com.example.ui.theme.CbUav
import com.example.ui.theme.CbUnknown
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatAviationPurple
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatCabBlue
import com.example.ui.theme.ThreatKh101Red
import com.example.ui.theme.ThreatReactiveOrange
import com.example.ui.theme.ThreatReconTeal
import com.example.ui.theme.ThreatUavGreen
import com.example.ui.theme.ThreatUnknownGray
import kotlin.math.cos
import kotlin.math.sin

val TargetBlackFill = Color(0xFF0B0E14)
val TargetWhiteFill = Color(0xFFFFFFFF)

/**
 * Only cruise missiles, ballistic missiles, and glide bombs (KAB) keep their original color
 * in the optional [IconSetVariant.CLASSIC_BLACK] icon set.
 * In the default [IconSetVariant.REALISTIC_WHITE] set, ALL targets are pure crisp white
 * and differentiated strictly by realistic top-down silhouette shape.
 */
fun shouldKeepOriginalThreatColor(type: ThreatType): Boolean {
    return type == ThreatType.BALLISTIC ||
        type == ThreatType.CRUISE_MISSILE ||
        type == ThreatType.CAB_GLIDE_BOMB
}

/**
 * Resolves the canonical threat accent color for UI badges, filters, and optional colored sets.
 */
fun resolveThreatColor(type: ThreatType, colorblindMode: Boolean): Color {
    return if (colorblindMode) {
        when (type) {
            ThreatType.BALLISTIC -> CbBallistic
            ThreatType.CRUISE_MISSILE -> CbCruiseMissile
            ThreatType.AVIATION, ThreatType.HELICOPTER -> CbAviation
            ThreatType.CAB_GLIDE_BOMB -> CbCab
            ThreatType.REACTIVE_UAV, ThreatType.UAV -> CbUav
            ThreatType.RECON_DRONE -> CbRecon
            else -> CbUnknown
        }
    } else {
        when (type) {
            ThreatType.BALLISTIC -> ThreatBallisticRed
            ThreatType.CRUISE_MISSILE -> ThreatKh101Red
            ThreatType.AVIATION, ThreatType.HELICOPTER -> ThreatAviationPurple
            ThreatType.CAB_GLIDE_BOMB -> ThreatCabBlue
            ThreatType.REACTIVE_UAV -> ThreatReactiveOrange
            ThreatType.UAV -> ThreatUavGreen
            ThreatType.RECON_DRONE -> ThreatReconTeal
            else -> ThreatUnknownGray
        }
    }
}

/**
 * Resolves the actual silhouette fill color according to the active [iconSetVariant].
 */
fun resolveIconFillColor(
    type: ThreatType,
    colorblindMode: Boolean,
    iconSetVariant: IconSetVariant
): Color {
    val accent = resolveThreatColor(type, colorblindMode)
    return when (iconSetVariant) {
        IconSetVariant.REALISTIC_WHITE -> TargetWhiteFill
        IconSetVariant.CLASSIC_BLACK -> if (shouldKeepOriginalThreatColor(type)) accent else TargetBlackFill
        IconSetVariant.HIGH_CONTRAST_OUTLINE -> TargetWhiteFill
        IconSetVariant.TACTICAL_FILLED -> accent
    }
}

/**
 * Computes zoom-adaptive target icon scale factor:
 * - Bold and readable at country overview zoom.
 * - Compact at street/building zoom so road details remain clear.
 */
fun computeAdaptiveTargetScale(cameraZoom: Float, userScale: Float): Float {
    val safeUser = userScale.coerceIn(0.75f, 1.80f)
    val zoomFactor = when {
        cameraZoom <= 1.2f -> 1.22f
        cameraZoom <= 3.5f -> 1.22f - ((cameraZoom - 1.2f) / 2.3f) * 0.14f
        cameraZoom <= 14f -> 1.08f - ((cameraZoom - 3.5f) / 10.5f) * 0.16f
        else -> 0.92f
    }
    return (zoomFactor * safeUser).coerceIn(0.74f, 2.15f)
}

/**
 * Draws a subtle directional uncertainty cone ahead of a moving target.
 * Widens as time passes without a fresh report. Never dims the icon itself.
 */
fun DrawScope.drawUncertaintyCone(
    origin: Offset,
    headingDeg: Float,
    color: Color,
    speedKmh: Int,
    ageMinutes: Float,
    cameraZoom: Float,
    scale: Float,
    alpha: Float
) {
    if (speedKmh <= 0 || alpha <= 0.05f) return
    val baseLen = when {
        speedKmh >= 900 -> 118f
        speedKmh >= 500 -> 92f
        speedKmh >= 300 -> 78f
        else -> 64f
    }
    val zoomMul = when {
        cameraZoom < 2f -> 0.92f
        cameraZoom < 12f -> 1.06f
        else -> 1.22f
    }
    val len = (baseLen * zoomMul * scale.coerceIn(0.8f, 1.35f)).coerceIn(40f, 175f)
    val halfSpreadDeg = (10f + ageMinutes.coerceIn(0f, 18f) * 1.15f).coerceIn(10f, 30f)
    val startAngle = headingDeg - 90f - halfSpreadDeg
    val sweepAngle = halfSpreadDeg * 2f

    val rad1 = Math.toRadians(startAngle.toDouble())
    val rad2 = Math.toRadians((startAngle + sweepAngle).toDouble())
    val p1 = Offset(origin.x + (cos(rad1) * len).toFloat(), origin.y + (sin(rad1) * len).toFloat())
    val p2 = Offset(origin.x + (cos(rad2) * len).toFloat(), origin.y + (sin(rad2) * len).toFloat())

    val conePath = Path().apply {
        moveTo(origin.x, origin.y)
        lineTo(p1.x, p1.y)
        arcTo(
            rect = Rect(
                left = origin.x - len,
                top = origin.y - len,
                right = origin.x + len,
                bottom = origin.y + len
            ),
            startAngleDegrees = startAngle,
            sweepAngleDegrees = sweepAngle,
            forceMoveTo = false
        )
        close()
    }

    drawPath(
        path = conePath,
        brush = Brush.radialGradient(
            colors = listOf(
                color.copy(alpha = 0.20f * alpha),
                color.copy(alpha = 0.06f * alpha),
                Color.Transparent
            ),
            center = origin,
            radius = len
        )
    )
    val edgeColor = color.copy(alpha = 0.26f * alpha)
    drawLine(edgeColor, origin, p1, strokeWidth = 1.0f)
    drawLine(edgeColor, origin, p2, strokeWidth = 1.0f)
}

/**
 * Draws a crisp thin ring around an ESTIMATED / PREDICTED target position.
 * Targets NEVER dim or fade — confirmed positions have NO ring, estimated positions
 * show the exact same bright icon surrounded by this thin crisp ring.
 */
fun DrawScope.drawEstimatedPositionRing(
    center: Offset,
    radiusPx: Float,
    isLightMap: Boolean,
    ringColor: Color = Color.White
) {
    val backing = if (isLightMap) Color(0x88000000) else Color(0x99060A12)
    drawCircle(
        color = backing,
        radius = radiusPx,
        center = center,
        style = Stroke(width = 3.0f)
    )
    drawCircle(
        color = if (isLightMap) Color(0xF50F172A) else ringColor.copy(alpha = 0.94f),
        radius = radiusPx,
        center = center,
        style = Stroke(width = 1.45f)
    )
}

/**
 * Draws a clean, realistic, high-contrast vector target silhouette with ZERO adjacent text.
 *
 * Key guarantees in default [IconSetVariant.REALISTIC_WHITE]:
 * - Always pure solid bright WHITE (#FFFFFF) — NEVER dims, NEVER fades, NEVER semi-transparent!
 * - Thin dark casing outline + soft drop shadow so white silhouettes pop on dark, light, and satellite maps.
 * - Distinct realistic top-down aerospace proportions per target type.
 * - Estimated positions add a thin crisp ring around the bright white icon (confirmed = no ring).
 */
fun DrawScope.drawCleanTargetIcon(
    center: Offset,
    threatType: ThreatType,
    headingDeg: Float,
    color: Color,
    scale: Float,
    alpha: Float,
    isLightMap: Boolean,
    isSatelliteMap: Boolean,
    isUnconfirmed: Boolean,
    colorblindMode: Boolean,
    dashedStrokeEffect: PathEffect,
    iconSetVariant: IconSetVariant = IconSetVariant.REALISTIC_WHITE,
    spriteBitmap: ImageBitmap? = null
) {
    // Estimated/predicted position indicator: crisp thin ring around the bright icon (no dimming, no text)
    if (isUnconfirmed) {
        drawEstimatedPositionRing(
            center = center,
            radiusPx = 22.0f * scale.coerceIn(0.82f, 1.38f),
            isLightMap = isLightMap && !isSatelliteMap,
            ringColor = TargetWhiteFill
        )
    }

    // Exact photo sprite rendering (zero labels, zero dimming, smooth heading rotation!)
    if (spriteBitmap != null && iconSetVariant == IconSetVariant.REALISTIC_WHITE) {
        val targetPx = (38f * scale).roundToInt().coerceIn(22, 128)
        val half = targetPx / 2
        withTransform({
            translate(left = center.x, top = center.y)
            rotate(degrees = headingDeg, pivot = Offset.Zero)
        }) {
            drawImage(
                image = spriteBitmap,
                dstOffset = IntOffset(-half, -half),
                dstSize = IntSize(targetPx, targetPx),
                alpha = alpha.coerceIn(0f, 1f),
                filterQuality = FilterQuality.High
            )
        }
        return
    }

    val isWhiteSet = iconSetVariant == IconSetVariant.REALISTIC_WHITE ||
        iconSetVariant == IconSetVariant.HIGH_CONTRAST_OUTLINE
    val isBlackSet = iconSetVariant == IconSetVariant.CLASSIC_BLACK
    val isColoredException = shouldKeepOriginalThreatColor(threatType)
    val useBlackFill = isBlackSet && !isColoredException

    val fillColor = when {
        isWhiteSet -> TargetWhiteFill
        useBlackFill -> TargetBlackFill
        else -> color
    }
    val casingColor = when {
        isWhiteSet -> Color(0xF2080C14)
        useBlackFill -> Color(0xFFF8FAFC)
        isSatelliteMap -> Color(0xEE070C14)
        isLightMap -> Color(0xF5FFFFFF)
        else -> Color(0xEE060A12)
    }
    val shadowColor = Color(0x88000000)
    // Solid full brightness ALWAYS for active/estimated targets (zero fading or semi-transparency)
    val solidAlpha = alpha.coerceIn(0f, 1f)
    val effectiveFill = fillColor.copy(alpha = solidAlpha)

    withTransform({
        translate(left = center.x, top = center.y)
        rotate(degrees = headingDeg, pivot = Offset.Zero)
        scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
    }) {
        val bodyPath = buildThreatSilhouettePath(threatType)

        // 1. Soft drop shadow offset downward for crisp depth on dark, light, and satellite layers
        withTransform({ translate(left = 0f, top = 1.9f) }) {
            drawPath(
                path = bodyPath,
                color = shadowColor.copy(alpha = 0.42f * solidAlpha),
                style = Stroke(width = 4.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(path = bodyPath, color = shadowColor.copy(alpha = 0.30f * solidAlpha))
        }

        // 2. Thin dark casing outline around white silhouettes (or white halo in CLASSIC_BLACK)
        val casingWidth = when {
            iconSetVariant == IconSetVariant.HIGH_CONTRAST_OUTLINE -> 3.8f
            isWhiteSet -> 2.8f
            useBlackFill -> 3.6f
            else -> 3.2f
        }
        drawPath(
            path = bodyPath,
            color = casingColor.copy(alpha = 0.96f * solidAlpha),
            style = Stroke(
                width = casingWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        // 3. Solid silhouette fill (never faded!)
        drawPath(path = bodyPath, color = effectiveFill)

        // 4. Realistic structural detail overlays that keep UAV vs REACTIVE_UAV unmistakably distinct
        val detailDark = if (isWhiteSet || (isLightMap && !useBlackFill && !isSatelliteMap)) {
            Color(0xD80A0F18)
        } else {
            Color(0xEEFFFFFF)
        }
        when (threatType) {
            ThreatType.UAV -> {
                // Reference photo: Герань-2 / Шахед — upturned wingtip endplates + rear engine block + pusher propeller!
                drawLine(casingColor.copy(alpha = solidAlpha), Offset(-13.4f, 6.0f), Offset(-12.2f, 10.6f), strokeWidth = 2.6f, cap = StrokeCap.Round)
                drawLine(casingColor.copy(alpha = solidAlpha), Offset(13.4f, 6.0f), Offset(12.2f, 10.6f), strokeWidth = 2.6f, cap = StrokeCap.Round)
                drawLine(effectiveFill, Offset(-13.1f, 6.4f), Offset(-12.1f, 10.2f), strokeWidth = 1.4f, cap = StrokeCap.Round)
                drawLine(effectiveFill, Offset(13.1f, 6.4f), Offset(12.1f, 10.2f), strokeWidth = 1.4f, cap = StrokeCap.Round)
                // Recessed cylindrical fuselage spine + engine collar
                drawLine(detailDark.copy(alpha = 0.48f * solidAlpha), Offset(0f, -10.0f), Offset(0f, 8.2f), strokeWidth = 0.9f, cap = StrokeCap.Round)
                drawLine(detailDark.copy(alpha = 0.72f * solidAlpha), Offset(-1.9f, 8.8f), Offset(1.9f, 8.8f), strokeWidth = 1.4f, cap = StrokeCap.Butt)
                // Crisp straight two-blade pusher propeller sticking straight out the back
                drawLine(casingColor.copy(alpha = solidAlpha), Offset(-4.6f, 12.0f), Offset(4.6f, 12.0f), strokeWidth = 2.6f, cap = StrokeCap.Round)
                drawLine(effectiveFill, Offset(-4.1f, 12.0f), Offset(4.1f, 12.0f), strokeWidth = 1.25f, cap = StrokeCap.Round)
                if (colorblindMode) {
                    drawCircle(detailDark, radius = 1.5f, center = Offset(0f, 2.2f))
                }
            }
            ThreatType.REACTIVE_UAV -> {
                // Reference photo: Герань-4 — clipped wingtips + dorsal jet intake oval + prominent conical rear nozzle (NO propeller!)
                drawLine(casingColor.copy(alpha = solidAlpha), Offset(-12.8f, 6.8f), Offset(-11.8f, 9.8f), strokeWidth = 2.3f, cap = StrokeCap.Round)
                drawLine(casingColor.copy(alpha = solidAlpha), Offset(12.8f, 6.8f), Offset(11.8f, 9.8f), strokeWidth = 2.3f, cap = StrokeCap.Round)
                drawLine(effectiveFill, Offset(-12.6f, 7.1f), Offset(-11.8f, 9.5f), strokeWidth = 1.2f, cap = StrokeCap.Round)
                drawLine(effectiveFill, Offset(12.6f, 7.1f), Offset(11.8f, 9.5f), strokeWidth = 1.2f, cap = StrokeCap.Round)
                // Dorsal circular/oval jet air intake hump on centerline
                drawOval(
                    color = detailDark.copy(alpha = 0.85f * solidAlpha),
                    topLeft = Offset(-1.55f, 1.2f),
                    size = Size(3.1f, 4.6f)
                )
                // Distinct dark nozzle rim separating fuselage from conical jet exhaust
                drawLine(detailDark.copy(alpha = 0.85f * solidAlpha), Offset(-2.3f, 8.2f), Offset(2.3f, 8.2f), strokeWidth = 1.3f, cap = StrokeCap.Butt)
            }
            ThreatType.HELICOPTER -> {
                // Wide 4-blade main rotor X + offset tail rotor bar
                val rotorDark = casingColor.copy(alpha = solidAlpha)
                drawLine(rotorDark, Offset(-11.4f, -8.2f), Offset(11.4f, 6.8f), strokeWidth = 2.8f, cap = StrokeCap.Round)
                drawLine(rotorDark, Offset(11.4f, -8.2f), Offset(-11.4f, 6.8f), strokeWidth = 2.8f, cap = StrokeCap.Round)
                drawLine(effectiveFill, Offset(-10.8f, -7.8f), Offset(10.8f, 6.4f), strokeWidth = 1.45f, cap = StrokeCap.Round)
                drawLine(effectiveFill, Offset(10.8f, -7.8f), Offset(-10.8f, 6.4f), strokeWidth = 1.45f, cap = StrokeCap.Round)
                drawCircle(rotorDark, radius = 2.2f, center = Offset(0f, -0.7f))
                drawCircle(effectiveFill, radius = 1.2f, center = Offset(0f, -0.7f))
                drawLine(rotorDark, Offset(1.5f, 11.4f), Offset(4.8f, 11.4f), strokeWidth = 2.0f, cap = StrokeCap.Round)
                drawLine(effectiveFill, Offset(1.8f, 11.4f), Offset(4.5f, 11.4f), strokeWidth = 0.9f, cap = StrokeCap.Round)
            }
            ThreatType.RECON_DRONE -> {
                drawCircle(detailDark.copy(alpha = 0.78f * solidAlpha), radius = 1.5f, center = Offset(0f, -2.5f))
            }
            ThreatType.CRUISE_MISSILE -> {
                // Reference photo: Іскандер-К / Герань-5 — subtle nose seam + cylindrical body spine
                drawLine(detailDark.copy(alpha = 0.65f * solidAlpha), Offset(-1.8f, -9.8f), Offset(1.8f, -9.8f), strokeWidth = 1.0f, cap = StrokeCap.Round)
                drawLine(detailDark.copy(alpha = 0.45f * solidAlpha), Offset(0f, -9.2f), Offset(0f, 10.6f), strokeWidth = 0.85f, cap = StrokeCap.Round)
            }
            ThreatType.BALLISTIC -> {
                // Reference photo: Іскандер-М / KN-23 — tapered warhead separation band + fin root creases
                drawLine(detailDark.copy(alpha = 0.72f * solidAlpha), Offset(-2.3f, -7.8f), Offset(2.3f, -7.8f), strokeWidth = 1.15f, cap = StrokeCap.Round)
                drawLine(detailDark.copy(alpha = 0.45f * solidAlpha), Offset(-2.6f, 6.2f), Offset(2.6f, 6.2f), strokeWidth = 0.9f, cap = StrokeCap.Round)
            }
            ThreatType.AVIATION -> {
                drawOval(
                    color = detailDark.copy(alpha = 0.72f * solidAlpha),
                    topLeft = Offset(-1.2f, -8.8f),
                    size = Size(2.4f, 4.8f)
                )
            }
            ThreatType.CAB_GLIDE_BOMB -> {
                drawLine(detailDark.copy(alpha = 0.65f * solidAlpha), Offset(-2.6f, -1.6f), Offset(2.6f, -1.6f), strokeWidth = 1.1f, cap = StrokeCap.Round)
            }
            else -> {
                drawCircle(detailDark.copy(alpha = 0.65f * solidAlpha), radius = 2.1f, center = Offset.Zero)
            }
        }
    }
}

private fun buildThreatSilhouettePath(threatType: ThreatType): Path {
    return when (threatType) {
        ThreatType.UAV -> Path().apply {
            // Photo-matched Герань-2 / Шахед: long cylindrical nose extending ahead of broad equilateral delta wing + rear pusher block
            moveTo(0f, -14.8f)
            lineTo(1.8f, -12.6f)
            lineTo(2.2f, -7.2f)
            lineTo(12.8f, 6.2f)
            lineTo(12.0f, 8.8f)
            lineTo(3.2f, 7.6f)
            lineTo(2.6f, 10.6f)
            lineTo(-2.6f, 10.6f)
            lineTo(-3.2f, 7.6f)
            lineTo(-12.0f, 8.8f)
            lineTo(-12.8f, 6.2f)
            lineTo(-2.2f, -7.2f)
            lineTo(-1.8f, -12.6f)
            close()
        }
        ThreatType.REACTIVE_UAV -> Path().apply {
            // Photo-matched Герань-4: blunt shorter nose, wider straight-back delta wing, large conical protruding jet exhaust nozzle
            moveTo(0f, -12.4f)
            lineTo(2.2f, -9.8f)
            lineTo(2.8f, -5.8f)
            lineTo(12.6f, 7.0f)
            lineTo(11.8f, 9.2f)
            lineTo(2.9f, 7.8f)
            lineTo(2.0f, 14.0f)
            lineTo(-2.0f, 14.0f)
            lineTo(-2.9f, 7.8f)
            lineTo(-11.8f, 9.2f)
            lineTo(-12.6f, 7.0f)
            lineTo(-2.8f, -5.8f)
            lineTo(-2.2f, -9.8f)
            close()
        }
        ThreatType.CRUISE_MISSILE -> Path().apply {
            // Photo-matched Іскандер-К / Герань-5: super-slender straight tube, blunt ogive nose, wide perpendicular straight wings & rectangular tail
            moveTo(0f, -16.6f)
            lineTo(1.8f, -13.6f)
            lineTo(1.9f, -4.4f)
            lineTo(12.4f, -4.4f)
            lineTo(12.4f, -1.6f)
            lineTo(1.9f, -1.6f)
            lineTo(1.9f, 9.4f)
            lineTo(5.6f, 9.4f)
            lineTo(5.6f, 11.8f)
            lineTo(1.8f, 11.8f)
            lineTo(1.4f, 13.8f)
            lineTo(-1.4f, 13.8f)
            lineTo(-1.8f, 11.8f)
            lineTo(-5.6f, 11.8f)
            lineTo(-5.6f, 9.4f)
            lineTo(-1.9f, 9.4f)
            lineTo(-1.9f, -1.6f)
            lineTo(-12.4f, -1.6f)
            lineTo(-12.4f, -4.4f)
            lineTo(-1.9f, -4.4f)
            lineTo(-1.8f, -13.6f)
            close()
        }
        ThreatType.BALLISTIC -> Path().apply {
            // Photo-matched Іскандер-М / KN-23: smooth long slightly-tapered cylinder, elongated sharp conical nose, tight rear triangular fins
            moveTo(0f, -17.6f)
            lineTo(2.0f, -11.8f)
            lineTo(2.8f, -5.8f)
            lineTo(3.0f, 8.2f)
            lineTo(5.6f, 12.8f)
            lineTo(4.6f, 14.2f)
            lineTo(2.4f, 13.4f)
            lineTo(1.8f, 14.6f)
            lineTo(-1.8f, 14.6f)
            lineTo(-2.4f, 13.4f)
            lineTo(-4.6f, 14.2f)
            lineTo(-5.6f, 12.8f)
            lineTo(-3.0f, 8.2f)
            lineTo(-2.8f, -5.8f)
            lineTo(-2.0f, -11.8f)
            close()
        }
        ThreatType.AVIATION -> Path().apply {
            // Realistic swept-wing fighter/bomber silhouette with twin horizontal tails & engine pods
            moveTo(0f, -15.4f)
            lineTo(2.0f, -9.2f)
            lineTo(3.2f, -4.4f)
            lineTo(13.8f, 3.0f)
            lineTo(13.2f, 5.8f)
            lineTo(4.0f, 3.6f)
            lineTo(3.6f, 7.2f)
            lineTo(7.8f, 10.6f)
            lineTo(7.0f, 13.2f)
            lineTo(2.8f, 11.4f)
            lineTo(2.2f, 13.6f)
            lineTo(0.8f, 12.2f)
            lineTo(-0.8f, 12.2f)
            lineTo(-2.2f, 13.6f)
            lineTo(-2.8f, 11.4f)
            lineTo(-7.0f, 13.2f)
            lineTo(-7.8f, 10.6f)
            lineTo(-3.6f, 7.2f)
            lineTo(-4.0f, 3.6f)
            lineTo(-13.2f, 5.8f)
            lineTo(-13.8f, 3.0f)
            lineTo(-3.2f, -4.4f)
            lineTo(-2.0f, -9.2f)
            close()
        }
        ThreatType.CAB_GLIDE_BOMB -> Path().apply {
            // Compact thick aerial bomb + pop-out straight glide wing kit + short tail fins
            moveTo(0f, -11.8f)
            lineTo(3.0f, -8.2f)
            lineTo(3.4f, -3.4f)
            lineTo(11.6f, -1.6f)
            lineTo(11.2f, 1.0f)
            lineTo(3.4f, 0.8f)
            lineTo(2.6f, 6.8f)
            lineTo(5.6f, 10.0f)
            lineTo(4.6f, 11.4f)
            lineTo(0f, 9.6f)
            lineTo(-4.6f, 11.4f)
            lineTo(-5.6f, 10.0f)
            lineTo(-2.6f, 6.8f)
            lineTo(-3.4f, 0.8f)
            lineTo(-11.2f, 1.0f)
            lineTo(-11.6f, -1.6f)
            lineTo(-3.4f, -3.4f)
            lineTo(-3.0f, -8.2f)
            close()
        }
        ThreatType.HELICOPTER -> Path().apply {
            // Teardrop cabin fuselage + long slim tail boom + small horizontal tail stabilizer
            moveTo(0f, -11.2f)
            lineTo(3.4f, -7.8f)
            lineTo(4.0f, -1.4f)
            lineTo(2.0f, 3.2f)
            lineTo(1.3f, 11.6f)
            lineTo(4.4f, 12.6f)
            lineTo(4.2f, 14.0f)
            lineTo(-4.2f, 14.0f)
            lineTo(-4.4f, 12.6f)
            lineTo(-1.3f, 11.6f)
            lineTo(-2.0f, 3.2f)
            lineTo(-4.0f, -1.4f)
            lineTo(-3.4f, -7.8f)
            close()
        }
        ThreatType.RECON_DRONE -> Path().apply {
            // High-aspect slender glider wings (Orlan / Zala / Supercam style)
            moveTo(0f, -11.6f)
            lineTo(1.6f, -3.2f)
            lineTo(14.8f, -1.0f)
            lineTo(14.4f, 1.4f)
            lineTo(1.8f, 0.4f)
            lineTo(1.3f, 8.2f)
            lineTo(5.2f, 10.4f)
            lineTo(4.6f, 11.8f)
            lineTo(0f, 10.2f)
            lineTo(-4.6f, 11.8f)
            lineTo(-5.2f, 10.4f)
            lineTo(-1.3f, 8.2f)
            lineTo(-1.8f, 0.4f)
            lineTo(-14.4f, 1.4f)
            lineTo(-14.8f, -1.0f)
            lineTo(-1.6f, -3.2f)
            close()
        }
        else -> Path().apply {
            // Simple neutral crisp hexagon for unknown target
            val r = 10.4f
            for (i in 0 until 6) {
                val angle = Math.toRadians((i * 60 - 90).toDouble())
                val x = (cos(angle) * r).toFloat()
                val y = (sin(angle) * r).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    }
}

/**
 * Pure numeric-only group badge placed tightly on the target icon (ZERO words, only digits).
 */
fun DrawScope.drawNumericGroupBadge(
    center: Offset,
    layout: TextLayoutResult,
    accentColor: Color,
    isLightMap: Boolean,
    scale: Float
) {
    val tw = layout.size.width.toFloat()
    val th = layout.size.height.toFloat()
    val padX = 5.5f * scale.coerceIn(0.85f, 1.2f)
    val padY = 2.0f * scale.coerceIn(0.85f, 1.2f)
    val badgeW = maxOf(tw + padX * 2f, th + padY * 2f)
    val badgeH = th + padY * 2f
    val topLeft = Offset(center.x - badgeW / 2f, center.y - badgeH / 2f)
    val bg = Color(0xF50B111B)
    val border = accentColor.copy(alpha = 0.95f)
    drawRoundRect(
        color = Color(0x66000000),
        topLeft = topLeft + Offset(0f, 1.5f),
        size = Size(badgeW, badgeH),
        cornerRadius = CornerRadius(badgeH / 2f, badgeH / 2f)
    )
    drawRoundRect(
        color = bg,
        topLeft = topLeft,
        size = Size(badgeW, badgeH),
        cornerRadius = CornerRadius(badgeH / 2f, badgeH / 2f)
    )
    drawRoundRect(
        color = border,
        topLeft = topLeft,
        size = Size(badgeW, badgeH),
        cornerRadius = CornerRadius(badgeH / 2f, badgeH / 2f),
        style = Stroke(width = 1.4f)
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(center.x - tw / 2f, center.y - th / 2f)
    )
}

/**
 * Draws the user's live GPS location dot with subtle accuracy pulse.
 */
fun DrawScope.drawMyLocationDot(
    center: Offset,
    pulse: Float
) {
    val gpsBlue = Color(0xFF3B82F6)
    val ringRadius = 12f + pulse * 14f
    val ringAlpha = (1f - pulse).coerceIn(0f, 1f) * 0.42f
    drawCircle(
        color = gpsBlue.copy(alpha = ringAlpha),
        radius = ringRadius,
        center = center
    )
    drawCircle(
        color = gpsBlue.copy(alpha = 0.16f),
        radius = 16f,
        center = center
    )
    drawCircle(
        color = Color.White,
        radius = 7.5f,
        center = center
    )
    drawCircle(
        color = gpsBlue,
        radius = 5.4f,
        center = center
    )
}

/**
 * Reusable vector glyph Composable shared by the Icon Legend sheet and Admin Panel picker.
 */
@Composable
fun TargetLegendGlyph(
    threatType: ThreatType,
    colorblindMode: Boolean = false,
    isLightSurface: Boolean = false,
    isUnconfirmed: Boolean = false,
    headingDeg: Float = 0f,
    glyphSize: Dp = 32.dp,
    iconSetVariant: IconSetVariant = IconSetVariant.REALISTIC_WHITE,
    spriteHintText: String? = null,
    overrideSpriteRes: Int? = null,
    modifier: Modifier = Modifier
) {
    val color = resolveThreatColor(threatType, colorblindMode)
    val dashed = PathEffect.dashPathEffect(floatArrayOf(5f, 4f))
    val sprites = rememberTargetSpriteBitmaps()
    val spriteRes = overrideSpriteRes ?: resolveTargetSpriteRes(threatType, spriteHintText)
    val spriteBmp = spriteRes?.let { sprites[it] }
    Canvas(modifier = modifier.size(glyphSize)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val scale = (minOf(size.width, size.height) / 42f).coerceIn(0.6f, 1.8f)
        drawCleanTargetIcon(
            center = Offset(cx, cy),
            threatType = threatType,
            headingDeg = headingDeg,
            color = color,
            scale = scale,
            alpha = 1f,
            isLightMap = isLightSurface,
            isSatelliteMap = false,
            isUnconfirmed = isUnconfirmed,
            colorblindMode = colorblindMode,
            dashedStrokeEffect = dashed,
            iconSetVariant = iconSetVariant,
            spriteBitmap = spriteBmp
        )
    }
}
