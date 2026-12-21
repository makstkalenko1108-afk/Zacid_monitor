package com.example.data.geo

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class OsmAdminGeometrySnapshot(
    val oblastPolygons: Map<String, List<List<LatLon>>> = emptyMap(),
    val raionPolygons: Map<String, List<List<LatLon>>> = emptyMap(),
    val isFromOsmGeoBoundaries: Boolean = false
)

/**
 * Fetches, caches, simplifies, and maps official OSM-derived Open geoBoundaries
 * ADM1 (Oblasts) & ADM2 (Raions) polygons to the radar's canonical boundary IDs.
 */
class OsmBoundaryCache private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val cacheDir = File(appContext.filesDir, "geo_cache").apply { mkdirs() }
    private val adm1File = File(cacheDir, "ukr_adm1_v2.geojson")
    private val adm2File = File(cacheDir, "ukr_adm2_v2.geojson")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(28, TimeUnit.SECONDS)
        .build()

    private val _snapshotFlow = MutableStateFlow(OsmAdminGeometrySnapshot())
    val snapshotFlow: StateFlow<OsmAdminGeometrySnapshot> = _snapshotFlow.asStateFlow()

    @Volatile
    private var isLoading = false

    fun ensureLoaded() {
        if (_snapshotFlow.value.isFromOsmGeoBoundaries || isLoading) return
        isLoading = true
        scope.launch {
            try {
                val now = System.currentTimeMillis()
                val maxAgeMs = 14L * 24 * 60 * 60_000L

                // 1. Emit cached disk files immediately if available
                val cachedAdm1 = readValidFile(adm1File)
                val cachedAdm2 = readValidFile(adm2File)
                if (cachedAdm1 != null || cachedAdm2 != null) {
                    parseAndEmit(cachedAdm1, cachedAdm2)
                }

                // 2. Refresh from geoBoundaries if missing or older than 14 days
                val adm1Fresh = if (cachedAdm1 != null && (now - adm1File.lastModified()) < maxAgeMs) {
                    cachedAdm1
                } else {
                    downloadGeoJson(
                        primaryUrl = "https://github.com/wmgeolab/geoBoundaries/raw/main/releaseData/gbOpen/UKR/ADM1/geoBoundaries-UKR-ADM1_simplified.geojson",
                        apiMetaUrl = "https://www.geoboundaries.org/api/current/gbOpen/UKR/ADM1/",
                        targetFile = adm1File
                    ) ?: cachedAdm1
                }

                val adm2Fresh = if (cachedAdm2 != null && (now - adm2File.lastModified()) < maxAgeMs) {
                    cachedAdm2
                } else {
                    downloadGeoJson(
                        primaryUrl = "https://github.com/wmgeolab/geoBoundaries/raw/main/releaseData/gbOpen/UKR/ADM2/geoBoundaries-UKR-ADM2_simplified.geojson",
                        apiMetaUrl = "https://www.geoboundaries.org/api/current/gbOpen/UKR/ADM2/",
                        targetFile = adm2File
                    ) ?: cachedAdm2
                }

                if (adm1Fresh != null || adm2Fresh != null) {
                    parseAndEmit(adm1Fresh, adm2Fresh)
                }
            } finally {
                isLoading = false
            }
        }
    }

    private fun readValidFile(file: File): String? {
        if (!file.exists() || file.length() < 1024L) return null
        return runCatching { file.readText() }.getOrNull()?.takeIf { it.contains("FeatureCollection") }
    }

    private fun downloadGeoJson(primaryUrl: String, apiMetaUrl: String, targetFile: File): String? {
        fetchString(primaryUrl)?.takeIf { it.contains("FeatureCollection") }?.let { body ->
            runCatching { targetFile.writeText(body) }
            return body
        }
        val metaJson = fetchString(apiMetaUrl) ?: return null
        val dlUrl = runCatching {
            val obj = JSONObject(metaJson)
            obj.optString("simplifiedGeometryGeoJSON").takeIf { it.startsWith("http") }
                ?: obj.optString("gjDownloadURL").takeIf { it.startsWith("http") }
        }.getOrNull() ?: return null
        val body = fetchString(dlUrl)?.takeIf { it.contains("FeatureCollection") } ?: return null
        runCatching { targetFile.writeText(body) }
        return body
    }

    private fun fetchString(url: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "ABK_MONITOR/1.0 (Android Tactical Radar)")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull()
    }

    private fun parseAndEmit(adm1Raw: String?, adm2Raw: String?) {
        val oblastMap = if (adm1Raw != null) parseAdm1Oblasts(adm1Raw) else emptyMap()
        val parsedAdm2 = if (adm2Raw != null) {
            parseAdm2Raions(adm2Raw, oblastMap)
        } else {
            ParsedAdm2Result(emptyMap(), null)
        }
        val raionMap = parsedAdm2.raions.toMutableMap()

        // Tessellate Kyiv's 10 districts inside the real OSM Kyiv enclave polygon (split along Dnipro bank)
        val osmKyivRings = parsedAdm2.kyivCityRings ?: oblastMap["kyiv_city"]
        val hasIndividualKyivAdm2 = RaionBoundariesData.raions
            .filter { it.oblastId == "kyiv_city" }
            .count { raionMap.containsKey(it.id) } >= 6
        if (!osmKyivRings.isNullOrEmpty() && !hasIndividualKyivAdm2) {
            val kyivOuter = osmKyivRings.maxByOrNull { it.size }
            if (kyivOuter != null && kyivOuter.size >= 3) {
                val kyivGroup = RaionBoundariesData.raions.filter { it.oblastId == "kyiv_city" }
                val leftBankIds = setOf("r_kyiv_desnianskyi", "r_kyiv_dniprovskyi", "r_kyiv_darnytskyi")
                val leftSeeds = kyivGroup.filter { it.id in leftBankIds }
                val rightSeeds = kyivGroup.filter { it.id !in leftBankIds }
                for (r in kyivGroup) {
                    val isLeft = r.id in leftBankIds
                    val bankPoly = clipPolygonByKyivDniproBank(kyivOuter, isLeftBank = isLeft)
                    val basePoly = if (bankPoly.size >= 3) bankPoly else kyivOuter
                    val peers = (if (isLeft) leftSeeds else rightSeeds)
                        .filter { it.id != r.id }
                        .map { it.center }
                    val clipped = if (peers.isEmpty()) basePoly else GeoMath.clipVoronoiToPolygon(basePoly, r.center, peers)
                    if (clipped.size >= 3) {
                        raionMap[r.id] = listOf(clipped)
                    }
                }
            }
        }

        // Clip any unmatched non-Kyiv-district raions against fresh ADM1 oblast borders so there are zero missing districts
        if (oblastMap.isNotEmpty()) {
            val missingByOblast = RaionBoundariesData.raions
                .filter { it.oblastId != "kyiv_city" && !raionMap.containsKey(it.id) }
                .groupBy { it.oblastId }
            missingByOblast.forEach { (oblastId, missingList) ->
                val parentPoly = oblastMap[oblastId]?.maxByOrNull { it.size } ?: return@forEach
                val peers = RaionBoundariesData.raions.filter { it.oblastId == oblastId }
                for (r in missingList) {
                    val others = peers.filter { it.id != r.id }.map { it.center }
                    val clipped = if (others.isEmpty()) parentPoly else GeoMath.clipVoronoiToPolygon(parentPoly, r.center, others)
                    if (clipped.size >= 3) {
                        raionMap[r.id] = listOf(clipped)
                    }
                }
            }
        }
        if (oblastMap.isNotEmpty() || raionMap.isNotEmpty()) {
            _snapshotFlow.value = OsmAdminGeometrySnapshot(
                oblastPolygons = oblastMap,
                raionPolygons = raionMap,
                isFromOsmGeoBoundaries = true
            )
        }
    }

    private fun clipPolygonByKyivDniproBank(poly: List<LatLon>, isLeftBank: Boolean): List<LatLon> {
        // Dnipro axis through Kyiv (~30.545 lon north -> ~30.585 lon south) via Sutherland-Hodgman half-plane clip
        if (poly.size < 3) return poly
        fun bankSide(p: LatLon): Double {
            val riverLon = 30.562 - (p.lat - 50.45) * 0.14
            return if (isLeftBank) (p.lon - riverLon) else (riverLon - p.lon)
        }
        val out = ArrayList<LatLon>(poly.size + 4)
        for (i in poly.indices) {
            val curr = poly[i]
            val prev = poly[(i - 1 + poly.size) % poly.size]
            val dCurr = bankSide(curr)
            val dPrev = bankSide(prev)
            if (dCurr >= 0.0) {
                if (dPrev < 0.0) {
                    val t = (dPrev / (dPrev - dCurr)).coerceIn(0.0, 1.0)
                    out.add(LatLon(prev.lat + (curr.lat - prev.lat) * t, prev.lon + (curr.lon - prev.lon) * t))
                }
                out.add(curr)
            } else if (dPrev >= 0.0) {
                val t = (dPrev / (dPrev - dCurr)).coerceIn(0.0, 1.0)
                out.add(LatLon(prev.lat + (curr.lat - prev.lat) * t, prev.lon + (curr.lon - prev.lon) * t))
            }
        }
        return if (out.size >= 3) out else poly
    }

    private data class ParsedAdm2Result(
        val raions: Map<String, List<List<LatLon>>>,
        val kyivCityRings: List<List<LatLon>>?
    )

    private fun parseAdm1Oblasts(raw: String): Map<String, List<List<LatLon>>> {
        val features = runCatching { JSONObject(raw).getJSONArray("features") }.getOrNull() ?: return emptyMap()
        val result = mutableMapOf<String, MutableList<List<LatLon>>>()
        for (i in 0 until features.length()) {
            val feat = features.optJSONObject(i) ?: continue
            val props = feat.optJSONObject("properties") ?: continue
            val geom = feat.optJSONObject("geometry") ?: continue
            val shapeName = props.optString("shapeName", "")
            val rings = extractOuterRings(geom, minSpacingDeg = 0.0008)
            if (rings.isEmpty()) continue
            val center = largestRingCentroid(rings) ?: continue

            val oblastId = matchOblastId(shapeName, center) ?: continue
            val bucket = result.getOrPut(oblastId) { mutableListOf() }
            bucket.addAll(rings)
        }
        return result
    }

    private fun parseAdm2Raions(
        raw: String,
        oblastMap: Map<String, List<List<LatLon>>>
    ): ParsedAdm2Result {
        val features = runCatching { JSONObject(raw).getJSONArray("features") }.getOrNull()
            ?: return ParsedAdm2Result(emptyMap(), null)
        val result = mutableMapOf<String, MutableList<List<LatLon>>>()
        val remainingRaions = RaionBoundariesData.raions.associateBy { it.id }.toMutableMap()
        var wholeKyivRings: List<List<LatLon>>? = null

        for (i in 0 until features.length()) {
            val feat = features.optJSONObject(i) ?: continue
            val props = feat.optJSONObject("properties") ?: continue
            val geom = feat.optJSONObject("geometry") ?: continue
            val shapeName = props.optString("shapeName", "")
            val rings = extractOuterRings(geom, minSpacingDeg = 0.0007)
            if (rings.isEmpty()) continue
            val center = largestRingCentroid(rings) ?: continue
            val norm = normalizeToken(shapeName)

            // Detect whole Kyiv City ADM2 feature so it does NOT overwrite just Shevchenkivskyi district
            val isWholeKyivFeature = (norm in setOf("kyiv", "kiev", "mkyiv", "mistokyiv", "kyivcity", "київ", "мкиїв")) &&
                GeoMath.distanceKm(center, LatLon(50.4501, 30.5234)) < 25.0
            if (isWholeKyivFeature) {
                wholeKyivRings = rings
                continue
            }

            val matchedId = matchRaionId(shapeName, center, oblastMap)
            if (matchedId != null) {
                result.getOrPut(matchedId) { mutableListOf() }.addAll(rings)
                remainingRaions.remove(matchedId)
            } else {
                // Fallback: closest unmatched non-Kyiv-district raion within 38 km of centroid
                val nearest = remainingRaions.values
                    .filter { it.oblastId != "kyiv_city" }
                    .minByOrNull { GeoMath.distanceKm(it.center, center) }
                    ?.takeIf { GeoMath.distanceKm(it.center, center) <= 38.0 }
                if (nearest != null) {
                    result.getOrPut(nearest.id) { mutableListOf() }.addAll(rings)
                    remainingRaions.remove(nearest.id)
                }
            }
        }
        return ParsedAdm2Result(result, wholeKyivRings)
    }

    private fun matchOblastId(shapeName: String, center: LatLon): String? {
        val rawLower = shapeName.lowercase().trim()
        val mentionsKyiv = rawLower.contains("kyiv") || rawLower.contains("kiev") || rawLower.contains("київ")
        if (mentionsKyiv) {
            val isExplicitOblast = rawLower.contains("oblast") || rawLower.contains("област") ||
                rawLower.contains("kyivsk") || rawLower.contains("київськ") ||
                GeoMath.distanceKm(center, LatLon(50.450, 30.523)) > 35.0
            return if (isExplicitOblast) "kyiv_oblast" else "kyiv_city"
        }

        val norm = normalizeToken(shapeName)
        oblastNameRules.forEach { (id, keys) ->
            if (keys.any { norm.contains(it) }) {
                return id
            }
        }
        return OblastPolygonsData.oblasts.minByOrNull { GeoMath.distanceKm(it.center, center) }?.id
    }

    private fun matchRaionId(
        shapeName: String,
        center: LatLon,
        oblastMap: Map<String, List<List<LatLon>>>
    ): String? {
        val norm = normalizeToken(shapeName)
        raionSpecialAliases[norm]?.let { aliasId ->
            val cand = RaionBoundariesData.findRaionById(aliasId)
            if (cand != null && GeoMath.distanceKm(cand.center, center) < 110.0) {
                return aliasId
            }
        }

        // 1. Exact key match (disambiguated by proximity < 110 km)
        for ((raionId, keys) in raionEnglishLookup) {
            if (keys.any { k -> norm == k }) {
                val candidate = RaionBoundariesData.findRaionById(raionId)
                if (candidate != null && GeoMath.distanceKm(candidate.center, center) < 110.0) {
                    return raionId
                }
            }
        }

        // 2. Longest substring/stem match (supports short stems like odesa, lviv, sumy, bucha + -skyi/-kyi suffixes)
        var bestId: String? = null
        var bestLen = 0
        for ((raionId, keys) in raionEnglishLookup) {
            val candidate = RaionBoundariesData.findRaionById(raionId) ?: continue
            if (GeoMath.distanceKm(candidate.center, center) >= 110.0) continue
            for (k in keys) {
                if (k.length >= 4 && norm.contains(k) && k.length > bestLen) {
                    bestLen = k.length
                    bestId = raionId
                }
            }
        }
        if (bestId != null) return bestId

        // 3. Spatial fallback: find containing oblast (preferring ADM1 polygons if loaded), then closest raion inside that oblast
        val parentOblastId = oblastMap.entries.firstOrNull { (_, polyList) ->
            polyList.any { ring -> GeoMath.containsPoint(ring, center) }
        }?.key ?: OblastPolygonsData.oblasts.firstOrNull {
            GeoMath.containsPoint(it.polygon, center)
        }?.id

        val pool = if (parentOblastId != null) {
            RaionBoundariesData.raions.filter { it.oblastId == parentOblastId }
        } else {
            RaionBoundariesData.raions
        }
        return pool.minByOrNull { GeoMath.distanceKm(it.center, center) }
            ?.takeIf { GeoMath.distanceKm(it.center, center) < 75.0 }
            ?.id
    }

    private fun normalizeToken(raw: String): String {
        return raw.lowercase()
            .replace("raion", "")
            .replace("rayon", "")
            .replace("district", "")
            .replace("oblast", "")
            .replace("region", "")
            .replace("city of ", "")
            .replace("autonomous republic of ", "")
            .replace("'", "")
            .replace("`", "")
            .replace("’", "")
            .replace("-", "")
            .replace("_", "")
            .replace(" ", "")
            .trim()
    }

    private fun extractOuterRings(geom: JSONObject, minSpacingDeg: Double): List<List<LatLon>> {
        val type = geom.optString("type")
        val coords = geom.optJSONArray("coordinates") ?: return emptyList()
        val rings = mutableListOf<List<LatLon>>()

        fun parseRing(arr: JSONArray): List<LatLon> {
            val len = arr.length()
            if (len < 3) return emptyList()
            val out = ArrayList<LatLon>(minOf(len, 900))
            var lastLat = Double.NaN
            var lastLon = Double.NaN
            for (k in 0 until len) {
                val pt = arr.optJSONArray(k) ?: continue
                if (pt.length() < 2) continue
                val lon = pt.optDouble(0, Double.NaN)
                val lat = pt.optDouble(1, Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue
                if (lastLat.isNaN() ||
                    abs(lat - lastLat) >= minSpacingDeg ||
                    abs(lon - lastLon) >= minSpacingDeg ||
                    k == len - 1
                ) {
                    out.add(LatLon(lat, lon))
                    lastLat = lat
                    lastLon = lon
                }
            }
            return if (out.size >= 3) out else emptyList()
        }

        if (type == "Polygon") {
            coords.optJSONArray(0)?.let { outer ->
                val parsed = parseRing(outer)
                if (parsed.size >= 3) rings.add(parsed)
            }
        } else if (type == "MultiPolygon") {
            val allParsed = mutableListOf<List<LatLon>>()
            for (pIdx in 0 until coords.length()) {
                val poly = coords.optJSONArray(pIdx) ?: continue
                val outer = poly.optJSONArray(0) ?: continue
                val parsed = parseRing(outer)
                if (parsed.size >= 3) allParsed.add(parsed)
            }
            // Keep major landmass & archipelago rings
            allParsed.sortedByDescending { it.size }.take(8).forEach { r ->
                if (r.size >= 4 || allParsed.size == 1) rings.add(r)
            }
        }
        return rings
    }

    private fun largestRingCentroid(rings: List<List<LatLon>>): LatLon? {
        val main = rings.maxByOrNull { it.size } ?: return null
        if (main.isEmpty()) return null
        var sumLat = 0.0
        var sumLon = 0.0
        for (p in main) {
            sumLat += p.lat
            sumLon += p.lon
        }
        return LatLon(sumLat / main.size, sumLon / main.size)
    }

    companion object {
        @Volatile
        private var INSTANCE: OsmBoundaryCache? = null

        fun getInstance(context: Context): OsmBoundaryCache {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: OsmBoundaryCache(context.applicationContext).also { INSTANCE = it }
            }
        }

        private val oblastNameRules: List<Pair<String, List<String>>> = listOf(
            "kyiv_city" to listOf("kyivcity", "mkyiv", "київ"),
            "kyiv_oblast" to listOf("kyiv", "kyivsk", "київська"),
            "volyn" to listOf("volyn", "волин"),
            "rivne" to listOf("rivne", "rivnens", "рівнен"),
            "zhytomyr" to listOf("zhytomyr", "zhytomyrsk", "житомир"),
            "chernihiv" to listOf("chernihiv", "chernihivsk", "чернігів"),
            "sumy" to listOf("sumy", "sumsk", "сумськ"),
            "lviv" to listOf("lviv", "lvivsk", "львів"),
            "zakarpattia" to listOf("zakarpattia", "zakarpatsk", "transcarpathia", "закарпат"),
            "ivano_frankivsk" to listOf("ivanofrankiv", "іванофранків"),
            "ternopil" to listOf("ternopil", "ternopilsk", "тернопіль"),
            "khmelnytskyi" to listOf("khmelnyts", "khmelnits", "хмельниц"),
            "chernivtsi" to listOf("chernivts", "chernivets", "чернівец"),
            "vinnytsia" to listOf("vinnyts", "vinnits", "вінниц"),
            "cherkasy" to listOf("cherkasy", "cherkask", "черкас"),
            "poltava" to listOf("poltava", "poltavsk", "полтав"),
            "kharkiv" to listOf("kharkiv", "kharkivsk", "харків"),
            "luhansk" to listOf("luhansk", "луган"),
            "donetsk" to listOf("donetsk", "донец"),
            "dnipro" to listOf("dnipropetrov", "dnipro", "дніпропетров"),
            "kirovohrad" to listOf("kirovohrad", "kropyvnyts", "кіровоград"),
            "odesa" to listOf("odesa", "odessa", "odesk", "одес"),
            "mykolaiv" to listOf("mykolaiv", "nikolaev", "миколаїв"),
            "kherson" to listOf("kherson", "херсон"),
            "zaporizhzhia" to listOf("zaporizh", "zaporiz", "запоріз"),
            "crimea" to listOf("crimea", "krym", "sevastopol", "крим", "севастопол")
        )

        private val raionSpecialAliases = mapOf(
            "bilatserkva" to "r_kyiv_bila_tserkva",
            "novohradvolynskyi" to "r_zhy_zviahel",
            "zviahel" to "r_zhy_zviahel",
            "novomoskovsk" to "r_dni_samar",
            "samar" to "r_dni_samar",
            "krasnohrad" to "r_kha_berestyn",
            "berestyn" to "r_kha_berestyn",
            "chervonohrad" to "r_lviv_sheptytskyi",
            "sheptytskyi" to "r_lviv_sheptytskyi",
            "krasnoperekopsk" to "r_crm_perekop",
            "perekop" to "r_crm_perekop",
            "krasnohvardiiske" to "r_crm_kurman",
            "kurman" to "r_crm_kurman",
            "yevpatoriia" to "r_crm_yevpatoria",
            "sievierodonetsk" to "r_luh_sievier",
            "siverskodonetsk" to "r_luh_sievier",
            "sevastopol" to "r_crm_bakhchysarai"
        )

        private val raionEnglishLookup: Map<String, List<String>> = mapOf(
            "r_kyiv_bila_tserkva" to listOf("bilatserkva"),
            "r_kyiv_boryspil" to listOf("boryspil"),
            "r_kyiv_brovary" to listOf("brovary"),
            "r_kyiv_bucha" to listOf("bucha", "buchanskyi"),
            "r_kyiv_vyshhorod" to listOf("vyshhorod"),
            "r_kyiv_obukhiv" to listOf("obukhiv"),
            "r_kyiv_fastiv" to listOf("fastiv"),
            "r_volyn_lutsk" to listOf("lutsk"),
            "r_volyn_volodymyr" to listOf("volodymyr"),
            "r_volyn_kovel" to listOf("kovel"),
            "r_volyn_kamin" to listOf("kaminkashyrskyi"),
            "r_rivne_rivne" to listOf("rivne"),
            "r_rivne_varash" to listOf("varash"),
            "r_rivne_dubno" to listOf("dubno"),
            "r_rivne_sarny" to listOf("sarny"),
            "r_zhy_zhytomyr" to listOf("zhytomyr"),
            "r_zhy_berdychiv" to listOf("berdychiv"),
            "r_zhy_zviahel" to listOf("zviahel", "novohradvolynskyi"),
            "r_zhy_korosten" to listOf("korosten"),
            "r_chn_chernihiv" to listOf("chernihiv"),
            "r_chn_koriukivka" to listOf("koriukivka"),
            "r_chn_nizhyn" to listOf("nizhyn"),
            "r_chn_novhorod" to listOf("novhorodsiverskyi"),
            "r_chn_pryluky" to listOf("pryluky"),
            "r_sum_sumy" to listOf("sumy"),
            "r_sum_konotop" to listOf("konotop"),
            "r_sum_okhtyrka" to listOf("okhtyrka"),
            "r_sum_romny" to listOf("romny"),
            "r_sum_shostka" to listOf("shostka"),
            "r_lviv_lviv" to listOf("lviv"),
            "r_lviv_drohobych" to listOf("drohobych"),
            "r_lviv_zolochiv" to listOf("zolochiv"),
            "r_lviv_sambir" to listOf("sambir"),
            "r_lviv_stryi" to listOf("stryi"),
            "r_lviv_sheptytskyi" to listOf("sheptytskyi", "chervonohrad"),
            "r_lviv_yavoriv" to listOf("yavoriv"),
            "r_zak_uzhhorod" to listOf("uzhhorod"),
            "r_zak_berehove" to listOf("berehove"),
            "r_zak_mukachevo" to listOf("mukachevo"),
            "r_zak_rakhiv" to listOf("rakhiv"),
            "r_zak_tiachiv" to listOf("tiachiv"),
            "r_zak_khust" to listOf("khust"),
            "r_ifr_ivano" to listOf("ivanofrankivsk"),
            "r_ifr_verkhovyna" to listOf("verkhovyna"),
            "r_ifr_kalush" to listOf("kalush"),
            "r_ifr_kolomyia" to listOf("kolomyia"),
            "r_ifr_kosiv" to listOf("kosiv"),
            "r_ifr_nadvirna" to listOf("nadvirna"),
            "r_ter_ternopil" to listOf("ternopil"),
            "r_ter_kremenets" to listOf("kremenets"),
            "r_ter_chortkiv" to listOf("chortkiv"),
            "r_khm_khmelnytskyi" to listOf("khmelnytskyi"),
            "r_khm_kamianets" to listOf("kamianetspodilskyi"),
            "r_khm_shepetivka" to listOf("shepetivka"),
            "r_chv_chernivtsi" to listOf("chernivtsi"),
            "r_chv_vyzhnytsia" to listOf("vyzhnytsia"),
            "r_chv_dnistrovskyi" to listOf("dnistrovskyi"),
            "r_vin_vinnytsia" to listOf("vinnytsia"),
            "r_vin_haisyn" to listOf("haisyn"),
            "r_vin_zhmerynka" to listOf("zhmerynka"),
            "r_vin_mohyliv" to listOf("mohylivpodilskyi"),
            "r_vin_tulchyn" to listOf("tulchyn"),
            "r_vin_khmilnyk" to listOf("khmilnyk"),
            "r_chk_cherkasy" to listOf("cherkasy"),
            "r_chk_zvenyhorodka" to listOf("zvenyhorodka"),
            "r_chk_zolotonosha" to listOf("zolotonosha"),
            "r_chk_uman" to listOf("uman"),
            "r_pol_poltava" to listOf("poltava"),
            "r_pol_kremenchuk" to listOf("kremenchuk"),
            "r_pol_lubny" to listOf("lubny"),
            "r_pol_myrhorod" to listOf("myrhorod"),
            "r_kir_kropyvnytskyi" to listOf("kropyvnytskyi"),
            "r_kir_holovanivsk" to listOf("holovanivsk"),
            "r_kir_novoukrainka" to listOf("novoukrainka"),
            "r_kir_oleksandriia" to listOf("oleksandriia"),
            "r_kha_kharkiv" to listOf("kharkiv"),
            "r_kha_bohodukhiv" to listOf("bohodukhiv"),
            "r_kha_izium" to listOf("izium"),
            "r_kha_berestyn" to listOf("berestyn", "krasnohrad"),
            "r_kha_kupiansk" to listOf("kupiansk"),
            "r_kha_lozova" to listOf("lozova"),
            "r_kha_chuhuiv" to listOf("chuhuiv"),
            "r_dni_dnipro" to listOf("dnipro"),
            "r_dni_kamianske" to listOf("kamianske"),
            "r_dni_kryvyi_rih" to listOf("kryvyirih"),
            "r_dni_nikopol" to listOf("nikopol"),
            "r_dni_samar" to listOf("samar", "novomoskovsk"),
            "r_dni_pavlohrad" to listOf("pavlohrad"),
            "r_dni_synelnykove" to listOf("synelnykove"),
            "r_ode_odesa" to listOf("odesa", "odessa"),
            "r_ode_berezivka" to listOf("berezivka"),
            "r_ode_bilhorod" to listOf("bilhoroddnistrovskyi"),
            "r_ode_bolhrad" to listOf("bolhrad"),
            "r_ode_izmail" to listOf("izmail"),
            "r_ode_podilsk" to listOf("podilsk"),
            "r_ode_rozdelna" to listOf("rozdilna"),
            "r_myk_mykolaiv" to listOf("mykolaiv"),
            "r_myk_bashtanka" to listOf("bashtanka"),
            "r_myk_voznesensk" to listOf("voznesensk"),
            "r_myk_pervomaisk" to listOf("pervomaisk"),
            "r_khe_kherson" to listOf("kherson"),
            "r_khe_beryslav" to listOf("beryslav"),
            "r_khe_henichesk" to listOf("henichesk"),
            "r_khe_kakhovka" to listOf("kakhovka"),
            "r_khe_skadovsk" to listOf("skadovsk"),
            "r_zap_zaporizhzhia" to listOf("zaporizhzhia"),
            "r_zap_berdiansk" to listOf("berdiansk"),
            "r_zap_vasylivka" to listOf("vasylivka"),
            "r_zap_melitopol" to listOf("melitopol"),
            "r_zap_polohy" to listOf("polohy"),
            "r_don_donetsk" to listOf("donetsk"),
            "r_don_bakhmut" to listOf("bakhmut"),
            "r_don_volnovakha" to listOf("volnovakha"),
            "r_don_horlivka" to listOf("horlivka"),
            "r_don_kalmiuske" to listOf("kalmiuske"),
            "r_don_kramatorsk" to listOf("kramatorsk"),
            "r_don_mariupol" to listOf("mariupol"),
            "r_don_pokrovsk" to listOf("pokrovsk"),
            "r_luh_luhansk" to listOf("luhansk"),
            "r_luh_alchevsk" to listOf("alchevsk"),
            "r_luh_dovzhansk" to listOf("dovzhansk"),
            "r_luh_rovenky" to listOf("rovenky"),
            "r_luh_svatove" to listOf("svatove"),
            "r_luh_sievier" to listOf("sievierodonetsk", "siverskodonetsk"),
            "r_luh_starobilsk" to listOf("starobilsk"),
            "r_luh_shchastia" to listOf("shchastia"),
            "r_kyiv_shevchenkivskyi" to listOf("shevchenkivskyi"),
            "r_kyiv_pecherskyi" to listOf("pecherskyi"),
            "r_kyiv_podilskyi" to listOf("podilskyi"),
            "r_kyiv_obolonskyi" to listOf("obolonskyi"),
            "r_kyiv_sviatoshynskyi" to listOf("sviatoshynskyi"),
            "r_kyiv_solomianskyi" to listOf("solomianskyi"),
            "r_kyiv_holosiivskyi" to listOf("holosiivskyi"),
            "r_kyiv_darnytskyi" to listOf("darnytskyi"),
            "r_kyiv_dniprovskyi" to listOf("dniprovskyi"),
            "r_kyiv_desnianskyi" to listOf("desnianskyi"),
            "r_crm_simferopol" to listOf("simferopol"),
            "r_crm_bakhchysarai" to listOf("bakhchysarai", "sevastopol"),
            "r_crm_bilohirsk" to listOf("bilohirsk"),
            "r_crm_dzhankoi" to listOf("dzhankoi"),
            "r_crm_yevpatoria" to listOf("yevpatoriia", "yevpatoria", "saky"),
            "r_crm_kerch" to listOf("kerch"),
            "r_crm_kurman" to listOf("kurman", "krasnohvardiiske"),
            "r_crm_perekop" to listOf("perekop", "krasnoperekopsk"),
            "r_crm_feodosia" to listOf("feodosiia", "feodosia"),
            "r_crm_yalta" to listOf("yalta")
        )
    }
}
