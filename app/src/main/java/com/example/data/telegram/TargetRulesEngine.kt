package com.example.data.telegram

import com.example.data.geo.GeoMath
import com.example.data.geo.LatLon
import com.example.data.geo.OblastPolygonsData
import com.example.data.model.AdminTargetConfig
import com.example.data.model.BenchmarkCaseResult
import com.example.data.model.BenchmarkSuiteResult
import com.example.data.model.DEFAULT_TRIGGER_DICTIONARY
import com.example.data.model.DEFAULT_TYPE_PHYSICS
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.REAL_WORLD_BENCHMARK_CASES
import com.example.data.model.RadarTarget
import com.example.data.model.TargetTypePhysics
import com.example.data.model.ThreatType
import com.example.data.model.TrackStatus
import kotlin.math.abs

/**
 * Clean, dynamic rules engine powering editable admin slang dictionaries, wave parsing,
 * oblast edge direction arrows, split/merge cues, strict falling attribution,
 * unrecognized-word discovery, and the 60-case real-world benchmark suite.
 */
object TargetRulesEngine {

    @Volatile
    private var currentConfig: AdminTargetConfig = AdminTargetConfig()

    fun applyConfig(config: AdminTargetConfig) {
        currentConfig = config
        val reactiveWords = config.triggerDictionary[ThreatType.REACTIVE_UAV.name]
        if (!reactiveWords.isNullOrEmpty()) {
            TargetGeoParser.setReactiveTriggerWords(reactiveWords)
        }
    }

    internal fun updateReactiveTriggerWordsInternal(words: List<String>) {
        val updatedDict = currentConfig.triggerDictionary.toMutableMap()
        updatedDict[ThreatType.REACTIVE_UAV.name] = words
        currentConfig = currentConfig.copy(triggerDictionary = updatedDict)
    }

    fun getConfig(): AdminTargetConfig = currentConfig

    fun getTriggerWordsFor(threatType: ThreatType): List<String> =
        currentConfig.triggerDictionary[threatType.name]
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotBlank() }
            ?: DEFAULT_TRIGGER_DICTIONARY[threatType.name].orEmpty()

    fun getPhysicsFor(threatType: ThreatType): TargetTypePhysics =
        currentConfig.typePhysics[threatType.name]
            ?: DEFAULT_TYPE_PHYSICS[threatType.name]
            ?: TargetTypePhysics(
                speedKmh = threatType.estimatedSpeedKmh.coerceAtLeast(100),
                turnRadiusKm = 2.0f,
                ttlMinutes = 35
            )

    fun classifyWithDictionary(lower: String): ThreatType? {
        // Disambiguate cruise variant "Іскандер-К" before generic ballistic token "іскандер"
        if (lower.contains("іскандер-к") || lower.contains("искандер-к")) {
            return ThreatType.CRUISE_MISSILE
        }
        val order = listOf(
            ThreatType.BALLISTIC,
            ThreatType.CRUISE_MISSILE,
            ThreatType.CAB_GLIDE_BOMB,
            ThreatType.HELICOPTER,
            ThreatType.REACTIVE_UAV,
            ThreatType.RECON_DRONE,
            ThreatType.UAV,
            ThreatType.AVIATION
        )
        for (type in order) {
            val words = getTriggerWordsFor(type)
            if (words.any { token -> token.isNotBlank() && containsToken(lower, token) }) {
                return type
            }
        }
        return null
    }

    private fun containsToken(lower: String, token: String): Boolean {
        if (token.length <= 3) {
            var start = 0
            while (start < lower.length) {
                val idx = lower.indexOf(token, start)
                if (idx < 0) return false
                val beforeOk = idx == 0 || !lower[idx - 1].isLetterOrDigit()
                val afterIdx = idx + token.length
                val afterOk = afterIdx >= lower.length || !lower[afterIdx].isLetterOrDigit()
                if (beforeOk && afterOk) return true
                start = idx + 1
            }
            return false
        }
        return lower.contains(token)
    }

    private val numericWaveRegex = Regex(
        """(?<!\d)([1-9])\s*(?:-?[аяйіе]|\.)?\s*(?:хвил[яіюе]|волн[аыуе])""",
        RegexOption.IGNORE_CASE
    )
    private val additiveQtyRegex = Regex(
        """(?:ще|еще|ещё|плюс|\+)\s*(\d{1,2})\s*(?:ціл|цел|бпла|шахед|дрон|ракет|каб|шт|мопед)?""",
        RegexOption.IGNORE_CASE
    )

    fun detectWaveNumber(lower: String): Int? {
        when {
            lower.contains("перша хвил") || lower.contains("первая волн") || lower.contains("1-ша хвил") -> return 1
            lower.contains("друга хвил") || lower.contains("вторая волн") || lower.contains("2-га хвил") -> return 2
            lower.contains("третя хвил") || lower.contains("третья волн") || lower.contains("3-тя хвил") -> return 3
            lower.contains("четверта хвил") || lower.contains("четвертая волн") || lower.contains("4-та хвил") -> return 4
            lower.contains("п'ята хвил") || lower.contains("пята хвил") || lower.contains("пятая волн") -> return 5
        }
        numericWaveRegex.find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        if (lower.contains("нова хвил") || lower.contains("новая волн")) return 2
        if (lower.contains("хвил") || lower.contains("волн")) return 1
        return null
    }

    fun detectAdditiveQuantity(lower: String): Int? {
        return additiveQtyRegex.find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 40)
    }

    fun isSplitCue(lower: String): Boolean =
        lower.contains("розділил") ||
            lower.contains("разделил") ||
            lower.contains("розлетіл") ||
            lower.contains("разлетел") ||
            lower.contains("розійшл") ||
            lower.contains("разошл")

    fun isMergeCue(lower: String): Boolean =
        lower.contains("об'єднал") ||
            lower.contains("обʼєднал") ||
            lower.contains("обєднал") ||
            lower.contains("объединил") ||
            lower.contains("злилис") ||
            lower.contains("слилис") ||
            lower.contains("зійшлис")

    /**
     * Detects phrases like "у напрямку Київщини з півночі", "в напрямку Київщини",
     * "група на північ від області" without a specific city name.
     */
    fun isGeneralDirectionOnly(lower: String, hasExplicitCity: Boolean): Boolean {
        if (hasExplicitCity) return false
        val hasDirectionCue = lower.contains("у напрямку") ||
            lower.contains("в напрямку") ||
            lower.contains("в направлении") ||
            lower.contains("в сторону") ||
            lower.contains("у бік") ||
            lower.contains("в бік") ||
            lower.contains("на північ від області") ||
            lower.contains("на південь від області") ||
            lower.contains("на схід від області") ||
            lower.contains("на захід від області") ||
            lower.contains("на север от области") ||
            lower.contains("на юг от области")
        return hasDirectionCue
    }

    /**
     * Computes an arrow start position on the oblast perimeter facing inward toward the oblast center,
     * so direction-only messages draw a bold directional arrow from the edge instead of a random dot.
     */
    fun resolveDirectionArrowForOblast(
        lower: String,
        oblastId: String?
    ): Pair<LatLon, Float>? {
        val polygonObj = if (oblastId != null) {
            OblastPolygonsData.findOblastById(oblastId)
        } else {
            null
        } ?: return null

        val center = polygonObj.center
        val allPts = polygonObj.polygon
        if (allPts.isEmpty()) return null

        val minLat = allPts.minOf { it.lat }
        val maxLat = allPts.maxOf { it.lat }
        val minLon = allPts.minOf { it.lon }
        val maxLon = allPts.maxOf { it.lon }

        val fromNorth = lower.contains("з півночі") || lower.contains("с севера") || lower.contains("на північ від") || lower.contains("на север от")
        val fromSouth = lower.contains("з півдня") || lower.contains("с юга") || lower.contains("на південь від") || lower.contains("на юг от")
        val fromEast = lower.contains("зі сходу") || lower.contains("с востока") || lower.contains("на схід від") || lower.contains("на восток от")
        val fromWest = lower.contains("із заходу") || lower.contains("з заходу") || lower.contains("с запада") || lower.contains("на захід від") || lower.contains("на запад от")

        val edgeOrigin = when {
            fromNorth && fromEast -> LatLon(maxLat, maxLon)
            fromNorth && fromWest -> LatLon(maxLat, minLon)
            fromSouth && fromEast -> LatLon(minLat, maxLon)
            fromSouth && fromWest -> LatLon(minLat, minLon)
            fromNorth -> LatLon(maxLat, center.lon)
            fromSouth -> LatLon(minLat, center.lon)
            fromEast -> LatLon(center.lat, maxLon)
            fromWest -> LatLon(center.lat, minLon)
            else -> LatLon(center.lat, maxLon)
        }
        val inwardHeading = GeoMath.bearingDegrees(edgeOrigin, center)
        return edgeOrigin to inwardHeading
    }

    /**
     * Strict falling attribution: only binds "падає" to the single closest compatible target
     * within [maxRadiusKm] (default 18 km) and [maxAgeMs] (default 6 min). Neighboring targets
     * flying nearby never receive a false falling state.
     */
    fun selectStrictFallingTarget(
        candidates: List<RadarTarget>,
        eventCoord: LatLon,
        eventTimeMillis: Long,
        preferredThreatType: ThreatType? = null,
        maxRadiusKm: Double = 18.0,
        maxAgeMs: Long = 6 * 60_000L
    ): RadarTarget? {
        return candidates
            .filter { target ->
                !target.isDowned &&
                    !target.isDirectionOnlyArrow &&
                    abs(eventTimeMillis - target.lastSeenMillis) <= maxAgeMs &&
                    (preferredThreatType == null || preferredThreatType == ThreatType.INFO || target.threatType == preferredThreatType)
            }
            .map { target -> target to GeoMath.distanceKm(target.coordinate, eventCoord) }
            .filter { (_, distKm) -> distKm <= maxRadiusKm }
            .minByOrNull { (_, distKm) -> distKm }
            ?.first
    }

    private val tacticalNoiseStopWords = setOf(
        "курс", "курсом", "напрямку", "напрямок", "сторону", "летить", "летять",
        "рух", "через", "район", "районі", "область", "області", "областью",
        "північ", "південь", "схід", "захід", "північний", "південний", "бік",
        "місто", "село", "поблизу", "біля", "над", "від", "приблизно", "зараз",
        "увага", "можливо", "локаційно", "ціль", "цілі", "група", "пара", "хвиля",
        "київ", "київщини", "бровари", "бориспіль", "харків", "одеса", "дніпро",
        "львів", "суми", "полтава", "чернігів", "черкаси", "житомир", "вінниця",
        "запоріжжя", "миколаїв", "херсон", "уже", "вже", "далі", "наступний",
        "також", "ще", "один", "одна", "два", "дві", "три", "немає", "чисто"
    )

    /**
     * Extracts a candidate unknown tactical slang word when a message has movement cues
     * but could not be classified to a concrete threat type.
     */
    fun extractUnrecognizedWord(msg: ParsedTelegramMessage): String? {
        if (msg.threatType != ThreatType.INFO) return null
        if (msg.isAirAlertNotice || msg.isTakedownNotice || msg.isExplosionOrImpact) return null
        val lower = msg.rawText.lowercase()
        val hasTacticalCue = lower.contains("курс") ||
            lower.contains("летить") ||
            lower.contains("летять") ||
            lower.contains("напрямку") ||
            lower.contains("над ") ||
            lower.contains("у бік ")
        if (!hasTacticalCue) return null

        val tokens = lower.split(Regex("""[^\p{L}\p{N}-]+"""))
            .map { it.trim('-') }
            .filter { it.length in 3..20 }
        val knownWords = currentConfig.triggerDictionary.values.flatten().toSet()
        return tokens.firstOrNull { tok ->
            tok !in tacticalNoiseStopWords &&
                knownWords.none { kw -> kw.contains(tok) || tok.contains(kw) } &&
                !tok.all { it.isDigit() }
        }
    }

    /**
     * Applies dense-traffic render priority: highest danger and closest-to-home targets
     * sort to the end of the list so Canvas draws them cleanly on top.
     */
    fun sortTargetsForDenseTraffic(
        targets: List<RadarTarget>,
        focusCoord: LatLon?
    ): List<RadarTarget> {
        return targets.sortedWith(
            compareBy<RadarTarget> { target ->
                if (target.isDirectionOnlyArrow) 0
                else if (target.status == TrackStatus.STALE) 1
                else 2
            }.thenBy { target ->
                target.threatType.priority
            }.thenByDescending { target ->
                if (focusCoord != null) GeoMath.distanceKm(focusCoord, target.coordinate) else 0.0
            }
        )
    }

    /**
     * Runs the 60-message real-world benchmark suite against the active parser & dictionary.
     */
    fun runBenchmarkSuite(nowMillis: Long = System.currentTimeMillis()): BenchmarkSuiteResult {
        val startMs = System.currentTimeMillis()
        val results = REAL_WORLD_BENCHMARK_CASES.map { case ->
            val parsed = TargetGeoParser.parseMessage(
                id = "bench_${case.id}",
                channelUsername = "benchmark",
                channelTitle = "Benchmark",
                regionHint = null,
                rawText = case.text,
                timestampMillis = nowMillis
            )
            val lowerText = case.text.lowercase()
            val isRejectedNews = AutonomousTelegramFilterEngine.isNewsOrAftermathReport(lowerText) ||
                AutonomousTelegramFilterEngine.isBatchRetrospectiveSummary(lowerText) ||
                Regex("""(?:збил[аио]|сбил[аио])\s+\d+\s*(?:із|из|/)\s*\d+""", RegexOption.IGNORE_CASE).containsMatchIn(lowerText)
            val checks = mutableListOf<Pair<Boolean, String>>()

            if (case.expectRejectedAsNews) {
                checks += (isRejectedNews to "newsFiltered=$isRejectedNews")
            } else {
                checks += (!isRejectedNews to "notNews=${!isRejectedNews}")
                case.expectedThreat?.let { exp ->
                    checks += ((parsed.threatType == exp) to "type=${parsed.threatType.name} (exp ${exp.name})")
                }
                case.expectDirectionArrow?.let { exp ->
                    checks += ((parsed.isDirectionOnlyArrow == exp) to "dirArrow=${parsed.isDirectionOnlyArrow} (exp $exp)")
                }
                case.expectFalling?.let { exp ->
                    checks += ((parsed.isFallingNotice == exp) to "falling=${parsed.isFallingNotice} (exp $exp)")
                }
                case.expectExplosion?.let { exp ->
                    checks += ((parsed.isExplosionOrImpact == exp) to "explosion=${parsed.isExplosionOrImpact} (exp $exp)")
                }
                case.expectCircling?.let { exp ->
                    checks += ((parsed.isCircling == exp) to "circling=${parsed.isCircling} (exp $exp)")
                }
                case.expectWaveNumber?.let { exp ->
                    checks += ((parsed.waveNumber == exp) to "wave=${parsed.waveNumber} (exp $exp)")
                }
                case.expectMinQuantity?.let { exp ->
                    checks += ((parsed.quantity >= exp) to "qty=${parsed.quantity} (exp >=$exp)")
                }
            }
            val allPassed = checks.all { it.first }
            val summary = checks.joinToString(", ") { it.second }
            BenchmarkCaseResult(
                caseItem = case,
                passed = allPassed,
                actualSummary = summary
            )
        }
        val passedCount = results.count { it.passed }
        return BenchmarkSuiteResult(
            totalCases = results.size,
            passedCases = passedCount,
            failedCases = results.size - passedCount,
            durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
            results = results
        )
    }
}
