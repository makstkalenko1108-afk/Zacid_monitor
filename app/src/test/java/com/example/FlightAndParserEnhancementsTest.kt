package com.example

import com.example.data.geo.CityGazetteerData
import com.example.data.geo.GeoMath
import com.example.data.geo.LatLon
import com.example.data.geo.OsmTileEngine
import com.example.data.geo.TargetFlightPhysics
import com.example.data.model.DEFAULT_REACTIVE_TRIGGER_WORDS
import com.example.data.model.IconSetVariant
import com.example.data.model.ThreatType
import com.example.data.telegram.TargetGeoParser
import com.example.ui.components.TargetBlackFill
import com.example.ui.components.resolveIconFillColor
import com.example.ui.components.resolveThreatColor
import com.example.ui.components.shouldKeepOriginalThreatColor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class FlightAndParserEnhancementsTest {

    @After
    fun restoreDefaultTriggers() {
        TargetGeoParser.setReactiveTriggerWords(DEFAULT_REACTIVE_TRIGGER_WORDS)
    }

    @Test
    fun parsesReactiveUavPhrasesSeparatelyFromRegularUav() {
        val phrases = listOf(
            "РБпЛА курсом на Київ",
            "реактивний БпЛА над Броварами",
            "реактивный шахед в сторону Чернігова"
        )
        for (phrase in phrases) {
            val parsed = TargetGeoParser.parseMessage(
                id = "t_${phrase.hashCode()}",
                channelUsername = "test",
                channelTitle = "Test",
                regionHint = null,
                rawText = phrase,
                timestampMillis = 1_000_000L
            )
            assertEquals("Expected REACTIVE_UAV for: $phrase", ThreatType.REACTIVE_UAV, parsed.threatType)
            assertTrue("Expected isReactiveUav=true for: $phrase", parsed.isReactiveUav)
        }

        val regular = TargetGeoParser.parseMessage(
            id = "t_reg",
            channelUsername = "test",
            channelTitle = "Test",
            regionHint = null,
            rawText = "шахед на Бровари",
            timestampMillis = 1_000_000L
        )
        assertEquals(ThreatType.UAV, regular.threatType)
        assertFalse(regular.isReactiveUav)
    }

    @Test
    fun parsesDynamicAdminEditableTriggerWords() {
        TargetGeoParser.setReactiveTriggerWords(listOf("реакт-тест"))
        val custom = TargetGeoParser.parseMessage(
            id = "t_custom",
            channelUsername = "test",
            channelTitle = "Test",
            regionHint = null,
            rawText = "новий реакт-тест на Київ",
            timestampMillis = 1_000_000L
        )
        assertEquals(ThreatType.REACTIVE_UAV, custom.threatType)
        assertTrue(custom.isReactiveUav)
    }

    @Test
    fun parsesHelicopterSeparatelyFromAviation() {
        val heli = TargetGeoParser.parseMessage(
            id = "t_heli",
            channelUsername = "test",
            channelTitle = "Test",
            regionHint = null,
            rawText = "вертоліт над Запоріжжям",
            timestampMillis = 1_000_000L
        )
        assertEquals(ThreatType.HELICOPTER, heli.threatType)
    }

    @Test
    fun routesNaBrovaryToExactBrovaryCoordinates() {
        val brovary = CityGazetteerData.cities.firstOrNull {
            it.nameUk.equals("Бровари", ignoreCase = true)
        }
        assertNotNull("Brovary must exist in CityGazetteerData", brovary)
        val parsed = TargetGeoParser.parseMessage(
            id = "t_brovary",
            channelUsername = "test",
            channelTitle = "Test",
            regionHint = "kyiv_oblast",
            rawText = "шахед з Чернігова на Бровары",
            timestampMillis = 1_000_000L
        )
        assertNotNull(parsed.targetCityId)
        val targetCity = CityGazetteerData.findCityById(parsed.targetCityId!!)
        assertNotNull(targetCity)
        val distKm = GeoMath.distanceKm(brovary!!.center, targetCity!!.center)
        assertTrue("Expected exact Brovary snap (<0.5 km), got $distKm km", distKm < 0.5)
    }

    @Test
    fun reactiveUavHasFasterSpeedWiderTurnAndLongerThinnerTrailThanUav() {
        val uav = TargetFlightPhysics.defaultTuning(ThreatType.UAV)
        val reactive = TargetFlightPhysics.defaultTuning(ThreatType.REACTIVE_UAV)
        assertTrue("Reactive UAV must be faster than piston UAV", reactive.speedKmh > uav.speedKmh)
        assertTrue("Reactive UAV must turn wider", reactive.turnRadiusKm > uav.turnRadiusKm)
        assertTrue("Reactive UAV trail must be longer", reactive.trailLengthFactor > uav.trailLengthFactor)
        assertTrue("Reactive UAV trail must be thinner", reactive.trailWidthPx < uav.trailWidthPx)

        val overrideTuning = TargetFlightPhysics.defaultTuning(
            threatType = ThreatType.REACTIVE_UAV,
            speedOverrides = mapOf(ThreatType.REACTIVE_UAV.name to 440)
        )
        assertEquals(440, overrideTuning.speedKmh)
    }

    @Test
    fun smoothTurningLimitsAngularStepPerSecond() {
        val next = TargetFlightPhysics.stepHeadingToward(
            currentDeg = 350f,
            targetDeg = 20f,
            dtSec = 0.5f,
            maxTurnRateDegPerSec = 20f
        )
        // Expected max step = 10 deg across 360 boundary -> 0 deg
        assertTrue("Expected ~0 deg, got $next", abs(TargetFlightPhysics.shortestAngleDelta(next, 0f)) < 0.1f)
    }

    @Test
    fun greatCircleAndSplineProduceSmoothMonotonicPointsWithoutTeleports() {
        val a = LatLon(50.4501, 30.5234) // Kyiv
        val b = LatLon(50.5114, 30.7900) // Brovary
        val c = LatLon(50.3480, 30.9550) // Boryspil
        val mid = TargetFlightPhysics.greatCircleInterpolate(a, c, 0.5)
        assertTrue(mid.lat in 50.3..50.5 && mid.lon in 30.5..31.0)

        val spline = TargetFlightPhysics.buildSmoothSplinePoints(listOf(a, b, c), subdivisionsPerSegment = 6)
        assertTrue(spline.size >= 13)
        // No point should jump wildly outside the bounding corridor
        for (p in spline) {
            assertTrue("Spline lat overshoot: ${p.lat}", p.lat in 50.25..50.60)
            assertTrue("Spline lon overshoot: ${p.lon}", p.lon in 30.45..31.05)
        }

        // Outlier spike filter: UAV cannot jump 150 km in 5 seconds
        assertFalse(
            TargetFlightPhysics.isPlausibleStep(
                from = a,
                to = LatLon(51.80, 30.52),
                elapsedMillis = 5_000L,
                threatType = ThreatType.UAV
            )
        )
    }

    @Test
    fun realisticWhiteDefaultMakesAllTypesWhiteWhileClassicBlackKeepsMissilesColored() {
        // Default REALISTIC_WHITE: ALL targets pure white, differentiated strictly by silhouette shape
        for (type in listOf(
            ThreatType.UAV,
            ThreatType.REACTIVE_UAV,
            ThreatType.RECON_DRONE,
            ThreatType.CRUISE_MISSILE,
            ThreatType.BALLISTIC,
            ThreatType.CAB_GLIDE_BOMB,
            ThreatType.AVIATION,
            ThreatType.HELICOPTER,
            ThreatType.INFO
        )) {
            assertEquals(
                "Expected pure white fill in REALISTIC_WHITE for $type",
                com.example.ui.components.TargetWhiteFill,
                resolveIconFillColor(type, colorblindMode = false, iconSetVariant = IconSetVariant.REALISTIC_WHITE)
            )
        }

        // Optional CLASSIC_BLACK variant still keeps only missiles, ballistics, and KAB colored
        assertTrue(shouldKeepOriginalThreatColor(ThreatType.BALLISTIC))
        assertTrue(shouldKeepOriginalThreatColor(ThreatType.CRUISE_MISSILE))
        assertTrue(shouldKeepOriginalThreatColor(ThreatType.CAB_GLIDE_BOMB))

        assertFalse(shouldKeepOriginalThreatColor(ThreatType.UAV))
        assertFalse(shouldKeepOriginalThreatColor(ThreatType.REACTIVE_UAV))
        assertFalse(shouldKeepOriginalThreatColor(ThreatType.RECON_DRONE))
        assertFalse(shouldKeepOriginalThreatColor(ThreatType.AVIATION))
        assertFalse(shouldKeepOriginalThreatColor(ThreatType.HELICOPTER))

        assertEquals(
            TargetBlackFill,
            resolveIconFillColor(ThreatType.UAV, colorblindMode = false, iconSetVariant = IconSetVariant.CLASSIC_BLACK)
        )
        assertEquals(
            TargetBlackFill,
            resolveIconFillColor(ThreatType.REACTIVE_UAV, colorblindMode = false, iconSetVariant = IconSetVariant.CLASSIC_BLACK)
        )
        assertEquals(
            resolveThreatColor(ThreatType.BALLISTIC, colorblindMode = false),
            resolveIconFillColor(ThreatType.BALLISTIC, colorblindMode = false, iconSetVariant = IconSetVariant.CLASSIC_BLACK)
        )
        assertEquals(
            resolveThreatColor(ThreatType.CRUISE_MISSILE, colorblindMode = false),
            resolveIconFillColor(ThreatType.CRUISE_MISSILE, colorblindMode = false, iconSetVariant = IconSetVariant.CLASSIC_BLACK)
        )
        assertEquals(
            resolveThreatColor(ThreatType.CAB_GLIDE_BOMB, colorblindMode = false),
            resolveIconFillColor(ThreatType.CAB_GLIDE_BOMB, colorblindMode = false, iconSetVariant = IconSetVariant.CLASSIC_BLACK)
        )
        assertNotEquals(
            TargetBlackFill,
            resolveIconFillColor(ThreatType.CRUISE_MISSILE, colorblindMode = false, iconSetVariant = IconSetVariant.CLASSIC_BLACK)
        )
    }

    @Test
    fun mapTilerUrlBuilderRefusesBlankKeyAndUsesConfiguredKey() {
        assertNull(OsmTileEngine.buildMapTilerTileUrl("", isLight = false, z = 10, x = 599, y = 345))
        assertNull(OsmTileEngine.buildMapTilerTileUrl("   ", isLight = true, z = 10, x = 599, y = 345))
        val darkUrl = OsmTileEngine.buildMapTilerTileUrl("DEMO_USER_KEY", isLight = false, z = 12, x = 2396, y = 1380)
        assertEquals(
            "https://api.maptiler.com/maps/dataviz-dark/256/12/2396/1380@2x.png?key=DEMO_USER_KEY",
            darkUrl
        )
        val lightUrl = OsmTileEngine.buildMapTilerTileUrl("DEMO_USER_KEY", isLight = true, z = 12, x = 2396, y = 1380)
        assertEquals(
            "https://api.maptiler.com/maps/dataviz-light/256/12/2396/1380@2x.png?key=DEMO_USER_KEY",
            lightUrl
        )
    }
}
