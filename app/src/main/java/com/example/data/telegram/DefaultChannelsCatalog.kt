package com.example.data.telegram

import com.example.data.local.TelegramChannelEntity
import com.example.data.model.ChannelCategory
import com.example.data.model.ChannelSyncStatus

/**
 * Каталог публічних Telegram-каналів моніторингу ППО та траєкторій БпЛА / ракет по всій Україні.
 */
object DefaultChannelsCatalog {

    private fun ch(
        username: String,
        title: String,
        category: ChannelCategory,
        regionHint: String? = null,
        weight: Float = 1.0f,
        enabled: Boolean = true
    ) = TelegramChannelEntity(
        username = username.lowercase().removePrefix("@"),
        title = title,
        category = category.name,
        regionHint = regionHint,
        reliabilityWeight = weight,
        isEnabled = enabled,
        isBuiltIn = true,
        syncStatus = ChannelSyncStatus.IDLE.name,
        lastSyncMillis = 0L,
        lastPostMillis = 0L,
        parsedMessagesCount = 0,
        latencyMs = 0L
    )

    val builtInChannels: List<TelegramChannelEntity> = listOf(
        // === ЄДИНЕ ДЖЕРЕЛО ДАНИХ (вказано користувачем) ===
        ch("zaxidmonitoring", "Захід України Моніторинг (@zaxidmonitoring)", ChannelCategory.NATIONAL, null, 2.5f, enabled = true)
    )
}
