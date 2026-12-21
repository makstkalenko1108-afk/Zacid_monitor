package com.example

import com.example.data.geo.CityGazetteerData
import com.example.data.geo.LatLon
import com.example.data.model.AdminTargetConfig
import com.example.data.model.DEFAULT_TRIGGER_DICTIONARY
import com.example.data.model.RadarTarget
import com.example.data.model.ThreatType
import com.example.data.model.TrackStatus
import com.example.data.telegram.TargetGeoParser
import com.example.data.telegram.TargetRulesEngine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetEnhancementsTest {

    @After
    fun resetRules() {
        TargetRulesEngine.applyConfig(AdminTargetConfig())
    }

    @Test
    fun mopedyAndMototsyklyClassifyAsUav() {
        val m1 = TargetGeoParser.parseMessage("s1", "ch", "CH", null, "Мопеди на Київщину", 1_700_000_000_000L)
        assertEquals(ThreatType.UAV, m1.threatType)

        val m2 = TargetGeoParser.parseMessage("s2", "ch", "CH", null, "2 мотоцикли над Борисполем", 1_700_000_000_000L)
        assertEquals(ThreatType.UAV, m2.threatType)
        assertTrue(m2.quantity >= 2)
    }

    @Test
    fun directionOnlyMessageDrawsBorderArrowAndIsReplacedByExactCity() {
        val now = 1_700_000_000_000L
        val arrowMsg = TargetGeoParser.parseMessage(
            id = "dir_1",
            channelUsername = "ch",
            channelTitle = "CH",
            regionHint = null,
            rawText = "У напрямку Київщини з півночі БпЛА",
            timestampMillis = now - 60_000L
        )
        assertTrue("Expected direction-only arrow flag", arrowMsg.isDirectionOnlyArrow)
        assertNotNull("Arrow needs oblast border coordinate", arrowMsg.coordinate)

        val arrowFusion = TargetGeoParser.fuseTargets(listOf(arrowMsg), emptyMap(), now, 60)
        assertTrue(arrowFusion.targets.any { it.isDirectionOnlyArrow })

        // Now an exact city fix arrives in Kyiv oblast -> arrow must be replaced by real target
        val cityMsg = TargetGeoParser.parseMessage(
            id = "city_1",
            channelUsername = "ch",
            channelTitle = "CH",
            regionHint = null,
            rawText = "БпЛА над Броварами курс на Київ",
            timestampMillis = now - 20_000L
        )
        val replacedFusion = TargetGeoParser.fuseTargets(listOf(arrowMsg, cityMsg), emptyMap(), now, 60)
        assertFalse("Direction arrow must be replaced once city arrives", replacedFusion.targets.any { it.isDirectionOnlyArrow })
        assertTrue(replacedFusion.targets.any { it.cityId == "brovary" })
    }

    @Test
    fun waveAndAdditiveQuantitiesParseCleanly() {
        val now = 1_700_000_000_000L
        val w2 = TargetGeoParser.parseMessage("w2", "ch", "CH", null, "Друга хвиля шахедів на Київщину", now)
        assertEquals(2, w2.waveNumber)
        assertEquals(ThreatType.UAV, w2.threatType)

        val plus3 = TargetGeoParser.parseMessage("p3", "ch", "CH", null, "Ще 3 цілі на Бровари", now)
        assertEquals(3, plus3.quantity)
        assertTrue(plus3.isAdditiveQuantity)
    }

    @Test
    fun dynamicDictionaryUpdateFromAdminTakesEffectImmediately() {
        val customWord = "жужжалка"
        val updatedDict = DEFAULT_TRIGGER_DICTIONARY.toMutableMap().apply {
            this[ThreatType.UAV.name] = (this[ThreatType.UAV.name].orEmpty() + customWord)
        }
        TargetRulesEngine.applyConfig(AdminTargetConfig(triggerDictionary = updatedDict))

        val parsed = TargetGeoParser.parseMessage("d1", "ch", "CH", null, "2 $customWord над Борисполем", 1_700_000_000_000L)
        assertEquals(ThreatType.UAV, parsed.threatType)
    }

    @Test
    fun strictFallingBindingDoesNotPoisonNeighboringTarget() {
        val now = 1_700_000_000_000L
        val near = RadarTarget(
            id = "t_near",
            threatType = ThreatType.UAV,
            quantity = 1,
            coordinate = LatLon(50.34, 30.62), // ~4 km away
            oblastId = "kyiv_oblast",
            raionId = null,
            cityId = "obukhiv",
            locationLabel = "Обухів",
            destinationLabel = null,
            headingDegrees = 0f,
            headingLabel = "Пн",
            lastSeenMillis = now - 60_000L,
            confidence = 0.9f,
            corroboratingChannels = listOf("ch"),
            latestSummary = "БпЛА"
        )
        val neighborFar = near.copy(
            id = "t_far",
            coordinate = LatLon(50.62, 30.92), // ~38 km away
            locationLabel = "Бровари"
        )
        val chosen = TargetRulesEngine.selectStrictFallingTarget(
            candidates = listOf(near, neighborFar),
            eventCoord = LatLon(50.35, 30.63),
            eventTimeMillis = now,
            preferredThreatType = ThreatType.UAV
        )
        assertEquals("t_near", chosen?.id)

        val tooFar = TargetRulesEngine.selectStrictFallingTarget(
            candidates = listOf(neighborFar),
            eventCoord = LatLon(50.35, 30.63),
            eventTimeMillis = now,
            preferredThreatType = ThreatType.UAV
        )
        assertNull("Neighbor 38 km away must not be marked falling", tooFar)
    }

    @Test
    fun lostTargetRemainsStaleThenExpiresAfterConfiguredTtl() {
        val now = 1_700_000_000_000L
        TargetRulesEngine.applyConfig(AdminTargetConfig(lostTargetTtlMinutes = 25))
        val staleMsg = TargetGeoParser.parseMessage(
            id = "st_1",
            channelUsername = "ch",
            channelTitle = "CH",
            regionHint = null,
            rawText = "Шахед над Борисполем",
            timestampMillis = now - 19 * 60_000L
        )
        val staleFusion = TargetGeoParser.fuseTargets(listOf(staleMsg), emptyMap(), now, 60)
        val staleTarget = staleFusion.targets.firstOrNull()
        assertNotNull("Stale target within 25 min TTL must remain visible", staleTarget)
        assertEquals(TrackStatus.STALE, staleTarget?.status)

        val expiredMsg = TargetGeoParser.parseMessage(
            id = "st_2",
            channelUsername = "ch",
            channelTitle = "CH",
            regionHint = null,
            rawText = "Шахед над Борисполем",
            timestampMillis = now - 28 * 60_000L
        )
        val expiredFusion = TargetGeoParser.fuseTargets(listOf(expiredMsg), emptyMap(), now, 60)
        assertTrue("Target older than 25 min TTL must be removed", expiredFusion.targets.isEmpty())
    }

    @Test
    fun groupSplitAndMergeMaintainAccurateCountsWithoutDuplicates() {
        val now = 1_700_000_000_000L
        val splitMsg = TargetGeoParser.parseMessage(
            id = "sp_1",
            channelUsername = "ch",
            channelTitle = "CH",
            regionHint = null,
            rawText = "4 БпЛА розділились над Полтавою курс на Київ",
            timestampMillis = now - 60_000L
        )
        val splitFusion = TargetGeoParser.fuseTargets(listOf(splitMsg), emptyMap(), now, 60)
        assertEquals("Split group must produce 2 tracks", 2, splitFusion.targets.size)
        assertEquals("Total unit count must stay preserved", 4, splitFusion.targets.sumOf { it.quantity })

        val g1 = TargetGeoParser.parseMessage("mg_1", "ch", "CH", null, "2 шахеди над Броварами на Київ", now - 120_000L)
        val g2 = TargetGeoParser.parseMessage("mg_2", "ch", "CH", null, "2 шахеди над Борисполем на Київ", now - 90_000L)
        val mergeMsg = TargetGeoParser.parseMessage("mg_3", "ch", "CH", null, "Групи БпЛА об'єдналися біля Броварів", now - 30_000L)
        val mergedFusion = TargetGeoParser.fuseTargets(listOf(g1, g2, mergeMsg), emptyMap(), now, 60)
        assertEquals("Merged groups must collapse into 1 track", 1, mergedFusion.targets.size)
    }

    @Test
    fun fullSixtyCaseRealWorldBenchmarkRunsCleanly() {
        val res = TargetRulesEngine.runBenchmarkSuite()
        assertEquals(60, res.totalCases)
        val failedDetails = res.results.filterNot { it.passed }
            .joinToString("\n") { "${it.caseItem.id}: ${it.caseItem.text} -> ${it.actualSummary}" }
        assertTrue("Expected all 60 real-world benchmark cases to pass, failures:\n$failedDetails", res.failedCases == 0)
    }
}
