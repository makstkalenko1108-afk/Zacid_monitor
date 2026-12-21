package com.example.ai

import android.util.Log
import com.example.data.geo.CityGazetteerData
import com.example.data.geo.GeoMath
import com.example.data.model.AnalyticsSnapshot
import com.example.data.model.RadarTarget
import com.example.data.model.ThreatType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class AiParsedMessageSuggestion(
    val cityId: String?,
    val cityNameUk: String?,
    val destinationNameUk: String?,
    val threatType: ThreatType,
    val confidenceReason: String,
    val suggestedTrackId: String? = null
)

data class AiMergeSuggestion(
    val primaryTrackId: String,
    val secondaryTrackId: String,
    val title: String,
    val reason: String
)

sealed interface AiTextUiState {
    data object Idle : AiTextUiState
    data object Loading : AiTextUiState
    data class Streaming(val text: String) : AiTextUiState
    data class Success(val text: String) : AiTextUiState
    data class Error(val message: String) : AiTextUiState
}

object AiRadarAssistant {
    private const val TAG = "AiRadarAssistant"
    private const val PRIMARY_MODEL = "gemini-4-hydrogen"
    private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L

    private val transientHttpRegex = Regex("\\b(?:429|503|504)\\b")
    private val nonTransientHttpRegex = Regex("\\b(?:400|401|403)\\b")
    private val transientPhrases = listOf(
        "unavailable", "overloaded", "high demand", "resource exhausted",
        "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
    )

    private val parseSchema = Schema.obj(
        properties = mapOf(
            "cityName" to Schema.string(description = "Primary Ukrainian settlement name mentioned or inferred", nullable = true),
            "destinationName" to Schema.string(description = "Target/heading city name if present", nullable = true),
            "threatType" to Schema.enumeration(
                values = listOf("UAV", "CRUISE_MISSILE", "BALLISTIC", "CAB_GLIDE_BOMB", "RECON_DRONE", "AVIATION", "INFO"),
                description = "Threat classification"
            ),
            "attachTrackId" to Schema.string(description = "ID of best matching active track if this continues it", nullable = true),
            "reason" to Schema.string(description = "Brief explanation in Ukrainian")
        ),
        optionalProperties = listOf("cityName", "destinationName", "attachTrackId")
    )

    private val mergeSchema = Schema.obj(
        properties = mapOf(
            "shouldMerge" to Schema.boolean(description = "True if two active tracks likely describe the same physical target"),
            "primaryId" to Schema.string(description = "First track id"),
            "secondaryId" to Schema.string(description = "Second track id"),
            "reason" to Schema.string(description = "Concise Ukrainian explanation")
        )
    )

    private val forecastSchema = Schema.obj(
        properties = mapOf(
            "destinations" to Schema.array(
                items = Schema.string(),
                description = "Up to 3 realistic Ukrainian towns ahead along the flight corridor"
            ),
            "rationale" to Schema.string(description = "Brief trajectory rationale in Ukrainian")
        )
    )

    private fun buildTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private fun buildJsonModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val primaryTextModel by lazy { buildTextModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackTextModel by lazy { buildTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private val primaryParseModel by lazy { buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, parseSchema) }
    private val fallbackParseModel by lazy { buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, parseSchema) }

    private val primaryMergeModel by lazy { buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, mergeSchema) }
    private val fallbackMergeModel by lazy { buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, mergeSchema) }

    private val primaryForecastModel by lazy { buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, forecastSchema) }
    private val fallbackForecastModel by lazy { buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, forecastSchema) }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || nonTransientHttpRegex.containsMatchIn(msg)) return false
            return transientHttpRegex.containsMatchIn(msg) || transientPhrases.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI timed out after ${PRIMARY_TIMEOUT_MS}ms; switching to fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary AI hit transient failure; switching to fallback", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun streamNightSummary(snapshot: AnalyticsSnapshot): Flow<AiTextUiState> = flow {
        emit(AiTextUiState.Loading)
        val topOblastsStr = snapshot.dailySummary.topOblasts
            .joinToString(", ") { "${it.first}: ${it.second}" }
            .ifBlank { "дані накопичуються" }
        val topRaionsStr = snapshot.topRaions.take(5)
            .joinToString(", ") { "${it.raionName} (${it.totalHits})" }
            .ifBlank { "не зафіксовано" }
        val countsByTypeStr = snapshot.dailySummary.countsByType.entries
            .joinToString(", ") { "${it.key.labelRu}: ${it.value}" }
            .ifBlank { "0" }
        val prompt = """
            Ти аналітик моніторингу повітряної обстановки в Україні. Напиши коротке, чітке, спокійне зведення українською мовою (4-6 речень, без паніки та вигадок, строго на основі цифр нижче):
            - Всього цілей за 24 год: ${snapshot.dailySummary.totalDetections}
            - Розподіл за типами: $countsByTypeStr
            - Збито: ${snapshot.dailySummary.downedCount}, робота ППО: ${snapshot.dailySummary.pvoWorkCount}, вибухи/падіння: ${snapshot.dailySummary.explosionCount}
            - Ніч (00:00-06:00) сьогодні: ${snapshot.dailySummary.nightTodayCount}, минулої ночі: ${snapshot.dailySummary.nightPrevCount}
            - Найактивніші області: $topOblastsStr
            - Топ районів за 7 днів: $topRaionsStr
        """.trimIndent()

        try {
            val fullText = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        emit(AiTextUiState.Streaming(buffer.toString()))
                    }
                }
                buffer.toString()
            }
            if (fullText.isNotBlank()) {
                emit(AiTextUiState.Success(fullText.trim()))
            } else {
                emit(AiTextUiState.Error("Модель повернула порожнє зведення."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Night summary AI timed out", e)
            emit(AiTextUiState.Error("Перевищено час очікування ІІ. Спробуйте ще раз."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Night summary AI failed", e)
            emit(AiTextUiState.Error(e.localizedMessage ?: "Помилка формування ІІ-зведення."))
        }
    }

    suspend fun parseAmbiguousMessage(
        rawText: String,
        activeTracks: List<RadarTarget>
    ): Result<AiParsedMessageSuggestion> = runCatching {
        val tracksContext = activeTracks.take(12).joinToString("\n") { t ->
            "${t.id} | ${t.threatType.name} | ${t.locationLabel} | курс ${t.headingDegrees?.toInt() ?: -1}°"
        }.ifBlank { "немає активних треків" }

        val prompt = """
            Проаналізуй неоднозначне повідомлення моніторингу повітряних загроз в Україні та витягни населений пункт, напрямок, тип загрози і (якщо доречно) ID активного треку для прив'язки.
            Повідомлення: "$rawText"
            Активні треки:
            $tracksContext
        """.trimIndent()

        val jsonStr = runWithFallback(primaryParseModel, fallbackParseModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (jsonStr.isBlank()) throw IllegalStateException("Порожня відповідь моделі")
        val obj = JSONObject(jsonStr)
        val rawCity = obj.optString("cityName").takeIf { it.isNotBlank() && it != "null" }
        val rawDest = obj.optString("destinationName").takeIf { it.isNotBlank() && it != "null" }
        val matchedCity = rawCity?.let { matchCityFromGazetteer(it) }
        val matchedDest = rawDest?.let { matchCityFromGazetteer(it) }
        val rawThreat = obj.optString("threatType")
        val threat = enumValues<ThreatType>().firstOrNull { it.name == rawThreat } ?: ThreatType.UAV
        val suggestedTrack = obj.optString("attachTrackId")
            .takeIf { id -> id.isNotBlank() && id != "null" && activeTracks.any { it.id == id } }
        val reason = obj.optString("reason").ifBlank { "Проаналізовано за допомогою ІІ" }

        AiParsedMessageSuggestion(
            cityId = matchedCity?.id,
            cityNameUk = matchedCity?.nameUk ?: rawCity,
            destinationNameUk = matchedDest?.nameUk ?: rawDest,
            threatType = threat,
            confidenceReason = reason,
            suggestedTrackId = suggestedTrack
        )
    }

    suspend fun evaluateMergeCandidate(activeTracks: List<RadarTarget>): Result<AiMergeSuggestion?> {
        if (activeTracks.size < 2) return Result.success(null)
        // Find closest compatible pair by type & spatial proximity first
        var bestPair: Pair<RadarTarget, RadarTarget>? = null
        var bestDist = Double.MAX_VALUE
        for (i in activeTracks.indices) {
            for (j in i + 1 until activeTracks.size) {
                val a = activeTracks[i]
                val b = activeTracks[j]
                if (a.threatType != b.threatType || a.isDowned || b.isDowned) continue
                val d = GeoMath.distanceKm(a.coordinate, b.coordinate)
                if (d in 1.5..48.0 && d < bestDist) {
                    bestDist = d
                    bestPair = a to b
                }
            }
        }
        val (a, b) = bestPair ?: return Result.success(null)

        return runCatching {
            val prompt = """
                Чи схоже, що ці два треки описують одну й ту саму фізичну ціль?
                Трек 1 (${a.id}): ${a.threatType.labelRu}, поблизу ${a.locationLabel}, курс ${a.headingDegrees?.toInt() ?: -1}°, швидкість ${a.calculatedSpeedKmh} км/год, канали ${a.corroboratingChannels.joinToString()}.
                Трек 2 (${b.id}): ${b.threatType.labelRu}, поблизу ${b.locationLabel}, курс ${b.headingDegrees?.toInt() ?: -1}°, швидкість ${b.calculatedSpeedKmh} км/год, канали ${b.corroboratingChannels.joinToString()}.
                Відстань між останніми точками: ${bestDist.toInt()} км.
            """.trimIndent()
            val jsonStr = runWithFallback(primaryMergeModel, fallbackMergeModel) { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }
            if (jsonStr.isBlank()) return@runCatching null
            val obj = JSONObject(jsonStr)
            if (!obj.optBoolean("shouldMerge", false)) return@runCatching null
            AiMergeSuggestion(
                primaryTrackId = a.id,
                secondaryTrackId = b.id,
                title = "${a.locationLabel} + ${b.locationLabel} (${bestDist.toInt()} км)",
                reason = obj.optString("reason").ifBlank { "Спільний коридор та тип цілі" }
            )
        }
    }

    suspend fun forecastDestinations(target: RadarTarget): Result<List<String>> = runCatching {
        val nearbyAhead = CityGazetteerData.cities
            .asSequence()
            .filter { it.id != target.cityId }
            .map { it to GeoMath.distanceKm(target.coordinate, it.center) }
            .filter { it.second in 8.0..180.0 }
            .sortedBy { it.second }
            .take(18)
            .joinToString(", ") { "${it.first.nameUk} (${it.second.toInt()} км)" }

        val prompt = """
            Вибери до 3 найбільш імовірних українських міст попереду за маршрутом цілі, спираючись ЛИШЕ на перелік найближчих міст нижче.
            Ціль: ${target.threatType.labelRu}, зараз: ${target.locationLabel}, курс: ${target.headingDegrees?.toInt() ?: -1}°, швидкість: ${target.calculatedSpeedKmh} км/год, історія: ${target.passedLocationLabels.joinToString(" -> ")}.
            Кандидати попереду: $nearbyAhead
        """.trimIndent()

        val jsonStr = runWithFallback(primaryForecastModel, fallbackForecastModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (jsonStr.isBlank()) return@runCatching emptyList()
        val arr = JSONObject(jsonStr).optJSONArray("destinations") ?: return@runCatching emptyList()
        val verified = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val rawName = arr.optString(i)
            val matched = matchCityFromGazetteer(rawName)
            if (matched != null && matched.nameUk !in verified) {
                verified.add(matched.nameUk)
            }
        }
        verified.take(3)
    }

    private fun matchCityFromGazetteer(raw: String) = raw.trim().lowercase().let { clean ->
        if (clean.length < 2) null
        else CityGazetteerData.cities.firstOrNull { c ->
            c.nameUk.equals(clean, ignoreCase = true) ||
                c.nameRu.equals(clean, ignoreCase = true) ||
                c.aliases.any { it.equals(clean, ignoreCase = true) }
        }
    }
}
