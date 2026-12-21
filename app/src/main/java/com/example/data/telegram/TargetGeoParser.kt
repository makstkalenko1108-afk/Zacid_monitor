package com.example.data.telegram

import com.example.data.geo.CityBoundary
import com.example.data.geo.CityGazetteerData
import com.example.data.geo.GeoMath
import com.example.data.geo.LatLon
import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.geo.UkrainianHighwaysData
import com.example.data.model.DisputeResolutionStatus
import com.example.data.model.DisputedMessageItem
import com.example.data.model.HomeLocation
import com.example.data.model.LiveRegionAlert
import com.example.data.model.MotionCue
import com.example.data.model.NeedsReviewMessageItem
import com.example.data.model.AdminTrackMutation
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.RadarTarget
import com.example.data.model.RaionStatus
import com.example.data.model.RegionAlertState
import com.example.data.model.RegionStatus
import com.example.data.model.ReviewDecisionRecord
import com.example.data.model.ReviewStatus
import com.example.data.model.TacticalEventKind
import com.example.data.model.TacticalEventMarker
import com.example.data.model.TargetSourceKind
import com.example.data.model.TargetTurnTrend
import com.example.data.model.ThreatType
import com.example.data.model.TrackStatus
import kotlin.math.abs
import kotlin.math.roundToInt

object TrackingConfig {
    const val MAX_TRACK_AGE_MS: Long = 30 * 60_000L
    const val STALE_AFTER_MS: Long = 16 * 60_000L
    const val CROSS_CHANNEL_DEDUP_WINDOW_MS: Long = 3 * 60_000L
    const val CROSS_CHANNEL_DEDUP_RADIUS_KM: Double = 6.0
    const val CROSS_CHANNEL_DISPUTE_WINDOW_MS: Long = 4 * 60_000L
    const val CROSS_CHANNEL_DISPUTE_RADIUS_KM: Double = 28.0
    const val LOCALIZATION_TOLERANCE_KM: Double = 16.0
    const val FAST_LOCALIZATION_TOLERANCE_KM: Double = 32.0
    const val COURSE_MAX_DEVIATION_DEG: Float = 115f
    const val DEFAULT_UAV_MAX_SPEED_KMH: Double = 230.0
    const val REACTIVE_UAV_MAX_SPEED_KMH: Double = 460.0
    const val RECON_DRONE_MAX_SPEED_KMH: Double = 180.0
    const val CRUISE_MISSILE_MAX_SPEED_KMH: Double = 980.0
    const val CAB_MAX_SPEED_KMH: Double = 780.0
    const val AVIATION_MAX_SPEED_KMH: Double = 1600.0
    const val BALLISTIC_MAX_SPEED_KMH: Double = 4500.0

    // Dead-reckoning & smooth motion parameters
    const val EXTRAPOLATION_START_AFTER_MS: Long = 25_000L
    const val EXTRAPOLATION_DASHED_AFTER_MS: Long = 90_000L
    const val EXTRAPOLATION_MAX_AGE_MS: Long = 18 * 60_000L
    const val UNCERTAINTY_BASE_KM: Double = 2.0
    const val UNCERTAINTY_GROWTH_KM_PER_MIN: Double = 0.65
    const val TURN_RATE_MAX_DEG_PER_SEC: Float = 18f
    const val CATCHUP_LERP_FACTOR: Double = 0.16

    fun maxTrackSpeedKmh(
        threatType: ThreatType,
        isReactiveUav: Boolean = false,
        isHighSpeed: Boolean = false
    ): Double = when {
        threatType == ThreatType.REACTIVE_UAV || (threatType == ThreatType.UAV && (isReactiveUav || isHighSpeed)) -> REACTIVE_UAV_MAX_SPEED_KMH
        threatType == ThreatType.UAV -> DEFAULT_UAV_MAX_SPEED_KMH
        threatType == ThreatType.HELICOPTER -> 360.0
        threatType == ThreatType.RECON_DRONE -> RECON_DRONE_MAX_SPEED_KMH
        threatType == ThreatType.CRUISE_MISSILE -> CRUISE_MISSILE_MAX_SPEED_KMH
        threatType == ThreatType.CAB_GLIDE_BOMB -> CAB_MAX_SPEED_KMH
        threatType == ThreatType.AVIATION -> AVIATION_MAX_SPEED_KMH
        threatType == ThreatType.BALLISTIC -> BALLISTIC_MAX_SPEED_KMH
        else -> DEFAULT_UAV_MAX_SPEED_KMH
    }

    fun defaultCruiseSpeedKmh(
        threatType: ThreatType,
        isReactiveUav: Boolean = false
    ): Int = when {
        threatType == ThreatType.REACTIVE_UAV || (threatType == ThreatType.UAV && isReactiveUav) -> 380
        threatType == ThreatType.UAV -> 165
        threatType == ThreatType.HELICOPTER -> 240
        threatType == ThreatType.RECON_DRONE -> 115
        threatType == ThreatType.CRUISE_MISSILE -> 850
        threatType == ThreatType.CAB_GLIDE_BOMB -> 640
        threatType == ThreatType.AVIATION -> 950
        threatType == ThreatType.BALLISTIC -> 3600
        else -> 165
    }
}

data class FusionResult(
    val targets: List<RadarTarget>,
    val oblastStatuses: Map<String, RegionStatus>,
    val raionStatuses: Map<String, RaionStatus>,
    val tacticalEvents: List<TacticalEventMarker> = emptyList(),
    val disputedMessages: List<DisputedMessageItem> = emptyList(),
    val needsReviewMessages: List<NeedsReviewMessageItem> = emptyList()
)

object TargetGeoParser {

    @Volatile
    private var dynamicReactiveTriggerWords: List<String> =
        com.example.data.model.DEFAULT_REACTIVE_TRIGGER_WORDS

    fun setReactiveTriggerWords(words: List<String>) {
        val cleaned = words.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
        dynamicReactiveTriggerWords = cleaned.ifEmpty {
            com.example.data.model.DEFAULT_REACTIVE_TRIGGER_WORDS
        }
        TargetRulesEngine.updateReactiveTriggerWordsInternal(dynamicReactiveTriggerWords)
    }

    fun getReactiveTriggerWords(): List<String> = dynamicReactiveTriggerWords

    private val quantityRegex = Regex(
        """(?<![:\d.])(?:до\s+)?(\d{1,2})\s*[xх×]?\s*(?:бпла|бплa|рбпла|шахед|шахід|дрон|мопед|мотоцикл|ракет|каб|цел|ціл)""",
        RegexOption.IGNORE_CASE
    )
    private val prefixQtyRegex = Regex(
        """(?<![:\d.])(\d{1,2})\s*[xх×]\s*""",
        RegexOption.IGNORE_CASE
    )
    private val altitudeRegex = Regex(
        """(?:на\s+висот[іи]|на\s+высот[еу]|висот[аиі]|высот[ауе]|h\s*[:=]?)\s*[:\-~≈]?\s*(\d{1,5}(?:[.,]\d{1,2})?)\s*(км|km|м|m)(?![а-яА-ЯёЁіїєґІЇЄҐa-zA-Z0-9])""",
        RegexOption.IGNORE_CASE
    )
    private val towardArrowHintRegex = Regex(
        """(?:^|[\s,(])(?:курс(?:\s+на)?|курсом\s+на|напрямок(?:\s+на)?|направление(?:\s+на)?|в\s+сторону|у\s+бік|в\s+бік|летить\s+на|летит\s+на|(?<!\p{L})на)\s+[а-яА-ЯёЁіїєґІЇЄҐ'-]{3,}""",
        RegexOption.IGNORE_CASE
    )
    private val coursePhraseRegex = Regex(
        """(?:курс(?:\s+на)?|курсом\s+на|напрямок(?:\s+на)?|направление(?:\s+на)?|летит(?:\s+на|\s+у\s+бік|\s+в\s+сторону)?|летять(?:\s+на|\s+у\s+бік|\s+в\s+сторону)?|рух(?:\s+на|\s+у\s+напрямку|\s+в\s+напрямку|\s+у\s+бік|\s+в\s+сторону)?|вектор(?:\s+на)?|у\s+напрямку|в\s+напрямку|у\s+бік|в\s+бік|в\s+сторону|->|→|через\s+[\wа-яА-ЯёЁіїєґІЇЄҐ'-]+\s+на|(?<!\p{L})на|(?<!\p{L})до)\s+([а-яА-ЯёЁіїєґІЇЄҐ'-]{3,28}(?:\s+[а-яА-ЯёЁіїєґІЇЄҐ'-]{3,20})?)""",
        RegexOption.IGNORE_CASE
    )

    private data class LaunchOriginSite(
        val labelUk: String,
        val coord: LatLon,
        val defaultBorderTargetCoord: LatLon,
        val defaultBorderOblastId: String,
        val aliases: List<String>,
        val requiresOriginPreposition: Boolean = false
    )

    private val launchOriginCatalog: List<LaunchOriginSite> = listOf(
        LaunchOriginSite(
            labelUk = "Курська обл.",
            coord = LatLon(51.73, 36.19),
            defaultBorderTargetCoord = LatLon(50.91, 34.80),
            defaultBorderOblastId = "sumy",
            aliases = listOf("курськ", "курск", "курська", "курської", "курской", "з курська", "із курська")
        ),
        LaunchOriginSite(
            labelUk = "Бєлгородська обл.",
            coord = LatLon(50.60, 36.59),
            defaultBorderTargetCoord = LatLon(49.99, 36.23),
            defaultBorderOblastId = "kharkiv",
            aliases = listOf("бєлгород", "белгород", "бєлгородськ", "белгородск")
        ),
        LaunchOriginSite(
            labelUk = "Воронезька обл.",
            coord = LatLon(51.67, 39.21),
            defaultBorderTargetCoord = LatLon(49.99, 36.23),
            defaultBorderOblastId = "kharkiv",
            aliases = listOf("воронеж", "воронезьк", "воронежск")
        ),
        LaunchOriginSite(
            labelUk = "Брянська обл.",
            coord = LatLon(53.24, 34.37),
            defaultBorderTargetCoord = LatLon(51.49, 31.29),
            defaultBorderOblastId = "chernihiv",
            aliases = listOf("брянськ", "брянск", "брянська", "брянської", "брянской")
        ),
        LaunchOriginSite(
            labelUk = "Орловська обл.",
            coord = LatLon(52.97, 36.07),
            defaultBorderTargetCoord = LatLon(51.49, 31.29),
            defaultBorderOblastId = "chernihiv",
            aliases = listOf("орел", "орла", "орловськ", "орловск")
        ),
        LaunchOriginSite(
            labelUk = "Липецька обл.",
            coord = LatLon(52.61, 39.59),
            defaultBorderTargetCoord = LatLon(50.91, 34.80),
            defaultBorderOblastId = "sumy",
            aliases = listOf("липецьк", "липецк")
        ),
        LaunchOriginSite(
            labelUk = "Таганрог",
            coord = LatLon(47.24, 38.90),
            defaultBorderTargetCoord = LatLon(47.84, 35.14),
            defaultBorderOblastId = "zaporizhzhia",
            aliases = listOf("таганрог", "таганрогу", "таганрога")
        ),
        LaunchOriginSite(
            labelUk = "Ростов-на-Дону",
            coord = LatLon(47.23, 39.72),
            defaultBorderTargetCoord = LatLon(48.46, 35.05),
            defaultBorderOblastId = "dnipro",
            aliases = listOf("ростов", "ростова", "ростовськ", "ростовск")
        ),
        LaunchOriginSite(
            labelUk = "Міллерово",
            coord = LatLon(48.92, 40.39),
            defaultBorderTargetCoord = LatLon(49.99, 36.23),
            defaultBorderOblastId = "kharkiv",
            aliases = listOf("міллерово", "миллерово")
        ),
        LaunchOriginSite(
            labelUk = "Приморсько-Ахтарськ",
            coord = LatLon(46.05, 38.17),
            defaultBorderTargetCoord = LatLon(47.84, 35.14),
            defaultBorderOblastId = "zaporizhzhia",
            aliases = listOf("приморсько-ахтарськ", "приморско-ахтарск", "ахтарськ", "ахтарск")
        ),
        LaunchOriginSite(
            labelUk = "Єйськ",
            coord = LatLon(46.71, 38.28),
            defaultBorderTargetCoord = LatLon(47.84, 35.14),
            defaultBorderOblastId = "zaporizhzhia",
            aliases = listOf("єйськ", "ейск")
        ),
        LaunchOriginSite(
            labelUk = "Тамбов",
            coord = LatLon(52.72, 41.45),
            defaultBorderTargetCoord = LatLon(49.59, 34.55),
            defaultBorderOblastId = "poltava",
            aliases = listOf("тамбов", "тамбова")
        ),
        LaunchOriginSite(
            labelUk = "Капустин Яр",
            coord = LatLon(48.57, 45.75),
            defaultBorderTargetCoord = LatLon(48.46, 35.05),
            defaultBorderOblastId = "dnipro",
            aliases = listOf("капустин яр", "астрахан")
        ),
        LaunchOriginSite(
            labelUk = "мис Чауда (Крим)",
            coord = LatLon(45.01, 35.84),
            defaultBorderTargetCoord = LatLon(46.48, 30.72),
            defaultBorderOblastId = "odesa",
            aliases = listOf("чауда", "чауди", "чауды")
        ),
        LaunchOriginSite(
            labelUk = "Джанкой (Крим)",
            coord = LatLon(45.71, 34.39),
            defaultBorderTargetCoord = LatLon(46.63, 32.62),
            defaultBorderOblastId = "kherson",
            aliases = listOf("джанкой", "джанкоя", "джанкою"),
            requiresOriginPreposition = true
        ),
        LaunchOriginSite(
            labelUk = "Гвардійське (Крим)",
            coord = LatLon(45.12, 34.03),
            defaultBorderTargetCoord = LatLon(46.63, 32.62),
            defaultBorderOblastId = "kherson",
            aliases = listOf("гвардійськ", "гвардейск"),
            requiresOriginPreposition = true
        ),
        LaunchOriginSite(
            labelUk = "Крим",
            coord = LatLon(45.42, 34.18),
            defaultBorderTargetCoord = LatLon(46.63, 32.62),
            defaultBorderOblastId = "kherson",
            aliases = listOf("з криму", "зі криму", "із криму", "из крыма", "пуск крим"),
            requiresOriginPreposition = false
        ),
        LaunchOriginSite(
            labelUk = "Чорне море",
            coord = LatLon(44.62, 31.70),
            defaultBorderTargetCoord = LatLon(46.48, 30.72),
            defaultBorderOblastId = "odesa",
            aliases = listOf("з чорного моря", "із чорного моря", "из черного моря", "акваторії чорного моря")
        ),
        LaunchOriginSite(
            labelUk = "Азовське море",
            coord = LatLon(46.18, 36.50),
            defaultBorderTargetCoord = LatLon(47.84, 35.14),
            defaultBorderOblastId = "zaporizhzhia",
            aliases = listOf("з азовського моря", "із азовського моря", "из азовского моря")
        )
    )

    private val directionalLaunchOrigins: List<Pair<List<String>, LaunchOriginSite>> = listOf(
        listOf("з північного сходу", "зі сходу-півночі", "с северо-востока", "північний схід", "пн-сх") to
            LaunchOriginSite("Пн-Сх напрямок", LatLon(51.45, 35.85), LatLon(50.91, 34.80), "sumy", emptyList()),
        listOf("з півночі", "с севера") to
            LaunchOriginSite("Північний напрямок", LatLon(52.10, 33.40), LatLon(51.49, 31.29), "chernihiv", emptyList()),
        listOf("зі сходу", "с востока", "східний напрямок") to
            LaunchOriginSite("Східний напрямок", LatLon(48.55, 39.75), LatLon(48.46, 35.05), "dnipro", emptyList()),
        listOf("з півдня", "с юга", "південний напрямок") to
            LaunchOriginSite("Південний напрямок", LatLon(45.55, 34.25), LatLon(46.97, 32.00), "mykolaiv", emptyList())
    )

    private val keywordCatalog: List<Pair<String, String>> = listOf(
        "рбпла" to "РБпЛА",
        "р-бпла" to "РБпЛА",
        "реактивн" to "Реактивний БпЛА",
        "високошвидкісн" to "Високошвидкісна ціль",
        "балістик" to "Балістика",
        "баллистик" to "Балістика",
        "іскандер" to "Іскандер",
        "искандер" to "Іскандер",
        "кинджал" to "Кинджал",
        "кинжал" to "Кинджал",
        "х-47" to "Х-47М2",
        "циркон" to "Циркон",
        "швидкісн" to "Швидкісна ціль",
        "крилат" to "Крилата ракета",
        "крылат" to "Крилата ракета",
        "калібр" to "Калібр",
        "калибр" to "Калібр",
        "х-101" to "Х-101",
        "х-59" to "Х-59",
        "х-69" to "Х-69",
        "х-22" to "Х-22",
        "ракет" to "Ракета",
        "міг-31" to "МіГ-31К",
        "миг-31" to "МіГ-31К",
        "ту-95" to "Ту-95МС",
        "ту-22" to "Ту-22М3",
        "каб" to "КАБ",
        "умпб" to "УМПБ",
        "авіабомб" to "Авіабомба",
        "авиабомб" to "Авіабомба",
        "орлан" to "Орлан",
        "zala" to "ZALA",
        "supercam" to "Supercam",
        "суперкам" to "Supercam",
        "ланцет" to "Ланцет",
        "розвід" to "Розвід-БпЛА",
        "развед" to "Розвід-БпЛА",
        "шахед" to "Shahed",
        "шахід" to "Shahed",
        "shahed" to "Shahed",
        "герань" to "Герань",
        "мопед" to "БпЛА",
        "бпла" to "БпЛА",
        "бплa" to "БпЛА",
        "безпілот" to "БпЛА",
        "беспилот" to "БпЛА",
        "дрон" to "Дрон",
        "тривог" to "Тривога",
        "тревог" to "Тривога",
        "відбій" to "Відбій",
        "отбой" to "Відбій"
    )

    private data class TokenSpan(val start: Int, val normalized: String)

    private val geoStopWords = setOf(
        "на", "у", "в", "до", "по", "над", "під", "под", "біля", "возле", "через",
        "район", "районі", "районе", "району", "область", "області", "области", "областью",
        "бпла", "рбпла", "шахед", "шахіди", "шахеда", "шахедів", "дрон", "дрони", "дрона", "дронів",
        "ракета", "ракети", "ракеты", "балістика", "баллистика", "курс", "курсом", "вектор",
        "сторону", "напрямок", "направлении", "напрямку", "тривога", "тревога", "відбій", "отбой",
        "чисто", "загроза", "угроза", "увага", "внимание", "збили", "сбили", "збито", "сбито",
        "падає", "падает", "працює", "работает", "вибух", "взрыв", "приліт", "прилет",
        "місто", "міста", "місті", "село", "села", "селі", "смт", "група", "групи", "группа", "группы", "груп",
        "ціль", "цілі", "цель", "цели", "висота", "высота", "швидкість", "скорость",
        "нові", "новий", "нова", "нових", "новые", "новый", "новая", "новых",
        "повітряні", "повітряна", "повітряну", "воздушная", "воздушные", "актуальна", "поточна",
        "чергова", "очередная", "багато", "много", "кілька", "несколько", "зараз", "сейчас", "наразі",
        "летить", "летять", "летит", "прямує", "прямують", "рухається", "рухаються",
        "обережно", "осторожно", "терміново", "срочно", "важливо", "важно", "далі", "далее",
        "бік", "небо", "небі", "небе"
    )

    private val aliasIndex: Map<String, List<CityBoundary>> by lazy {
        val map = LinkedHashMap<String, MutableList<CityBoundary>>(CityGazetteerData.cities.size * 3)
        for (city in CityGazetteerData.cities) {
            for (rawAlias in city.aliases) {
                val key = normalizePhraseKey(rawAlias)
                if (key.length >= 2) {
                    val list = map.getOrPut(key) { mutableListOf() }
                    if (list.none { it.id == city.id }) {
                        list.add(city)
                    }
                }
            }
        }
        map
    }

    private fun wordStemVariants(word: String): List<String> {
        if (word.length < 4 || word in geoStopWords) return emptyList()
        val out = LinkedHashSet<String>(14)
        // 3-char plural instrumental and alternating -їв stems
        if (word.endsWith("ами") || word.endsWith("ями")) {
            val base = word.dropLast(3)
            if (base.length >= 3) {
                out.add(base)
                out.add(base + "и")
                out.add(base + "ы")
                out.add(base + "а")
                out.add(base + "о")
                out.add(base + "е")
                out.add(base + "ь")
                out.add(base + "я")
            }
        }
        if (word.endsWith("єві") || word.endsWith("єву") || word.endsWith("єва") || word.endsWith("єве")) {
            val base = word.dropLast(3)
            if (base.length >= 2) {
                out.add(base + "їв")
            }
        }
        if (word.endsWith("еві") || word.endsWith("еву") || word.endsWith("ева") || word.endsWith("евi")) {
            val base = word.dropLast(3)
            if (base.length >= 3) {
                out.add(base + "ів")
            }
        }
        if (word.endsWith("євом") || word.endsWith("овом") || word.endsWith("евом")) {
            val base = word.dropLast(4)
            if (base.length >= 2) {
                out.add(base + if (word.endsWith("євом")) "їв" else "ів")
                out.add(base + "ів")
            }
        }
        // Exact nominative forms and common Slavic declension stems (2-char endings)
        when {
            word.endsWith("ові") || word.endsWith("еві") || word.endsWith("ої") || word.endsWith("ою") || word.endsWith("ею") || word.endsWith("єю") || word.endsWith("ах") || word.endsWith("ях") || word.endsWith("ам") || word.endsWith("ів") || word.endsWith("ей") || word.endsWith("ом") || word.endsWith("ем") || word.endsWith("ям") || word.endsWith("их") || word.endsWith("ій") -> {
                val base = word.dropLast(2)
                if (base.length >= 3) {
                    out.add(base)
                    out.add(base + "а")
                    out.add(base + "о")
                    out.add(base + "е")
                    out.add(base + "и")
                    out.add(base + "ы")
                    out.add(base + "ь")
                    out.add(base + "я")
                    if (word.endsWith("ові") || word.endsWith("еві") || word.endsWith("ою") || word.endsWith("ею")) {
                        out.add(base + "ий")
                    }
                    if (word.endsWith("ій") || word.endsWith("ої")) {
                        out.add(base + "а")
                        out.add(base + "ий")
                    }
                }
            }
        }
        // Palatalizations in Ukrainian locative/dative: ці -> ка, зі -> га, сі -> ха
        if (word.endsWith("ці") && word.length >= 5) {
            val b = word.dropLast(2)
            out.add(b + "к")
            out.add(b + "ка")
        }
        if (word.endsWith("зі") && word.length >= 5) {
            val b = word.dropLast(2)
            out.add(b + "г")
            out.add(b + "га")
        }
        if (word.endsWith("сі") && word.length >= 5) {
            val b = word.dropLast(2)
            out.add(b + "х")
            out.add(b + "ха")
        }
        if (word.endsWith("ові") && word.length >= 6) {
            // харкові / києві / миколаєві (о->і vowel alternation)
            val b = word.dropLast(3)
            if (b.length >= 4) out.add(b)
        }
        if (word.last() in charArrayOf('а', 'я', 'у', 'ю', 'і', 'ї', 'е', 'є', 'и', 'ы', 'ь')) {
            val base = word.dropLast(1)
            if (base.length >= 3) {
                out.add(base)
                out.add(base + "а")
                out.add(base + "о")
                out.add(base + "е")
                out.add(base + "и")
                out.add(base + "ы")
                out.add(base + "ь")
                out.add(base + "я")
                // Alternating i -> о / е stems (харкові -> харків, борисполі -> бориспіль, ірпені -> ірпінь)
                if (base.contains("ор") && base.length >= 5) {
                    out.add(base.replace("ов", "ів"))
                }
                if (base.endsWith("ов") && base.length >= 5) {
                    out.add(base.dropLast(2) + "ів")
                }
                if (base.endsWith("ен") && base.length >= 5) {
                    out.add(base.dropLast(2) + "інь")
                }
                if (base.endsWith("ол") && base.length >= 5) {
                    out.add(base.dropLast(2) + "іль")
                }
            }
        }
        return out.toList()
    }

    private fun lookupPhraseWithCases(phrase: String): List<CityBoundary>? {
        aliasIndex[phrase]?.let { return it }
        val parts = phrase.split(' ').filter { it.isNotBlank() }
        if (parts.isEmpty() || parts.any { it in geoStopWords }) return null

        if (parts.size == 1) {
            val w = parts[0]
            if (w.length < 4) return null
            for (cand in wordStemVariants(w)) {
                aliasIndex[cand]?.let { return it }
            }
            return null
        }

        if (parts.size == 2) {
            val firstVars = listOf(parts[0]) + wordStemVariants(parts[0])
            val secondVars = listOf(parts[1]) + wordStemVariants(parts[1])
            for (f in firstVars) {
                for (s in secondVars) {
                    aliasIndex["$f $s"]?.let { return it }
                }
            }
        }
        return null
    }

    private fun normalizePhraseKey(raw: String): String {
        val sb = StringBuilder(raw.length)
        var lastSpace = true
        for (ch in raw.lowercase()) {
            if (ch.isLetterOrDigit() || ch == '\'' || ch == '’' || ch == '-') {
                sb.append(if (ch == '’') '\'' else ch)
                lastSpace = false
            } else if (!lastSpace) {
                sb.append(' ')
                lastSpace = true
            }
        }
        return sb.toString().trim()
    }

    private fun tokenize(lower: String): List<TokenSpan> {
        val result = ArrayList<TokenSpan>(24)
        var start = -1
        val sb = StringBuilder()
        for (i in lower.indices) {
            val ch = lower[i]
            val isTokenChar = ch.isLetterOrDigit() || ch == '\'' || ch == '’' || ch == '-'
            if (isTokenChar) {
                if (start < 0) start = i
                sb.append(if (ch == '’') '\'' else ch)
            } else if (start >= 0) {
                result.add(TokenSpan(start, sb.toString()))
                sb.setLength(0)
                start = -1
            }
        }
        if (start >= 0) {
            result.add(TokenSpan(start, sb.toString()))
        }
        return result
    }

    fun containsAnyGeoEntity(text: String): Boolean {
        val lower = text.lowercase().replace('’', '\'').replace('_', ' ')
        if (extractLaunchOrigin(lower, classifyThreat(lower)) != null) return true
        val hasRaion = RaionBoundariesData.raions.any { raion ->
            raion.aliases.any { alias ->
                if (alias.length <= 5) findWordStart(lower, alias) >= 0 else lower.contains(alias)
            }
        }
        if (hasRaion) return true
        val hasOblast = OblastPolygonsData.oblasts.any { oblast ->
            oblast.aliases.any { alias ->
                if (alias.length <= 4) findWordStart(lower, alias) >= 0 else lower.contains(alias)
            }
        }
        if (hasOblast) return true
        if (UkrainianHighwaysData.findHighwayInText(lower) != null) return true
        return findMentionedCities(lower, emptySet()).isNotEmpty()
    }

    private fun extractLaunchOrigin(lower: String, threatType: ThreatType): LaunchOriginSite? {
        for (site in launchOriginCatalog) {
            for (alias in site.aliases) {
                val idx = lower.indexOf(alias)
                if (idx < 0) continue
                val beforeOk = idx == 0 || !lower[idx - 1].isLetterOrDigit()
                if (!beforeOk) continue
                if (site.requiresOriginPreposition) {
                    val prefixWindow = lower.substring(maxOf(0, idx - 12), idx)
                    val hasPrep = prefixWindow.endsWith("з ") ||
                        prefixWindow.endsWith("зі ") ||
                        prefixWindow.endsWith("із ") ||
                        prefixWindow.endsWith("из ") ||
                        prefixWindow.endsWith("від ") ||
                        prefixWindow.contains("пуск")
                    if (!hasPrep) continue
                }
                return site
            }
        }
        if (threatType == ThreatType.BALLISTIC || threatType == ThreatType.CRUISE_MISSILE) {
            for ((tokens, site) in directionalLaunchOrigins) {
                if (tokens.any { lower.contains(it) }) {
                    return site
                }
            }
        }
        return null
    }

    fun parseMessage(
        id: String,
        channelUsername: String,
        channelTitle: String,
        regionHint: String?,
        rawText: String,
        timestampMillis: Long,
        isSimulated: Boolean = false,
        replyToPostId: String? = null,
        inheritedThreatType: ThreatType? = null,
        inheritedReactiveUav: Boolean = false,
        inheritedHighSpeed: Boolean = false,
        isTakedownNotice: Boolean = false,
        inheritedCoordinate: LatLon? = null,
        inheritedOblastId: String? = null,
        inheritedRaionId: String? = null,
        inheritedCityId: String? = null,
        inheritedCityName: String? = null
    ): ParsedTelegramMessage {
        val lower = rawText.lowercase().replace('’', '\'').replace('_', ' ')
        val rawThreatType = classifyThreat(lower)
        val isAirAlertNotice = rawThreatType != ThreatType.ALL_CLEAR && (
            rawThreatType == ThreatType.AIR_ALERT ||
                containsAny(
                    lower,
                    "повітряна тривога", "повітряної тривоги", "повітряну тривогу",
                    "воздушная тревога", "воздушной тревоги", "воздушную тревогу",
                    "оголошено тривогу", "объявлена тревога",
                    "тривога в", "тривога у", "тривога:", "тривога —", "тривога -",
                    "тревога в", "тревога:", "тревога —", "тревога -"
                ) ||
                (rawText.contains("🔴") && containsAny(lower, "тривог", "тревог", "област", "район"))
            )
        val quantity = extractQuantity(lower)
        val parsedAltitudeMeters = extractAltitudeMeters(lower)
        val isFallingNotice = !isTakedownNotice && containsAny(
            lower,
            "падає", "падает", "падають", "падают", "знижується", "снижается"
        )
        val isAirDefenseActive = containsAny(
            lower,
            "працює ппо", "работает пво", "робота ппо", "відпрацювала ппо", "відпрацювало ппо"
        )
        val isExplosionOrImpact = containsAny(
            lower,
            "вибух", "вибухи", "взрыв", "взрывы", "приліт", "прильот", "прильоти", "прилет",
            "влучання", "попадание"
        )
        val parsedReactiveUav = rawThreatType == ThreatType.REACTIVE_UAV ||
            dynamicReactiveTriggerWords.any { token -> token.isNotBlank() && lower.contains(token) }
        val parsedHighSpeed = rawThreatType == ThreatType.BALLISTIC || containsAny(
            lower,
            "високошвидкісн", "высокоскоростн", "швидкісна ціль", "швидкісні цілі",
            "быстрая цель", "скоростная цель", "кинджал", "кинжал", "циркон",
            "іскандер", "искандер", "х-22", "х-32", "х-47"
        )
        val launchOrigin = extractLaunchOrigin(lower, rawThreatType)

        val explicitlyMatchedOblasts = OblastPolygonsData.oblasts.filter { oblast ->
            oblast.aliases.any { alias ->
                if (alias.length <= 4) findWordStart(lower, alias) >= 0 else lower.contains(alias)
            }
        }
        val explicitOblastIdSet = explicitlyMatchedOblasts.mapTo(HashSet()) { it.id }

        val rawMatchedRaions = RaionBoundariesData.raions.filter { raion ->
            raion.aliases.any { alias ->
                val idx = if (alias.length <= 5) findWordStart(lower, alias) else lower.indexOf(alias)
                if (idx < 0) return@any false
                // Guard against matching an oblast adjective (e.g. "харківська область" or "черниговская область") as its capital raion
                if (!alias.contains("район") && !alias.contains("р-н")) {
                    val tailEnd = minOf(lower.length, idx + alias.length + 18)
                    val tailWindow = lower.substring(idx + alias.length, tailEnd)
                    val wordRest = tailWindow.takeWhile { it.isLetterOrDigit() }
                    val afterWord = tailWindow.drop(wordRest.length).trimStart()
                    val isFeminineOblastAdj = wordRest in setOf("а", "ая", "ої", "ой", "ій", "у", "ую", "ою")
                    val followedByOblast = afterWord.startsWith("област") || afterWord.startsWith("обл")
                    if (isFeminineOblastAdj || followedByOblast) return@any false
                }
                true
            }
        }
        // Disambiguate colliding district stems (e.g. Podilskyi Kyiv vs Odesa; Dniprovskyi Kyiv vs Dnipro)
        val explicitlyMatchedRaions = if (explicitOblastIdSet.isNotEmpty()) {
            val inExplicitOblasts = rawMatchedRaions.filter { it.oblastId in explicitOblastIdSet }
            if (inExplicitOblasts.isNotEmpty()) inExplicitOblasts else rawMatchedRaions
        } else {
            rawMatchedRaions
        }

        val preferredOblasts = (
            explicitOblastIdSet +
                explicitlyMatchedRaions.map { it.oblastId } +
                listOfNotNull(inheritedOblastId, regionHint)
            ).toSet()

        val mentionedCities = findMentionedCities(lower, preferredOblasts)
        var primaryCity = mentionedCities.firstOrNull()
        var targetCity: CityBoundary? = null
        val matchedHighway = if (primaryCity == null && explicitlyMatchedRaions.isEmpty()) {
            UkrainianHighwaysData.findHighwayInText(lower)
        } else {
            null
        }
        val highwayNearestRaion = matchedHighway?.second?.let { anchor ->
            RaionBoundariesData.findNearestRaion(anchor, preferredOblasts.firstOrNull())
        }

        val hasAnyExplicitGeo = primaryCity != null ||
            explicitlyMatchedRaions.isNotEmpty() ||
            explicitlyMatchedOblasts.isNotEmpty() ||
            matchedHighway != null

        val usableInheritedThreat = inheritedThreatType?.takeIf {
            it != ThreatType.INFO && it != ThreatType.ALL_CLEAR && it != ThreatType.AIR_ALERT
        }
        val threatType = when {
            rawThreatType != ThreatType.INFO -> rawThreatType
            usableInheritedThreat != null && (hasAnyExplicitGeo || isTakedownNotice || isFallingNotice || replyToPostId != null) ->
                usableInheritedThreat
            isTakedownNotice || isFallingNotice -> ThreatType.UAV
            else -> ThreatType.INFO
        }

        val isReactiveUav = parsedReactiveUav || (
            usableInheritedThreat != null &&
                inheritedReactiveUav &&
                (rawThreatType == ThreatType.INFO || rawThreatType == usableInheritedThreat || isTakedownNotice || isFallingNotice)
            )
        val isHighSpeed = parsedHighSpeed || (
            usableInheritedThreat != null &&
                inheritedHighSpeed &&
                (rawThreatType == ThreatType.INFO || rawThreatType == usableInheritedThreat || isTakedownNotice || isFallingNotice)
            )

        val courseMatches = coursePhraseRegex.findAll(lower).toList()
        for (courseMatch in courseMatches.asReversed()) {
            val courseTargetPhrase = courseMatch.groupValues.getOrNull(1)?.trim() ?: continue
            val phraseKey = normalizePhraseKey(courseTargetPhrase)
            val courseTokens = phraseKey.split(' ').filter { it.isNotBlank() }
            var found: CityBoundary? = null
            outer@ for (len in minOf(3, courseTokens.size) downTo 1) {
                for (i in 0..(courseTokens.size - len)) {
                    val key = courseTokens.subList(i, i + len).joinToString(" ")
                    val cands = lookupPhraseWithCases(key)
                    if (cands != null) {
                        found = disambiguateCandidate(cands, preferredOblasts, mentionedCities)
                        break@outer
                    }
                }
            }
            if (found != null) {
                targetCity = found
                break
            }
        }
        if (targetCity == null && mentionedCities.size >= 2) {
            targetCity = mentionedCities.last()
        }
        if (primaryCity == targetCity && mentionedCities.size >= 2) {
            primaryCity = mentionedCities[0]
            targetCity = mentionedCities.last()
        }

        // CRITICAL: city "kyiv" alone does NOT restrict alerts to one Kyiv district —
        // city-wide alerts apply to all 10 Kyiv City districts unless specific microdistricts/raions were mentioned!
        val wholeExplicitOblasts = if (threatType == ThreatType.AIR_ALERT || isAirAlertNotice || threatType == ThreatType.ALL_CLEAR) {
            explicitlyMatchedOblasts
                .filter { ob -> explicitlyMatchedRaions.none { it.oblastId == ob.id } }
                .map { it.id }
                .toSet()
        } else {
            emptySet()
        }
        val specificCityRaionIds = mentionedCities
            .filter { it.id != "kyiv" && it.oblastId !in wholeExplicitOblasts }
            .map { it.raionId }
        val specificRaionIds = (explicitlyMatchedRaions.map { it.id } + specificCityRaionIds).distinct()

        val canInheritLocation = !hasAnyExplicitGeo &&
            (isTakedownNotice || isFallingNotice || isAirDefenseActive || isExplosionOrImpact || replyToPostId != null)
        val rawMatchedOblast = primaryCity?.oblastId?.let { OblastPolygonsData.findOblastById(it) }
            ?: explicitlyMatchedRaions.firstOrNull()?.oblastId?.let { OblastPolygonsData.findOblastById(it) }
            ?: explicitlyMatchedOblasts.firstOrNull()
            ?: highwayNearestRaion?.oblastId?.let { OblastPolygonsData.findOblastById(it) }
            ?: if (canInheritLocation) inheritedOblastId?.let { OblastPolygonsData.findOblastById(it) } else { null }
                ?: if (threatType != ThreatType.INFO) regionHint?.let { OblastPolygonsData.findOblastById(it) } else { null }

        val matchedOblast = rawMatchedOblast ?: if (threatType == ThreatType.BALLISTIC && launchOrigin != null) {
            OblastPolygonsData.findOblastById(launchOrigin.defaultBorderOblastId)
        } else {
            null
        }

        val mentionedOblastIds = (
            explicitlyMatchedOblasts.map { it.id } +
                mentionedCities.map { it.oblastId } +
                explicitlyMatchedRaions.map { it.oblastId } +
                listOfNotNull(highwayNearestRaion?.oblastId)
            ).distinct().ifEmpty {
            listOfNotNull(matchedOblast?.id)
        }

        val coordinate = primaryCity?.center
            ?: explicitlyMatchedRaions.firstOrNull()?.center
            ?: matchedHighway?.second
            ?: explicitlyMatchedOblasts.firstOrNull()?.center
            ?: (if (canInheritLocation) inheritedCoordinate else null)
            ?: rawMatchedOblast?.center
            ?: if (threatType == ThreatType.BALLISTIC && launchOrigin != null) {
                launchOrigin.defaultBorderTargetCoord
            } else {
                null
            }

        val resolvedCityId = primaryCity?.id ?: if (canInheritLocation) inheritedCityId else null
        val resolvedCityName = primaryCity?.nameUk
            ?: matchedHighway?.let { "Траса ${it.first.code}" }
            ?: if (canInheritLocation) inheritedCityName else null

        val resolvedRaionId = when {
            primaryCity != null && primaryCity.id != "kyiv" -> primaryCity.raionId
            explicitlyMatchedRaions.isNotEmpty() -> explicitlyMatchedRaions.first().id
            primaryCity != null -> primaryCity.raionId
            highwayNearestRaion != null -> highwayNearestRaion.id
            canInheritLocation && inheritedRaionId != null -> inheritedRaionId
            else -> coordinate?.let { RaionBoundariesData.findNearestRaion(it, matchedOblast?.id)?.id }
        }

        val routeCities = buildList {
            addAll(mentionedCities)
            if (targetCity != null && none { it.id == targetCity.id }) {
                add(targetCity)
            }
        }
        val routePoints = mutableListOf<LatLon>()
        val routeLabels = mutableListOf<String>()
        if (launchOrigin != null && (threatType == ThreatType.BALLISTIC || threatType == ThreatType.CRUISE_MISSILE)) {
            routePoints.add(launchOrigin.coord)
            routeLabels.add(launchOrigin.labelUk)
        }
        for (rc in routeCities) {
            if (routePoints.isEmpty() || GeoMath.distanceKm(routePoints.last(), rc.center) >= 1.5) {
                routePoints.add(rc.center)
                routeLabels.add(rc.nameUk)
            }
        }
        if (routePoints.isEmpty() && coordinate != null && !isTakedownNotice) {
            routePoints.add(coordinate)
            routeLabels.add(resolvedCityName ?: explicitlyMatchedRaions.firstOrNull()?.nameUk ?: matchedOblast?.nameUk ?: "")
        }

        var (headingDeg, headingLabel) = resolveHeading(lower, primaryCity, targetCity)
        if (headingDeg == null && launchOrigin != null && coordinate != null) {
            headingDeg = GeoMath.bearingDegrees(launchOrigin.coord, coordinate)
            headingLabel = "з ${launchOrigin.labelUk}"
        }
        val matchedKeywords = extractMatchedKeywords(lower)
        val hasNextCityHint = containsAny(
            lower,
            "наступне місто", "следующий город", "наступна точка", "следующая точка",
            "наступний нп", "следующий нп", "перелітає у", "перелетает в", "далі на"
        )
        val motionCue = when {
            isFallingNotice -> MotionCue.FALLING
            targetCity != null && !isTakedownNotice && towardArrowHintRegex.containsMatchIn(lower) ->
                MotionCue.TOWARD_ARROW_FIRST
            routePoints.size >= 2 || hasNextCityHint -> MotionCue.NEXT_CITY_FLY_FIRST
            else -> MotionCue.STATIC
        }

        val hasCityMatch = primaryCity != null
        val hasOblastOnly = primaryCity == null && explicitlyMatchedRaions.isEmpty() && matchedOblast != null
        val precisionLevel = com.example.data.geo.TargetAccuracyEngine.parseLocationPrecision(
            lowerText = lower,
            hasCityMatch = hasCityMatch,
            hasOblastOnly = hasOblastOnly
        )
        val relativeOffset = com.example.data.geo.TargetAccuracyEngine.parseRelativeOffset(
            lowerText = lower,
            isOblastLevel = hasOblastOnly
        )
        val adjustedCoord = coordinate?.let { base ->
            if (relativeOffset != null && targetCity == null) {
                com.example.data.geo.TargetAccuracyEngine.applyRelativeOffset(base, relativeOffset)
            } else base
        }
        val isCircling = com.example.data.geo.TargetAccuracyEngine.isCirclingOrManeuveringPhrase(lower) ||
            lower.contains("нарізає кола") || lower.contains("нарезает круги")
        val isSameTargetRef = com.example.data.geo.TargetAccuracyEngine.isSameTargetContinuationPhrase(lower)
        val isLaunchOrTakeoffNotice = com.example.data.geo.TargetAccuracyEngine.isLaunchOrTakeoffPhrase(lower)
        val waveNumber = TargetRulesEngine.detectWaveNumber(lower)
        val additiveQty = TargetRulesEngine.detectAdditiveQuantity(lower)
        val isSplitNotice = TargetRulesEngine.isSplitCue(lower)
        val isMergeNotice = TargetRulesEngine.isMergeCue(lower)
        val mentionsOblastDirectionPhrase = lower.contains("напрямку ") ||
            lower.contains("від області") ||
            lower.contains("от области")
        val isDirOnly = TargetRulesEngine.isGeneralDirectionOnly(
            lower = lower,
            hasExplicitCity = (hasCityMatch || explicitlyMatchedRaions.isNotEmpty()) && !mentionsOblastDirectionPhrase
        ) || (mentionsOblastDirectionPhrase && !hasCityMatch && explicitlyMatchedRaions.isEmpty())
        val resolvedArrowOblastId = matchedOblast?.id ?: if (mentionsOblastDirectionPhrase) "kyiv_oblast" else null
        val resolvedArrowOblast = resolvedArrowOblastId?.let { OblastPolygonsData.findOblastById(it) }
        val dirArrowPair = if (isDirOnly && resolvedArrowOblastId != null) {
            TargetRulesEngine.resolveDirectionArrowForOblast(lower, resolvedArrowOblastId)
        } else null
        val finalCoord = dirArrowPair?.first ?: adjustedCoord
        val finalHeadingDeg = dirArrowPair?.second ?: headingDeg
        val finalHeadingLabel = if (dirArrowPair != null && resolvedArrowOblast != null) {
            "→ ${resolvedArrowOblast.nameUk}"
        } else headingLabel

        return ParsedTelegramMessage(
            id = id,
            channelUsername = channelUsername,
            channelTitle = channelTitle,
            rawText = rawText,
            timestampMillis = timestampMillis,
            threatType = threatType,
            quantity = additiveQty ?: quantity,
            oblastId = matchedOblast?.id ?: if (dirArrowPair != null) resolvedArrowOblastId else null,
            raionId = resolvedRaionId,
            mentionedRaionIds = specificRaionIds,
            mentionedOblastIds = mentionedOblastIds,
            cityId = resolvedCityId,
            cityNameRu = resolvedCityName,
            targetCityId = targetCity?.id,
            targetCityNameRu = targetCity?.nameUk,
            coordinate = finalCoord,
            headingDegrees = finalHeadingDeg,
            headingLabel = finalHeadingLabel,
            routePoints = if (dirArrowPair != null) listOf(dirArrowPair.first) else routePoints,
            routeLabels = if (dirArrowPair != null && resolvedArrowOblast != null) listOf(resolvedArrowOblast.nameUk) else routeLabels,
            matchedKeywords = matchedKeywords,
            launchOriginLabel = launchOrigin?.labelUk,
            launchOriginCoord = launchOrigin?.coord,
            isReactiveUav = isReactiveUav,
            isHighSpeed = isHighSpeed,
            isAirAlertNotice = isAirAlertNotice,
            isSimulated = isSimulated,
            replyToPostId = replyToPostId,
            isTakedownNotice = isTakedownNotice,
            isFallingNotice = isFallingNotice,
            isAirDefenseActive = isAirDefenseActive,
            isExplosionOrImpact = isExplosionOrImpact,
            parsedAltitudeMeters = parsedAltitudeMeters,
            sourceKind = TargetSourceKind.AUTO_ROBOT,
            motionCue = motionCue,
            precisionLevel = precisionLevel,
            precisionRadiusKm = precisionLevel.defaultRadiusKm,
            isCircling = isCircling,
            isSameTargetRef = isSameTargetRef,
            isLaunchOrTakeoffNotice = isLaunchOrTakeoffNotice,
            waveNumber = waveNumber,
            isDirectionOnlyArrow = dirArrowPair != null,
            isSplitNotice = isSplitNotice,
            isMergeNotice = isMergeNotice,
            isAdditiveQuantity = additiveQty != null
        )
    }

    private fun disambiguateCandidate(
        candidates: List<CityBoundary>,
        preferredOblasts: Set<String>,
        contextCities: List<CityBoundary>
    ): CityBoundary {
        if (candidates.size == 1) return candidates.first()
        candidates.firstOrNull { it.oblastId in preferredOblasts }?.let { return it }
        // Major regional hub / capital / metropolis wins against small same-name village unless context locks that oblast
        val majorHub = candidates
            .filter { it.tier.ordinal <= com.example.data.geo.CityTier.REGIONAL_HUB.ordinal }
            .minByOrNull { it.tier.ordinal }
        val contextOblasts = contextCities.map { it.oblastId }.toSet()
        val sameOblastCandidates = candidates.filter { it.oblastId in contextOblasts }
        if (sameOblastCandidates.isNotEmpty() && majorHub == null) {
            return sameOblastCandidates.minBy { it.tier.ordinal }
        }
        val anchor = contextCities.lastOrNull()
        if (anchor != null) {
            return candidates.minWith(
                compareBy<CityBoundary> { cand ->
                    // Score tier prominence combined with corridor distance plausibility from anchor
                    val tierPenalty = cand.tier.ordinal * 45.0
                    val distKm = GeoMath.distanceKm(anchor.center, cand.center)
                    val sameOblastBonus = if (cand.oblastId == anchor.oblastId && majorHub == null) -55.0 else 0.0
                    tierPenalty + distKm * 0.25 + sameOblastBonus
                }.thenBy { if (it.oblastId == "kyiv_oblast" || it.oblastId == "kyiv_city") 0 else 1 }
            )
        }
        if (majorHub != null) return majorHub
        return candidates.minWith(
            compareBy<CityBoundary> { it.tier.ordinal }
                .thenBy { if (it.oblastId == "kyiv_oblast" || it.oblastId == "kyiv_city") 0 else 1 }
        )
    }

    private fun findMentionedCities(
        lower: String,
        preferredOblasts: Set<String>
    ): List<CityBoundary> {
        val tokens = tokenize(lower)
        if (tokens.isEmpty()) return emptyList()

        val rawMatches = ArrayList<Pair<Int, List<CityBoundary>>>()
        var i = 0
        while (i < tokens.size) {
            var matchedLen = 0
            var matchedCandidates: List<CityBoundary>? = null

            val maxLen = minOf(3, tokens.size - i)
            for (len in maxLen downTo 1) {
                val phrase = buildString {
                    for (k in 0 until len) {
                        if (k > 0) append(' ')
                        append(tokens[i + k].normalized)
                    }
                }
                val cands = lookupPhraseWithCases(phrase)
                if (cands != null) {
                    matchedLen = len
                    matchedCandidates = cands
                    break
                }
            }
            if (matchedCandidates != null) {
                rawMatches.add(tokens[i].start to matchedCandidates)
                i += matchedLen
            } else {
                i++
            }
        }

        if (rawMatches.isEmpty()) return emptyList()

        // First pass: resolve unambiguous cities to enrich context oblast hints
        val resolvedContext = rawMatches
            .filter { it.second.size == 1 }
            .map { it.second.first() }

        val ordered = mutableListOf<CityBoundary>()
        val usedIds = mutableSetOf<String>()
        for ((_, cands) in rawMatches.sortedBy { it.first }) {
            val chosen = disambiguateCandidate(cands, preferredOblasts, resolvedContext + ordered)
            if (usedIds.add(chosen.id)) {
                ordered.add(chosen)
            }
        }
        return ordered
    }

    private fun extractMatchedKeywords(lower: String): List<String> {
        val out = LinkedHashSet<String>(4)
        for ((token, label) in keywordCatalog) {
            if (lower.contains(token)) {
                out.add(label)
                if (out.size >= 5) break
            }
        }
        return out.toList()
    }

    private fun classifyThreat(lower: String): ThreatType {
        val hasClear = containsAny(
            lower,
            "відбій", "отбой", "відміна тривоги", "отмена тревоги",
            "локаційно чисто", "локационно чисто", "загрози немає", "угрозы нет",
            "небезпека минула", "опасность миновала"
        ) || lower.trim() == "чисто" || containsAny(lower, "область, чисто", "район, чисто", "області чисто")
        val hasNewActiveDeclaration = containsAny(
            lower,
            "повітряна тривога", "повітряну тривогу",
            "воздушная тревога", "воздушную тревогу",
            "оголошено тривогу", "объявлена тревога",
            "нова ціль", "новий пуск", "повторна тривога", "зліт міг"
        )
        if (hasClear && !hasNewActiveDeclaration) {
            return ThreatType.ALL_CLEAR
        }

        val dictMatch = TargetRulesEngine.classifyWithDictionary(lower)
        val hasExplicitAirAlert = containsAny(
            lower,
            "повітряна тривога", "повітряної тривоги", "повітряну тривогу",
            "воздушная тревога", "воздушной тревоги", "воздушную тревогу",
            "оголошено тривогу", "объявлена тревога",
            "повторна тривога"
        ) || lower.trim() == "повітряна тривога" || lower.trim() == "тривога"
        val hasAirAlert = hasExplicitAirAlert || containsAny(
            lower,
            "тривога в", "тривога у", "тривога:", "тривога —", "тривога -",
            "тревога в", "тревога:", "тревога —", "тревога -",
            "підвищена небезпека", "потенційна загроза",
            "артобстріл", "артобстрел", "загроза артобстрілу",
            "загроза для", "угроза для"
        )

        return when {
            dictMatch in listOf(ThreatType.BALLISTIC, ThreatType.CRUISE_MISSILE, ThreatType.CAB_GLIDE_BOMB) -> dictMatch!!
            hasExplicitAirAlert -> ThreatType.AIR_ALERT
            dictMatch != null -> dictMatch
            hasClear -> ThreatType.ALL_CLEAR
            hasAirAlert -> ThreatType.AIR_ALERT
            else -> ThreatType.INFO
        }
    }

    private fun extractAltitudeMeters(lower: String): Int? {
        altitudeRegex.find(lower)?.let { match ->
            val rawNum = match.groupValues.getOrNull(1)?.replace(',', '.') ?: return@let
            val num = rawNum.toDoubleOrNull() ?: return@let
            val unit = match.groupValues.getOrNull(2)?.lowercase().orEmpty()
            val meters = if (unit.startsWith("к") || unit.startsWith("k")) {
                (num * 1000.0).roundToInt()
            } else {
                num.roundToInt()
            }
            return meters.coerceIn(20, 60_000)
        }
        return when {
            containsAny(lower, "низька висота", "низкая высота", "мала висота", "малая высота", "над дахами", "над домами") -> 180
            containsAny(lower, "середня висота", "средняя высота") -> 1500
            containsAny(lower, "висока висота", "высокая высота") -> 6500
            else -> null
        }
    }

    private fun extractQuantity(lower: String): Int {
        quantityRegex.find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            return it.coerceIn(1, 50)
        }
        prefixQtyRegex.find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            return it.coerceIn(1, 50)
        }
        if (containsAny(lower, "група", "группа", "несколько", "кілька", "рой", "десятки")) return 3
        return 1
    }

    private fun findWordStart(text: String, word: String): Int {
        var startIndex = 0
        while (startIndex < text.length) {
            val idx = text.indexOf(word, startIndex)
            if (idx < 0) return -1
            val beforeOk = idx == 0 || !text[idx - 1].isLetterOrDigit()
            val afterIdx = idx + word.length
            val afterOk = afterIdx >= text.length || !text[afterIdx].isLetterOrDigit()
            if (beforeOk && afterOk) return idx
            startIndex = idx + 1
        }
        return -1
    }

    private fun resolveHeading(
        lower: String,
        fromCity: CityBoundary?,
        toCity: CityBoundary?
    ): Pair<Float?, String?> {
        if (fromCity != null && toCity != null && fromCity.id != toCity.id) {
            val deg = GeoMath.bearingDegrees(fromCity.center, toCity.center)
            return deg to "→ ${toCity.nameUk}"
        }
        return when {
            containsAny(lower, "північно-схід", "северо-восток", "пн-сх", "с-в") -> 45f to "Пн-Сх (45°)"
            containsAny(lower, "північно-захід", "северо-запад", "пн-зх", "с-з") -> 315f to "Пн-Зх (315°)"
            containsAny(lower, "південно-схід", "юго-восток", "пд-сх", "ю-в") -> 135f to "Пд-Сх (135°)"
            containsAny(lower, "південно-захід", "юго-запад", "пд-зх", "ю-з") -> 225f to "Пд-Зх (225°)"
            containsAny(lower, "на північ", "на север", "північний курс") -> 0f to "Північ (0°)"
            containsAny(lower, "на схід", "на восток", "східний курс") -> 90f to "Схід (90°)"
            containsAny(lower, "на південь", "на юг", "південний курс") -> 180f to "Південь (180°)"
            containsAny(lower, "на захід", "на запад", "західний курс") -> 270f to "Захід (270°)"
            else -> null to null
        }
    }

    private fun containsAny(text: String, vararg tokens: String): Boolean =
        tokens.any { text.contains(it) }

    private val strictNewTrackTokens = listOf(
        "нова ціль", "новая цель", "ще один", "ще одна", "ещё один", "еще один",
        "ещё одна", "еще одна", "другий ", "друга ціль", "второй ", "вторая цель",
        "нова група", "новая группа", "нові груп", "новые груп",
        "інша група", "другая группа", "додатковий", "дополнительн"
    )

    private val groupCueTokens = listOf("група", "группа", "зграя", "рой ")

    private fun hasStrictNewTrackCue(lower: String): Boolean =
        strictNewTrackTokens.any { lower.contains(it) }

    private fun hasGroupCue(lower: String): Boolean =
        groupCueTokens.any { lower.contains(it) }

    fun fuseTargets(
        messages: List<ParsedTelegramMessage>,
        channelWeights: Map<String, Float>,
        nowMillis: Long,
        retentionMinutes: Int,
        liveAlerts: List<LiveRegionAlert> = emptyList(),
        alertAuthoritativeChannels: Set<String> = emptySet(),
        manualTargets: List<RadarTarget> = emptyList(),
        resolvedDisputes: Map<String, DisputeResolutionStatus> = emptyMap(),
        homeLocation: HomeLocation? = null,
        needsReviewCandidates: List<ParsedTelegramMessage> = emptyList(),
        reviewDecisions: Map<String, ReviewDecisionRecord> = emptyMap(),
        adminTrackMutations: List<AdminTrackMutation> = emptyList(),
        softDeletedTrackIds: Set<String> = emptySet()
    ): FusionResult {
        val targetCutoff = nowMillis - retentionMinutes * 60_000L
        val alertWindowCutoff = nowMillis - maxOf(retentionMinutes, 360) * 60_000L

        val promotedReviewMessages = needsReviewCandidates.mapNotNull { cand ->
            val rec = reviewDecisions[cand.id] ?: return@mapNotNull null
            if (rec.status != ReviewStatus.CONFIRMED.name || rec.attachToTrackId != null) return@mapNotNull null
            val city = rec.cityId?.let { CityGazetteerData.findCityById(it) } ?: return@mapNotNull null
            val resolvedThreat = rec.threatType
                ?.let { runCatching { ThreatType.valueOf(it) }.getOrNull() }
                ?: cand.threatType.takeIf { it != ThreatType.INFO }
                ?: ThreatType.UAV
            cand.copy(
                threatType = resolvedThreat,
                cityId = city.id,
                cityNameRu = city.nameUk,
                raionId = city.raionId,
                oblastId = city.oblastId,
                coordinate = city.center,
                routePoints = listOf(city.center),
                routeLabels = listOf(city.nameUk),
                sourceKind = TargetSourceKind.ADMIN_HUMAN
            )
        }

        val effectiveMessages = if (promotedReviewMessages.isEmpty()) {
            messages
        } else {
            messages + promotedReviewMessages
        }

        val reviewCutoff = nowMillis - maxOf(retentionMinutes, 120) * 60_000L
        val needsReviewItems = needsReviewCandidates
            .filter { it.timestampMillis >= reviewCutoff }
            .distinctBy { it.id }
            .map { cand ->
                val rec = reviewDecisions[cand.id]
                val status = rec?.status?.let { raw ->
                    runCatching { ReviewStatus.valueOf(raw) }.getOrNull()
                } ?: ReviewStatus.PENDING
                NeedsReviewMessageItem(
                    id = cand.id,
                    rawText = cand.rawText,
                    channelUsername = cand.channelUsername,
                    channelTitle = cand.channelTitle,
                    threatType = cand.threatType,
                    quantity = cand.quantity,
                    altitudeMeters = cand.parsedAltitudeMeters,
                    headingLabel = cand.headingLabel,
                    timestampMillis = cand.timestampMillis,
                    status = status
                )
            }
            .sortedByDescending { it.timestampMillis }

        val recentForAlerts = effectiveMessages
            .filter { it.timestampMillis >= alertWindowCutoff }
            .sortedByDescending { it.timestampMillis }

        val recentTargets = recentForAlerts.filter { it.timestampMillis >= targetCutoff }

        val normalizedAuthChannels = if (alertAuthoritativeChannels.isEmpty()) {
            emptySet()
        } else {
            alertAuthoritativeChannels.mapTo(HashSet()) { it.lowercase().removePrefix("@").trim() }
        }
        fun isAuthoritativeAlertSource(msg: ParsedTelegramMessage): Boolean {
            return normalizedAuthChannels.isEmpty() ||
                msg.isSimulated ||
                msg.channelUsername.lowercase().removePrefix("@").trim() in normalizedAuthChannels
        }

        val latestClearByOblast = mutableMapOf<String, Long>()
        val latestClearByRaion = mutableMapOf<String, Long>()
        for (msg in recentForAlerts) {
            if (msg.threatType == ThreatType.ALL_CLEAR && isAuthoritativeAlertSource(msg)) {
                if (msg.mentionedRaionIds.isNotEmpty()) {
                    msg.mentionedRaionIds.forEach { rid ->
                        val prev = latestClearByRaion[rid] ?: 0L
                        if (msg.timestampMillis > prev) latestClearByRaion[rid] = msg.timestampMillis
                    }
                } else {
                    msg.mentionedOblastIds.forEach { oid ->
                        val prev = latestClearByOblast[oid] ?: 0L
                        if (msg.timestampMillis > prev) latestClearByOblast[oid] = msg.timestampMillis
                    }
                }
            }
        }

        // 1. Telegram air-raid alert declarations (city-wide Kyiv applies to all 10 Kyiv districts)
        val telegramActiveAlertRaions = mutableMapOf<String, Pair<ThreatType, Long>>()
        for (msg in recentForAlerts) {
            if ((msg.threatType != ThreatType.AIR_ALERT && !msg.isAirAlertNotice) || !isAuthoritativeAlertSource(msg)) continue
            val alertThreat = if (msg.threatType == ThreatType.INFO || msg.threatType == ThreatType.ALL_CLEAR) {
                ThreatType.AIR_ALERT
            } else {
                msg.threatType
            }
            val affectedRaions = if (msg.mentionedRaionIds.isNotEmpty()) {
                msg.mentionedRaionIds
            } else {
                msg.mentionedOblastIds.flatMap { oid ->
                    RaionBoundariesData.raions.filter { it.oblastId == oid }.map { it.id }
                }
            }
            for (rid in affectedRaions) {
                val raion = RaionBoundariesData.findRaionById(rid) ?: continue
                val newestClear = maxOf(
                    latestClearByRaion[rid] ?: 0L,
                    latestClearByOblast[raion.oblastId] ?: 0L
                )
                if (newestClear < msg.timestampMillis) {
                    val prev = telegramActiveAlertRaions[rid]
                    if (prev == null || msg.timestampMillis > prev.second) {
                        telegramActiveAlertRaions[rid] = alertThreat to msg.timestampMillis
                    }
                }
            }
        }

        // 2. Persistent active region alerts (kept until explicit ALL_CLEAR even with zero active targets)
        val liveDistrictAlertRaions = mutableMapOf<String, LiveRegionAlert>()
        val oblastsWithLiveDistricts = liveAlerts.mapNotNull { if (it.raionId != null) it.oblastId else null }.toSet()
        for (alert in liveAlerts) {
            if (alert.raionId != null) {
                val r = RaionBoundariesData.findRaionById(alert.raionId) ?: continue
                val newestClear = maxOf(
                    latestClearByRaion[r.id] ?: 0L,
                    latestClearByOblast[r.oblastId] ?: 0L
                )
                if (newestClear < alert.startedAtMillis) {
                    liveDistrictAlertRaions[alert.raionId] = alert
                }
            } else if (alert.oblastId != null && alert.oblastId !in oblastsWithLiveDistricts) {
                RaionBoundariesData.raions.filter { it.oblastId == alert.oblastId }.forEach { r ->
                    val newestClear = maxOf(
                        latestClearByRaion[r.id] ?: 0L,
                        latestClearByOblast[r.oblastId] ?: 0L
                    )
                    if (newestClear < alert.startedAtMillis) {
                        liveDistrictAlertRaions.putIfAbsent(r.id, alert)
                    }
                }
            }
        }

        // 3. Tactical event markers (falling impact, downed, active PVO, explosion/arrival) with short fade-out lifetimes
        val rawEvents = mutableListOf<TacticalEventMarker>()
        for (msg in recentTargets) {
            val coord = msg.coordinate ?: continue
            val locLabel = msg.cityNameRu
                ?: msg.raionId?.let { RaionBoundariesData.findRaionById(it)?.nameUk }
                ?: msg.oblastId?.let { OblastPolygonsData.findOblastById(it)?.nameUk }
                ?: "Сектор"

            fun addEventIfFresh(kind: TacticalEventKind, ttlMillis: Long) {
                val expiresAt = msg.timestampMillis + ttlMillis
                if (nowMillis <= expiresAt) {
                    val duplicate = rawEvents.any { ex ->
                        ex.kind == kind &&
                            abs(ex.timestampMillis - msg.timestampMillis) <= 120_000L &&
                            GeoMath.distanceKm(ex.coordinate, coord) <= 15.0
                    }
                    if (!duplicate) {
                        rawEvents.add(
                            TacticalEventMarker(
                                id = "evt_${kind.name}_${msg.id}",
                                kind = kind,
                                coordinate = coord,
                                locationLabel = locLabel,
                                raionId = msg.raionId,
                                oblastId = msg.oblastId,
                                timestampMillis = msg.timestampMillis,
                                expiresAtMillis = expiresAt,
                                summary = msg.rawText.take(140),
                                sourceChannel = msg.channelTitle.ifBlank { msg.channelUsername },
                                sourceKind = msg.sourceKind
                            )
                        )
                    }
                }
            }

            val evtTtlMs = TargetRulesEngine.getConfig().eventMarkerTtlMinutes.coerceIn(2, 60) * 60_000L
            if (msg.isExplosionOrImpact) addEventIfFresh(TacticalEventKind.EXPLOSION_IMPACT, evtTtlMs)
            if (msg.isAirDefenseActive) addEventIfFresh(TacticalEventKind.AIR_DEFENSE_WORK, (evtTtlMs / 2).coerceAtLeast(4 * 60_000L))
            if (msg.isFallingNotice) addEventIfFresh(TacticalEventKind.FALLING_IMPACT, evtTtlMs)
            if (msg.isTakedownNotice) addEventIfFresh(TacticalEventKind.DOWNED, (evtTtlMs / 2).coerceAtLeast(4 * 60_000L))
            if (msg.isLaunchOrTakeoffNotice) addEventIfFresh(TacticalEventKind.LAUNCH_TAKEOFF, maxOf(evtTtlMs, 8 * 60_000L))
        }

        // 4. Moving / discrete airborne target tracking with reply-to, 30-min course+speed binding & 3-min/6-km dedup
        val activeDetections = recentTargets
            .filter { msg ->
                val oblastClear = msg.oblastId?.let { latestClearByOblast[it] } ?: 0L
                val raionClear = msg.raionId?.let { latestClearByRaion[it] } ?: 0L
                val newestClear = maxOf(oblastClear, raionClear)
                val isCourseInfoUpdate = msg.threatType == ThreatType.INFO &&
                    msg.coordinate != null &&
                    (msg.targetCityId != null || msg.headingDegrees != null || msg.routePoints.size >= 2)
                val isTrackFix = msg.threatType != ThreatType.INFO &&
                    msg.threatType != ThreatType.ALL_CLEAR &&
                    msg.threatType != ThreatType.AIR_ALERT &&
                    msg.coordinate != null
                (msg.isTakedownNotice || msg.isFallingNotice || isTrackFix || isCourseInfoUpdate) &&
                    newestClear < msg.timestampMillis
            }
            .sortedBy { it.timestampMillis }

        data class TrackCluster(
            val rootPostId: String,
            val messageIds: MutableSet<String>,
            val observations: MutableList<ParsedTelegramMessage>,
            var isDowned: Boolean = false,
            var downedAtMillis: Long? = null,
            var takedownSummary: String? = null,
            var isFalling: Boolean = false,
            var fallingAtMillis: Long? = null,
            var winningDisputeMsgId: String? = null
        ) {
            fun primaryThreatType(): ThreatType {
                return observations.lastOrNull {
                    it.threatType != ThreatType.INFO &&
                        it.threatType != ThreatType.ALL_CLEAR &&
                        it.threatType != ThreatType.AIR_ALERT
                }?.threatType ?: ThreatType.UAV
            }

            fun latestHeadingDegrees(): Float? {
                val withCoord = observations.filter { it.coordinate != null }
                val latest = withCoord.lastOrNull() ?: observations.lastOrNull()
                if (latest?.headingDegrees != null) return latest.headingDegrees
                if (withCoord.size >= 2) {
                    val a = withCoord[withCoord.size - 2].coordinate!!
                    val b = withCoord.last().coordinate!!
                    if (GeoMath.distanceKm(a, b) >= 1.2) {
                        return GeoMath.bearingDegrees(a, b)
                    }
                }
                return observations.lastOrNull { it.headingDegrees != null }?.headingDegrees
            }
        }

        fun registerMessageIds(set: MutableSet<String>, rawId: String) {
            val clean = rawId.lowercase().trim()
            if (clean.isNotEmpty()) {
                set.add(clean)
                set.add(clean.substringBefore("_seg_"))
            }
        }

        fun channelPriorityScore(m: ParsedTelegramMessage): Double {
            val weight = (channelWeights[m.channelUsername] ?: 1.0f).toDouble()
            val specificity = 1.0 + m.threatType.priority * 0.14 + if (m.cityId != null) 0.25 else 0.0
            return weight * specificity
        }

        val disputedMessages = mutableListOf<DisputedMessageItem>()
        val seenDisputeIds = HashSet<String>()
        val tracks = mutableListOf<TrackCluster>()

        for (msg in activeDetections) {
            val replyKey = msg.replyToPostId?.lowercase()?.trim()
            val replyMatch = if (!replyKey.isNullOrBlank()) {
                tracks.firstOrNull { replyKey in it.messageIds }
            } else null

            if (replyMatch != null) {
                if (msg.isTakedownNotice) {
                    // Direct reply "Збили" to a target's message chain removes the target completely
                    tracks.remove(replyMatch)
                } else {
                    if (msg.coordinate != null) {
                        replyMatch.observations.add(msg)
                        registerMessageIds(replyMatch.messageIds, msg.id)
                        replyMatch.isDowned = false
                        replyMatch.downedAtMillis = null
                        replyMatch.takedownSummary = null
                    }
                    if (msg.isFallingNotice) {
                        replyMatch.isFalling = true
                        replyMatch.fallingAtMillis = msg.timestampMillis
                    }
                }
                continue
            }

            if (msg.isTakedownNotice) {
                // Non-reply takedown notice ("Збили..."): mark closest active target as downed (blinks on map)
                val activeOnly = tracks.filter { !it.isDowned }
                val candidates = activeOnly.ifEmpty { tracks }
                val matched = candidates
                    .filter { tr ->
                        val lastTs = tr.observations.last().timestampMillis
                        (msg.timestampMillis - lastTs) in 0L..(25 * 60_000L)
                    }
                    .minByOrNull { tr ->
                        val newestFix = tr.observations.last()
                        val baseDist = if (msg.coordinate != null && newestFix.coordinate != null) {
                            GeoMath.distanceKm(msg.coordinate, newestFix.coordinate)
                        } else {
                            999.0
                        }
                        when {
                            msg.cityId != null && newestFix.cityId == msg.cityId -> baseDist - 100.0
                            msg.raionId != null && newestFix.raionId == msg.raionId -> baseDist - 50.0
                            msg.oblastId != null && newestFix.oblastId == msg.oblastId && baseDist <= 45.0 -> baseDist
                            msg.coordinate != null && baseDist <= 45.0 -> baseDist + 10.0
                            msg.coordinate == null && newestFix.channelUsername.equals(msg.channelUsername, ignoreCase = true) -> 20.0
                            else -> 9999.0
                        }
                    }
                if (matched != null) {
                    val newestFix = matched.observations.last()
                    val closeEnough = (msg.cityId != null && newestFix.cityId == msg.cityId) ||
                        (msg.raionId != null && newestFix.raionId == msg.raionId) ||
                        (msg.coordinate != null && newestFix.coordinate != null &&
                            GeoMath.distanceKm(msg.coordinate, newestFix.coordinate) <= 45.0) ||
                        (msg.coordinate == null && newestFix.channelUsername.equals(msg.channelUsername, ignoreCase = true))
                    if (closeEnough) {
                        matched.isDowned = true
                        matched.downedAtMillis = msg.timestampMillis
                        matched.takedownSummary = msg.rawText.take(180)
                        registerMessageIds(matched.messageIds, msg.id)
                    }
                }
                continue
            }

            val coord = msg.coordinate ?: continue
            val msgLower = msg.rawText.lowercase()
            val strictNewCue = hasStrictNewTrackCue(msgLower)
            val groupCue = hasGroupCue(msgLower)

            // Replace oblast border direction arrows once a real city-level fix arrives
            if (!msg.isDirectionOnlyArrow && msg.cityId != null && msg.oblastId != null) {
                val kyivGroup = setOf("kyiv_city", "kyiv_oblast")
                tracks.removeAll { tr ->
                    val arrowOblast = tr.observations.lastOrNull()?.oblastId
                    val sameRegion = arrowOblast == msg.oblastId ||
                        (arrowOblast in kyivGroup && msg.oblastId in kyivGroup)
                    tr.observations.all { it.isDirectionOnlyArrow } &&
                        sameRegion &&
                        (tr.primaryThreatType() == msg.threatType || msg.threatType == ThreatType.INFO)
                }
            }

            // Merge compatible nearby tracks cleanly when "об'єдналися" arrives
            if (msg.isMergeNotice) {
                val mergeCandidates = tracks.filter { tr ->
                    !tr.isDowned &&
                        tr.observations.lastOrNull()?.coordinate?.let { GeoMath.distanceKm(it, coord) <= 55.0 } == true &&
                        (msg.threatType == ThreatType.INFO || tr.primaryThreatType() == msg.threatType)
                }
                if (mergeCandidates.size >= 2) {
                    val primary = mergeCandidates.first()
                    val absorbed = mergeCandidates.drop(1)
                    val extraQty = absorbed.sumOf { tr -> tr.observations.maxOfOrNull { it.quantity } ?: 1 }
                    val primaryQty = primary.observations.maxOfOrNull { it.quantity } ?: 1
                    primary.observations.add(msg.copy(quantity = primaryQty + extraQty))
                    registerMessageIds(primary.messageIds, msg.id)
                    absorbed.forEach { ab ->
                        primary.messageIds.addAll(ab.messageIds)
                        tracks.remove(ab)
                    }
                    continue
                }
            }

            // Cross-channel exact duplicate folding (<= 3 min & <= 6 km): corroborate without spawning new marker
            if (!strictNewCue) {
                val crossChannelEcho = tracks
                    .filter { !it.isDowned }
                    .mapNotNull { tr ->
                        val latest = tr.observations.last()
                        val dt = msg.timestampMillis - latest.timestampMillis
                        if (dt !in 0L..TrackingConfig.CROSS_CHANNEL_DEDUP_WINDOW_MS) return@mapNotNull null
                        if (latest.channelUsername.equals(msg.channelUsername, ignoreCase = true)) return@mapNotNull null
                        val trackThreat = tr.primaryThreatType()
                        val typeCompatible = msg.isFallingNotice ||
                            msg.threatType == ThreatType.INFO ||
                            trackThreat == msg.threatType
                        if (!typeCompatible) return@mapNotNull null
                        val latestCoord = latest.coordinate ?: return@mapNotNull null
                        val distKm = GeoMath.distanceKm(latestCoord, coord)
                        if (distKm <= TrackingConfig.CROSS_CHANNEL_DEDUP_RADIUS_KM) tr to distKm else null
                    }
                    .minByOrNull { it.second }
                    ?.first

                if (crossChannelEcho != null) {
                    crossChannelEcho.observations.add(msg)
                    registerMessageIds(crossChannelEcho.messageIds, msg.id)
                    if (msg.isFallingNotice) {
                        crossChannelEcho.isFalling = true
                        crossChannelEcho.fallingAtMillis = msg.timestampMillis
                    }
                    continue
                }
            }

            val skipMovementBinding = strictNewCue || (groupCue && tracks.any { !it.isDowned })

            val logicalMatch = if (!skipMovementBinding) {
                tracks
                    .filter { tr -> !tr.isDowned || msg.isFallingNotice }
                    .mapNotNull { tr ->
                        val latest = tr.observations.last()
                        val dt = msg.timestampMillis - latest.timestampMillis
                        if (dt !in 0L..TrackingConfig.MAX_TRACK_AGE_MS) return@mapNotNull null
                        val trackThreat = tr.primaryThreatType()
                        val typeCompatible = msg.isFallingNotice ||
                            msg.threatType == ThreatType.INFO ||
                            trackThreat == msg.threatType
                        if (!typeCompatible) return@mapNotNull null

                        val latestCoord = latest.coordinate ?: return@mapNotNull null
                        val distKm = GeoMath.distanceKm(latestCoord, coord)

                        val isFastWeapon = trackThreat in listOf(
                            ThreatType.BALLISTIC,
                            ThreatType.CRUISE_MISSILE,
                            ThreatType.AVIATION,
                            ThreatType.CAB_GLIDE_BOMB
                        )
                        val maxSpeedKmh = TrackingConfig.maxTrackSpeedKmh(
                            threatType = trackThreat,
                            isReactiveUav = tr.observations.any { it.isReactiveUav } || msg.isReactiveUav,
                            isHighSpeed = tr.observations.any { it.isHighSpeed } || msg.isHighSpeed
                        )
                        val hours = dt / 3_600_000.0
                        val toleranceKm = if (isFastWeapon) {
                            TrackingConfig.FAST_LOCALIZATION_TOLERANCE_KM
                        } else {
                            TrackingConfig.LOCALIZATION_TOLERANCE_KM
                        }
                        val realisticMaxDistKm = if (msg.isFallingNotice) {
                            // Strict falling attribution: only nearest target within 18 km and 6 min
                            if (dt > 6 * 60_000L) return@mapNotNull null
                            18.0
                        } else {
                            hours * maxSpeedKmh + toleranceKm
                        }
                        if (distKm > realisticMaxDistKm) return@mapNotNull null

                        // Course-compatibility check: reject points clearly behind / contradicting heading
                        val trackHeading = tr.latestHeadingDegrees()
                        var anglePenalty = 0.0
                        if (trackHeading != null && distKm >= 4.0 && !msg.isFallingNotice) {
                            val moveBearing = GeoMath.bearingDegrees(latestCoord, coord)
                            val angleDiff = GeoMath.angularDifferenceDegrees(trackHeading, moveBearing)
                            if (angleDiff > TrackingConfig.COURSE_MAX_DEVIATION_DEG) {
                                return@mapNotNull null
                            }
                            anglePenalty = angleDiff * 0.22
                        }
                        if (msg.headingDegrees != null && trackHeading != null && distKm >= 8.0 && !msg.isFallingNotice) {
                            val headingDiff = GeoMath.angularDifferenceDegrees(trackHeading, msg.headingDegrees)
                            if (headingDiff > 125f) return@mapNotNull null
                            anglePenalty += headingDiff * 0.08
                        }

                        val sameChannel = latest.channelUsername.equals(msg.channelUsername, ignoreCase = true)
                        val score = distKm + anglePenalty + (if (sameChannel) -3.0 else 0.0)
                        tr to score
                    }
                    .minByOrNull { it.second }
                    ?.first
            } else {
                null
            }

            if (logicalMatch != null) {
                logicalMatch.observations.add(msg)
                registerMessageIds(logicalMatch.messageIds, msg.id)
                logicalMatch.isDowned = false
                logicalMatch.downedAtMillis = null
                logicalMatch.takedownSummary = null
                if (msg.isFallingNotice) {
                    logicalMatch.isFalling = true
                    logicalMatch.fallingAtMillis = msg.timestampMillis
                }
                continue
            }

            // Course-only INFO updates should never create a brand-new standalone track if no track matched
            if (msg.threatType == ThreatType.INFO && !msg.isFallingNotice) {
                continue
            }

            // Cross-channel conflicting reports check (within 28 km & 4 minutes across different channels)
            val crossChannelConflict = if (!strictNewCue) {
                tracks
                    .filter { !it.isDowned }
                    .mapNotNull { tr ->
                        val latest = tr.observations.last()
                        val dt = msg.timestampMillis - latest.timestampMillis
                        if (dt !in 0L..TrackingConfig.CROSS_CHANNEL_DISPUTE_WINDOW_MS) return@mapNotNull null
                        if (latest.channelUsername.equals(msg.channelUsername, ignoreCase = true)) return@mapNotNull null
                        val latestCoord = latest.coordinate ?: return@mapNotNull null
                        val distKm = GeoMath.distanceKm(latestCoord, coord)
                        if (distKm <= TrackingConfig.CROSS_CHANNEL_DISPUTE_RADIUS_KM &&
                            (latest.oblastId == msg.oblastId || distKm <= 20.0)
                        ) {
                            tr to distKm
                        } else {
                            null
                        }
                    }
                    .minByOrNull { it.second }
                    ?.first
            } else {
                null
            }

            if (crossChannelConflict != null) {
                val anchor = crossChannelConflict.observations.last()
                val baseA = anchor.id.substringBefore("_seg_")
                val baseB = msg.id.substringBefore("_seg_")
                val pairSorted = listOf(baseA, baseB).sorted()
                val disputeId = "disp_${pairSorted[0]}_${pairSorted[1]}"
                val distKm = anchor.coordinate?.let { GeoMath.distanceKm(it, coord) } ?: 0.0
                val isDisagreement = anchor.threatType != msg.threatType || distKm >= 12.0

                val resolution = resolvedDisputes[disputeId] ?: DisputeResolutionStatus.PENDING
                if (isDisagreement && seenDisputeIds.add(disputeId)) {
                    disputedMessages.add(
                        DisputedMessageItem(
                            id = disputeId,
                            primaryMessageId = anchor.id,
                            conflictingMessageId = msg.id,
                            channelA = anchor.channelTitle.ifBlank { anchor.channelUsername },
                            channelB = msg.channelTitle.ifBlank { msg.channelUsername },
                            threatTypeA = anchor.threatType,
                            threatTypeB = msg.threatType,
                            cityNameA = anchor.cityNameRu ?: anchor.raionId ?: anchor.oblastId ?: "Сектор",
                            cityNameB = msg.cityNameRu ?: msg.raionId ?: msg.oblastId ?: "Сектор",
                            summaryA = anchor.rawText.take(140),
                            summaryB = msg.rawText.take(140),
                            oblastId = msg.oblastId ?: anchor.oblastId,
                            raionId = msg.raionId ?: anchor.raionId,
                            coordinate = coord,
                            timestampMillis = msg.timestampMillis,
                            status = resolution
                        )
                    )
                }

                when (resolution) {
                    DisputeResolutionStatus.APPROVED_A -> crossChannelConflict.winningDisputeMsgId = anchor.id
                    DisputeResolutionStatus.APPROVED_B -> crossChannelConflict.winningDisputeMsgId = msg.id
                    else -> Unit
                }

                // Merge into same track so cross-channel duplicates never flood the map
                crossChannelConflict.observations.add(msg)
                registerMessageIds(crossChannelConflict.messageIds, msg.id)
                if (msg.isFallingNotice) {
                    crossChannelConflict.isFalling = true
                    crossChannelConflict.fallingAtMillis = msg.timestampMillis
                }
            } else {
                val ids = LinkedHashSet<String>()
                registerMessageIds(ids, msg.id)
                tracks.add(
                    TrackCluster(
                        rootPostId = msg.id,
                        messageIds = ids,
                        observations = mutableListOf(msg),
                        isFalling = msg.isFallingNotice,
                        fallingAtMillis = if (msg.isFallingNotice) msg.timestampMillis else null
                    )
                )
            }
        }

        fun computeDynamicSpeedKmh(
            observations: List<ParsedTelegramMessage>,
            threatType: ThreatType,
            isReactiveUav: Boolean,
            isHighSpeed: Boolean
        ): Int {
            // Calculate speed strictly from the LAST TWO distinct point+time fixes
            var computedLastSegmentKmh: Int? = null
            for (i in (observations.size - 1) downTo 1) {
                val prev = observations[i - 1]
                val curr = observations[i]
                val dtMillis = curr.timestampMillis - prev.timestampMillis
                if (dtMillis < 5_000L) continue
                val prevPt = prev.routePoints.lastOrNull() ?: prev.coordinate ?: continue
                val currPt = curr.coordinate ?: curr.routePoints.firstOrNull() ?: continue
                val distKm = GeoMath.distanceKm(prevPt, currPt)
                if (distKm < 0.8) continue
                val rawSpeedKmh = distKm / (dtMillis / 3_600_000.0)
                if (rawSpeedKmh in 25.0..6500.0) {
                    computedLastSegmentKmh = rawSpeedKmh.roundToInt()
                    break
                }
            }

            val defaultSpeed = when {
                threatType == ThreatType.UAV && isReactiveUav -> 380
                threatType == ThreatType.UAV && isHighSpeed -> 340
                else -> threatType.estimatedSpeedKmh
            }
            val computed = computedLastSegmentKmh ?: return defaultSpeed

            return when (threatType) {
                ThreatType.UAV -> if (isReactiveUav || isHighSpeed) {
                    computed.coerceIn(240, 620)
                } else {
                    computed.coerceIn(95, 320)
                }
                ThreatType.REACTIVE_UAV -> computed.coerceIn(240, 620)
                ThreatType.HELICOPTER -> computed.coerceIn(120, 360)
                ThreatType.RECON_DRONE -> computed.coerceIn(65, 210)
                ThreatType.CRUISE_MISSILE -> computed.coerceIn(550, 1150)
                ThreatType.CAB_GLIDE_BOMB -> computed.coerceIn(400, 900)
                ThreatType.AVIATION -> computed.coerceIn(650, 1850)
                ThreatType.BALLISTIC -> computed.coerceIn(1800, 5600)
                else -> defaultSpeed
            }
        }

        val homeCoord = homeLocation?.takeIf { it.isConfigured }?.let { resolveHomeCoordinate(it) }

        fun computeTurnTrend(
            waypoints: List<LatLon>,
            headingDeg: Float?,
            currentCoord: LatLon
        ): TargetTurnTrend? {
            if (homeCoord == null) return null
            if (waypoints.size >= 2) {
                val prevPt = waypoints[waypoints.size - 2]
                val distPrev = GeoMath.distanceKm(prevPt, homeCoord)
                val distCurr = GeoMath.distanceKm(currentCoord, homeCoord)
                val delta = distCurr - distPrev
                if (delta <= -3.0) return TargetTurnTrend.TURNING_TOWARD
                if (delta >= 3.0) return TargetTurnTrend.MOVING_AWAY
            }
            if (headingDeg != null) {
                val brng = GeoMath.bearingDegrees(currentCoord, homeCoord)
                val diff = GeoMath.angularDifferenceDegrees(headingDeg, brng)
                if (diff <= 34f) return TargetTurnTrend.TURNING_TOWARD
                if (diff >= 120f) return TargetTurnTrend.MOVING_AWAY
            }
            return TargetTurnTrend.STEADY
        }

        val fusedAutoTargets = tracks.map { track ->
            val chronological = track.observations.sortedBy { it.timestampMillis }
            val earliest = chronological.first()
            val newest = chronological.last()

            // Respect dispute resolution or channel priority weighting for threatType when channels disagree
            val priorityMsg = track.winningDisputeMsgId?.let { winId ->
                chronological.firstOrNull { it.id == winId }
            } ?: chronological
                .filter {
                    newest.timestampMillis - it.timestampMillis <= 4 * 60_000L &&
                        it.threatType != ThreatType.INFO &&
                        it.threatType != ThreatType.ALL_CLEAR
                }
                .maxByOrNull { channelPriorityScore(it) }
                ?: chronological.lastOrNull {
                    it.threatType != ThreatType.INFO &&
                        it.threatType != ThreatType.ALL_CLEAR &&
                        it.threatType != ThreatType.AIR_ALERT
                }
                ?: newest

            val channels = chronological.map { it.channelUsername }.distinct()
            val totalWeight = channels.sumOf { (channelWeights[it] ?: 1.0f).toDouble() }.toFloat()
            val effectiveLastMillis = track.downedAtMillis ?: newest.timestampMillis
            val ageMinutes = ((nowMillis - effectiveLastMillis) / 60_000f).coerceAtLeast(0f)
            val recencyFactor = (1f - ageMinutes / (retentionMinutes * 1.4f)).coerceIn(0.45f, 1.0f)
            val confidence = ((0.52f + (totalWeight - 1f) * 0.18f).coerceIn(0.55f, 0.99f) * recencyFactor)
                .coerceIn(0.40f, 0.99f)

            val bestCity = newest.cityNameRu ?: chronological.lastOrNull { it.cityNameRu != null }?.cityNameRu
            val bestRaion = (newest.raionId ?: chronological.lastOrNull { it.raionId != null }?.raionId)
                ?.let { RaionBoundariesData.findRaionById(it)?.nameUk }
            val bestOblast = (newest.oblastId ?: chronological.lastOrNull { it.oblastId != null }?.oblastId)
                ?.let { OblastPolygonsData.findOblastById(it)?.nameUk }
            val locationLabel = bestCity ?: bestRaion ?: bestOblast ?: "Сектор спостереження"

            // Build chronological multi-point route across waypoints with per-point timestamps
            val waypoints = mutableListOf<LatLon>()
            val waypointLabels = mutableListOf<String>()
            val waypointTimestamps = mutableListOf<Long>()
            for (m in chronological) {
                val pts = if (m.routePoints.isNotEmpty()) {
                    m.routePoints.zip(m.routeLabels.ifEmpty { List(m.routePoints.size) { "" } })
                } else {
                    listOfNotNull(m.coordinate?.let { it to (m.cityNameRu ?: "") })
                }
                for ((pt, lbl) in pts) {
                    val lastPt = waypoints.lastOrNull()
                    val tooClose = lastPt != null && GeoMath.distanceKm(lastPt, pt) < 1.2
                    if (!tooClose) {
                        waypoints.add(pt)
                        waypointTimestamps.add(m.timestampMillis)
                        if (lbl.isNotBlank()) waypointLabels.add(lbl)
                    } else if (lbl.isNotBlank() && waypointLabels.lastOrNull().isNullOrBlank()) {
                        if (waypointLabels.isNotEmpty()) {
                            waypointLabels[waypointLabels.lastIndex] = lbl
                        } else {
                            waypointLabels.add(lbl)
                        }
                    }
                }
            }

            val destLabel = newest.targetCityNameRu ?: chronological.lastOrNull { it.targetCityNameRu != null }?.targetCityNameRu
            val destCityId = newest.targetCityId ?: chronological.lastOrNull { it.targetCityId != null }?.targetCityId
            val originLabel = newest.launchOriginLabel ?: chronological.firstNotNullOfOrNull { it.launchOriginLabel }
            val originCoord = newest.launchOriginCoord ?: chronological.firstNotNullOfOrNull { it.launchOriginCoord }
            val computedHeadingDeg = newest.headingDegrees
                ?: if (waypoints.size >= 2) {
                    GeoMath.bearingDegrees(waypoints[waypoints.size - 2], waypoints.last())
                } else {
                    chronological.lastOrNull { it.headingDegrees != null }?.headingDegrees
                }
            val prevHeadingDeg = if (waypoints.size >= 3) {
                GeoMath.bearingDegrees(waypoints[waypoints.size - 3], waypoints[waypoints.size - 2])
            } else null

            val headingLbl = newest.headingLabel
                ?: if (waypointLabels.size >= 2) "→ ${waypointLabels.last()}" else {
                    chronological.lastOrNull { it.headingLabel != null }?.headingLabel
                }
            val maxQty = chronological.maxOf { it.quantity }
            val keywords = chronological.flatMap { it.matchedKeywords }.distinct().take(5)
            val reactiveFlag = chronological.any { it.isReactiveUav }
            val highSpeedFlag = chronological.any { it.isHighSpeed }
            val chosenThreatType = if (priorityMsg.threatType == ThreatType.INFO) ThreatType.UAV else priorityMsg.threatType
            val dynSpeedKmh = computeDynamicSpeedKmh(
                observations = chronological,
                threatType = chosenThreatType,
                isReactiveUav = reactiveFlag,
                isHighSpeed = highSpeedFlag
            )
            val altitudeMeters = chronological.lastOrNull { it.parsedAltitudeMeters != null }?.parsedAltitudeMeters
            val resolvedCoord = newest.coordinate!!
            val resolvedMotionCue = when {
                track.isFalling -> MotionCue.FALLING
                newest.motionCue != MotionCue.STATIC -> newest.motionCue
                waypoints.size >= 2 -> MotionCue.NEXT_CITY_FLY_FIRST
                else -> MotionCue.STATIC
            }

            RadarTarget(
                id = "trk_${track.rootPostId}",
                threatType = chosenThreatType,
                quantity = maxQty,
                coordinate = resolvedCoord,
                oblastId = newest.oblastId,
                raionId = newest.raionId,
                cityId = newest.cityId,
                targetCityId = destCityId,
                locationLabel = locationLabel,
                destinationLabel = destLabel,
                headingDegrees = computedHeadingDeg,
                headingLabel = headingLbl,
                waypoints = waypoints,
                waypointLabels = waypointLabels.distinct(),
                waypointTimestampsMillis = waypointTimestamps,
                firstSeenMillis = earliest.timestampMillis,
                lastSeenMillis = effectiveLastMillis,
                confidence = confidence,
                corroboratingChannels = channels,
                latestSummary = track.takedownSummary ?: newest.rawText.take(180),
                matchedKeywords = keywords,
                launchOriginLabel = originLabel,
                launchOriginCoord = originCoord,
                isReactiveUav = reactiveFlag,
                isHighSpeed = highSpeedFlag,
                isSimulated = chronological.any { it.isSimulated },
                isDowned = track.isDowned,
                downedAtMillis = track.downedAtMillis,
                calculatedSpeedKmh = dynSpeedKmh,
                messageIds = track.messageIds.toList(),
                sourceKind = priorityMsg.sourceKind,
                altitudeMeters = altitudeMeters,
                isFalling = track.isFalling,
                fallingAtMillis = track.fallingAtMillis,
                motionCue = resolvedMotionCue,
                turnTrend = computeTurnTrend(waypoints, computedHeadingDeg, resolvedCoord),
                previousHeadingDegrees = prevHeadingDeg,
                passedLocationLabels = waypointLabels.distinct(),
                predictedDestinations = computePredictedDestinations(
                    coord = resolvedCoord,
                    headingDeg = computedHeadingDeg,
                    speedKmh = dynSpeedKmh,
                    explicitDest = destLabel,
                    currentCityId = newest.cityId
                ),
                precisionLevel = newest.precisionLevel,
                precisionRadiusKm = newest.precisionRadiusKm,
                isCircling = chronological.any { it.isCircling },
                hasExitedUkraine = !com.example.data.geo.UkrainianHighwaysData.isInsideUkraineBounds(resolvedCoord),
                waveNumber = chronological.lastOrNull { it.waveNumber != null }?.waveNumber,
                isDirectionOnlyArrow = newest.isDirectionOnlyArrow && chronological.none { !it.isDirectionOnlyArrow && it.cityId != null },
                isMergedGroup = chronological.any { it.isMergeNotice },
                formationCount = maxQty.coerceAtLeast(1)
            )
        }

        // Merge admin targets (never auto-cleaned or auto-merged until removed or expiresAtMillis passes)
        val activeManualTargets = manualTargets
            .filter { mt ->
                val exp = mt.expiresAtMillis
                exp == null || exp <= 0L || nowMillis <= exp
            }
            .map { mt ->
                mt.copy(
                    sourceKind = TargetSourceKind.ADMIN_HUMAN,
                    turnTrend = computeTurnTrend(mt.waypoints, mt.headingDegrees, mt.coordinate)
                )
            }

        val lostTtlMs = (TargetRulesEngine.getConfig().lostTargetTtlMinutes.coerceAtLeast(10)) * 60_000L
        val filteredAutoTargets = fusedAutoTargets.filter { tr ->
            tr.isDowned || tr.isFalling || (nowMillis - tr.lastSeenMillis) <= lostTtlMs
        }

        // Handle "розділились" split cues by spawning diverging sibling tracks while preserving exact total unit count
        val adjustedParents = mutableListOf<RadarTarget>()
        val splitSiblings = mutableListOf<RadarTarget>()
        for (target in filteredAutoTargets) {
            val hasSplit = target.latestSummary.lowercase().let { TargetRulesEngine.isSplitCue(it) }
            if (hasSplit && target.quantity >= 2 && target.headingDegrees != null) {
                val baseHdg = target.headingDegrees
                val splitQtyA = (target.quantity / 2).coerceAtLeast(1)
                val splitQtyB = (target.quantity - splitQtyA).coerceAtLeast(1)
                val siblingCoord = com.example.data.geo.TargetFlightPhysics.destinationPoint(
                    from = target.coordinate,
                    bearingDeg = (baseHdg + 32f) % 360f,
                    distanceKm = 5.5
                )
                adjustedParents.add(
                    target.copy(
                        quantity = splitQtyA,
                        formationCount = splitQtyA,
                        headingDegrees = (baseHdg - 18f + 360f) % 360f
                    )
                )
                splitSiblings.add(
                    target.copy(
                        id = "${target.id}_split_b",
                        quantity = splitQtyB,
                        formationCount = splitQtyB,
                        coordinate = siblingCoord,
                        headingDegrees = (baseHdg + 28f) % 360f,
                        splitFromTrackId = target.id
                    )
                )
            } else {
                adjustedParents.add(target)
            }
        }

        val combinedTargets = (adjustedParents + splitSiblings + activeManualTargets).toMutableList()

        // Apply confirmed NeedsReview attachments onto existing tracks
        reviewDecisions.values
            .filter { it.status == ReviewStatus.CONFIRMED.name && !it.attachToTrackId.isNullOrBlank() && !it.cityId.isNullOrBlank() }
            .sortedBy { it.updatedAtMillis }
            .forEach { rec ->
                val city = CityGazetteerData.findCityById(rec.cityId!!) ?: return@forEach
                val idx = combinedTargets.indexOfFirst { it.id == rec.attachToTrackId }
                if (idx >= 0) {
                    val existing = combinedTargets[idx]
                    val newTs = maxOf(existing.lastSeenMillis + 1000L, rec.updatedAtMillis)
                    val updated = appendCityWaypointToTarget(
                        target = existing,
                        city = city,
                        destinationCity = null,
                        altitudeMeters = existing.altitudeMeters,
                        timestampMillis = newTs,
                        summary = "Підтверджено адміном: ${city.nameUk}"
                    )
                    combinedTargets[idx] = updated.copy(
                        turnTrend = computeTurnTrend(updated.waypoints, updated.headingDegrees, updated.coordinate)
                    )
                }
            }

        // Apply admin track mutations (APPEND_WAYPOINT, MERGE_TRACKS, SPLIT_TRACK)
        adminTrackMutations
            .sortedBy { it.createdAtMillis }
            .forEach { mut ->
                when (mut.kind) {
                    "APPEND_WAYPOINT" -> {
                        val idx = combinedTargets.indexOfFirst { it.id == mut.targetTrackId }
                        val city = mut.cityId?.let { CityGazetteerData.findCityById(it) }
                        if (idx >= 0 && city != null) {
                            val existing = combinedTargets[idx]
                            val dest = mut.destinationCityId?.let { CityGazetteerData.findCityById(it) }
                            val newTs = maxOf(existing.lastSeenMillis + 1000L, mut.createdAtMillis)
                            val updated = appendCityWaypointToTarget(
                                target = existing,
                                city = city,
                                destinationCity = dest,
                                altitudeMeters = mut.altitudeMeters ?: existing.altitudeMeters,
                                timestampMillis = newTs,
                                summary = mut.notes.ifBlank { "Точка треку (${city.nameUk})" }
                            )
                            combinedTargets[idx] = updated.copy(
                                turnTrend = computeTurnTrend(updated.waypoints, updated.headingDegrees, updated.coordinate),
                                editedByAdminAtMillis = mut.createdAtMillis,
                                editedByAdminName = mut.adminName.ifBlank { "Адмін" }
                            )
                        }
                    }
                    "MERGE_TRACKS" -> {
                        val idxA = combinedTargets.indexOfFirst { it.id == mut.targetTrackId }
                        val idxB = mut.secondaryTrackId?.let { sec -> combinedTargets.indexOfFirst { it.id == sec } } ?: -1
                        if (idxA >= 0 && idxB >= 0 && idxA != idxB) {
                            val a = combinedTargets[idxA]
                            val b = combinedTargets[idxB]
                            val merged = mergeTwoTargets(a, b)
                            combinedTargets[idxA] = merged.copy(
                                turnTrend = computeTurnTrend(merged.waypoints, merged.headingDegrees, merged.coordinate),
                                editedByAdminAtMillis = mut.createdAtMillis,
                                editedByAdminName = mut.adminName.ifBlank { "Адмін" }
                            )
                            combinedTargets.removeAt(idxB)
                        }
                    }
                    "SPLIT_TRACK" -> {
                        val idx = combinedTargets.indexOfFirst { it.id == mut.targetTrackId }
                        if (idx >= 0) {
                            val t = combinedTargets[idx]
                            if (t.waypoints.size >= 2) {
                                val splitAt = (mut.splitIndex ?: (t.waypoints.size / 2)).coerceIn(1, t.waypoints.size - 1)
                                val (firstHalf, secondHalf) = splitTargetAtWaypoint(t, splitAt, mut.createdAtMillis)
                                combinedTargets[idx] = firstHalf.copy(
                                    turnTrend = computeTurnTrend(firstHalf.waypoints, firstHalf.headingDegrees, firstHalf.coordinate),
                                    editedByAdminAtMillis = mut.createdAtMillis,
                                    editedByAdminName = mut.adminName.ifBlank { "Адмін" }
                                )
                                combinedTargets.add(
                                    secondHalf.copy(
                                        turnTrend = computeTurnTrend(secondHalf.waypoints, secondHalf.headingDegrees, secondHalf.coordinate),
                                        editedByAdminAtMillis = mut.createdAtMillis,
                                        editedByAdminName = mut.adminName.ifBlank { "Адмін" }
                                    )
                                )
                            }
                        }
                    }
                }
            }

        val rawTargets = combinedTargets
            .filterNot { it.id in softDeletedTrackIds }
            .map { target ->
                val computedStatus = when {
                    target.isDowned -> TrackStatus.SHOT
                    target.isFalling -> TrackStatus.FALLEN
                    (nowMillis - target.lastSeenMillis) > TrackingConfig.STALE_AFTER_MS -> TrackStatus.STALE
                    else -> TrackStatus.ACTIVE
                }
                val passed = (target.passedLocationLabels.ifEmpty { target.waypointLabels }).distinct()
                val predicted = target.predictedDestinations.ifEmpty {
                    computePredictedDestinations(
                        coord = target.coordinate,
                        headingDeg = target.headingDegrees,
                        speedKmh = target.calculatedSpeedKmh,
                        explicitDest = target.destinationLabel,
                        currentCityId = target.cityId
                    )
                }
                target.copy(
                    status = computedStatus,
                    passedLocationLabels = passed,
                    predictedDestinations = predicted
                )
            }

        // 5. Per-raion status combining discrete targets + Live persisted raion alerts + Telegram raion alerts (zero synthetic alert predictions)
        val raionStatuses = RaionBoundariesData.raions.associate { raion ->
            val directTargets = rawTargets.filter { it.raionId == raion.id }
            val liveAlert = liveDistrictAlertRaions[raion.id]
            val tgAlert = telegramActiveAlertRaions[raion.id]

            val highestDiscrete = directTargets.maxByOrNull { it.threatType.priority }?.threatType
            val highest = listOfNotNull(highestDiscrete, liveAlert?.threatType, tgAlert?.first)
                .maxByOrNull { it.priority }

            val finalState = threatToAlertState(highest)

            val lastUpd = maxOf(
                directTargets.maxOfOrNull { it.lastSeenMillis } ?: 0L,
                liveAlert?.startedAtMillis ?: 0L,
                tgAlert?.second ?: 0L,
                latestClearByRaion[raion.id] ?: 0L,
                latestClearByOblast[raion.oblastId] ?: 0L
            )

            raion.id to RaionStatus(
                raionId = raion.id,
                oblastId = raion.oblastId,
                alertState = finalState,
                activeTargetsCount = directTargets.sumOf { it.quantity },
                highestThreat = highest,
                etaMinutes = null,
                approachingThreat = null,
                approachingFromLabel = null,
                lastUpdateMillis = lastUpd
            )
        }

        // 6. Annotate each target with next downstream raion course ETA
        val enrichedTargets = rawTargets.map { target ->
            val heading = target.headingDegrees
            val speed = target.calculatedSpeedKmh
            if (heading != null && speed > 0 && !target.isDowned && !target.isFalling) {
                val maxRange = if (speed >= 700) 360.0 else 210.0
                val minRange = if (target.oblastId == "kyiv_city") 2.5 else 12.0
                val nextRaion = RaionBoundariesData.raions
                    .filter { it.id != target.raionId }
                    .mapNotNull { raion ->
                        val dist = GeoMath.distanceKm(target.coordinate, raion.center)
                        if (dist !in minRange..maxRange) return@mapNotNull null
                        val brng = GeoMath.bearingDegrees(target.coordinate, raion.center)
                        val diff = GeoMath.angularDifferenceDegrees(heading, brng)
                        if (diff > 26f) return@mapNotNull null
                        val etaMin = ((dist / speed) * 60.0).roundToInt().coerceAtLeast(1)
                        Triple(etaMin, raion.nameUk, dist)
                    }
                    .minByOrNull { it.third }

                if (nextRaion != null) {
                    target.copy(
                        nextApproachingEtaMinutes = nextRaion.first,
                        nextApproachingTimeMillis = nowMillis + nextRaion.first * 60_000L,
                        nextApproachingRegionLabel = nextRaion.second
                    )
                } else target
            } else target
        }.sortedWith(compareByDescending<RadarTarget> { it.threatType.priority }.thenByDescending { it.lastSeenMillis })

        // 7. Per-oblast status aggregating active raion alerts + active targets
        val oblastStatuses = OblastPolygonsData.oblasts.associate { oblast ->
            val oblastTargets = enrichedTargets.filter { it.oblastId == oblast.id }
            val oblastRaions = raionStatuses.values.filter { it.oblastId == oblast.id }

            val highestTargetThreat = oblastTargets.maxByOrNull { it.threatType.priority }?.threatType
            val highestRaionThreat = oblastRaions.mapNotNull { it.highestThreat }.maxByOrNull { it.priority }
            val highest = listOfNotNull(highestTargetThreat, highestRaionThreat).maxByOrNull { it.priority }
            val finalState = threatToAlertState(highest)

            val lastUpd = maxOf(
                oblastTargets.maxOfOrNull { it.lastSeenMillis } ?: 0L,
                oblastRaions.maxOfOrNull { it.lastUpdateMillis } ?: 0L,
                latestClearByOblast[oblast.id] ?: 0L
            )

            oblast.id to RegionStatus(
                oblastId = oblast.id,
                alertState = finalState,
                activeTargetsCount = oblastTargets.sumOf { it.quantity },
                highestThreat = highest,
                etaMinutes = null,
                approachingThreat = null,
                lastUpdateMillis = lastUpd
            )
        }

        return FusionResult(
            targets = enrichedTargets,
            oblastStatuses = oblastStatuses,
            raionStatuses = raionStatuses,
            tacticalEvents = rawEvents.sortedByDescending { it.timestampMillis },
            disputedMessages = disputedMessages.sortedByDescending { it.timestampMillis },
            needsReviewMessages = needsReviewItems
        )
    }

    private fun appendCityWaypointToTarget(
        target: RadarTarget,
        city: CityBoundary,
        destinationCity: CityBoundary?,
        altitudeMeters: Int?,
        timestampMillis: Long,
        summary: String
    ): RadarTarget {
        val baseWps = target.waypoints.ifEmpty { listOf(target.coordinate) }.toMutableList()
        val baseLbls = target.waypointLabels.ifEmpty { listOf(target.locationLabel) }.toMutableList()
        val baseTimes = target.waypointTimestampsMillis.ifEmpty { listOf(target.lastSeenMillis) }.toMutableList()
        while (baseLbls.size < baseWps.size) baseLbls.add(target.locationLabel)
        while (baseTimes.size < baseWps.size) baseTimes.add(target.lastSeenMillis)

        val prevPt = baseWps.lastOrNull()
        val prevTs = baseTimes.lastOrNull() ?: target.lastSeenMillis
        if (prevPt == null || GeoMath.distanceKm(prevPt, city.center) >= 0.8) {
            baseWps.add(city.center)
            baseLbls.add(city.nameUk)
            baseTimes.add(timestampMillis)
        }
        val headingDeg = when {
            destinationCity != null -> GeoMath.bearingDegrees(city.center, destinationCity.center)
            baseWps.size >= 2 -> GeoMath.bearingDegrees(baseWps[baseWps.size - 2], baseWps.last())
            else -> target.headingDegrees
        }
        val dtMs = (timestampMillis - prevTs).coerceAtLeast(1_000L)
        val distKm = prevPt?.let { GeoMath.distanceKm(it, city.center) } ?: 0.0
        val newSpeed = if (distKm >= 0.8 && dtMs >= 5_000L) {
            (distKm / (dtMs / 3_600_000.0)).roundToInt().coerceIn(60, 4500)
        } else {
            target.calculatedSpeedKmh
        }

        return target.copy(
            coordinate = city.center,
            cityId = city.id,
            raionId = city.raionId,
            oblastId = city.oblastId,
            locationLabel = city.nameUk,
            targetCityId = destinationCity?.id ?: target.targetCityId,
            destinationLabel = destinationCity?.nameUk ?: target.destinationLabel,
            headingDegrees = headingDeg,
            headingLabel = destinationCity?.let { "→ ${it.nameUk}" } ?: headingDeg?.let { "${it.roundToInt()}°" } ?: target.headingLabel,
            waypoints = baseWps,
            waypointLabels = baseLbls.distinct(),
            waypointTimestampsMillis = baseTimes,
            lastSeenMillis = timestampMillis,
            calculatedSpeedKmh = newSpeed,
            altitudeMeters = altitudeMeters ?: target.altitudeMeters,
            sourceKind = TargetSourceKind.ADMIN_HUMAN,
            latestSummary = summary,
            motionCue = if (destinationCity != null) MotionCue.TOWARD_ARROW_FIRST else MotionCue.NEXT_CITY_FLY_FIRST,
            isDowned = false,
            downedAtMillis = null
        )
    }

    private fun mergeTwoTargets(a: RadarTarget, b: RadarTarget): RadarTarget {
        val points = mutableListOf<Triple<LatLon, String, Long>>()
        fun addAllFrom(t: RadarTarget) {
            val wps = t.waypoints.ifEmpty { listOf(t.coordinate) }
            wps.forEachIndexed { idx, pt ->
                val lbl = t.waypointLabels.getOrNull(idx) ?: t.locationLabel
                val ts = t.waypointTimestampsMillis.getOrNull(idx) ?: t.lastSeenMillis
                points.add(Triple(pt, lbl, ts))
            }
        }
        addAllFrom(a)
        addAllFrom(b)
        val sorted = points.sortedBy { it.third }
        val deduped = mutableListOf<Triple<LatLon, String, Long>>()
        for (item in sorted) {
            val prev = deduped.lastOrNull()?.first
            if (prev == null || GeoMath.distanceKm(prev, item.first) >= 0.8) {
                deduped.add(item)
            }
        }
        val newer = if (a.lastSeenMillis >= b.lastSeenMillis) a else b
        val older = if (newer == a) b else a
        val wps = deduped.map { it.first }
        val headingDeg = if (wps.size >= 2) {
            GeoMath.bearingDegrees(wps[wps.size - 2], wps.last())
        } else {
            newer.headingDegrees ?: older.headingDegrees
        }
        return newer.copy(
            id = a.id,
            threatType = if (a.threatType.priority >= b.threatType.priority) a.threatType else b.threatType,
            quantity = maxOf(a.quantity, b.quantity),
            waypoints = wps,
            waypointLabels = deduped.map { it.second }.filter { it.isNotBlank() }.distinct(),
            waypointTimestampsMillis = deduped.map { it.third },
            firstSeenMillis = minOf(a.firstSeenMillis, b.firstSeenMillis),
            lastSeenMillis = maxOf(a.lastSeenMillis, b.lastSeenMillis),
            headingDegrees = headingDeg,
            corroboratingChannels = (a.corroboratingChannels + b.corroboratingChannels).distinct(),
            messageIds = (a.messageIds + b.messageIds).distinct(),
            sourceKind = TargetSourceKind.ADMIN_HUMAN,
            motionCue = MotionCue.NEXT_CITY_FLY_FIRST
        )
    }

    private fun splitTargetAtWaypoint(
        t: RadarTarget,
        splitAt: Int,
        createdAtMillis: Long
    ): Pair<RadarTarget, RadarTarget> {
        val wps = t.waypoints
        val times = t.waypointTimestampsMillis
        val firstWps = wps.subList(0, splitAt).toList()
        val secondWps = wps.subList(splitAt, wps.size).toList()
        val firstTimes = if (times.size >= wps.size) times.subList(0, splitAt).toList() else List(firstWps.size) { t.firstSeenMillis }
        val secondTimes = if (times.size >= wps.size) times.subList(splitAt, wps.size).toList() else List(secondWps.size) { t.lastSeenMillis }

        val firstCoord = firstWps.last()
        val firstCity = CityGazetteerData.cities.minByOrNull { GeoMath.distanceKm(it.center, firstCoord) }
        val firstHeading = if (firstWps.size >= 2) GeoMath.bearingDegrees(firstWps[firstWps.size - 2], firstWps.last()) else t.headingDegrees

        val secondCoord = secondWps.last()
        val secondCity = CityGazetteerData.cities.minByOrNull { GeoMath.distanceKm(it.center, secondCoord) }
        val secondHeading = if (secondWps.size >= 2) GeoMath.bearingDegrees(secondWps[secondWps.size - 2], secondWps.last()) else t.headingDegrees

        val firstTrack = t.copy(
            coordinate = firstCoord,
            cityId = firstCity?.id ?: t.cityId,
            raionId = firstCity?.raionId ?: t.raionId,
            oblastId = firstCity?.oblastId ?: t.oblastId,
            locationLabel = firstCity?.nameUk ?: t.locationLabel,
            waypoints = firstWps,
            waypointLabels = listOfNotNull(firstCity?.nameUk).ifEmpty { listOf(t.locationLabel) },
            waypointTimestampsMillis = firstTimes,
            lastSeenMillis = firstTimes.lastOrNull() ?: t.firstSeenMillis,
            headingDegrees = firstHeading,
            sourceKind = TargetSourceKind.ADMIN_HUMAN
        )
        val secondTrack = t.copy(
            id = "${t.id}_split_$createdAtMillis",
            coordinate = secondCoord,
            cityId = secondCity?.id ?: t.cityId,
            raionId = secondCity?.raionId ?: t.raionId,
            oblastId = secondCity?.oblastId ?: t.oblastId,
            locationLabel = secondCity?.nameUk ?: t.locationLabel,
            waypoints = secondWps,
            waypointLabels = listOfNotNull(secondCity?.nameUk).ifEmpty { listOf(t.locationLabel) },
            waypointTimestampsMillis = secondTimes,
            firstSeenMillis = secondTimes.firstOrNull() ?: t.lastSeenMillis,
            lastSeenMillis = secondTimes.lastOrNull() ?: t.lastSeenMillis,
            headingDegrees = secondHeading,
            sourceKind = TargetSourceKind.ADMIN_HUMAN
        )
        return firstTrack to secondTrack
    }

    fun threatToAlertState(threat: ThreatType?): RegionAlertState = when (threat) {
        ThreatType.BALLISTIC,
        ThreatType.CRUISE_MISSILE,
        ThreatType.AIR_ALERT,
        ThreatType.CAB_GLIDE_BOMB,
        ThreatType.AVIATION -> RegionAlertState.CRITICAL
        ThreatType.UAV,
        ThreatType.REACTIVE_UAV,
        ThreatType.HELICOPTER -> RegionAlertState.WARNING
        ThreatType.RECON_DRONE -> RegionAlertState.WATCH
        else -> RegionAlertState.CLEAR
    }

    fun resolveHomeCoordinate(home: com.example.data.model.HomeLocation): LatLon? {
        if (!home.isConfigured) return null
        return home.cityId?.let { CityGazetteerData.findCityById(it)?.center }
            ?: home.raionId?.let { RaionBoundariesData.findRaionById(it)?.center }
            ?: home.oblastId?.let { OblastPolygonsData.findOblastById(it)?.center }
    }

    fun computePredictedDestinations(
        coord: LatLon,
        headingDeg: Float?,
        speedKmh: Int,
        explicitDest: String?,
        currentCityId: String?
    ): List<String> {
        val out = LinkedHashSet<String>(3)
        if (!explicitDest.isNullOrBlank()) {
            out.add(explicitDest)
        }
        if (headingDeg != null) {
            val maxRange = if (speedKmh >= 700) 260.0 else 135.0
            CityGazetteerData.cities
                .asSequence()
                .filter { it.id != currentCityId }
                .mapNotNull { city ->
                    val dist = GeoMath.distanceKm(coord, city.center)
                    if (dist !in 6.0..maxRange) return@mapNotNull null
                    val brng = GeoMath.bearingDegrees(coord, city.center)
                    val diff = GeoMath.angularDifferenceDegrees(headingDeg, brng)
                    if (diff > 24f) return@mapNotNull null
                    Triple(city.nameUk, dist, city.tier.ordinal)
                }
                .sortedWith(compareBy<Triple<String, Double, Int>> { it.third }.thenBy { it.second })
                .take(3)
                .forEach { out.add(it.first) }
        }
        return out.toList().take(3)
    }

    fun evaluateHomeRelevance(
        target: RadarTarget,
        home: com.example.data.model.HomeLocation,
        customRadiusKm: Int = 35
    ): com.example.data.model.HomeRelevance {
        if (!home.isConfigured) {
            return com.example.data.model.HomeRelevance(isRelevant = true, isDirectHit = false)
        }
        val homeCity = home.cityId?.let { CityGazetteerData.findCityById(it) }
        val homeRaion = home.raionId?.let { RaionBoundariesData.findRaionById(it) }
        val homeCoord = resolveHomeCoordinate(home)

        val wholeKyivHome = home.cityId == "kyiv" || home.raionId == "r_kyiv_city" ||
            (home.oblastId == "kyiv_city" && home.raionId == null && home.cityId == null)
        val matchesCity = home.cityId != null && target.cityId == home.cityId
        val matchesRaion = home.raionId != null && home.raionId != "r_kyiv_city" && target.raionId == home.raionId
        val matchesWholeKyiv = wholeKyivHome && target.oblastId == "kyiv_city"
        val matchesOblastDirect = home.raionId == null && home.cityId == null &&
            home.oblastId != null && target.oblastId == home.oblastId
        val ballisticSameOblast = target.threatType == ThreatType.BALLISTIC &&
            home.oblastId != null && target.oblastId == home.oblastId

        if (matchesCity || matchesRaion || matchesWholeKyiv || matchesOblastDirect || ballisticSameOblast) {
            return com.example.data.model.HomeRelevance(
                isRelevant = true,
                isDirectHit = true,
                etaMinutes = 0,
                reasonRu = "У вашому секторі"
            )
        }

        val matchesDestCity = target.destinationLabel != null && homeCity != null &&
            (target.destinationLabel.equals(homeCity.nameUk, ignoreCase = true) ||
                target.destinationLabel.equals(homeCity.nameRu, ignoreCase = true))
        val matchesDestRaion = target.destinationLabel != null && homeRaion != null &&
            (homeRaion.nameUk.contains(target.destinationLabel, ignoreCase = true) ||
                homeRaion.nameRu.contains(target.destinationLabel, ignoreCase = true))
        val waypointNearHome = homeCoord != null && target.waypoints.any { wp ->
            GeoMath.distanceKm(wp, homeCoord) <= minOf(28.0, customRadiusKm.toDouble())
        }

        if (matchesDestCity || matchesDestRaion || waypointNearHome) {
            val distKm = homeCoord?.let { GeoMath.distanceKm(target.coordinate, it) } ?: 50.0
            val speed = target.calculatedSpeedKmh.coerceAtLeast(120)
            val eta = ((distKm / speed) * 60.0).roundToInt().coerceAtLeast(1)
            return com.example.data.model.HomeRelevance(
                isRelevant = true,
                isDirectHit = false,
                etaMinutes = eta,
                reasonRu = "Курс на вас (~$eta хв)"
            )
        }

        val heading = target.headingDegrees
        val speed = target.calculatedSpeedKmh
        if (homeCoord != null && heading != null && speed > 0) {
            val distKm = GeoMath.distanceKm(target.coordinate, homeCoord)
            val maxRangeKm = if (speed >= 700) 420.0 else 210.0
            if (distKm <= maxRangeKm) {
                val bearing = GeoMath.bearingDegrees(target.coordinate, homeCoord)
                val diff = GeoMath.angularDifferenceDegrees(heading, bearing)
                if (diff <= 28f) {
                    val eta = ((distKm / speed) * 60.0).roundToInt().coerceAtLeast(1)
                    return com.example.data.model.HomeRelevance(
                        isRelevant = true,
                        isDirectHit = false,
                        etaMinutes = eta,
                        reasonRu = "Вектор на ваш сектор (~$eta хв)"
                    )
                }
            }
        }

        if (homeCoord != null && GeoMath.distanceKm(target.coordinate, homeCoord) <= customRadiusKm.toDouble()) {
            val spd = target.calculatedSpeedKmh.coerceAtLeast(120)
            val distKm = GeoMath.distanceKm(target.coordinate, homeCoord)
            val eta = ((distKm / spd) * 60.0).roundToInt().coerceAtLeast(1)
            return com.example.data.model.HomeRelevance(
                isRelevant = true,
                isDirectHit = false,
                etaMinutes = eta,
                reasonRu = "В радіусі $customRadiusKm км (${distKm.roundToInt()} км)"
            )
        }

        return com.example.data.model.HomeRelevance(
            isRelevant = false,
            isDirectHit = false,
            etaMinutes = null,
            reasonRu = "Поза вашим сектором"
        )
    }

    fun isMessageRelevantToHome(
        msg: ParsedTelegramMessage,
        home: com.example.data.model.HomeLocation
    ): Boolean {
        if (!home.isConfigured) return true
        if (home.cityId != null && (msg.cityId == home.cityId || msg.targetCityId == home.cityId)) return true
        if (home.raionId != null && home.raionId != "r_kyiv_city" &&
            (msg.raionId == home.raionId || home.raionId in msg.mentionedRaionIds)
        ) return true

        val wholeKyivHome = (home.cityId == "kyiv" || home.raionId == "r_kyiv_city") &&
            (msg.oblastId == "kyiv_city" || "kyiv_city" in msg.mentionedOblastIds)
        if (wholeKyivHome) return true

        val onlyOblastConfigured = home.cityId == null && home.raionId == null
        val isWholeOblastMsg = msg.mentionedRaionIds.isEmpty() &&
            (msg.threatType == ThreatType.AIR_ALERT || msg.isAirAlertNotice || msg.threatType == ThreatType.ALL_CLEAR)
        val isBallisticInOblast = msg.threatType == ThreatType.BALLISTIC &&
            home.oblastId != null &&
            (msg.oblastId == home.oblastId || home.oblastId in msg.mentionedOblastIds)

        if ((onlyOblastConfigured || isWholeOblastMsg || isBallisticInOblast) &&
            home.oblastId != null &&
            (msg.oblastId == home.oblastId || home.oblastId in msg.mentionedOblastIds)
        ) {
            return true
        }

        val homeCoord = resolveHomeCoordinate(home)
        val msgCoord = msg.coordinate
        val heading = msg.headingDegrees
        val speed = msg.threatType.estimatedSpeedKmh
        if (homeCoord != null && msg.routePoints.any { GeoMath.distanceKm(it, homeCoord) <= 24.0 }) {
            return true
        }
        if (homeCoord != null && msgCoord != null) {
            val distKm = GeoMath.distanceKm(msgCoord, homeCoord)
            if (distKm <= 35.0 && msg.threatType != ThreatType.INFO) return true
            if (heading != null && speed > 0) {
                val maxRangeKm = if (speed >= 700) 420.0 else 210.0
                if (distKm <= maxRangeKm) {
                    val bearing = GeoMath.bearingDegrees(msgCoord, homeCoord)
                    if (GeoMath.angularDifferenceDegrees(heading, bearing) <= 28f) return true
                }
            }
        }
        return false
    }

    /**
     * Strict destination-city check: returns true ONLY if the user configured a Home City
     * AND the threat message explicitly states that destination city (e.g. "РБпЛА на Ірпінь").
     */
    fun matchesExplicitHomeCityDestination(
        target: RadarTarget,
        home: com.example.data.model.HomeLocation
    ): Boolean {
        val homeCityId = home.cityId ?: return false
        return target.targetCityId != null && target.targetCityId == homeCityId
    }
}
