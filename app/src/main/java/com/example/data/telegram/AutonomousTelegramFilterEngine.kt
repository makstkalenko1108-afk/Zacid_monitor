package com.example.data.telegram

import com.example.data.local.CachedPostEntity
import com.example.data.model.AutonomousFilterStats
import com.example.data.model.ParsedTelegramMessage
import com.example.data.model.RejectedMessageItem
import com.example.data.model.TelegramChannelInfo
import com.example.data.model.ThreatType

enum class FilterRejectionReason(val labelUk: String) {
    CHANNEL_DISABLED("Канал вимкнено"),
    NOISE_PROMO("Реклама / збір"),
    RETROSPECTIVE_SUMMARY("Підсумкове зведення"),
    NEWS_OR_AFTERMATH("Новина / Наслідки атаки"),
    NO_THREAT_KEYWORD("Немає ознак повітряної загрози"),
    NO_GEO_MATCH("Не знайдено прив'язки на карті")
}

data class FilterPostDecision(
    val accepted: Boolean,
    val rejectionReason: FilterRejectionReason? = null,
    val segments: List<ParsedTelegramMessage> = emptyList(),
    val matchedKeywords: List<String> = emptyList(),
    val unlocatedCandidates: List<ParsedTelegramMessage> = emptyList(),
    val bestRejectedCandidate: ParsedTelegramMessage? = null
)

data class AutonomousFilterBatchResult(
    val parsedMessages: List<ParsedTelegramMessage>,
    val stats: AutonomousFilterStats,
    val needsReviewCandidates: List<ParsedTelegramMessage> = emptyList(),
    val rejectedMessages: List<RejectedMessageItem> = emptyList()
)

/**
 * Модуль автономної фільтрації, очищення від інформаційного шуму та розбору
 * цілей із популярних публічних Telegram-каналів моніторингу.
 */
object AutonomousTelegramFilterEngine {

    private val footerNoiseLineRegex = Regex(
        """^(?:👉|📲|🔗|📢|✅|☑️)?\s*(?:підписат|подписат|надіслати\s+новин|прислать\s+новост|запропонуват|підтримат|долучайт|читайте\s+також|єтривога\s*\|.*|t\.me/|https?://t\.me/|https?://linktr\.ee/|@zaxidmonitoring\b|@ukrainealarmsignal\b|@etryvoga\b).*$""",
        RegexOption.IGNORE_CASE
    )

    private val promoTokens = listOf(
        "збір на", "сбор на", "монобанк", "банку", "донат", "реквізит",
        "реквизит", "номер картк", "розіграш", "розыгрыш", "промокод",
        "реклам", "ваканс", "купити", "знижк", "кешбек", "казино", "ставк"
    )

    private val retrospectiveSummaryTokens = listOf(
        "було збито", "было сбито", "за минулу добу", "за прошлые сутки",
        "сьогодні вночі", "сегодня ночью", "минулої ночі", "прошлой ночью",
        "вчора", "вчера", "підсумки", "итоги", "загалом знищено", "всього збито",
        "силами ппо збито", "силами пво сбито", "повітряні сили збили",
        "повітряні сили знищили", "звіт ппо", "отчет пво"
    )

    private val retrospectivePluralCountRegex = Regex(
        """(?:збито|знищено|сбито|уничтожено|подавлено)\s+\d{2,}\s*(?:бпла|шахед|шахід|дрон|ракет|ціл|цел)|(?:із|из)\s+\d+\s+(?:бпла|шахед|ракет)""",
        RegexOption.IGNORE_CASE
    )

    private val newsAftermathTokens = listOf(
        "загинул", "загиблих", "загинув", "загинула", "погиб", "постраждал", "пострадавш",
        "поранен", "ранен", "травмован", "жертв", "руйнуван", "зруйнован", "разрушен",
        "пошкоджен", "поврежден", "ушкоджен", "рятувальник", "спасател", "дснс", "гсчс",
        "пожеж", "пожар", "наслідк", "последств", "ліквідац", "ликвидац",
        "після удару", "после удара", "після атаки", "после атаки",
        "через балістичн", "через ракетн", "через атаку", "через удар",
        "внаслідок удар", "внаслідок атак", "в результате удар", "в результате атак",
        "повідомив", "повідомляє", "сообщил", "сообщает", "мер міста", "голова ова", "начальник ова"
    )

    private val strictLiveFlightTokens = listOf(
        "курс", "курсом", "летит", "летять", "прямує", "прямують", "наближа",
        "в повітрі", "в воздухе", "пуск ", "пуски ", "зліт ", "взлет ",
        "у бік", "в сторону", "напрямок на", "направление на", "->", "→"
    )

    private val liveTakedownTokens = listOf(
        "збили", "збито", "сбили", "сбито", "мінус", "минус",
        "знищено", "уничтожено", "подавлено реб", "приземлили",
        "локаційно втрачен", "локационно потерян"
    )

    private val liveFallingTokens = listOf(
        "падає", "падает", "падають", "падают", "знижується", "снижается"
    )

    private val livePvoTokens = listOf(
        "працює ппо", "работает пво", "відпрацювала ппо", "відпрацювало ппо", "робота ппо"
    )

    private val liveExplosionTokens = listOf(
        "вибух", "вибухи", "взрыв", "взрывы", "приліт", "прильот", "прильоти", "прилет",
        "влучання", "попадание"
    )

    private val liveThreatActionTokens = listOf(
        "курс", "рух", "летит", "летять", "прямує", "прямують", "наближа",
        "фіксує", "фіксують", "фиксирует", "зараз", "сейчас", "наразі",
        "нові груп", "новые групп", "повторн", "тривога", "тревога",
        "відбій", "отбой", "підвищена небезпека", "потенційна загроза",
        "ракетна небезпека", "ракетная опасность", "артобстріл", "артобстрел",
        "в укриття", "в укрытие", "загроза", "угроза", "пуск", "в повітрі",
        "в воздухе", "напрямок", "направление", "у бік", "в сторону", "над ",
        "в районі", "в районе", "біля ", "возле ", "->", "→"
    )

    private val bulletPrefixRegex = Regex(
        """^\s*(?:[•▪▪️▫🔸🔹⚡️⚡❗️❗🚀🛸✈️🔴🟢🟡🟠🔵⚪⚠️🚨📢📍💥🎯🛡️🔔⏱️⏰📌➤▶\-—*]+\s*)*(?:\[?\d{1,2}:\d{2}\]?\s*[-–—|]?\s*)?(?:[•▪▪️▫🔸🔹⚡️⚡❗️❗🚀🛸✈️🔴🟢🟡🟠🔵⚪⚠️🚨📢📍💥🎯🛡️🔔⏱️⏰📌➤▶\-—*]+\s*)*"""
    )

    private val headerContextTokens = listOf(
        "рбпла", "бпла", "реактивн", "високошвидкісн", "швидкісн",
        "шахед", "шахід", "ракет", "крилат", "балістик", "баліст",
        "каб", "тривог", "тревог", "відбій", "отбой", "небезпек", "опасност",
        "загроз", "угроз", "міг-31", "розвід", "артобстріл"
    )

    /**
     * Високопріоритетні популярні канали українського моніторингу повітряної обстановки.
     */
    val popularChannelUsernames: Set<String> = setOf(
        "zaxidmonitoring"
    )

    fun isPopularChannel(username: String): Boolean {
        val clean = username.lowercase().removePrefix("@").trim()
        return clean in popularChannelUsernames
    }

    fun isBatchRetrospectiveSummary(lower: String): Boolean {
        if (retrospectiveSummaryTokens.any { lower.contains(it) }) return true
        if (retrospectivePluralCountRegex.containsMatchIn(lower)) return true
        return false
    }

    fun isNewsOrAftermathReport(lower: String): Boolean {
        val hasAftermathSignal = newsAftermathTokens.any { lower.contains(it) }
        if (!hasAftermathSignal) return false
        val hasStrictLiveFlight = strictLiveFlightTokens.any { lower.contains(it) }
        val hasExplicitActiveAlert = lower.contains("повітряна тривога") ||
            lower.contains("воздушная тревога") ||
            lower.contains("оголошено тривогу") ||
            lower.contains("нова ціль") ||
            lower.contains("повторна тривога")
        return !hasStrictLiveFlight && !hasExplicitActiveAlert
    }

    fun isLiveTakedownText(lower: String): Boolean {
        if (isBatchRetrospectiveSummary(lower) || isNewsOrAftermathReport(lower)) return false
        return liveTakedownTokens.any { lower.contains(it) }
    }

    fun isLiveTacticalSignalText(lower: String): Boolean {
        if (isBatchRetrospectiveSummary(lower) || isNewsOrAftermathReport(lower)) return false
        return liveFallingTokens.any { lower.contains(it) } ||
            livePvoTokens.any { lower.contains(it) } ||
            liveExplosionTokens.any { lower.contains(it) }
    }

    private val forwardedTokens = listOf(
        "forwarded from", "переслано от", "переслано від", "архів за", "архив за", "учора о ", "вчора о "
    )
    private const val MAX_LIVE_TARGET_POST_AGE_MS = 45 * 60_000L

    fun processBatch(
        posts: List<CachedPostEntity>,
        channels: List<TelegramChannelInfo>,
        referenceNowMillis: Long? = null
    ): AutonomousFilterBatchResult {
        val nowMillis = referenceNowMillis
            ?: posts.maxOfOrNull { it.timestampMillis }
            ?: System.currentTimeMillis()
        val channelMap = channels.associateBy { it.username.lowercase() }
        val parsedMessages = mutableListOf<ParsedTelegramMessage>()
        val needsReviewCandidates = mutableListOf<ParsedTelegramMessage>()
        val rejectedMessages = mutableListOf<RejectedMessageItem>()
        val keywordCounts = mutableMapOf<String, Int>()
        var filteredNoiseCount = 0
        var splitClausesCount = 0
        var scannedCount = 0

        // Process chronologically so reply-to links and logical non-reply follow-ups resolve parent context reliably
        val chronologicalPosts = posts.sortedBy { it.timestampMillis }
        val parsedByPostId = HashMap<String, ParsedTelegramMessage>(chronologicalPosts.size)
        val latestActiveThreatByChannel = HashMap<String, ParsedTelegramMessage>()

        for (post in chronologicalPosts) {
            val ch = channelMap[post.channelUsername.lowercase()]
            if (ch != null && !ch.isEnabled) continue
            scannedCount++

            val chKey = post.channelUsername.lowercase().trim()
            val replyKey = post.replyToPostId?.lowercase()?.trim()
            val replyParent = replyKey?.let { parsedByPostId[it] }

            val cleanedPreview = stripChannelFooters(post.rawText)
            val previewLower = cleanedPreview.lowercase()
            val isAuthAlertChannel = chKey == "zaxidmonitoring"
            val isForwardedOld = forwardedTokens.any { previewLower.contains(it) }
            val isTooOldForTarget = !isAuthAlertChannel &&
                (nowMillis - post.timestampMillis) > MAX_LIVE_TARGET_POST_AGE_MS &&
                !previewLower.contains("відбій") &&
                !previewLower.contains("отбой") &&
                !previewLower.contains("тривог")
            if (isForwardedOld || isTooOldForTarget) {
                filteredNoiseCount++
                continue
            }

            val isExplicitClear = previewLower.contains("відбій") || previewLower.contains("отбой")
            val isTakedown = isLiveTakedownText(previewLower)
            val isTacticalSignal = isLiveTacticalSignalText(previewLower)
            val recentSameChannel = latestActiveThreatByChannel[chKey]?.takeIf { prev ->
                (post.timestampMillis - prev.timestampMillis) in 0L..360_000L
            }

            // Logical non-reply continuation: e.g. "Київ РБпЛА" followed shortly by "Троєщина", "Падає" or "Збили"
            val logicalFollowUp = if (
                replyParent == null &&
                recentSameChannel != null &&
                !isExplicitClear &&
                !promoTokens.any { previewLower.contains(it) } &&
                !isBatchRetrospectiveSummary(previewLower) &&
                cleanedPreview.length <= 72 &&
                (isTakedown || isTacticalSignal || TargetGeoParser.containsAnyGeoEntity(cleanedPreview))
            ) {
                recentSameChannel
            } else {
                null
            }

            val contextParent = replyParent ?: logicalFollowUp

            val decision = filterAndParsePost(
                id = post.id,
                channelUsername = post.channelUsername,
                channelTitle = ch?.title ?: post.channelTitle,
                regionHint = ch?.regionHint ?: contextParent?.oblastId,
                rawText = post.rawText,
                timestampMillis = post.timestampMillis,
                isSimulated = false,
                replyToPostId = post.replyToPostId,
                inheritedThreatType = contextParent?.threatType,
                inheritedReactiveUav = contextParent?.isReactiveUav == true,
                inheritedHighSpeed = contextParent?.isHighSpeed == true,
                inheritedCoordinate = contextParent?.coordinate,
                inheritedOblastId = contextParent?.oblastId,
                inheritedRaionId = contextParent?.raionId,
                inheritedCityId = contextParent?.cityId,
                inheritedCityName = contextParent?.cityNameRu
            )

            if (decision.unlocatedCandidates.isNotEmpty()) {
                needsReviewCandidates.addAll(decision.unlocatedCandidates)
            }

            if (decision.accepted && decision.segments.isNotEmpty()) {
                parsedMessages.addAll(decision.segments)
                val firstSeg = decision.segments.first()
                parsedByPostId[post.id.lowercase().trim()] = firstSeg
                val activeTargetSeg = decision.segments.lastOrNull { seg ->
                    !seg.isTakedownNotice &&
                        seg.threatType != ThreatType.INFO &&
                        seg.threatType != ThreatType.ALL_CLEAR &&
                        seg.threatType != ThreatType.AIR_ALERT &&
                        seg.coordinate != null
                }
                if (activeTargetSeg != null) {
                    latestActiveThreatByChannel[chKey] = activeTargetSeg
                }
                if (decision.segments.size > 1) {
                    splitClausesCount += decision.segments.size
                }
                for (kw in decision.matchedKeywords) {
                    keywordCounts[kw] = (keywordCounts[kw] ?: 0) + 1
                }
            } else {
                filteredNoiseCount++
                val reason = decision.rejectionReason ?: FilterRejectionReason.NO_THREAT_KEYWORD
                if (!isAuthAlertChannel && reason != FilterRejectionReason.CHANNEL_DISABLED) {
                    rejectedMessages.add(
                        RejectedMessageItem(
                            id = post.id,
                            channelUsername = post.channelUsername,
                            channelTitle = ch?.title ?: post.channelTitle,
                            rawText = cleanedPreview,
                            timestampMillis = post.timestampMillis,
                            reasonCode = reason.name,
                            reasonLabelUk = reason.labelUk,
                            parsedCandidate = decision.bestRejectedCandidate
                        )
                    )
                }
            }
        }

        val activePopular = channels.count { it.isEnabled && isPopularChannel(it.username) }
        val topKeywords = keywordCounts.entries
            .sortedByDescending { it.value }
            .take(6)
            .map { it.key }

        return AutonomousFilterBatchResult(
            parsedMessages = parsedMessages.sortedByDescending { it.timestampMillis },
            stats = AutonomousFilterStats(
                scannedPostsCount = scannedCount,
                acceptedTargetsCount = parsedMessages.size,
                filteredNoiseCount = filteredNoiseCount,
                splitClausesCount = splitClausesCount,
                activePopularChannelsCount = activePopular,
                topMatchedKeywords = topKeywords
            ),
            needsReviewCandidates = needsReviewCandidates.sortedByDescending { it.timestampMillis },
            rejectedMessages = rejectedMessages
                .sortedByDescending { it.timestampMillis }
                .take(60)
        )
    }

    fun filterAndParsePost(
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
        inheritedCoordinate: com.example.data.geo.LatLon? = null,
        inheritedOblastId: String? = null,
        inheritedRaionId: String? = null,
        inheritedCityId: String? = null,
        inheritedCityName: String? = null
    ): FilterPostDecision {
        val cleanedText = stripChannelFooters(rawText)
        if (cleanedText.isBlank()) {
            return FilterPostDecision(accepted = false, rejectionReason = FilterRejectionReason.NO_THREAT_KEYWORD)
        }

        val lowerFull = cleanedText.lowercase()

        // 1. Відсіюємо збори, рекламу та промо без ознак активної повітряної загрози
        val hasLiveAction = liveThreatActionTokens.any { lowerFull.contains(it) } ||
            isLiveTakedownText(lowerFull) ||
            isLiveTacticalSignalText(lowerFull)
        val isPromo = promoTokens.any { lowerFull.contains(it) }
        if (isPromo && !hasLiveAction) {
            return FilterPostDecision(accepted = false, rejectionReason = FilterRejectionReason.NOISE_PROMO)
        }

        // 1b. Відсіюємо новини про наслідки / постраждалих / загиблих без активної цілі в повітрі
        if (isNewsOrAftermathReport(lowerFull)) {
            val candidate = TargetGeoParser.parseMessage(
                id = id,
                channelUsername = channelUsername,
                channelTitle = channelTitle,
                regionHint = regionHint,
                rawText = cleanedText,
                timestampMillis = timestampMillis,
                isSimulated = isSimulated,
                replyToPostId = replyToPostId
            )
            return FilterPostDecision(
                accepted = false,
                rejectionReason = FilterRejectionReason.NEWS_OR_AFTERMATH,
                bestRejectedCandidate = candidate
            )
        }

        // 2. Розбиваємо багаторядкові зведення на незалежні сегменти цілей (якщо їх кілька)
        val candidateClauses = extractActionableClauses(cleanedText)

        val acceptedSegments = mutableListOf<ParsedTelegramMessage>()
        val unlocatedCandidates = mutableListOf<ParsedTelegramMessage>()
        val collectedKeywords = LinkedHashSet<String>()
        var lastRejection: FilterRejectionReason? = null
        var lastRejectedParsed: ParsedTelegramMessage? = null

        candidateClauses.forEachIndexed { idx, clauseText ->
            val clauseLower = clauseText.lowercase()
            val clauseLiveAction = liveThreatActionTokens.any { clauseLower.contains(it) } ||
                isLiveTacticalSignalText(clauseLower)
            val isSummary = isBatchRetrospectiveSummary(clauseLower)
            val isNews = isNewsOrAftermathReport(clauseLower)
            val isLiveTakedown = isLiveTakedownText(clauseLower)
            val hasExplicitClear = clauseLower.contains("відбій") || clauseLower.contains("отбой")

            if (isNews) {
                lastRejection = FilterRejectionReason.NEWS_OR_AFTERMATH
                return@forEachIndexed
            }

            if (isSummary && !clauseLiveAction && !hasExplicitClear) {
                lastRejection = FilterRejectionReason.RETROSPECTIVE_SUMMARY
                return@forEachIndexed
            }

            val segId = if (candidateClauses.size == 1) id else "${id}_seg_$idx"
            val parsed = TargetGeoParser.parseMessage(
                id = segId,
                channelUsername = channelUsername,
                channelTitle = channelTitle,
                regionHint = regionHint,
                rawText = clauseText,
                timestampMillis = timestampMillis,
                isSimulated = isSimulated,
                replyToPostId = replyToPostId,
                inheritedThreatType = inheritedThreatType,
                inheritedReactiveUav = inheritedReactiveUav,
                inheritedHighSpeed = inheritedHighSpeed,
                isTakedownNotice = isLiveTakedown,
                inheritedCoordinate = inheritedCoordinate,
                inheritedOblastId = inheritedOblastId,
                inheritedRaionId = inheritedRaionId,
                inheritedCityId = inheritedCityId,
                inheritedCityName = inheritedCityName
            )

            val actionable = isActionableParsedMessage(parsed, clauseLower)
            if (actionable == null) {
                acceptedSegments.add(parsed)
                collectedKeywords.addAll(parsed.matchedKeywords)
            } else {
                lastRejection = actionable
                lastRejectedParsed = parsed
                if (actionable == FilterRejectionReason.NO_GEO_MATCH &&
                    !isSummary &&
                    !isPromo &&
                    (
                        (parsed.threatType != ThreatType.INFO &&
                            parsed.threatType != ThreatType.ALL_CLEAR &&
                            parsed.threatType != ThreatType.AIR_ALERT) ||
                            parsed.isFallingNotice ||
                            parsed.isExplosionOrImpact ||
                            parsed.isAirDefenseActive
                        )
                ) {
                    unlocatedCandidates.add(parsed)
                }
            }
        }

        if (acceptedSegments.isEmpty()) {
            return FilterPostDecision(
                accepted = false,
                rejectionReason = lastRejection ?: FilterRejectionReason.NO_THREAT_KEYWORD,
                unlocatedCandidates = unlocatedCandidates,
                bestRejectedCandidate = lastRejectedParsed
            )
        }

        return FilterPostDecision(
            accepted = true,
            segments = acceptedSegments,
            matchedKeywords = collectedKeywords.toList(),
            unlocatedCandidates = unlocatedCandidates
        )
    }

    private fun isActionableParsedMessage(
        parsed: ParsedTelegramMessage,
        clauseLower: String
    ): FilterRejectionReason? {
        if (parsed.isTakedownNotice || parsed.isFallingNotice || parsed.isAirDefenseActive || parsed.isExplosionOrImpact) {
            val hasContextOrGeo = parsed.replyToPostId != null ||
                parsed.coordinate != null ||
                parsed.oblastId != null ||
                parsed.raionId != null
            return if (hasContextOrGeo) null else FilterRejectionReason.NO_GEO_MATCH
        }

        // Allow course/location updates without repeated weapon keywords to reach track fusion
        val isCourseTrackUpdate = parsed.threatType == ThreatType.INFO &&
            parsed.coordinate != null &&
            (parsed.targetCityId != null || parsed.headingDegrees != null || parsed.routePoints.size >= 2)
        if (parsed.threatType == ThreatType.INFO && !isCourseTrackUpdate) {
            return FilterRejectionReason.NO_THREAT_KEYWORD
        }
        // ALL_CLEAR або AIR_ALERT приймаємо, якщо є хоча б область/район/місто
        val hasGeo = parsed.coordinate != null ||
            parsed.launchOriginCoord != null ||
            parsed.oblastId != null ||
            parsed.raionId != null ||
            parsed.mentionedOblastIds.isNotEmpty() ||
            parsed.mentionedRaionIds.isNotEmpty()

        if (!hasGeo && parsed.threatType != ThreatType.AVIATION) {
            return FilterRejectionReason.NO_GEO_MATCH
        }

        if (isBatchRetrospectiveSummary(clauseLower) &&
            !liveThreatActionTokens.any { clauseLower.contains(it) } &&
            parsed.threatType != ThreatType.ALL_CLEAR
        ) {
            return FilterRejectionReason.RETROSPECTIVE_SUMMARY
        }

        return null
    }

    private fun stripChannelFooters(rawText: String): String {
        val keptLines = rawText.lines()
            .map { it.trim() }
            .filter { line -> line.isNotBlank() && !footerNoiseLineRegex.matches(line) }
        return keptLines.joinToString("\n").trim()
    }

    /**
     * Виділяє незалежні рядки / пункти повідомлення. Якщо пост однорядковий або
     * без списку загроз, повертає єдиний блок, щоб зберегти маршрут по точках.
     */
    private fun extractActionableClauses(cleanedText: String): List<String> {
        val lines = cleanedText.lines()
            .map { bulletPrefixRegex.replace(it, "").trim() }
            .filter { it.length >= 4 }

        if (lines.size <= 1) {
            val semiParts = cleanedText.split(';')
                .map { bulletPrefixRegex.replace(it, "").trim() }
                .filter { it.length >= 6 }
            val independentSemi = semiParts.count { hasThreatOrAlertToken(it.lowercase()) }
            return if (semiParts.size > 1 && independentSemi >= 2) semiParts else listOf(cleanedText)
        }

        val firstLine = lines.first()
        val firstLower = firstLine.lowercase()
        val firstHasHeaderToken = headerContextTokens.any { firstLower.contains(it) }
        val firstLooksLikeHeader = firstHasHeaderToken && (
            firstLine.endsWith(":") ||
                (firstLine.length <= 48 && !TargetGeoParser.containsAnyGeoEntity(firstLine))
            )

        val headerPrefix = if (firstLooksLikeHeader) {
            firstLine.removeSuffix(":").trim()
        } else {
            null
        }

        val bodyLines = if (headerPrefix != null) lines.drop(1) else lines
        if (bodyLines.isEmpty()) return listOf(cleanedText)

        if (headerPrefix != null) {
            return bodyLines.map { line ->
                val lLower = line.lowercase()
                if (!hasThreatOrAlertToken(lLower)) "$headerPrefix: $line" else line
            }
        }

        // Без загального заголовка об'єднуємо рядки-продовження та деталі типу загрози без географії з попереднім пунктом
        val merged = mutableListOf<String>()
        for (line in bodyLines) {
            val lLower = line.lowercase()
            val hasGeo = TargetGeoParser.containsAnyGeoEntity(line)
            val isStandaloneAviation = lLower.contains("міг-31") || lLower.contains("ту-95") || lLower.contains("ту-22")
            if (merged.isNotEmpty() && (!hasThreatOrAlertToken(lLower) || (!hasGeo && !isStandaloneAviation))) {
                merged[merged.lastIndex] = "${merged.last()} $line"
            } else {
                merged.add(line)
            }
        }
        return if (merged.isEmpty()) listOf(cleanedText) else merged
    }

    private fun hasThreatOrAlertToken(lower: String): Boolean {
        return headerContextTokens.any { lower.contains(it) } ||
            lower.contains("відбій") ||
            lower.contains("отбой") ||
            lower.contains("чисто") ||
            lower.contains("авіац") ||
            lower.contains("авиац") ||
            lower.contains("дрон") ||
            lower.contains("мопед") ||
            lower.contains("герань") ||
            lower.contains("зліт") ||
            lower.contains("взлет") ||
            lower.contains("загроза") ||
            lower.contains("угроза") ||
            lower.contains("небезпек") ||
            lower.contains("опасност") ||
            lower.contains("обстріл") ||
            lower.contains("обстрел") ||
            lower.contains("попереджен") ||
            isLiveTacticalSignalText(lower) ||
            isLiveTakedownText(lower)
    }
}
