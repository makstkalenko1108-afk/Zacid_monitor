package com.example

import com.example.data.geo.LatLon
import com.example.data.geo.TargetAccuracyEngine
import com.example.data.model.LocationPrecisionLevel
import com.example.data.model.RadarTarget
import com.example.data.model.TacticalEventKind
import com.example.data.model.ThreatType
import com.example.data.telegram.TargetGeoParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class TargetAccuracyEngineTest {

    @Test
    fun precisionLevelsDifferBetweenOverNearbyRaionAndOblast() {
        val over = TargetAccuracyEngine.parseLocationPrecision("шахед над борисполем", hasCityMatch = true, hasOblastOnly = false)
        val nearby = TargetAccuracyEngine.parseLocationPrecision("шахед біля борисполя", hasCityMatch = true, hasOblastOnly = false)
        val raion = TargetAccuracyEngine.parseLocationPrecision("бпла в районі броварів", hasCityMatch = true, hasOblastOnly = false)
        val oblast = TargetAccuracyEngine.parseLocationPrecision("бпла на київщині", hasCityMatch = false, hasOblastOnly = true)

        assertEquals(LocationPrecisionLevel.DIRECT_OVER, over)
        assertEquals(LocationPrecisionLevel.NEARBY, nearby)
        assertEquals(LocationPrecisionLevel.IN_RAION, raion)
        assertEquals(LocationPrecisionLevel.IN_OBLAST, oblast)
        assertTrue(over.defaultRadiusKm < nearby.defaultRadiusKm)
        assertTrue(nearby.defaultRadiusKm < raion.defaultRadiusKm)
        assertTrue(raion.defaultRadiusKm < oblast.defaultRadiusKm)

        // End-to-end parser check matching acceptance criteria: "біля Борисполя" vs "на Київщині"
        val parsedBoryspil = TargetGeoParser.parseMessage("p1", "test", "Test", null, "БпЛА біля Борисполя", 1_000_000L)
        val parsedKyivOblast = TargetGeoParser.parseMessage("p2", "test", "Test", null, "БпЛА на Київщині", 1_000_000L)
        assertTrue(parsedBoryspil.precisionRadiusKm < parsedKyivOblast.precisionRadiusKm)
    }

    @Test
    fun relativeOffsetShiftsCoordinateNorthOfAnchor() {
        val anchor = LatLon(50.35, 30.95) // Boryspil
        val off = TargetAccuracyEngine.parseRelativeOffset("шахед північніше борисполя")
        assertNotNull(off)
        val shifted = TargetAccuracyEngine.applyRelativeOffset(anchor, off)
        assertTrue("Expected shifted lat > anchor lat", shifted.lat > anchor.lat + 0.05)
    }

    @Test
    fun kalmanSmootherAndRetrospectiveRefinementProduceSmoothPoints() {
        val pts = listOf(
            LatLon(50.00, 30.00),
            LatLon(50.05, 30.05),
            LatLon(50.10, 30.10)
        )
        val ts = listOf(0L, 60_000L, 120_000L)
        val smoothed = TargetAccuracyEngine.smoothTrackPoints(pts, ts)
        assertEquals(3, smoothed.size)
        assertTrue(smoothed.last().speedKmh > 100.0)

        val refined = TargetAccuracyEngine.refineTrailRetrospectively(pts, LatLon(50.12, 30.12))
        assertEquals(50.12, refined.last().lat, 0.0001)
    }

    @Test
    fun channelLatencyCompensationAndQuarantineWork() {
        val tracker = TargetAccuracyEngine.ChannelLatencyTracker()
        tracker.recordSample("chan_a", eventTimeMillis = 100_000L, receivedTimeMillis = 160_000L) // 60s delay
        assertEquals(60_000L, tracker.typicalDelayMs("chan_a"))
        val start = LatLon(50.45, 30.52)
        val comp = tracker.compensateCoordinate(start, headingDeg = 0f, speedKmh = 180, channel = "chan_a")
        assertTrue("Expected northward compensation", comp.lat > start.lat)

        val q = TargetAccuracyEngine.OutlierQuarantineTracker()
        val spike = LatLon(52.50, 30.52)
        assertFalse("First contradictory jump must be quarantined", q.evaluate("t1", start, spike, 5_000L, ThreatType.UAV, "c1", 10_000L))
        assertTrue("Corroborated jump within window accepted", q.evaluate("t1", start, spike, 15_000L, ThreatType.UAV, "c2", 25_000L))
    }

    @Test
    fun conflictVotingEscalatesNearTieToAdmin() {
        val tie = TargetAccuracyEngine.resolveChannelConflict(
            listOf(
                TargetAccuracyEngine.ChannelVote("a", "kyiv", 1.0, 100_000L),
                TargetAccuracyEngine.ChannelVote("b", "brovary", 1.0, 105_000L)
            )
        )
        assertTrue(tie is TargetAccuracyEngine.ConflictOutcome.NeedsAdminReview)

        val clear = TargetAccuracyEngine.resolveChannelConflict(
            listOf(
                TargetAccuracyEngine.ChannelVote("a", "kyiv", 2.0, 100_000L),
                TargetAccuracyEngine.ChannelVote("b", "kyiv", 1.5, 102_000L),
                TargetAccuracyEngine.ChannelVote("c", "brovary", 0.5, 103_000L)
            )
        )
        assertTrue(clear is TargetAccuracyEngine.ConflictOutcome.Winner && clear.optionKey == "kyiv")
    }

    @Test
    fun kyivTimeFormattingRespectsDstWinterVsSummer() {
        // 2026-01-15 12:00:00 UTC -> 14:00:00 EET (UTC+2)
        val winterUtc = 1768478400000L
        // 2026-07-15 12:00:00 UTC -> 15:00:00 EEST (UTC+3)
        val summerUtc = 1784116800000L
        assertEquals("14:00:00", TargetAccuracyEngine.formatKyivHms(winterUtc))
        assertEquals("15:00:00", TargetAccuracyEngine.formatKyivHms(summerUtc))
    }

    @Test
    fun circlingOrbitMovesContinuouslyAndAntiOverlapSeparatesCloseTargets() {
        assertTrue(TargetAccuracyEngine.isCirclingOrManeuveringPhrase("шахед кружляє над борисполем"))
        assertTrue(TargetAccuracyEngine.isSameTargetContinuationPhrase("та сама ціль продовжує рух"))
        assertTrue(TargetAccuracyEngine.isLaunchOrTakeoffPhrase("пуск балістики з курська"))
        assertEquals(TargetAccuracyEngine.GroupAction.SPLIT, TargetAccuracyEngine.detectGroupAction("шахеди розділились"))

        val center = LatLon(50.35, 30.95)
        val s1 = TargetAccuracyEngine.computeOrbitState(center, 4.0, nowMillis = 0L, periodSeconds = 30.0)
        val s2 = TargetAccuracyEngine.computeOrbitState(center, 4.0, nowMillis = 7_500L, periodSeconds = 30.0)
        assertTrue("Orbiting target must move over time", s1.coord != s2.coord)

        val xs = floatArrayOf(100f, 102f)
        val ys = floatArrayOf(100f, 101f)
        TargetAccuracyEngine.resolveAntiOverlapPositions(xs, ys, count = 2, minSeparationPx = 36f)
        val dist = hypot(xs[1] - xs[0], ys[1] - ys[0])
        assertTrue("Expected anti-overlap separation >= 35px, got $dist", dist >= 35f)
    }

    @Test
    fun mergeCandidatesAndStateLabelsAndLaunchEventWork() {
        val a = RadarTarget(
            id = "a", threatType = ThreatType.UAV, quantity = 1,
            coordinate = LatLon(50.40, 30.60), oblastId = null, raionId = null, cityId = null,
            locationLabel = "Бровари", destinationLabel = null, headingDegrees = 270f, headingLabel = "W",
            lastSeenMillis = 1000L, confidence = 0.8f, corroboratingChannels = listOf("ch1", "ch2"),
            latestSummary = "", isCircling = true
        )
        val b = a.copy(id = "b", coordinate = LatLon(50.41, 30.63), headingDegrees = 275f, isCircling = false)
        val cands = TargetAccuracyEngine.detectMergeCandidates(listOf(a, b))
        assertEquals(1, cands.size)
        assertEquals("Кружляє", a.trackStateLabelUk)
        assertNotNull(TacticalEventKind.LAUNCH_TAKEOFF)
    }
}
