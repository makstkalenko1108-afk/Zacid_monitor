package com.example

import com.example.data.local.HistoricalEventEntity
import com.example.data.model.ChannelCategory
import com.example.data.model.TargetSourceKind
import com.example.data.model.TelegramChannelInfo
import com.example.data.model.ThreatType
import com.example.data.repository.AnalyticsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AnalyticsEngineTest {

    @Test
    fun computesHourlyHeatmapNightDeltaSpeedAltitudeAndCsvExport() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val now = cal.timeInMillis
        val today3Am = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 3)
        }.timeInMillis
        val yesterday3Am = today3Am - 24L * 3_600_000L

        val events = listOf(
            HistoricalEventEntity(
                id = "ev_1",
                trackId = "t_today_1",
                threatType = ThreatType.UAV.name,
                eventKind = "TRACK",
                quantity = 2,
                lat = 50.45,
                lon = 30.52,
                headingDegrees = 45f,
                speedKmh = 180,
                altitudeMeters = 450,
                oblastId = "kyiv_city",
                raionId = "r_kyiv_city_center",
                cityId = "kyiv",
                locationLabel = "Київ",
                destinationLabel = "Вишгород",
                sourceChannel = "kpszsu",
                sourceKind = TargetSourceKind.AUTO_ROBOT.name,
                summary = "БпЛА над Києвом",
                timestampMillis = today3Am
            ),
            HistoricalEventEntity(
                id = "ev_2",
                trackId = "t_yesterday_1",
                threatType = ThreatType.CRUISE_MISSILE.name,
                eventKind = "TRACK",
                quantity = 1,
                lat = 50.55,
                lon = 30.49,
                headingDegrees = 180f,
                speedKmh = 840,
                altitudeMeters = 200,
                oblastId = "kyiv_oblast",
                raionId = "r_kyiv_vyshhorod",
                cityId = "vyshhorod",
                locationLabel = "Вишгород",
                destinationLabel = "Київ",
                sourceChannel = "kpszsu",
                sourceKind = TargetSourceKind.AUTO_ROBOT.name,
                summary = "КР на Київ",
                timestampMillis = yesterday3Am
            ),
            HistoricalEventEntity(
                id = "ev_3",
                trackId = "t_today_2",
                threatType = ThreatType.UAV.name,
                eventKind = "TRACK",
                quantity = 1,
                lat = 50.55,
                lon = 30.49,
                headingDegrees = 0f,
                speedKmh = 200,
                altitudeMeters = 350,
                oblastId = "kyiv_oblast",
                raionId = "r_kyiv_vyshhorod",
                cityId = "vyshhorod",
                locationLabel = "Вишгород",
                destinationLabel = null,
                sourceChannel = "kpszsu",
                sourceKind = TargetSourceKind.AUTO_ROBOT.name,
                summary = "БпЛА у Вишгороді",
                timestampMillis = now - 3_600_000L
            )
        )

        val channels = listOf(
            TelegramChannelInfo(
                username = "kpszsu",
                title = "ПС ЗСУ",
                category = ChannelCategory.NATIONAL,
                latencyMs = 420L,
                parsedMessagesCount = 5
            )
        )

        val snapshot = AnalyticsEngine.computeAnalyticsSnapshot(
            rawEvents = events,
            nowMillis = now,
            channels = channels
        )

        assertEquals(24, snapshot.hourlyHeatmap24h.size)
        assertEquals(1, snapshot.dailySummary.nightTodayCount)
        assertEquals(1, snapshot.dailySummary.nightPrevCount)
        assertEquals(190, snapshot.dailySummary.avgSpeedByType[ThreatType.UAV])
        assertEquals(400, snapshot.dailySummary.avgAltitudeByType[ThreatType.UAV])
        assertEquals(420L, snapshot.channelAvgLatencyMs["kpszsu"])

        val csv = AnalyticsEngine.exportAnalyticsCsv(snapshot, events, channels)
        assertTrue(csv.contains("section,metric,value"))
        assertTrue(csv.contains("t_today_1"))
        assertTrue(csv.contains("t_today_2"))
    }
}
