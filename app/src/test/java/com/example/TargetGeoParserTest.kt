package com.example

import com.example.data.geo.CityGazetteerData
import com.example.data.geo.LatLon
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.geo.UkrainianHighwaysData
import com.example.data.local.CachedPostEntity
import com.example.data.local.HistoricalEventEntity
import com.example.data.model.ChannelCategory
import com.example.data.model.LiveRegionAlert
import com.example.data.model.RadarTarget
import com.example.data.model.RegionAlertState
import com.example.data.model.TargetSourceKind
import com.example.data.model.TelegramChannelInfo
import com.example.data.model.ThreatType
import com.example.data.telegram.AutonomousTelegramFilterEngine
import com.example.data.telegram.DefaultChannelsCatalog
import com.example.data.telegram.FilterRejectionReason
import com.example.data.telegram.TargetGeoParser
import com.example.data.telegram.TrackingConfig
import com.example.ui.components.computeTargetMotionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetGeoParserTest {

    @Test
    fun parsesUavCourseAndFusesCorroboratingChannels() {
        val now = 1_700_000_000_000L
        val m1 = TargetGeoParser.parseMessage(
            id = "1",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "3х БпЛА в районе Белая Церковь, курс на Киев",
            timestampMillis = now - 60_000L
        )
        val m2 = TargetGeoParser.parseMessage(
            id = "2",
            channelUsername = "kpszsu",
            channelTitle = "ПС ЗСУ",
            regionHint = null,
            rawText = "Подтверждаю 3х шахеда в районе Белая Церковь, направление Киев",
            timestampMillis = now - 30_000L
        )

        assertEquals(ThreatType.UAV, m1.threatType)
        assertEquals(3, m1.quantity)
        assertEquals("bila_tserkva", m1.cityId)
        assertEquals("r_kyiv_bila_tserkva", m1.raionId)
        assertEquals("kyiv", m1.targetCityId)
        assertNotNull(m1.headingDegrees)

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(m1, m2),
            channelWeights = mapOf("abk_monitor" to 2.0f, "kpszsu" to 1.5f),
            nowMillis = now,
            retentionMinutes = 35
        )

        assertEquals(1, fusion.targets.size)
        assertEquals(2, fusion.targets.first().corroboratingChannels.size)
        assertTrue(fusion.targets.first().confidence > 0.7f)
        assertEquals(3, fusion.oblastStatuses["kyiv_oblast"]?.activeTargetsCount)
        assertEquals(RegionAlertState.WARNING, fusion.raionStatuses["r_kyiv_bila_tserkva"]?.alertState)

        val target = fusion.targets.first()
        assertNotNull(target.nextApproachingEtaMinutes)
        assertNotNull(target.nextApproachingTimeMillis)
        val clearRaionsWithEta = fusion.raionStatuses.values.count {
            it.alertState == RegionAlertState.WATCH && it.etaMinutes != null
        }
        assertEquals("Estimated alert start WATCH predictions must be disabled", 0, clearRaionsWithEta)
    }

    @Test
    fun parsesMultiRaionAirAlertAndMergesLiveDistrictAlerts() {
        val now = 1_700_000_000_000L
        val alertMsg = TargetGeoParser.parseMessage(
            id = "alert_1",
            channelUsername = "air_alert_ua",
            channelTitle = "Повітряна Тривога",
            regionHint = null,
            rawText = "🔴 Повітряна тривога в Сумський район, Конотопський район та Шосткинський район!",
            timestampMillis = now - 120 * 60_000L // 2 hours ago, still active until all-clear!
        )
        assertEquals(ThreatType.AIR_ALERT, alertMsg.threatType)
        assertTrue(alertMsg.mentionedRaionIds.contains("r_sum_sumy"))
        assertTrue(alertMsg.mentionedRaionIds.contains("r_sum_konotop"))
        assertTrue(alertMsg.mentionedRaionIds.contains("r_sum_shostka"))

        val clearMsg = TargetGeoParser.parseMessage(
            id = "clear_1",
            channelUsername = "air_alert_ua",
            channelTitle = "Повітряна Тривога",
            regionHint = null,
            rawText = "🟢 Відбій повітряної тривоги в Конотопський район",
            timestampMillis = now - 10 * 60_000L
        )
        assertEquals(ThreatType.ALL_CLEAR, clearMsg.threatType)

        val liveAlerts = listOf(
            LiveRegionAlert(
                raionId = "r_kyiv_brovary",
                oblastId = "kyiv_oblast",
                regionName = "Броварський район",
                startedAtMillis = now - 300_000L
            )
        )

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(alertMsg, clearMsg),
            channelWeights = mapOf("air_alert_ua" to 1.3f),
            nowMillis = now,
            retentionMinutes = 35,
            liveAlerts = liveAlerts
        )

        assertEquals(RegionAlertState.CRITICAL, fusion.raionStatuses["r_sum_sumy"]?.alertState)
        assertEquals(RegionAlertState.CRITICAL, fusion.raionStatuses["r_sum_shostka"]?.alertState)
        assertEquals(RegionAlertState.CLEAR, fusion.raionStatuses["r_sum_konotop"]?.alertState)
        assertEquals(RegionAlertState.CRITICAL, fusion.raionStatuses["r_kyiv_brovary"]?.alertState)
        assertEquals(RegionAlertState.CLEAR, fusion.raionStatuses["r_kyiv_bucha"]?.alertState)
    }

    @Test
    fun allClearClearsOlderTargetsInSameOblast() {
        val now = 1_700_000_000_000L
        val threat = TargetGeoParser.parseMessage(
            id = "1",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "Ракета на Одесса",
            timestampMillis = now - 300_000L
        )
        val clear = TargetGeoParser.parseMessage(
            id = "2",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "Одесса - відбій тривоги, чисто",
            timestampMillis = now - 60_000L
        )

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(threat, clear),
            channelWeights = mapOf("abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )
        assertTrue(fusion.targets.isEmpty())
    }

    @Test
    fun boundariesAndAbkCatalogAreCompleteAndValid() {
        assertTrue(OblastPolygonsData.nationalBorder.size >= 50)
        assertEquals(26, OblastPolygonsData.oblasts.size)
        assertTrue(RaionBoundariesData.raions.size >= 130)
        assertEquals(10, RaionBoundariesData.kyivDistricts().size)
        assertTrue("Expected comprehensive settlements gazetteer >= 500, got ${CityGazetteerData.cities.size}", CityGazetteerData.cities.size >= 500)
        val kyivOblastCount = CityGazetteerData.cities.count { it.oblastId == "kyiv_oblast" }
        assertTrue("Expected Kyiv Oblast settlements >= 150, got $kyivOblastCount", kyivOblastCount >= 150)
        assertTrue(DefaultChannelsCatalog.builtInChannels.any { it.username == "abk_monitor" })

        val uniqueIds = CityGazetteerData.cities.map { it.id }.toSet()
        assertEquals(CityGazetteerData.cities.size, uniqueIds.size)

        OblastPolygonsData.oblasts.forEach { ob ->
            assertTrue("Polygon too small for ${ob.id}", ob.polygon.size >= 6)
        }
        assertTrue("Expected Dnipro reservoirs & estuaries", OblastPolygonsData.waterBodies.size >= 6)
        val containmentChecks = listOf(
            "kyiv" to "kyiv_city",
            "bila_tserkva" to "kyiv_oblast",
            "chernihiv" to "chernihiv",
            "sumy" to "sumy",
            "zhytomyr" to "zhytomyr",
            "rivne" to "rivne",
            "lutsk" to "volyn",
            "lviv" to "lviv",
            "uzhhorod" to "zakarpattia",
            "ivano_frankivsk" to "ivano_frankivsk",
            "ternopil" to "ternopil",
            "khmelnytskyi" to "khmelnytskyi",
            "chernivtsi" to "chernivtsi",
            "vinnytsia" to "vinnytsia",
            "cherkasy" to "cherkasy",
            "uman" to "cherkasy",
            "poltava" to "poltava",
            "kropyvnytskyi" to "kirovohrad",
            "kryvyi_rih" to "dnipro",
            "dnipro" to "dnipro",
            "zaporizhzhia" to "zaporizhzhia",
            "melitopol" to "zaporizhzhia",
            "berdiansk" to "zaporizhzhia",
            "kharkiv" to "kharkiv",
            "izium" to "kharkiv",
            "odesa" to "odesa",
            "izmail" to "odesa",
            "mykolaiv" to "mykolaiv",
            "kherson" to "kherson",
            "simferopol" to "crimea",
            "mariupol" to "donetsk",
            "donetsk" to "donetsk",
            "luhansk" to "luhansk"
        )
        containmentChecks.forEach { (cityId, oblastId) ->
            val city = CityGazetteerData.cities.first { it.id == cityId }
            val oblast = OblastPolygonsData.findOblastById(oblastId)!!
            assertTrue(
                "Expected city $cityId to lie inside oblast $oblastId",
                com.example.data.geo.GeoMath.containsPoint(oblast.polygon, city.center)
            )
        }
        RaionBoundariesData.raions.forEach { rn ->
            assertTrue("Raion polygon too small for ${rn.id}", rn.polygon.size >= 3)
        }
        CityGazetteerData.cities.forEach { city ->
            assertTrue("City boundary missing for ${city.id}", city.boundaryPolygon.size >= 6)
        }
    }

    @Test
    fun kyivCityAlertAppliesToAllTenDistrictsWhileMovingTargetsTrackByDistrictAndWaypoints() {
        val now = 1_700_000_000_000L
        val kyivAlert = TargetGeoParser.parseMessage(
            id = "kyiv_alert_1",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "🔴 Повітряна тривога в м. Київ! Всім в укриття.",
            timestampMillis = now - 120_000L
        )
        val kyivUavRoute = TargetGeoParser.parseMessage(
            id = "kyiv_uav_1",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "2х БпЛА над Оболонь, рух через Поділ (Виноградар), курс на Печерськ",
            timestampMillis = now - 45_000L
        )

        assertEquals("r_kyiv_obolonskyi", kyivUavRoute.raionId)
        assertTrue("Expected multi-point waypoints >= 3, got ${kyivUavRoute.routePoints.size}", kyivUavRoute.routePoints.size >= 3)

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(kyivAlert, kyivUavRoute),
            channelWeights = mapOf("abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )

        // All 10 Kyiv City administrative districts must have CRITICAL alert from city-wide Kyiv alert
        RaionBoundariesData.kyivDistricts().forEach { district ->
            assertEquals(
                "Expected CRITICAL alert in Kyiv district ${district.id}",
                RegionAlertState.CRITICAL,
                fusion.raionStatuses[district.id]?.alertState
            )
        }

        // Only Оболонський р-н holds the active UAV target count inside Kyiv
        assertEquals(2, fusion.raionStatuses["r_kyiv_obolonskyi"]?.activeTargetsCount)
        assertEquals(0, fusion.raionStatuses["r_kyiv_darnytskyi"]?.activeTargetsCount)

        val uavTarget = fusion.targets.first()
        assertTrue("Expected target waypoints >= 3", uavTarget.waypoints.size >= 3)
        assertTrue(uavTarget.waypointLabels.any { it.contains("Оболонь") })
        assertTrue(uavTarget.waypointLabels.any { it.contains("Печерськ") })
    }

    @Test
    fun homeLocationCorridorFilteringIgnoresRivneWhenUserInKyiv() {
        val now = 1_700_000_000_000L
        val kyivHome = com.example.data.model.HomeLocation(
            cityId = "kyiv",
            raionId = "r_kyiv_city",
            oblastId = "kyiv_city",
            displayLabel = "Київ"
        )
        val uavToRivne = TargetGeoParser.parseMessage(
            id = "rivne_1",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "2х БпЛА в районі Житомир, курс на Рівне",
            timestampMillis = now - 60_000L
        )
        val uavToKyiv = TargetGeoParser.parseMessage(
            id = "kyiv_1",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "3х БпЛА в районі Біла Церква, курс на Київ",
            timestampMillis = now - 60_000L
        )

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(uavToRivne, uavToKyiv),
            channelWeights = mapOf("abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )
        val rivneTarget = fusion.targets.first { it.destinationLabel == "Рівне" }
        val kyivTarget = fusion.targets.first { it.destinationLabel == "Київ" }

        val rivneRel = TargetGeoParser.evaluateHomeRelevance(rivneTarget, kyivHome)
        val kyivRel = TargetGeoParser.evaluateHomeRelevance(kyivTarget, kyivHome)

        assertTrue("Target heading to Rivne should NOT alert Kyiv user", !rivneRel.isRelevant)
        assertTrue("Target heading to Kyiv MUST alert Kyiv user", kyivRel.isRelevant)
        assertNotNull(kyivRel.etaMinutes)
    }

    @Test
    fun splitsMultiRegionCompoundMessageIntoSeparateTargets() {
        val now = 1_700_000_000_000L
        val decision = com.example.data.telegram.AutonomousTelegramFilterEngine.filterAndParsePost(
            id = "multi_1",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "• БпЛА на Вінниччині\n• БпЛА в районі Запоріжжя",
            timestampMillis = now - 30_000L
        )

        val segments = decision.segments
        assertEquals("Expected 2 separate parsed targets", 2, segments.size)
        val oblastiIds = segments.mapNotNull { it.oblastId }.toSet()
        assertTrue(oblastiIds.contains("vinnytsia"))
        assertTrue(oblastiIds.contains("zaporizhzhia"))

        val fusion = TargetGeoParser.fuseTargets(
            messages = segments,
            channelWeights = mapOf("abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )
        assertEquals("Expected 2 independent RadarTargets on map", 2, fusion.targets.size)
        assertEquals(RegionAlertState.WARNING, fusion.oblastStatuses["vinnytsia"]?.alertState)
        assertEquals(RegionAlertState.WARNING, fusion.oblastStatuses["zaporizhzhia"]?.alertState)
    }

    @Test
    fun splitsNewlineAndEmojiSeparatedThreatsAndComputesMissileCourse() {
        val now = 1_700_000_000_000L
        val decision = com.example.data.telegram.AutonomousTelegramFilterEngine.filterAndParsePost(
            id = "multi_2",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "❗️2х БпЛА на Полтавщині\n🚀 Крилата ракета Кропивницький -> Умань -> Вінниця",
            timestampMillis = now - 20_000L
        )
        val segments = decision.segments
        assertEquals(2, segments.size)
        assertTrue(segments.any { it.threatType == ThreatType.UAV && it.oblastId == "poltava" })
        val missileSeg = segments.first { it.threatType == ThreatType.CRUISE_MISSILE }
        assertTrue(missileSeg.routePoints.size >= 3)

        val fusion = TargetGeoParser.fuseTargets(
            messages = segments,
            channelWeights = mapOf("abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )
        assertEquals(2, fusion.targets.size)
        val missileTarget = fusion.targets.first { it.threatType == ThreatType.CRUISE_MISSILE }
        assertNotNull(missileTarget.headingDegrees)
        assertEquals(RegionAlertState.CRITICAL, fusion.oblastStatuses["kirovohrad"]?.alertState)
        assertEquals(RegionAlertState.WARNING, fusion.oblastStatuses["poltava"]?.alertState)
    }

    @Test
    fun coMentionedOblastAndCapitalAlertActivatesAllRaionsInOblast() {
        val now = 1_700_000_000_000L
        val msg = TargetGeoParser.parseMessage(
            id = "kha_full_1",
            channelUsername = "ukrainealarmsignal",
            channelTitle = "єТривога",
            regionHint = null,
            rawText = "🔴 Повітряна тривога: Харківська область (м. Харків)",
            timestampMillis = now - 60_000L
        )
        assertEquals(ThreatType.AIR_ALERT, msg.threatType)

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(msg),
            channelWeights = mapOf("ukrainealarmsignal" to 1.65f),
            nowMillis = now,
            retentionMinutes = 35
        )
        val kharkivRaions = RaionBoundariesData.raions.filter { it.oblastId == "kharkiv" }
        assertTrue(kharkivRaions.size >= 5)
        kharkivRaions.forEach { raion ->
            assertEquals(
                "Expected CRITICAL alert across whole Kharkiv oblast (${raion.id})",
                RegionAlertState.CRITICAL,
                fusion.raionStatuses[raion.id]?.alertState
            )
        }
    }

    @Test
    fun multipleChannelReportsProduceValidTargetsAndMixedAlertStates() {
        val now = 1_700_000_000_000L
        val msgs = listOf(
            TargetGeoParser.parseMessage("s1", "abk_monitor", "ABK_MONITOR", null, "3х БпЛА в районі Бровари, курс на Київ", now - 60_000L),
            TargetGeoParser.parseMessage("s2", "kpszsu", "ПС ЗСУ", null, "Крилата ракета через Біла Церква, курс на Житомир", now - 40_000L),
            TargetGeoParser.parseMessage("s3", "abk_monitor", "ABK_MONITOR", null, "Пуск балістики з Криму у напрямку Дніпро", now - 25_000L),
            TargetGeoParser.parseMessage("s4", "ukrainealarmsignal", "єТривога", null, "Повітряна тривога! Київська область", now - 20_000L),
            TargetGeoParser.parseMessage("s5", "abk_monitor", "ABK_MONITOR", null, "2х БпЛА в районі Миргород, курс на Полтава", now - 15_000L)
        )
        val fusion = TargetGeoParser.fuseTargets(
            messages = msgs,
            channelWeights = mapOf("ukrainealarmsignal" to 1.65f, "abk_monitor" to 2.0f, "kpszsu" to 1.8f),
            nowMillis = now,
            retentionMinutes = 35
        )
        assertTrue(fusion.targets.any { it.threatType == ThreatType.UAV })
        assertTrue(fusion.targets.any { it.threatType == ThreatType.CRUISE_MISSILE })
        assertTrue(fusion.targets.any { it.threatType == ThreatType.BALLISTIC && it.launchOriginCoord != null })
        assertTrue(fusion.targets.all { it.coordinate.lat in 44.0..53.0 && it.coordinate.lon in 22.0..41.0 })
        assertTrue(fusion.raionStatuses.values.any { it.alertState == RegionAlertState.CRITICAL })
        assertTrue(fusion.raionStatuses.values.any { it.alertState == RegionAlertState.WARNING })
    }

    @Test
    fun ballisticOriginDetectionPopulatesLauncherCoordinate() {
        val now = 1_700_000_000_000L
        val kurskAlert = TargetGeoParser.parseMessage(
            id = "bal_kursk",
            channelUsername = "ukrainealarmsignal",
            channelTitle = "єТривога",
            regionHint = null,
            rawText = "Загроза балістики з Курська!",
            timestampMillis = now - 30_000L
        )
        assertEquals(ThreatType.BALLISTIC, kurskAlert.threatType)
        assertEquals("Курська обл.", kurskAlert.launchOriginLabel)
        assertNotNull(kurskAlert.launchOriginCoord)
        assertNotNull(kurskAlert.coordinate)

        val crimeaLaunch = TargetGeoParser.parseMessage(
            id = "bal_crimea",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "Пуск балістики з Криму у напрямку Дніпро",
            timestampMillis = now - 20_000L
        )
        assertEquals(ThreatType.BALLISTIC, crimeaLaunch.threatType)
        assertEquals("Крим", crimeaLaunch.launchOriginLabel)
        assertNotNull(crimeaLaunch.launchOriginCoord)
        assertTrue(crimeaLaunch.isHighSpeed)
        assertEquals("dnipro", crimeaLaunch.targetCityId)

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(kurskAlert, crimeaLaunch),
            channelWeights = mapOf("ukrainealarmsignal" to 1.65f, "abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )
        assertTrue(fusion.targets.any { it.launchOriginLabel == "Курська обл." && it.launchOriginCoord != null })
        assertTrue(fusion.targets.any { it.launchOriginLabel == "Крим" && it.launchOriginCoord != null })
    }

    @Test
    fun strictExplicitDestinationCityRuleMatchesOnlyConfiguredDestinationCity() {
        val now = 1_700_000_000_000L
        val irpinHome = com.example.data.model.HomeLocation(
            cityId = "irpin",
            raionId = "r_kyiv_bucha",
            oblastId = "kyiv_oblast",
            displayLabel = "Ірпінь"
        )

        val directReactiveToIrpin = TargetGeoParser.parseMessage(
            id = "rbpla_irpin_direct",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "РБпЛА на Ірпінь",
            timestampMillis = now - 30_000L
        )
        val routedReactiveToIrpin = TargetGeoParser.parseMessage(
            id = "rbpla_irpin_route",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "РБпЛА Київ -> Ірпінь",
            timestampMillis = now - 25_000L
        )
        val highSpeedToIrpin = TargetGeoParser.parseMessage(
            id = "hs_irpin",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "Високошвидкісна ціль на Ірпінь",
            timestampMillis = now - 20_000L
        )
        val reactiveToRivne = TargetGeoParser.parseMessage(
            id = "rbpla_rivne",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "РБпЛА на Рівне",
            timestampMillis = now - 15_000L
        )
        val reactiveOverIrpinNoDest = TargetGeoParser.parseMessage(
            id = "rbpla_over_irpin",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "РБпЛА над Ірпінь",
            timestampMillis = now - 10_000L
        )

        assertTrue(directReactiveToIrpin.isReactiveUav)
        assertEquals("irpin", directReactiveToIrpin.targetCityId)
        assertTrue(routedReactiveToIrpin.isReactiveUav)
        assertEquals("irpin", routedReactiveToIrpin.targetCityId)
        assertTrue(highSpeedToIrpin.isHighSpeed)
        assertEquals("irpin", highSpeedToIrpin.targetCityId)
        assertEquals(null, reactiveOverIrpinNoDest.targetCityId)

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(directReactiveToIrpin, highSpeedToIrpin, reactiveToRivne),
            channelWeights = mapOf("abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )
        val irpinReactiveTarget = fusion.targets.first { it.isReactiveUav && it.targetCityId == "irpin" }
        val irpinHighSpeedTarget = fusion.targets.first { it.isHighSpeed && it.targetCityId == "irpin" }
        val rivneTarget = fusion.targets.first { it.targetCityId == "rivne" }

        assertTrue(TargetGeoParser.matchesExplicitHomeCityDestination(irpinReactiveTarget, irpinHome))
        assertTrue(TargetGeoParser.matchesExplicitHomeCityDestination(irpinHighSpeedTarget, irpinHome))
        org.junit.Assert.assertFalse(TargetGeoParser.matchesExplicitHomeCityDestination(rivneTarget, irpinHome))

        val overOnlyFusion = TargetGeoParser.fuseTargets(
            messages = listOf(reactiveOverIrpinNoDest),
            channelWeights = mapOf("abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )
        org.junit.Assert.assertFalse(
            TargetGeoParser.matchesExplicitHomeCityDestination(overOnlyFusion.targets.first(), irpinHome)
        )
    }

    @Test
    fun kabAndAviationTriggerCriticalRedWhileOnlyUavTriggersWarningYellow() {
        val now = 1_700_000_000_000L

        assertEquals(RegionAlertState.CRITICAL, TargetGeoParser.threatToAlertState(ThreatType.CAB_GLIDE_BOMB))
        assertEquals(RegionAlertState.CRITICAL, TargetGeoParser.threatToAlertState(ThreatType.AVIATION))
        assertEquals(RegionAlertState.CRITICAL, TargetGeoParser.threatToAlertState(ThreatType.BALLISTIC))
        assertEquals(RegionAlertState.CRITICAL, TargetGeoParser.threatToAlertState(ThreatType.CRUISE_MISSILE))
        assertEquals(RegionAlertState.CRITICAL, TargetGeoParser.threatToAlertState(ThreatType.AIR_ALERT))
        assertEquals(RegionAlertState.WARNING, TargetGeoParser.threatToAlertState(ThreatType.UAV))
        assertEquals(RegionAlertState.WATCH, TargetGeoParser.threatToAlertState(ThreatType.RECON_DRONE))
        assertEquals(RegionAlertState.CLEAR, TargetGeoParser.threatToAlertState(null))

        val kabMsg = TargetGeoParser.parseMessage(
            id = "kab_kupyansk",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = "Харківська",
            rawText = "КАБ в районі Куп'янськ",
            timestampMillis = now - 15_000L
        )
        val aviationMsg = TargetGeoParser.parseMessage(
            id = "avi_vovchansk",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = "Харківська",
            rawText = "Бойова авіація Су-34 в районі Вовчанськ",
            timestampMillis = now - 12_000L
        )
        val uavMsg = TargetGeoParser.parseMessage(
            id = "uav_brovary",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = "Київська",
            rawText = "БпЛА в районі Бровари",
            timestampMillis = now - 10_000L
        )
        val reactiveUavMsg = TargetGeoParser.parseMessage(
            id = "rbpla_irpin",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = "Київська",
            rawText = "РБпЛА на Ірпінь",
            timestampMillis = now - 5_000L
        )

        assertEquals(ThreatType.CAB_GLIDE_BOMB, kabMsg.threatType)
        assertEquals(ThreatType.AVIATION, aviationMsg.threatType)
        assertEquals(ThreatType.UAV, uavMsg.threatType)
        assertEquals(ThreatType.REACTIVE_UAV, reactiveUavMsg.threatType)

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(kabMsg, aviationMsg, uavMsg, reactiveUavMsg),
            channelWeights = mapOf("abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )

        val kupianskRaion = kabMsg.raionId ?: error("Expected raion for Куп'янськ")
        val vovchanskRaion = aviationMsg.raionId ?: error("Expected raion for Вовчанськ")
        val brovaryRaion = uavMsg.raionId ?: error("Expected raion for Бровари")
        val buchaRaion = reactiveUavMsg.raionId ?: error("Expected raion for Ірпінь")

        assertEquals(RegionAlertState.CRITICAL, fusion.raionStatuses[kupianskRaion]?.alertState)
        assertEquals(RegionAlertState.CRITICAL, fusion.raionStatuses[vovchanskRaion]?.alertState)
        assertEquals(RegionAlertState.CRITICAL, fusion.oblastStatuses["kharkiv"]?.alertState)
        assertEquals(RegionAlertState.WARNING, fusion.raionStatuses[brovaryRaion]?.alertState)
        assertEquals(RegionAlertState.WARNING, fusion.raionStatuses[buchaRaion]?.alertState)
        assertEquals(RegionAlertState.WARNING, fusion.oblastStatuses["kyiv_oblast"]?.alertState)
    }

    @Test
    fun authoritativeAlertChannelsRestrictsAlertsAndAllClearsToUkraineAlarmSignal() {
        val now = 1_700_000_000_000L

        val nonAuthSumyAlert = TargetGeoParser.parseMessage(
            id = "other_sumy",
            channelUsername = "air_alert_ua",
            channelTitle = "Other Alert",
            regionHint = null,
            rawText = "🔴 Повітряна тривога: Сумська область",
            timestampMillis = now - 60_000L
        )
        val authOdesaAlert = TargetGeoParser.parseMessage(
            id = "uas_odesa",
            channelUsername = "ukrainealarmsignal",
            channelTitle = "UkraineAlarmSignal",
            regionHint = null,
            rawText = "🔴 Повітряна тривога: Одеська область",
            timestampMillis = now - 50_000L
        )
        val nonAuthOdesaClear = TargetGeoParser.parseMessage(
            id = "other_odesa_clear",
            channelUsername = "air_alert_ua",
            channelTitle = "Other Alert",
            regionHint = null,
            rawText = "🟢 Відбій повітряної тривоги: Одеська область",
            timestampMillis = now - 20_000L
        )
        val kpszsuUav = TargetGeoParser.parseMessage(
            id = "kpszsu_uav_poltava",
            channelUsername = "kpszsu",
            channelTitle = "ПС ЗСУ",
            regionHint = null,
            rawText = "БпЛА в районі Полтава",
            timestampMillis = now - 15_000L
        )

        val fusion1 = TargetGeoParser.fuseTargets(
            messages = listOf(nonAuthSumyAlert, authOdesaAlert, nonAuthOdesaClear, kpszsuUav),
            channelWeights = mapOf("ukrainealarmsignal" to 2.5f, "air_alert_ua" to 1.3f, "kpszsu" to 1.8f),
            nowMillis = now,
            retentionMinutes = 35,
            alertAuthoritativeChannels = setOf("ukrainealarmsignal")
        )

        // Non-authoritative AIR_ALERT is ignored; authoritative Odesa alert ignores non-authoritative ALL_CLEAR
        assertEquals(RegionAlertState.CLEAR, fusion1.oblastStatuses["sumy"]?.alertState)
        assertEquals(RegionAlertState.CRITICAL, fusion1.oblastStatuses["odesa"]?.alertState)
        // Operational UAV targets from other channels still appear normally
        assertTrue(fusion1.targets.any { it.oblastId == "poltava" && it.threatType == ThreatType.UAV })
        assertEquals(RegionAlertState.WARNING, fusion1.oblastStatuses["poltava"]?.alertState)

        val authOdesaClear = TargetGeoParser.parseMessage(
            id = "uas_odesa_clear",
            channelUsername = "ukrainealarmsignal",
            channelTitle = "UkraineAlarmSignal",
            regionHint = null,
            rawText = "🟢 Відбій повітряної тривоги: Одеська область",
            timestampMillis = now - 5_000L
        )

        val fusion2 = TargetGeoParser.fuseTargets(
            messages = listOf(authOdesaAlert, authOdesaClear),
            channelWeights = mapOf("ukrainealarmsignal" to 2.5f),
            nowMillis = now,
            retentionMinutes = 35,
            alertAuthoritativeChannels = setOf("ukrainealarmsignal")
        )
        assertEquals(RegionAlertState.CLEAR, fusion2.oblastStatuses["odesa"]?.alertState)
    }

    @Test
    fun persistedLiveAlertsRemainActiveWithZeroTargetsUntilAllClear() {
        val now = 1_700_000_000_000L
        val persistedAlert = com.example.data.model.LiveRegionAlert(
            raionId = null,
            oblastId = "sumy",
            regionName = "Сумська область",
            startedAtMillis = now - 5 * 60 * 60_000L, // 5 hours ago (long past target retention)
            threatType = ThreatType.AIR_ALERT
        )

        val fusionWithZeroTargets = TargetGeoParser.fuseTargets(
            messages = emptyList(),
            channelWeights = mapOf("ukrainealarmsignal" to 2.5f),
            nowMillis = now,
            retentionMinutes = 35,
            liveAlerts = listOf(persistedAlert),
            alertAuthoritativeChannels = setOf("ukrainealarmsignal")
        )
        assertTrue(fusionWithZeroTargets.targets.isEmpty())
        assertEquals(RegionAlertState.CRITICAL, fusionWithZeroTargets.oblastStatuses["sumy"]?.alertState)

        val newerClear = TargetGeoParser.parseMessage(
            id = "uas_sumy_clear",
            channelUsername = "ukrainealarmsignal",
            channelTitle = "UkraineAlarmSignal",
            regionHint = null,
            rawText = "🟢 Відбій повітряної тривоги: Сумська область",
            timestampMillis = now - 10_000L
        )
        val fusionCleared = TargetGeoParser.fuseTargets(
            messages = listOf(newerClear),
            channelWeights = mapOf("ukrainealarmsignal" to 2.5f),
            nowMillis = now,
            retentionMinutes = 35,
            liveAlerts = listOf(persistedAlert),
            alertAuthoritativeChannels = setOf("ukrainealarmsignal")
        )
        assertEquals(RegionAlertState.CLEAR, fusionCleared.oblastStatuses["sumy"]?.alertState)
    }

    @Test
    fun ukraineAlarmSignalOblastsRaionsDeclensionsAndAllClearWithWeaponMentionsWork() {
        val now = 1_700_000_000_000L

        val chernihivAlert = TargetGeoParser.parseMessage(
            id = "uas_cn_1",
            channelUsername = "ukrainealarmsignal",
            channelTitle = "UkraineAlarmSignal",
            regionHint = null,
            rawText = "🔴 Повітряна тривога в Чернігівській області (загроза БпЛА)",
            timestampMillis = now - 120_000L
        )
        assertEquals(ThreatType.AIR_ALERT, chernihivAlert.threatType)
        assertEquals("chernihiv", chernihivAlert.oblastId)

        val ivanoFrankivskAlert = TargetGeoParser.parseMessage(
            id = "uas_if_1",
            channelUsername = "ukrainealarmsignal",
            channelTitle = "UkraineAlarmSignal",
            regionHint = null,
            rawText = "🔴 Повітряна тривога!\n#Івано_Франківська_область",
            timestampMillis = now - 110_000L
        )
        assertEquals(ThreatType.AIR_ALERT, ivanoFrankivskAlert.threatType)
        assertEquals("ivano_frankivsk", ivanoFrankivskAlert.oblastId)

        val nikopolAlert = TargetGeoParser.parseMessage(
            id = "uas_nik_1",
            channelUsername = "ukrainealarmsignal",
            channelTitle = "UkraineAlarmSignal",
            regionHint = null,
            rawText = "🔴 Повітряна тривога: у Нікопольському районі",
            timestampMillis = now - 100_000L
        )
        assertEquals(ThreatType.AIR_ALERT, nikopolAlert.threatType)
        assertTrue(nikopolAlert.mentionedRaionIds.contains("r_dni_nikopol"))

        val brovaryAlert = TargetGeoParser.parseMessage(
            id = "uas_bro_1",
            channelUsername = "ukrainealarmsignal",
            channelTitle = "UkraineAlarmSignal",
            regionHint = null,
            rawText = "🔴 Загроза для Броварського району, Київська область",
            timestampMillis = now - 90_000L
        )
        assertEquals(ThreatType.AIR_ALERT, brovaryAlert.threatType)
        assertTrue(brovaryAlert.mentionedRaionIds.contains("r_kyiv_brovary"))

        // Explicit all-clear mentioning weapon ("відбій загрози БпЛА") MUST be ALL_CLEAR, not UAV!
        val chernihivClear = TargetGeoParser.parseMessage(
            id = "uas_cn_clear",
            channelUsername = "ukrainealarmsignal",
            channelTitle = "UkraineAlarmSignal",
            regionHint = null,
            rawText = "🟢 Відбій загрози БпЛА в Чернігівській області",
            timestampMillis = now - 10_000L
        )
        assertEquals(ThreatType.ALL_CLEAR, chernihivClear.threatType)

        // Kyiv Oblast alert must NOT trigger Kyiv City and vice versa
        val kyivOblastOnlyAlert = TargetGeoParser.parseMessage(
            id = "uas_ko_1",
            channelUsername = "ukrainealarmsignal",
            channelTitle = "UkraineAlarmSignal",
            regionHint = null,
            rawText = "🔴 Повітряна тривога в Київській області!",
            timestampMillis = now - 80_000L
        )
        assertEquals("kyiv_oblast", kyivOblastOnlyAlert.oblastId)

        // Dnipro Oblast vs Kyiv City "Дніпровський район" disambiguation
        val dniproOblastRaion = TargetGeoParser.parseMessage(
            id = "uas_dni_dnipro_r",
            channelUsername = "ukrainealarmsignal",
            channelTitle = "UkraineAlarmSignal",
            regionHint = null,
            rawText = "🔴 Повітряна тривога: Дніпропетровська область, Дніпровський район",
            timestampMillis = now - 70_000L
        )
        assertTrue(dniproOblastRaion.mentionedRaionIds.contains("r_dni_dnipro"))
        org.junit.Assert.assertFalse(dniproOblastRaion.mentionedRaionIds.contains("r_kyiv_dniprovskyi"))

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(
                chernihivAlert,
                chernihivClear,
                ivanoFrankivskAlert,
                nikopolAlert,
                brovaryAlert,
                kyivOblastOnlyAlert,
                dniproOblastRaion
            ),
            channelWeights = mapOf("ukrainealarmsignal" to 2.5f),
            nowMillis = now,
            retentionMinutes = 35,
            alertAuthoritativeChannels = setOf("ukrainealarmsignal")
        )

        assertEquals(RegionAlertState.CLEAR, fusion.oblastStatuses["chernihiv"]?.alertState)
        assertEquals(RegionAlertState.CRITICAL, fusion.oblastStatuses["ivano_frankivsk"]?.alertState)
        assertEquals(RegionAlertState.CRITICAL, fusion.raionStatuses["r_dni_nikopol"]?.alertState)
        assertEquals(RegionAlertState.CRITICAL, fusion.raionStatuses["r_kyiv_brovary"]?.alertState)
        assertEquals(RegionAlertState.CRITICAL, fusion.oblastStatuses["kyiv_oblast"]?.alertState)
        assertEquals(RegionAlertState.CLEAR, fusion.oblastStatuses["kyiv_city"]?.alertState)
        assertEquals(RegionAlertState.CRITICAL, fusion.raionStatuses["r_dni_dnipro"]?.alertState)
        assertEquals(RegionAlertState.CLEAR, fusion.raionStatuses["r_kyiv_dniprovskyi"]?.alertState)
    }

    @Test
    fun replyChainMovesTargetToTroieshchynaAndKeepsStableTrackId() {
        val now = 1_700_000_000_000L
        val channels = listOf(
            TelegramChannelInfo("abk_monitor", "ABK_MONITOR", ChannelCategory.UAV_MISSILE, reliabilityWeight = 2.0f)
        )
        val p1 = CachedPostEntity(
            id = "abk_monitor_101",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            rawText = "Київ РБпЛА",
            timestampMillis = now - 180_000L
        )
        val p2 = CachedPostEntity(
            id = "abk_monitor_102",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            rawText = "Троєщина",
            timestampMillis = now - 60_000L,
            replyToPostId = "abk_monitor_101"
        )

        val step1Batch = AutonomousTelegramFilterEngine.processBatch(listOf(p1), channels)
        val step1Fusion = TargetGeoParser.fuseTargets(
            messages = step1Batch.parsedMessages,
            channelWeights = mapOf("abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )
        assertEquals(1, step1Fusion.targets.size)
        val initialTarget = step1Fusion.targets.first()
        assertEquals("kyiv", initialTarget.cityId)
        assertTrue(initialTarget.isReactiveUav)

        val step2Batch = AutonomousTelegramFilterEngine.processBatch(listOf(p1, p2), channels)
        val step2Fusion = TargetGeoParser.fuseTargets(
            messages = step2Batch.parsedMessages,
            channelWeights = mapOf("abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )
        assertEquals(1, step2Fusion.targets.size)
        val movedTarget = step2Fusion.targets.first()
        assertEquals("Track ID must remain stable for one-way animation", initialTarget.id, movedTarget.id)
        assertEquals("kyiv_troieshchyna", movedTarget.cityId)
        assertEquals("r_kyiv_desnianskyi", movedTarget.raionId)
        assertTrue(movedTarget.isReactiveUav)
        assertEquals(2, movedTarget.waypoints.size)
        assertEquals(listOf("Київ", "Троєщина"), movedTarget.waypointLabels)
        assertFalse(movedTarget.isDowned)
    }

    @Test
    fun nonReplyLogicalFollowUpMovesTargetWithoutExplicitReplyId() {
        val now = 1_700_000_000_000L
        val channels = listOf(
            TelegramChannelInfo("abk_monitor", "ABK_MONITOR", ChannelCategory.UAV_MISSILE, reliabilityWeight = 2.0f)
        )
        val p1 = CachedPostEntity(
            id = "abk_monitor_201",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            rawText = "Київ РБпЛА",
            timestampMillis = now - 150_000L
        )
        val p2 = CachedPostEntity(
            id = "abk_monitor_202",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            rawText = "Троєщина",
            timestampMillis = now - 30_000L,
            replyToPostId = null
        )

        val batch = AutonomousTelegramFilterEngine.processBatch(listOf(p1, p2), channels)
        val fusion = TargetGeoParser.fuseTargets(
            messages = batch.parsedMessages,
            channelWeights = mapOf("abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )
        assertEquals(1, fusion.targets.size)
        val target = fusion.targets.first()
        assertEquals("kyiv_troieshchyna", target.cityId)
        assertEquals(2, target.waypoints.size)
        assertTrue(target.isReactiveUav)
    }

    @Test
    fun nonReplyTakedownBlinksWhileReplyTakedownRemovesTarget() {
        val now = 1_700_000_000_000L
        val channels = listOf(
            TelegramChannelInfo("abk_monitor", "ABK_MONITOR", ChannelCategory.UAV_MISSILE, reliabilityWeight = 2.0f)
        )
        val p1 = CachedPostEntity(
            id = "abk_monitor_301",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            rawText = "Київ РБпЛА",
            timestampMillis = now - 240_000L
        )
        val p2 = CachedPostEntity(
            id = "abk_monitor_302",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            rawText = "Троєщина",
            timestampMillis = now - 120_000L,
            replyToPostId = "abk_monitor_301"
        )
        val nonReplyDowned = CachedPostEntity(
            id = "abk_monitor_303",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            rawText = "Збили на Троєщині",
            timestampMillis = now - 60_000L,
            replyToPostId = null
        )

        val blinkingBatch = AutonomousTelegramFilterEngine.processBatch(
            listOf(p1, p2, nonReplyDowned),
            channels
        )
        val blinkingFusion = TargetGeoParser.fuseTargets(
            messages = blinkingBatch.parsedMessages,
            channelWeights = mapOf("abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )
        assertEquals("Non-reply takedown must keep target blinking on map", 1, blinkingFusion.targets.size)
        assertTrue(blinkingFusion.targets.first().isDowned)
        assertEquals("kyiv_troieshchyna", blinkingFusion.targets.first().cityId)

        val replyDowned = CachedPostEntity(
            id = "abk_monitor_304",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            rawText = "Збили",
            timestampMillis = now - 20_000L,
            replyToPostId = "abk_monitor_302"
        )
        val removedBatch = AutonomousTelegramFilterEngine.processBatch(
            listOf(p1, p2, replyDowned),
            channels
        )
        val removedFusion = TargetGeoParser.fuseTargets(
            messages = removedBatch.parsedMessages,
            channelWeights = mapOf("abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )
        assertTrue("Reply takedown to Troieshchyna message must remove target", removedFusion.targets.isEmpty())
    }

    @Test
    fun dynamicSpeedChangesLogicallyBasedOnMessageTiming() {
        val now = 1_700_000_000_000L
        val channels = listOf(
            TelegramChannelInfo("abk_monitor", "ABK_MONITOR", ChannelCategory.UAV_MISSILE, reliabilityWeight = 2.0f)
        )

        // Kyiv -> Bila Tserkva is ~78 km.
        // Fast sequence: 20 minutes apart -> ~234 km/h
        val fast1 = CachedPostEntity(
            id = "spd_fast_1",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            rawText = "БпЛА в районі Біла Церква",
            timestampMillis = now - 21 * 60_000L
        )
        val fast2 = CachedPostEntity(
            id = "spd_fast_2",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            rawText = "Київ",
            timestampMillis = now - 1 * 60_000L,
            replyToPostId = "spd_fast_1"
        )
        val fastBatch = AutonomousTelegramFilterEngine.processBatch(listOf(fast1, fast2), channels)
        val fastFusion = TargetGeoParser.fuseTargets(
            messages = fastBatch.parsedMessages,
            channelWeights = mapOf("abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )

        // Slower sequence: Kyiv -> Troieshchyna (~10.1 km) in 5 minutes -> ~121 km/h
        val slow1 = CachedPostEntity(
            id = "spd_slow_1",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            rawText = "БпЛА в районі Київ",
            timestampMillis = now - 6 * 60_000L
        )
        val slow2 = CachedPostEntity(
            id = "spd_slow_2",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            rawText = "Троєщина",
            timestampMillis = now - 1 * 60_000L,
            replyToPostId = "spd_slow_1"
        )
        val slowBatch = AutonomousTelegramFilterEngine.processBatch(listOf(slow1, slow2), channels)
        val slowFusion = TargetGeoParser.fuseTargets(
            messages = slowBatch.parsedMessages,
            channelWeights = mapOf("abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )

        val fastSpeed = fastFusion.targets.first().calculatedSpeedKmh
        val slowSpeed = slowFusion.targets.first().calculatedSpeedKmh
        assertTrue("Expected fast dynamic speed > 210 km/h, got $fastSpeed", fastSpeed > 210)
        assertTrue("Expected slow dynamic speed < 155 km/h, got $slowSpeed", slowSpeed < 155)
        assertNotEquals(185, fastSpeed)
        assertNotEquals(185, slowSpeed)
    }

    @Test
    fun parsesDeclensionsAltitudeChysteNeboAndMotionCues() {
        val now = 1_700_000_000_000L
        assertTrue(DefaultChannelsCatalog.builtInChannels.any { it.username == "chyste_nebo_kyiv" })

        val mCase1 = TargetGeoParser.parseMessage(
            id = "case_1",
            channelUsername = "chyste_nebo_kyiv",
            channelTitle = "Чисте небо Київська область",
            regionHint = "Київська",
            rawText = "БпЛА над Броварами, курс на Ірпінь, висота 350 м",
            timestampMillis = now - 60_000L
        )
        assertEquals("brovary", mCase1.cityId)
        assertEquals("irpin", mCase1.targetCityId)
        assertEquals(350, mCase1.parsedAltitudeMeters)
        assertEquals(com.example.data.model.MotionCue.TOWARD_ARROW_FIRST, mCase1.motionCue)

        val mCase2 = TargetGeoParser.parseMessage(
            id = "case_2",
            channelUsername = "chyste_nebo_kyiv",
            channelTitle = "Чисте небо Київська область",
            regionHint = "Київська",
            rawText = "Наступне місто - Троєщина, на висоті 1.8 км",
            timestampMillis = now - 30_000L
        )
        assertEquals("kyiv_troieshchyna", mCase2.cityId)
        assertEquals(1800, mCase2.parsedAltitudeMeters)
        assertEquals(com.example.data.model.MotionCue.NEXT_CITY_FLY_FIRST, mCase2.motionCue)

        val mKharkivCase = TargetGeoParser.parseMessage(
            id = "case_kha",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "Шахед у Харкові, курсом до Білої Церкви",
            timestampMillis = now - 20_000L
        )
        assertEquals("kharkiv", mKharkivCase.cityId)
        assertEquals("bila_tserkva", mKharkivCase.targetCityId)
    }

    @Test
    fun generatesFallingAirDefenseExplosionTacticalMarkersWithTtl() {
        val now = 1_700_000_000_000L
        val falling = TargetGeoParser.parseMessage(
            id = "evt_fall",
            channelUsername = "chyste_nebo_kyiv",
            channelTitle = "Чисте небо Київська область",
            regionHint = "Київська",
            rawText = "БпЛА падає в районі Бровари!",
            timestampMillis = now - 40_000L
        )
        val pvo = TargetGeoParser.parseMessage(
            id = "evt_pvo",
            channelUsername = "chyste_nebo_kyiv",
            channelTitle = "Чисте небо Київська область",
            regionHint = "Київська",
            rawText = "Гучно, працює ППО в районі Ірпінь!",
            timestampMillis = now - 30_000L
        )
        val explosion = TargetGeoParser.parseMessage(
            id = "evt_exp",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "Вибух, приліт у Харкові!",
            timestampMillis = now - 20_000L
        )

        assertTrue(falling.isFallingNotice)
        assertTrue(pvo.isAirDefenseActive)
        assertTrue(explosion.isExplosionOrImpact)

        val fusion = TargetGeoParser.fuseTargets(
            messages = listOf(falling, pvo, explosion),
            channelWeights = mapOf("chyste_nebo_kyiv" to 1.8f, "abk_monitor" to 2.0f),
            nowMillis = now,
            retentionMinutes = 35
        )
        assertTrue(fusion.tacticalEvents.any { it.kind == com.example.data.model.TacticalEventKind.FALLING_IMPACT })
        assertTrue(fusion.tacticalEvents.any { it.kind == com.example.data.model.TacticalEventKind.AIR_DEFENSE_WORK })
        assertTrue(fusion.tacticalEvents.any { it.kind == com.example.data.model.TacticalEventKind.EXPLOSION_IMPACT })
        val fallingTarget = fusion.targets.firstOrNull { it.cityId == "brovary" }
        assertNotNull(fallingTarget)
        assertTrue(fallingTarget!!.isFalling)

        // Past 7 minutes, falling/explosion markers must have expired
        val expiredFusion = TargetGeoParser.fuseTargets(
            messages = listOf(falling, pvo, explosion),
            channelWeights = mapOf("chyste_nebo_kyiv" to 1.8f, "abk_monitor" to 2.0f),
            nowMillis = now + 7 * 60_000L,
            retentionMinutes = 35
        )
        assertTrue("Expired tactical markers must fade away", expiredFusion.tacticalEvents.isEmpty())
    }

    @Test
    fun crossChannelDisputeResolutionAndManualAdminFusionWork() {
        val now = 1_700_000_000_000L
        val highPriorityMsg = TargetGeoParser.parseMessage(
            id = "disp_a",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "Крилата ракета над Біла Церква",
            timestampMillis = now - 20_000L
        )
        val lowerPriorityConflict = TargetGeoParser.parseMessage(
            id = "disp_b",
            channelUsername = "radar_ukraine",
            channelTitle = "Radar UA",
            regionHint = null,
            rawText = "БпЛА в районі Біла Церква",
            timestampMillis = now - 15_000L
        )

        val brovaryCenter = CityGazetteerData.findCityById("brovary")!!.center
        val manualAdminTarget = com.example.data.model.RadarTarget(
            id = "manual_adm_1",
            threatType = ThreatType.RECON_DRONE,
            quantity = 1,
            coordinate = brovaryCenter,
            oblastId = "kyiv_oblast",
            raionId = "r_kyiv_brovary",
            cityId = "brovary",
            locationLabel = "Бровари",
            destinationLabel = "Київ",
            headingDegrees = 255f,
            headingLabel = "Зх",
            waypoints = listOf(brovaryCenter),
            waypointLabels = listOf("Бровари"),
            waypointTimestampsMillis = listOf(now - 5_000L),
            firstSeenMillis = now - 5_000L,
            lastSeenMillis = now - 5_000L,
            confidence = 1.0f,
            corroboratingChannels = listOf("Адмін"),
            latestSummary = "Ручна мітка адміна",
            sourceKind = com.example.data.model.TargetSourceKind.ADMIN_HUMAN,
            altitudeMeters = 2100
        )

        val fusionPending = TargetGeoParser.fuseTargets(
            messages = listOf(highPriorityMsg, lowerPriorityConflict),
            channelWeights = mapOf("abk_monitor" to 2.2f, "radar_ukraine" to 1.0f),
            nowMillis = now,
            retentionMinutes = 35,
            manualTargets = listOf(manualAdminTarget)
        )
        assertTrue("Expected cross-channel conflict dispute item", fusionPending.disputedMessages.isNotEmpty())
        val dispute = fusionPending.disputedMessages.first()
        val bilaTserkvaTarget = fusionPending.targets.first { it.cityId == "bila_tserkva" }
        // Higher priority/weight channel wins by default
        assertEquals(ThreatType.CRUISE_MISSILE, bilaTserkvaTarget.threatType)
        assertTrue(fusionPending.targets.any {
            it.id == "manual_adm_1" &&
                it.sourceKind == com.example.data.model.TargetSourceKind.ADMIN_HUMAN &&
                it.effectiveAltitudeMeters == 2100
        })

        // Approving channel B switches threatType when dispute resolved to APPROVED_B
        val fusionApprovedB = TargetGeoParser.fuseTargets(
            messages = listOf(highPriorityMsg, lowerPriorityConflict),
            channelWeights = mapOf("abk_monitor" to 2.2f, "radar_ukraine" to 1.0f),
            nowMillis = now,
            retentionMinutes = 35,
            resolvedDisputes = mapOf(dispute.id to com.example.data.model.DisputeResolutionStatus.APPROVED_B)
        )
        val resolvedTarget = fusionApprovedB.targets.first { it.cityId == "bila_tserkva" }
        assertEquals(ThreatType.UAV, resolvedTarget.threatType)
    }

    @Test
    fun analyticsEngineComputesHeatmapCorridorsTopRaionsSummaryAndTimeline() {
        val now = 1_700_000_000_000L
        val events = listOf(
            HistoricalEventEntity(
                id = "ev1",
                trackId = "trk_uav_1",
                threatType = ThreatType.UAV.name,
                eventKind = "TRACK",
                quantity = 3,
                lat = 50.511,
                lon = 30.790,
                headingDegrees = 250f,
                speedKmh = 185,
                altitudeMeters = 280,
                oblastId = "kyiv",
                raionId = "r_kyiv_brovary",
                cityId = "brovary",
                locationLabel = "Бровари",
                destinationLabel = "Київ",
                sourceChannel = "abk_monitor",
                sourceKind = TargetSourceKind.AUTO_ROBOT.name,
                summary = "БпЛА Бровари -> Київ",
                timestampMillis = now - 3_600_000L
            ),
            HistoricalEventEntity(
                id = "ev2",
                trackId = "trk_bal_1",
                threatType = ThreatType.BALLISTIC.name,
                eventKind = "EXPLOSION_IMPACT",
                quantity = 1,
                lat = 50.4501,
                lon = 30.5234,
                headingDegrees = 315f,
                speedKmh = 2800,
                altitudeMeters = 4000,
                oblastId = "kyiv_city",
                raionId = null,
                cityId = "kyiv",
                locationLabel = "Київ",
                destinationLabel = null,
                sourceChannel = "kpszsu",
                sourceKind = TargetSourceKind.AUTO_ROBOT.name,
                summary = "Вибух у Києві",
                timestampMillis = now - 2_000_000L
            )
        )
        val snapshot = com.example.data.repository.AnalyticsEngine.computeAnalyticsSnapshot(events, now)

        assertTrue("Expected 7d heatmap points", snapshot.heatmapPoints.isNotEmpty())
        assertTrue("Expected top targeted raions", snapshot.topRaions.isNotEmpty())
        assertTrue("Expected 8 Kyiv approach corridors", snapshot.kyivApproachCorridors.size == 8)
        assertTrue("Expected Kyiv approaches share > 0", snapshot.kyivApproachCorridors.any { it.count > 0 })
        assertTrue("Expected 24h daily summary detections > 0", snapshot.dailySummary.totalDetections > 0)
        assertTrue("Expected oblast breakdown in EOD summary", snapshot.dailySummary.topOblasts.isNotEmpty())

        val (timelineTargets, _) = com.example.data.repository.AnalyticsEngine.reconstructTimelineAt(
            events24h = events,
            atMillis = now - 3_600_000L
        )
        assertTrue("Expected reconstructed timeline targets", timelineTargets.isNotEmpty())
    }

    @Test
    fun newsOrAftermathFilterRejectsCasualtyNewsAndAcceptsLiveBallisticWarning() {
        val now = 1_700_000_000_000L
        val channel = TelegramChannelInfo(
            username = "abk_monitor",
            title = "ABK_MONITOR",
            category = ChannelCategory.NATIONAL,
            isEnabled = true
        )
        val posts = listOf(
            CachedPostEntity(
                id = "news_1",
                channelUsername = "abk_monitor",
                channelTitle = "ABK_MONITOR",
                rawText = "Через балістичний удар у Києві загинули двоє людей, рятувальники ДСНС гасять пожежу",
                timestampMillis = now - 60_000L
            ),
            CachedPostEntity(
                id = "live_1",
                channelUsername = "abk_monitor",
                channelTitle = "ABK_MONITOR",
                rawText = "Балістика на Київ! Усі в укриття!",
                timestampMillis = now - 30_000L
            )
        )
        val result = AutonomousTelegramFilterEngine.processBatch(
            posts = posts,
            channels = listOf(channel),
            referenceNowMillis = now
        )
        assertEquals(1, result.parsedMessages.size)
        assertEquals("live_1", result.parsedMessages.first().id)
        assertEquals(ThreatType.BALLISTIC, result.parsedMessages.first().threatType)

        assertEquals(1, result.rejectedMessages.size)
        assertEquals("news_1", result.rejectedMessages.first().id)
        assertEquals(FilterRejectionReason.NEWS_OR_AFTERMATH.name, result.rejectedMessages.first().reasonCode)
    }

    @Test
    fun parsesKyivMicrodistrictsHighwaysAndCorridorDisambiguation() {
        val now = 1_700_000_000_000L
        val sovkyMsg = TargetGeoParser.parseMessage(
            id = "md_1",
            channelUsername = "chyste_nebo_kyiv",
            channelTitle = "Чисте небо",
            regionHint = "kyiv_city",
            rawText = "БпЛА на Совках, курс на Теремки",
            timestampMillis = now - 30_000L
        )
        assertEquals("kyiv_sovky", sovkyMsg.cityId)
        assertEquals("kyiv_teremky", sovkyMsg.targetCityId)

        val highwayMsg = TargetGeoParser.parseMessage(
            id = "hw_1",
            channelUsername = "abk_monitor",
            channelTitle = "ABK_MONITOR",
            regionHint = null,
            rawText = "Шахед біля траси М-06, рух на захід",
            timestampMillis = now - 20_000L
        )
        assertEquals(ThreatType.UAV, highwayMsg.threatType)
        assertNotNull(highwayMsg.coordinate)
        assertTrue(highwayMsg.cityNameRu?.contains("М-06") == true)

        val corridorMsg = TargetGeoParser.parseMessage(
            id = "cor_1",
            channelUsername = "kpszsu",
            channelTitle = "ПС ЗСУ",
            regionHint = null,
            rawText = "Крилата ракета Львів -> Хмельницький",
            timestampMillis = now - 10_000L
        )
        assertEquals("lviv", corridorMsg.cityId)
        assertEquals("khmelnytskyi", corridorMsg.targetCityId)
        assertNotNull(corridorMsg.headingDegrees)
    }

    @Test
    fun deadReckoningExtrapolatesGrowsUncertaintyStopsOnFallingAndClampsAtBorder() {
        val now = 1_700_000_000_000L
        val target = RadarTarget(
            id = "trk_dr_1",
            threatType = ThreatType.UAV,
            quantity = 1,
            coordinate = LatLon(50.4501, 30.5234),
            oblastId = "kyiv_city",
            raionId = null,
            cityId = "kyiv",
            locationLabel = "Київ",
            destinationLabel = "Житомир",
            headingDegrees = 270f,
            headingLabel = "→ Житомир",
            firstSeenMillis = now - 180_000L,
            lastSeenMillis = now - 120_000L, // 2 minutes stale
            confidence = 0.9f,
            corroboratingChannels = listOf("abk_monitor"),
            latestSummary = "БпЛА курс на Житомир",
            calculatedSpeedKmh = 180
        )

        val activeExtra = computeTargetMotionState(target, 0f, animate = true, nowMillis = now)
        assertTrue(activeExtra.isExtrapolated)
        assertTrue(activeExtra.isDashedExtrapolated)
        assertFalse(activeExtra.isUnknownPosition)
        assertTrue(activeExtra.uncertaintyRadiusKm > TrackingConfig.UNCERTAINTY_BASE_KM)
        assertTrue("Target moving west should decrease longitude", activeExtra.coord.lon < target.coordinate.lon)

        val fallingStopped = computeTargetMotionState(
            target.copy(isFalling = true),
            0f,
            animate = true,
            nowMillis = now
        )
        assertFalse(fallingStopped.isExtrapolated)
        assertEquals(target.coordinate, fallingStopped.coord)

        val unknownOld = computeTargetMotionState(
            target.copy(lastSeenMillis = now - (TrackingConfig.EXTRAPOLATION_MAX_AGE_MS + 60_000L)),
            0f,
            animate = true,
            nowMillis = now
        )
        assertTrue(unknownOld.isUnknownPosition)

        val borderTarget = target.copy(
            coordinate = LatLon(51.45, 23.68),
            headingDegrees = 270f,
            calculatedSpeedKmh = 600,
            lastSeenMillis = now - 300_000L
        )
        val clamped = computeTargetMotionState(borderTarget, 0f, animate = true, nowMillis = now)
        assertTrue(clamped.exitedBorder)
        assertTrue(UkrainianHighwaysData.isInsideUkraineBounds(clamped.coord))
    }
}



