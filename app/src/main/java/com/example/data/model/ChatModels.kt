package com.example.data.model

import androidx.annotation.Keep
import com.example.data.geo.LatLon
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

enum class ChatRoom(
    val id: String,
    val titleUk: String,
    val subtitleUk: String
) {
    GENERAL("general", "Загальний", "Вся Україна • оперативний чат"),
    KYIV("kyiv", "Київ", "Столиця та Київська область"),
    NORTH("north", "Північ", "Чернігів, Суми, Житомир, Полтава"),
    SOUTH("south", "Південь", "Одеса, Миколаїв, Херсон, Крим"),
    EAST("east", "Схід", "Харків, Дніпро, Запоріжжя, Донбас"),
    WEST("west", "Захід", "Львів, Вінниця, Рівне, Луцьк, Карпати");

    companion object {
        fun fromId(id: String): ChatRoom? = entries.firstOrNull { it.id == id }

        fun recommendForOblast(oblastId: String?): ChatRoom = when (oblastId) {
            "kyiv_city", "kyiv_oblast" -> KYIV
            "chernihiv", "sumy", "zhytomyr", "poltava", "cherkasy" -> NORTH
            "odesa", "mykolaiv", "kherson", "crimea", "kirovohrad" -> SOUTH
            "kharkiv", "dnipro", "zaporizhzhia", "donetsk", "luhansk" -> EAST
            "lviv", "volyn", "rivne", "ternopil", "khmelnytskyi", "vinnytsia",
            "ivano_frankivsk", "zakarpattia", "chernivtsi" -> WEST
            else -> GENERAL
        }
    }
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderRole: String = "USER",
    val roomId: String = ChatRoom.GENERAL.id,
    val text: String = "",
    val replyToMessageId: String? = null,
    val replyToSenderName: String? = null,
    val replyToSnippet: String? = null,
    @get:PropertyName("isDeleted")
    @PropertyName("isDeleted")
    val isDeleted: Boolean = false,
    val deletedBy: String? = null,
    val attachedTargetLabel: String? = null,
    val attachedThreatType: String? = null,
    val attachedLat: Double? = null,
    val attachedLon: Double? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val hasValidTargetAttachment: Boolean
        get() = !isDeleted &&
            attachedLat != null &&
            attachedLon != null &&
            attachedLat in 43.0..54.0 &&
            attachedLon in 21.0..42.0

    fun resolvedThreatType(): ThreatType? =
        attachedThreatType?.let { raw -> ThreatType.entries.firstOrNull { it.name == raw } }

    fun attachmentCoordinate(): LatLon? =
        if (hasValidTargetAttachment) LatLon(attachedLat!!, attachedLon!!) else null
}

@Keep
@IgnoreExtraProperties
data class ChatModerationStatus(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val banned: Boolean = false,
    val mutedUntilMillis: Long = 0L,
    val reason: String = "",
    val moderatorUid: String = "",
    val moderatorName: String = "",
    val updatedAtMillis: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isCurrentlyMuted(nowMillis: Long = System.currentTimeMillis()): Boolean =
        !banned && mutedUntilMillis > nowMillis

    fun isRestricted(nowMillis: Long = System.currentTimeMillis()): Boolean =
        banned || mutedUntilMillis > nowMillis
}

data class PendingSharedTarget(
    val label: String,
    val threatType: ThreatType,
    val coordinate: LatLon,
    val recommendedRoomId: String
)
