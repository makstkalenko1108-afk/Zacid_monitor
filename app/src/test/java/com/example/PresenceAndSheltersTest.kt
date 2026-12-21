package com.example

import com.example.data.firebase.CloudAdminRepository
import com.example.data.geo.LatLon
import com.example.data.geo.NearbySheltersClient
import com.example.data.geo.OsmShelterPoint
import com.example.data.model.RadarTarget
import com.example.data.model.TargetSourceKind
import com.example.data.model.ThreatType
import com.example.data.firebase.UserRoleKind
import com.example.data.telegram.TargetGeoParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PresenceAndSheltersTest {

    @Test
    fun `kyiv gis geojson parses point and polygon shelters with official attribution`() {
        val sampleGeoJson = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "id": 101,
                  "geometry": { "type": "Point", "coordinates": [30.5234, 50.4501] },
                  "properties": {
                    "name": "Укриття Хрещатик, 22",
                    "address": "вул. Хрещатик, 22",
                    "district": "Шевченківський",
                    "type": "Найпростіше укриття",
                    "status": "Відчинено"
                  }
                },
                {
                  "type": "Feature",
                  "id": 102,
                  "geometry": {
                    "type": "Polygon",
                    "coordinates": [[[30.510, 50.440], [30.520, 50.440], [30.520, 50.450], [30.510, 50.450], [30.510, 50.440]]]
                  },
                  "properties": {
                    "adresa": "бул. Тараса Шевченка, 10",
                    "rayon": "Шевченківський"
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = NearbySheltersClient.parseKyivGisGeoJson(
            rawJson = sampleGeoJson,
            center = LatLon(50.4501, 30.5234)
        )

        assertEquals(2, parsed.size)
        val first = parsed[0]
        assertEquals("kyiv_101", first.id)
        assertEquals(50.4501, first.coordinate.lat, 0.0001)
        assertEquals(30.5234, first.coordinate.lon, 0.0001)
        assertEquals("Укриття Хрещатик, 22", first.name)
        assertTrue(first.address.contains("Хрещатик"))
        assertTrue(first.notes.contains("Відчинено"))
        assertTrue(first.isOfficialSource)
        assertEquals("КМДА Open Data (CC-BY)", first.sourceAttribution)

        val second = parsed[1]
        assertEquals("kyiv_102", second.id)
        assertEquals(50.444, second.coordinate.lat, 0.002)
        assertEquals(30.514, second.coordinate.lon, 0.002)
        assertTrue(second.isOfficialSource)
    }

    @Test
    fun `irpin kml parses lon-lat placemark coordinates and strips html description`() {
        val sampleKml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <kml xmlns="http://www.opengis.net/kml/2.2">
              <Document>
                <Placemark>
                  <name>вул. Соборна, 105</name>
                  <description><![CDATA[Підвальне приміщення<br/>Доступ: 24/7 &amp; безбар'єрний]]></description>
                  <Point>
                    <coordinates>30.2397,50.5218,0</coordinates>
                  </Point>
                </Placemark>
              </Document>
            </kml>
        """.trimIndent()

        val parsed = NearbySheltersClient.parseIrpinKml(
            rawXml = sampleKml,
            center = LatLon(50.5200, 30.2400)
        )

        assertEquals(1, parsed.size)
        val shelter = parsed.single()
        assertEquals(50.5218, shelter.coordinate.lat, 0.0001)
        assertEquals(30.2397, shelter.coordinate.lon, 0.0001)
        assertEquals("вул. Соборна, 105", shelter.address)
        assertTrue(shelter.notes.contains("Доступ: 24/7 & безбар'єрний"))
        assertFalse(shelter.notes.contains("<br"))
        assertTrue(shelter.isOfficialSource)
        assertEquals("Ірпінська міська рада (imr.gov.ua)", shelter.sourceAttribution)
    }

    @Test
    fun `overpass parser handles nodes and ways and safely rejects non-json error pages`() {
        val htmlError = "<html><body>504 Gateway Time-out</body></html>"
        assertTrue(NearbySheltersClient.parseOverpassJson(htmlError, LatLon(50.45, 30.52)).isEmpty())

        val validJson = """
            {
              "elements": [
                {
                  "type": "node",
                  "id": 2001,
                  "lat": 50.454,
                  "lon": 30.521,
                  "tags": {
                    "amenity": "shelter",
                    "name:uk": "Сховище №1",
                    "addr:street": "Прорізна",
                    "addr:housenumber": "8",
                    "capacity": "120"
                  }
                },
                {
                  "type": "way",
                  "id": 2002,
                  "center": { "lat": 50.459, "lon": 30.518 },
                  "tags": {
                    "bunker_type": "bomb_shelter"
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = NearbySheltersClient.parseOverpassJson(validJson, LatLon(50.45, 30.52))
        assertEquals(2, parsed.size)
        assertEquals("osm_node_2001", parsed[0].id)
        assertEquals("Сховище №1", parsed[0].name)
        assertEquals("Прорізна, 8", parsed[0].address)
        assertTrue(parsed[0].notes.contains("Місткість: 120"))
        assertFalse(parsed[0].isOfficialSource)
        assertEquals("osm_way_2002", parsed[1].id)
        assertEquals(50.459, parsed[1].coordinate.lat, 0.0001)
    }

    @Test
    fun `shelter deduplication prioritizes official kyiv or irpin points over duplicate osm within 25m`() {
        val center = LatLon(50.4501, 30.5234)
        val osmDup = OsmShelterPoint(
            id = "osm_dup",
            name = "OSM Shelter",
            categoryLabel = "Укриття (OSM)",
            coordinate = LatLon(50.45015, 30.52345), // ~6m away
            distanceKm = 0.01,
            isOfficialSource = false
        )
        val officialKyiv = OsmShelterPoint(
            id = "kyiv_official",
            name = "Офіційне укриття КМДА",
            categoryLabel = "Захисна споруда",
            coordinate = LatLon(50.4501, 30.5234),
            distanceKm = 0.0,
            isOfficialSource = true
        )
        val farOsm = OsmShelterPoint(
            id = "osm_far",
            name = "Дальнє укриття OSM",
            categoryLabel = "Укриття (OSM)",
            coordinate = LatLon(50.4550, 30.5290), // ~670m away
            distanceKm = 0.67,
            isOfficialSource = false
        )

        val deduped = NearbySheltersClient.deduplicateShelters(
            rawList = listOf(osmDup, officialKyiv, farOsm),
            center = center,
            maxResults = 50
        )

        assertEquals(2, deduped.size)
        assertEquals("kyiv_official", deduped[0].id)
        assertEquals("osm_far", deduped[1].id)
    }

    @Test
    fun `parseRoleKind grants SUPERADMIN only for exact superadmin role`() {
        assertEquals(UserRoleKind.SUPERADMIN, CloudAdminRepository.parseRoleKind("superadmin"))
        assertEquals(UserRoleKind.SUPERADMIN, CloudAdminRepository.parseRoleKind("  SuperAdmin "))
        assertEquals(UserRoleKind.USER, CloudAdminRepository.parseRoleKind("MAIN_ADMIN"))
        assertEquals(UserRoleKind.USER, CloudAdminRepository.parseRoleKind("admin"))
        assertEquals(UserRoleKind.USER, CloudAdminRepository.parseRoleKind("ADMIN"))
        assertEquals(UserRoleKind.USER, CloudAdminRepository.parseRoleKind("operator"))
        assertEquals(UserRoleKind.USER, CloudAdminRepository.parseRoleKind("OPERATOR"))
        assertEquals(UserRoleKind.USER, CloudAdminRepository.parseRoleKind("USER"))
        assertEquals(UserRoleKind.USER, CloudAdminRepository.parseRoleKind("unknown"))
        assertEquals(UserRoleKind.USER, CloudAdminRepository.parseRoleKind(null))
    }

    @Test
    fun `shelter deduplication preserves irpin points when dense kyiv points exceed maxResults`() {
        val kyivCenter = LatLon(50.4501, 30.5234)
        val kyivPoints = (1..25).map { idx ->
            OsmShelterPoint(
                id = "kyiv_$idx",
                name = "КМДА №$idx",
                categoryLabel = "Захисна споруда",
                coordinate = LatLon(50.4501 + idx * 0.002, 30.5234 + idx * 0.002),
                distanceKm = idx * 0.25,
                isOfficialSource = true
            )
        }
        val irpinPoints = (1..4).map { idx ->
            OsmShelterPoint(
                id = "irpin_$idx",
                name = "Ірпінь №$idx",
                categoryLabel = "Укриття",
                coordinate = LatLon(50.5218 + idx * 0.002, 30.2397 + idx * 0.002),
                distanceKm = 21.0 + idx * 0.3,
                isOfficialSource = true
            )
        }

        val deduped = NearbySheltersClient.deduplicateShelters(
            rawList = kyivPoints + irpinPoints,
            center = kyivCenter,
            maxResults = 12
        )

        assertEquals(12, deduped.size)
        val retainedIrpin = deduped.count { it.id.startsWith("irpin_") }
        assertEquals(4, retainedIrpin)
    }

    @Test
    fun `fuseTargets keeps admin manual targets past 90 minutes until explicit expiresAtMillis`() {
        val nowMs = 1_750_000_000_000L
        val threeHoursAgo = nowMs - 3 * 60 * 60_000L
        val persistentTarget = RadarTarget(
            id = "adm_persistent",
            threatType = ThreatType.UAV,
            quantity = 1,
            coordinate = LatLon(50.4501, 30.5234),
            oblastId = "kyiv_oblast",
            raionId = null,
            cityId = "kyiv",
            locationLabel = "Київ",
            destinationLabel = null,
            headingDegrees = 90f,
            headingLabel = "Сх",
            lastSeenMillis = threeHoursAgo,
            confidence = 1.0f,
            corroboratingChannels = listOf("Адмін"),
            latestSummary = "Ручна ціль",
            sourceKind = TargetSourceKind.ADMIN_HUMAN,
            expiresAtMillis = null
        )
        val expiredTarget = persistentTarget.copy(
            id = "op_expired",
            expiresAtMillis = nowMs - 1_000L
        )
        val futureExpiringTarget = persistentTarget.copy(
            id = "op_future_expiry",
            expiresAtMillis = nowMs + 60_000L
        )

        val fused = TargetGeoParser.fuseTargets(
            messages = emptyList(),
            channelWeights = emptyMap(),
            nowMillis = nowMs,
            retentionMinutes = 45,
            manualTargets = listOf(persistentTarget, expiredTarget, futureExpiringTarget)
        )

        val ids = fused.targets.map { it.id }.toSet()
        assertTrue(ids.contains("adm_persistent"))
        assertTrue(ids.contains("op_future_expiry"))
        assertFalse(ids.contains("op_expired"))
    }
}
