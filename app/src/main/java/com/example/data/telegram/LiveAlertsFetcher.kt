package com.example.data.telegram

import com.example.data.geo.OblastPolygonsData
import com.example.data.geo.RaionBoundariesData
import com.example.data.model.LiveRegionAlert
import com.example.data.model.ThreatType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Fetches real-time official Ukrainian air-raid alert states (by district/raion and oblast)
 * from open no-key aggregation endpoints (UkraineAlarm raw feed via Ubilling + unified fallback).
 */
class LiveAlertsFetcher {

    private val client = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun fetchLiveAlerts(): List<LiveRegionAlert>? = withContext(Dispatchers.IO) {
        // 1. Try granular district-level UkraineAlarm raw feed first
        val rawResult = runCatching {
            fetchUkraineAlarmRaw("https://ubilling.net.ua/aerialalerts/?source=ual&raw")
        }.getOrNull()

        if (rawResult != null) {
            return@withContext rawResult
        }

        // 2. Try unified oblast-level feed as reliable fallback
        runCatching {
            fetchUbillingStates("https://ubilling.net.ua/aerialalerts/")
        }.getOrNull()
    }

    private fun fetchUkraineAlarmRaw(url: String): List<LiveRegionAlert>? {
        val body = httpGet(url) ?: return null
        val trimmed = body.trim()
        val array: JSONArray? = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> {
                val obj = JSONObject(trimmed)
                obj.optJSONArray("raw")
                    ?: obj.optJSONArray("alerts")
                    ?: (obj.opt("raw") as? String)?.takeIf { it.trim().startsWith("[") }?.let { JSONArray(it) }
            }
            else -> null
        }
        if (array == null || array.length() == 0) return null

        val results = mutableListOf<LiveRegionAlert>()
        val now = System.currentTimeMillis()

        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val regionName = item.optString("regionName", "").trim()
            if (regionName.isEmpty()) continue
            val regionType = item.optString("regionType", "")
            val activeAlerts = item.optJSONArray("activeAlerts")
            if (activeAlerts == null || activeAlerts.length() == 0) continue

            val firstAlert = activeAlerts.optJSONObject(0)
            val startIso = firstAlert?.optString("startDate") ?: item.optString("lastUpdate")
            val startedAt = parseTimestamp(startIso) ?: now
            val alertTypeStr = firstAlert?.optString("alertType", "").orEmpty().lowercase()
            val threat = if (alertTypeStr.contains("artillery") || alertTypeStr.contains("urban")) {
                ThreatType.CAB_GLIDE_BOMB
            } else {
                ThreatType.AIR_ALERT
            }

            val lowerName = regionName.lowercase()
            val isDistrict = regionType.equals("District", ignoreCase = true) ||
                lowerName.contains("район") ||
                lowerName.contains("р-н")

            if (isDistrict) {
                val matchedRaion = matchRaion(lowerName)
                if (matchedRaion != null) {
                    results.add(
                        LiveRegionAlert(
                            raionId = matchedRaion.id,
                            oblastId = matchedRaion.oblastId,
                            regionName = regionName,
                            startedAtMillis = startedAt,
                            threatType = threat
                        )
                    )
                }
            } else {
                val matchedOblast = matchOblast(lowerName)
                if (matchedOblast != null) {
                    results.add(
                        LiveRegionAlert(
                            raionId = null,
                            oblastId = matchedOblast.id,
                            regionName = regionName,
                            startedAtMillis = startedAt,
                            threatType = threat
                        )
                    )
                }
            }
        }
        return results
    }

    private fun fetchUbillingStates(url: String): List<LiveRegionAlert>? {
        val body = httpGet(url) ?: return null
        val root = JSONObject(body)
        val states = root.optJSONObject("states") ?: return null
        val results = mutableListOf<LiveRegionAlert>()
        val now = System.currentTimeMillis()

        val keys = states.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val entry = states.optJSONObject(key) ?: continue
            if (!entry.optBoolean("alertnow", false)) continue

            val matchedOblast = matchOblast(key.lowercase()) ?: continue
            val changedStr = entry.optString("changed", "")
            val startedAt = parseTimestamp(changedStr) ?: now

            results.add(
                LiveRegionAlert(
                    raionId = null,
                    oblastId = matchedOblast.id,
                    regionName = key,
                    startedAtMillis = startedAt,
                    threatType = ThreatType.AIR_ALERT
                )
            )
        }
        return results
    }

    private fun matchRaion(lowerName: String): com.example.data.geo.RaionBoundary? {
        val cleaned = lowerName
            .replace(" район", "")
            .replace(" р-н", "")
            .replace("г.", "")
            .replace("м.", "")
            .trim()
        return RaionBoundariesData.raions.firstOrNull { raion ->
            raion.aliases.any { alias ->
                lowerName.contains(alias) || cleaned == alias || alias == cleaned
            }
        }
    }

    private fun matchOblast(lowerName: String): com.example.data.geo.OblastBoundary? {
        return when {
            lowerName.contains("м. київ") || lowerName.contains("г. киев") || lowerName == "київ" ->
                OblastPolygonsData.findOblastById("kyiv_city")
            lowerName.contains("крим") || lowerName.contains("крым") || lowerName.contains("севастоп") ->
                OblastPolygonsData.findOblastById("crimea")
            else -> OblastPolygonsData.oblasts.firstOrNull { ob ->
                ob.id != "kyiv_city" && ob.aliases.any { lowerName.contains(it) }
            }
        }
    }

    private fun httpGet(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "ABK_MONITOR/1.0")
            .header("Accept", "application/json")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            return resp.body?.string()
        }
    }

    private fun parseTimestamp(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd HH:mm:ss"
        )
        for (p in patterns) {
            runCatching {
                val sdf = SimpleDateFormat(p, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone(if (p.contains("T")) "UTC" else "Europe/Kyiv")
                }
                sdf.parse(raw)?.time?.let { return it }
            }
        }
        return null
    }
}
