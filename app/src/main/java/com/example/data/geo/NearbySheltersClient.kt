package com.example.data.geo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

data class OsmShelterPoint(
    val id: String,
    val name: String,
    val categoryLabel: String,
    val coordinate: LatLon,
    val distanceKm: Double,
    val address: String = "",
    val notes: String = "",
    val sourceAttribution: String = "© OpenStreetMap (ODbL)",
    val isOfficialSource: Boolean = false
)

object NearbySheltersClient {

    private const val KYIV_GIS_URL =
        "https://gis.kyivcity.gov.ua/server/rest/services/KYIV_API/stiykist/MapServer/0/query"
    private const val IRPIN_KML_URL =
        "https://www.google.com/maps/d/u/0/kml?mid=1mJvLErhcplTudyItWiMYtm-L9MrOMx0&forcekml=1"
    private val OVERPASS_MIRRORS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://lz4.overpass-api.de/api/interpreter",
        "https://z.overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter"
    )

    private const val IRPIN_CACHE_TTL_MS = 15 * 60_000L
    private const val DEDUP_DISTANCE_KM = 0.025
    private const val MAX_OVERPASS_SPAN_LAT = 0.35
    private const val MAX_OVERPASS_SPAN_LON = 0.55

    private val client = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val irpinMutex = Mutex()

    @Volatile
    private var irpinCachedAtMs: Long = 0L

    @Volatile
    private var irpinCachedPoints: List<OsmShelterPoint> = emptyList()

    private fun bboxOverlaps(
        minLat: Double,
        minLon: Double,
        maxLat: Double,
        maxLon: Double,
        boxMinLat: Double,
        boxMinLon: Double,
        boxMaxLat: Double,
        boxMaxLon: Double
    ): Boolean {
        return maxLat >= boxMinLat && minLat <= boxMaxLat && maxLon >= boxMinLon && minLon <= boxMaxLon
    }

    suspend fun fetchNearbyShelters(
        center: LatLon,
        radiusMeters: Int = 3500
    ): Result<List<OsmShelterPoint>> {
        val rKm = radiusMeters.coerceIn(500, 10_000) / 1000.0
        val dLat = rKm / 111.0
        val cosLat = cos(Math.toRadians(center.lat)).coerceAtLeast(0.25)
        val dLon = rKm / (111.32 * cosLat)
        return fetchSheltersInViewport(
            minLat = center.lat - dLat,
            minLon = center.lon - dLon,
            maxLat = center.lat + dLat,
            maxLon = center.lon + dLon,
            center = center,
            maxResults = 60
        ).map { list ->
            list.filter { it.distanceKm <= rKm + 0.5 }.take(25)
        }
    }

    suspend fun fetchSheltersInViewport(
        minLat: Double,
        minLon: Double,
        maxLat: Double,
        maxLon: Double,
        center: LatLon = LatLon((minLat + maxLat) * 0.5, (minLon + maxLon) * 0.5),
        maxResults: Int = 160
    ): Result<List<OsmShelterPoint>> = withContext(Dispatchers.IO) {
        val s = min(minLat, maxLat).coerceIn(44.0, 53.0)
        val n = max(minLat, maxLat).coerceIn(44.0, 53.0)
        val w = min(minLon, maxLon).coerceIn(22.0, 41.0)
        val e = max(minLon, maxLon).coerceIn(22.0, 41.0)

        if (n - s < 0.0005 || e - w < 0.0005) {
            return@withContext Result.success(emptyList())
        }

        val kyivOverlap = bboxOverlaps(s, w, n, e, 50.25, 30.20, 50.60, 30.80)
        val irpinOverlap = bboxOverlaps(s, w, n, e, 50.47, 30.17, 50.57, 30.32)

        coroutineScope {
            val kyivJob = async {
                if (kyivOverlap) queryKyivGis(s, w, n, e, center) else Result.success(emptyList())
            }
            val irpinJob = async {
                if (irpinOverlap) queryIrpinKmlViewport(s, w, n, e, center) else Result.success(emptyList())
            }
            val osmJob = async {
                queryOverpassViewport(s, w, n, e, center)
            }

            val kyivRes = kyivJob.await()
            val irpinRes = irpinJob.await()
            val osmRes = osmJob.await()

            val mergedRaw = buildList {
                kyivRes.getOrNull()?.let { addAll(it) }
                irpinRes.getOrNull()?.let { addAll(it) }
                osmRes.getOrNull()?.let { addAll(it) }
            }

            if (mergedRaw.isEmpty() && kyivRes.isFailure && irpinRes.isFailure && osmRes.isFailure) {
                val err = kyivRes.exceptionOrNull()
                    ?: irpinRes.exceptionOrNull()
                    ?: osmRes.exceptionOrNull()
                    ?: IllegalStateException("Сервери укриттів тимчасово недоступні")
                return@coroutineScope Result.failure(err)
            }
            if (mergedRaw.isEmpty() && !kyivOverlap && !irpinOverlap && osmRes.isFailure) {
                return@coroutineScope Result.failure(
                    osmRes.exceptionOrNull() ?: IllegalStateException("Не вдалося завантажити укриття OpenStreetMap")
                )
            }

            val deduplicated = deduplicateShelters(mergedRaw, center, maxResults)
            Result.success(deduplicated)
        }
    }

    private fun queryKyivGis(
        minLat: Double,
        minLon: Double,
        maxLat: Double,
        maxLon: Double,
        center: LatLon
    ): Result<List<OsmShelterPoint>> = runCatching {
        val clampedW = max(minLon, 30.20)
        val clampedS = max(minLat, 50.25)
        val clampedE = min(maxLon, 30.80)
        val clampedN = min(maxLat, 50.60)
        val geom = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f", clampedW, clampedS, clampedE, clampedN)
        val url = "$KYIV_GIS_URL?geometry=$geom&geometryType=esriGeometryEnvelope" +
            "&inSR=4326&outSR=4326&outFields=*&returnGeometry=true&resultRecordCount=250&f=geojson"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "ABKMonitorAndroid/1.0")
            .header("Accept", "application/json, application/geo+json")
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Київ ГІС недоступний (HTTP ${resp.code})")
            }
            val raw = resp.body?.string().orEmpty()
            if (!raw.trimStart().startsWith("{")) {
                throw IllegalStateException("Київ ГІС повернув некоректну відповідь")
            }
            parseKyivGisGeoJson(raw, center)
        }
    }

    private suspend fun queryIrpinKmlViewport(
        minLat: Double,
        minLon: Double,
        maxLat: Double,
        maxLon: Double,
        center: LatLon
    ): Result<List<OsmShelterPoint>> {
        val now = System.currentTimeMillis()
        val cached = irpinCachedPoints
        val allPoints: List<OsmShelterPoint> = if (cached.isNotEmpty() && now - irpinCachedAtMs < IRPIN_CACHE_TTL_MS) {
            cached
        } else {
            irpinMutex.withLock {
                val nowLocked = System.currentTimeMillis()
                val rechecked = irpinCachedPoints
                if (rechecked.isNotEmpty() && nowLocked - irpinCachedAtMs < IRPIN_CACHE_TTL_MS) {
                    rechecked
                } else {
                    val fetchRes = runCatching {
                        val req = Request.Builder()
                            .url(IRPIN_KML_URL)
                            .header("User-Agent", "ABKMonitorAndroid/1.0")
                            .get()
                            .build()
                        client.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) {
                                throw IllegalStateException("Ірпінь KML недоступний (HTTP ${resp.code})")
                            }
                            val raw = resp.body?.string().orEmpty()
                            parseIrpinKml(raw, center)
                        }
                    }
                    if (fetchRes.isFailure) {
                        if (rechecked.isNotEmpty()) {
                            rechecked
                        } else {
                            return Result.failure(fetchRes.exceptionOrNull()!!)
                        }
                    } else {
                        val parsed = fetchRes.getOrThrow()
                        irpinCachedPoints = parsed
                        irpinCachedAtMs = System.currentTimeMillis()
                        parsed
                    }
                }
            }
        }

        val inView = allPoints.mapNotNull { p ->
            if (p.coordinate.lat in minLat..maxLat && p.coordinate.lon in minLon..maxLon) {
                p.copy(distanceKm = GeoMath.distanceKm(center, p.coordinate))
            } else {
                null
            }
        }
        return Result.success(inView)
    }

    private fun queryOverpassViewport(
        minLat: Double,
        minLon: Double,
        maxLat: Double,
        maxLon: Double,
        center: LatLon
    ): Result<List<OsmShelterPoint>> {
        val midLat = (minLat + maxLat) * 0.5
        val midLon = (minLon + maxLon) * 0.5
        val halfLat = min((maxLat - minLat) * 0.5, MAX_OVERPASS_SPAN_LAT * 0.5)
        val halfLon = min((maxLon - minLon) * 0.5, MAX_OVERPASS_SPAN_LON * 0.5)

        val s = midLat - halfLat
        val n = midLat + halfLat
        val w = midLon - halfLon
        val e = midLon + halfLon

        val bboxStr = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f", s, w, n, e)
        val query = """
            [out:json][timeout:8];
            (
              node["amenity"="shelter"]($bboxStr);
              way["amenity"="shelter"]($bboxStr);
              node["bunker_type"]($bboxStr);
              way["bunker_type"]($bboxStr);
              node["emergency"="assembly_point"]($bboxStr);
            );
            out center 100;
        """.trimIndent()

        var lastError: Throwable? = null
        for (mirrorUrl in OVERPASS_MIRRORS) {
            val attempt = runCatching {
                val body = FormBody.Builder().add("data", query).build()
                val req = Request.Builder()
                    .url(mirrorUrl)
                    .header("User-Agent", "ABKMonitorAndroid/1.0")
                    .header("Accept", "*/*")
                    .post(body)
                    .build()

                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Overpass HTTP ${resp.code}")
                    }
                    val raw = resp.body?.string().orEmpty()
                    if (raw.isBlank()) return@use emptyList()
                    if (!raw.trimStart().startsWith("{")) {
                        throw IllegalStateException("Overpass повернув не JSON")
                    }
                    parseOverpassJson(raw, center)
                }
            }
            if (attempt.isSuccess) {
                return attempt
            }
            lastError = attempt.exceptionOrNull()
        }
        return Result.failure(lastError ?: IllegalStateException("Сервер OpenStreetMap тимчасово недоступний"))
    }

    internal fun deduplicateShelters(
        rawList: List<OsmShelterPoint>,
        center: LatLon,
        maxResults: Int
    ): List<OsmShelterPoint> {
        val sortedPriority = rawList
            .map { it.copy(distanceKm = GeoMath.distanceKm(center, it.coordinate)) }
            .sortedWith(
                compareByDescending<OsmShelterPoint> { it.isOfficialSource }
                    .thenBy { it.distanceKm }
            )

        val irpinPts = sortedPriority.filter { it.id.startsWith("irpin_") }
        val otherPts = sortedPriority.filterNot { it.id.startsWith("irpin_") }
        val accepted = ArrayList<OsmShelterPoint>(min(sortedPriority.size, maxResults))

        fun tryAccept(candidate: OsmShelterPoint, cap: Int): Boolean {
            val duplicate = accepted.any { existing ->
                abs(existing.coordinate.lat - candidate.coordinate.lat) < 0.0004 &&
                    abs(existing.coordinate.lon - candidate.coordinate.lon) < 0.0006 &&
                    GeoMath.distanceKm(existing.coordinate, candidate.coordinate) < DEDUP_DISTANCE_KM
            }
            if (!duplicate && accepted.size < cap) {
                accepted.add(candidate)
                return true
            }
            return false
        }

        // Preserve Irpin official points inside viewport so dense Kyiv GIS records do not crowd them out
        val irpinCap = min(irpinPts.size, maxResults / 2)
        for (p in irpinPts) {
            tryAccept(p, irpinCap)
        }
        for (p in otherPts) {
            if (!tryAccept(p, maxResults) && accepted.size >= maxResults) break
        }
        return accepted.sortedBy { it.distanceKm }
    }

    internal fun parseKyivGisGeoJson(rawJson: String, center: LatLon): List<OsmShelterPoint> {
        if (!rawJson.trimStart().startsWith("{")) return emptyList()
        val root = JSONObject(rawJson)
        val features = root.optJSONArray("features") ?: return emptyList()
        val out = ArrayList<OsmShelterPoint>(features.length())

        for (i in 0 until features.length()) {
            val feature = features.optJSONObject(i) ?: continue
            val geom = feature.optJSONObject("geometry") ?: continue
            val coord = extractGeoJsonPoint(geom) ?: continue
            val props = feature.optJSONObject("properties") ?: JSONObject()

            val fid = feature.opt("id")?.toString()?.takeIf { it.isNotBlank() }
                ?: props.firstNonBlank("OBJECTID", "objectid", "FID", "fid", "id")
                ?: "row_$i"

            val address = props.firstNonBlank(
                "address", "ADDRESS", "adresa", "ADRESA", "addr", "street", "vul",
                "full_address", "adres", "loc", "location"
            ).orEmpty()
            val district = props.firstNonBlank("district", "DISTRICT", "rayon", "RAYON", "raion").orEmpty()
            val rawName = props.firstNonBlank(
                "name", "NAME", "nazva", "NAZVA", "title", "TITLE", "object_name", "name_uk"
            )
            val shelterType = props.firstNonBlank(
                "type", "TYPE", "typ", "TYP", "vid", "VID", "kind", "KIND", "category", "shelter_type"
            )
            val kindDetail = props.firstNonBlank("kind", "KIND", "type_building")
            val workingTime = props.firstNonBlank("working_time", "WORKING_TIME")
            val status = props.firstNonBlank("status", "STATUS", "stan", "STAN", "accessibility", "access")
            val owner = props.firstNonBlank("owner", "OWNER", "balans", "BALANS", "balance_holder")
            val extraNote = props.firstNonBlank("note", "NOTE", "notes", "description", "opys", "OPYS", "comment")
                ?.takeUnless { it == "-" || it == "—" }

            val fullAddress = listOfNotNull(
                address.takeIf { it.isNotBlank() },
                district.takeIf { it.isNotBlank() && !address.contains(it, ignoreCase = true) }?.let { "$it р-н" }
            ).joinToString(", ")

            val displayName = rawName
                ?: address.takeIf { it.isNotBlank() }
                ?: shelterType?.let { "Укриття ($it)" }
                ?: "Укриття цивільного захисту (Київ)"

            val notes = listOfNotNull(
                kindDetail?.takeIf { !it.equals(shelterType, ignoreCase = true) }?.let { "Тип: $it" },
                workingTime?.let { "Графік: $it" },
                status?.let { "Стан: $it" },
                owner?.let { "Балансоутримувач: $it" },
                extraNote
            ).joinToString(" • ")

            out.add(
                OsmShelterPoint(
                    id = "kyiv_$fid",
                    name = displayName,
                    categoryLabel = shelterType ?: "Захисна споруда (Київ ГІС)",
                    coordinate = coord,
                    distanceKm = GeoMath.distanceKm(center, coord),
                    address = fullAddress,
                    notes = notes,
                    sourceAttribution = "КМДА Open Data (CC-BY)",
                    isOfficialSource = true
                )
            )
        }
        return out
    }

    internal fun parseIrpinKml(rawXml: String, center: LatLon): List<OsmShelterPoint> {
        val trimmed = rawXml.trimStart()
        if (!trimmed.startsWith("<")) return emptyList()

        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(trimmed)))
        val placemarks = doc.getElementsByTagName("Placemark")
        val out = ArrayList<OsmShelterPoint>(placemarks.length)

        for (i in 0 until placemarks.length) {
            val el = placemarks.item(i) as? Element ?: continue
            val rawName = el.firstTagText("name").orEmpty().trim()
            val rawDesc = stripHtmlTags(el.firstTagText("description").orEmpty())
            val coordsText = el.firstTagText("coordinates").orEmpty().trim()
            val coord = parseKmlCoordinates(coordsText) ?: continue

            val name = rawName.ifBlank { "Укриття м. Ірпінь #${i + 1}" }
            val address = if (rawName.any { it.isDigit() } && (
                    rawName.contains("вул", ignoreCase = true) ||
                        rawName.contains("пров", ignoreCase = true) ||
                        rawName.contains("просп", ignoreCase = true) ||
                        rawName.contains("бул", ignoreCase = true)
                    )
            ) {
                rawName
            } else {
                ""
            }

            out.add(
                OsmShelterPoint(
                    id = "irpin_${i}_${String.format(Locale.US, "%.4f_%.4f", coord.lat, coord.lon)}",
                    name = name,
                    categoryLabel = "Укриття Ірпінської МТГ",
                    coordinate = coord,
                    distanceKm = GeoMath.distanceKm(center, coord),
                    address = address,
                    notes = rawDesc,
                    sourceAttribution = "Ірпінська міська рада (imr.gov.ua)",
                    isOfficialSource = true
                )
            )
        }
        return out
    }

    internal fun parseOverpassJson(rawJson: String, center: LatLon): List<OsmShelterPoint> {
        if (!rawJson.trimStart().startsWith("{")) return emptyList()
        val elements = JSONObject(rawJson).optJSONArray("elements") ?: return emptyList()
        val out = ArrayList<OsmShelterPoint>(elements.length())

        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            val centerObj = el.optJSONObject("center")
            val lat = el.optDouble("lat").takeIf { !it.isNaN() }
                ?: centerObj?.optDouble("lat")?.takeIf { !it.isNaN() }
                ?: continue
            val lon = el.optDouble("lon").takeIf { !it.isNaN() }
                ?: centerObj?.optDouble("lon")?.takeIf { !it.isNaN() }
                ?: continue
            val tags = el.optJSONObject("tags")

            val name = tags?.optString("name:uk")?.takeIf { it.isNotBlank() }
                ?: tags?.optString("name")?.takeIf { it.isNotBlank() }
                ?: "Укриття / Пункт безпеки"
            val category = when {
                tags?.optString("bunker_type").orEmpty().isNotBlank() ->
                    "Сховище (${tags?.optString("bunker_type")})"
                tags?.optString("emergency") == "assembly_point" -> "Пункт збору"
                tags?.optString("shelter_type").orEmpty().isNotBlank() ->
                    "Укриття (${tags?.optString("shelter_type")})"
                else -> "Укриття (OSM)"
            }
            val street = tags?.optString("addr:street").orEmpty()
            val house = tags?.optString("addr:housenumber").orEmpty()
            val city = tags?.optString("addr:city").orEmpty()
            val address = listOfNotNull(
                listOf(street, house).filter { it.isNotBlank() }.joinToString(", ").takeIf { it.isNotBlank() },
                city.takeIf { it.isNotBlank() }
            ).joinToString(", ")

            val notes = listOfNotNull(
                tags?.optString("description:uk")?.takeIf { it.isNotBlank() }
                    ?: tags?.optString("description")?.takeIf { it.isNotBlank() },
                tags?.optString("access")?.takeIf { it.isNotBlank() }?.let { "Доступ: $it" },
                tags?.optString("capacity")?.takeIf { it.isNotBlank() }?.let { "Місткість: $it" }
            ).joinToString(" • ")

            val coord = LatLon(lat, lon)
            out.add(
                OsmShelterPoint(
                    id = "osm_${el.optString("type", "n")}_${el.optLong("id")}",
                    name = name,
                    categoryLabel = category,
                    coordinate = coord,
                    distanceKm = GeoMath.distanceKm(center, coord),
                    address = address,
                    notes = notes,
                    sourceAttribution = "© OpenStreetMap contributors (ODbL)",
                    isOfficialSource = false
                )
            )
        }
        return out
    }

    private fun extractGeoJsonPoint(geom: JSONObject): LatLon? {
        val type = geom.optString("type")
        val coords = geom.optJSONArray("coordinates") ?: return null
        return when (type) {
            "Point" -> pairToLatLon(coords)
            "MultiPoint" -> (coords.optJSONArray(0))?.let { pairToLatLon(it) }
            "Polygon" -> centroidOfRing(coords.optJSONArray(0))
            "MultiPolygon" -> centroidOfRing(coords.optJSONArray(0)?.optJSONArray(0))
            else -> null
        }
    }

    private fun pairToLatLon(arr: JSONArray?): LatLon? {
        if (arr == null || arr.length() < 2) return null
        val lon = arr.optDouble(0)
        val lat = arr.optDouble(1)
        if (lat.isNaN() || lon.isNaN() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return LatLon(lat, lon)
    }

    private fun centroidOfRing(ring: JSONArray?): LatLon? {
        if (ring == null || ring.length() == 0) return null
        var sumLat = 0.0
        var sumLon = 0.0
        var cnt = 0
        for (i in 0 until ring.length()) {
            val pt = pairToLatLon(ring.optJSONArray(i)) ?: continue
            sumLat += pt.lat
            sumLon += pt.lon
            cnt++
        }
        return if (cnt > 0) LatLon(sumLat / cnt, sumLon / cnt) else null
    }

    private fun JSONObject.firstNonBlank(vararg keys: String): String? {
        for (k in keys) {
            val direct = optString(k).trim()
            if (direct.isNotBlank() && !direct.equals("null", ignoreCase = true)) return direct
        }
        val iter = keys()
        while (iter.hasNext()) {
            val actual = iter.next()
            if (keys.any { it.equals(actual, ignoreCase = true) }) {
                val v = optString(actual).trim()
                if (v.isNotBlank() && !v.equals("null", ignoreCase = true)) return v
            }
        }
        return null
    }

    private fun Element.firstTagText(tagName: String): String? {
        val nodes = getElementsByTagName(tagName)
        if (nodes.length == 0) return null
        return nodes.item(0)?.textContent
    }

    private fun parseKmlCoordinates(raw: String): LatLon? {
        val firstTuple = raw.trim().split(Regex("\\s+")).firstOrNull { it.contains(",") } ?: return null
        val parts = firstTuple.split(",")
        if (parts.size < 2) return null
        val lon = parts[0].trim().toDoubleOrNull() ?: return null
        val lat = parts[1].trim().toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return LatLon(lat, lon)
    }

    private fun stripHtmlTags(raw: String): String {
        if (raw.isBlank()) return ""
        return raw
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }
}
