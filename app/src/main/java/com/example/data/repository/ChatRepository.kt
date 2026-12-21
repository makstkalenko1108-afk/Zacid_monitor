package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.UserRoleKind
import com.example.data.firebase.handleFirestoreError
import com.example.data.local.LocalChatModerationRecord
import com.example.data.local.RadarSettingsStore
import com.example.data.model.ChatMessage
import com.example.data.model.ChatModerationStatus
import com.example.data.model.ChatRoom
import com.example.data.model.PendingSharedTarget
import com.example.ui.auth.AdminIdentityGuard
import com.example.ui.auth.isFirebaseConfigured
import com.example.ui.auth.isMainAdminNickSpoof
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class ChatRepository private constructor(
    private val db: FirebaseFirestore?,
    private val restClient: FirestoreRestChatClient?,
    private val settingsStore: RadarSettingsStore?
) {
    val isUsingRestFallback: Boolean
        get() = db == null && restClient != null

    private val restRefreshSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 2)

    constructor(db: FirebaseFirestore) : this(db = db, restClient = null, settingsStore = null)

    constructor(context: Context) : this(
        db = resolveFirestoreOrNull(context),
        restClient = resolveRestClient(context),
        settingsStore = RadarSettingsStore(context.applicationContext ?: context)
    )

    private fun messagesCollection(dbInstance: FirebaseFirestore, roomId: String) =
        dbInstance.collection("chat_rooms").document(roomId).collection("messages")

    private fun moderationCollection(dbInstance: FirebaseFirestore) =
        dbInstance.collection("chat_moderation")

    fun observeMessages(roomId: String): Flow<List<ChatMessage>> {
        val validRoom = ChatRoom.fromId(roomId)?.id ?: ChatRoom.GENERAL.id
        val hiddenFlow = settingsStore?.hiddenChatMessagesFlow ?: flowOf(emptyMap())
        val baseFlow: Flow<List<ChatMessage>> = when {
            db != null -> {
                val path = "chat_rooms/$validRoom/messages"
                messagesCollection(db, validRoom)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(100)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.documents.mapNotNull { doc ->
                            doc.toObject(
                                ChatMessage::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        }
                    }
                    .catch { e ->
                        val firestoreError = generateSequence(e) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && e is CancellationException) throw e
                        if (firestoreError != null) {
                            handleFirestoreError(firestoreError, OperationType.LIST, path)
                        }
                        throw e
                    }
            }
            restClient != null -> {
                flow {
                    var lastSuccessful: List<ChatMessage>? = null
                    while (currentCoroutineContext().isActive) {
                        try {
                            val messages = restClient.fetchMessages(validRoom)
                            lastSuccessful = messages
                            emit(messages)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (lastSuccessful == null) throw e
                        }
                        withTimeoutOrNull(3_500L) {
                            restRefreshSignal.first()
                        }
                    }
                }
            }
            else -> flow { throw IllegalStateException("Клієнт чату не ініціалізовано") }
        }

        return combine(baseFlow, hiddenFlow) { messages, hiddenMap ->
            if (hiddenMap.isEmpty()) {
                messages
            } else {
                messages.map { msg ->
                    val deletedByLocal = hiddenMap[msg.id]
                    if (deletedByLocal != null && !msg.isDeleted) {
                        msg.copy(
                            isDeleted = true,
                            deletedBy = deletedByLocal,
                            text = "[Повідомлення видалено модератором]"
                        )
                    } else {
                        msg
                    }
                }
            }
        }
    }

    fun observeMyModeration(senderId: String): Flow<ChatModerationStatus?> {
        val cleanId = senderId.trim().take(64)
        if (!cleanId.matches(Regex("^[a-zA-Z0-9_\\-]{4,64}$"))) {
            return flowOf(null)
        }
        val localFlow = (settingsStore?.localChatModerationsFlow ?: flowOf(emptyList()))
            .map { list -> list.firstOrNull { it.senderId == cleanId }?.toDomain() }

        val cloudFlow: Flow<ChatModerationStatus?> = when {
            db != null -> {
                val docRef = moderationCollection(db).document(cleanId)
                val path = docRef.path
                docRef.snapshots()
                    .map { snap ->
                        if (!snap.exists()) null
                        else snap.toObject(
                            ChatModerationStatus::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                    .catch { e ->
                        val firestoreError = generateSequence(e) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && e is CancellationException) throw e
                        if (firestoreError != null) {
                            runCatching { handleFirestoreError(firestoreError, OperationType.GET, path) }
                        }
                        emit(null)
                    }
            }
            restClient != null -> {
                flow {
                    while (currentCoroutineContext().isActive) {
                        val status = runCatching { restClient.fetchModeration(cleanId) }.getOrNull()
                        emit(status)
                        withTimeoutOrNull(8_000L) {
                            restRefreshSignal.first()
                        }
                    }
                }
            }
            else -> flowOf(null)
        }

        return combine(cloudFlow, localFlow) { cloud, local ->
            val now = System.currentTimeMillis()
            when {
                cloud != null && cloud.isRestricted(now) -> cloud
                local != null && local.isRestricted(now) -> local
                else -> null
            }
        }
    }

    fun observeAllModerations(canModerate: Boolean): Flow<List<ChatModerationStatus>> {
        if (!canModerate) return flowOf(emptyList())
        val firestore = db
        if (firestore != null) {
            return moderationCollection(firestore)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    val now = System.currentTimeMillis()
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            ChatModerationStatus::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }.filter { it.isRestricted(now) }
                        .sortedByDescending { it.updatedAtMillis }
                }
                .catch { e ->
                    val firestoreError = generateSequence(e) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && e is CancellationException) throw e
                    emit(emptyList())
                }
        }
        val store = settingsStore ?: return flowOf(emptyList())
        return store.localChatModerationsFlow.map { list ->
            val now = System.currentTimeMillis()
            list.map { it.toDomain() }
                .filter { it.isRestricted(now) }
                .sortedByDescending { it.updatedAtMillis }
        }
    }

    suspend fun sendMessage(
        roomId: String,
        senderId: String,
        senderName: String,
        senderRole: UserRoleKind = UserRoleKind.USER,
        rawText: String,
        replyTo: ChatMessage? = null,
        attachment: PendingSharedTarget? = null
    ): Result<Unit> {
        val validRoom = ChatRoom.fromId(roomId)?.id
            ?: return Result.failure(IllegalArgumentException("Невідома кімната чату"))

        val cleanSenderId = senderId.trim().take(64)
        if (!cleanSenderId.matches(Regex("^[a-zA-Z0-9_\\-]{4,64}$"))) {
            return Result.failure(IllegalArgumentException("Некоректний ідентифікатор пристрою"))
        }

        val isSuperadmin = senderRole == UserRoleKind.SUPERADMIN
        val cleanSenderName = if (isSuperadmin) {
            "Адмін • ${AdminIdentityGuard.MAIN_ADMIN_NICKNAME}"
        } else {
            senderName
                .trim()
                .replace(Regex("\\s+"), " ")
                .take(60)
                .ifBlank { "Спостерігач" }
        }

        if (!isSuperadmin && isMainAdminNickSpoof(cleanSenderName, false)) {
            return Result.failure(IllegalArgumentException("Нік «узшник» доступний лише головному адміну"))
        }

        val cleanText = rawText.trim().take(600)
        if (cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Повідомлення не може бути порожнім"))
        }

        val validAttachment = attachment?.takeIf {
            it.coordinate.lat in 43.0..54.0 && it.coordinate.lon in 21.0..42.0
        }

        val cloudRoleStr = if (isSuperadmin) "superadmin" else UserRoleKind.USER.name

        val firestore = db
        if (firestore != null) {
            val docRef = messagesCollection(firestore, validRoom).document()
            val path = docRef.path
            val payload = buildMap<String, Any?> {
                put("senderId", cleanSenderId)
                put("senderName", cleanSenderName)
                put("senderRole", cloudRoleStr)
                put("roomId", validRoom)
                put("text", cleanText)
                put("isDeleted", false)
                if (replyTo != null && replyTo.id.isNotBlank()) {
                    put("replyToMessageId", replyTo.id.take(128))
                    put("replyToSenderName", replyTo.senderName.take(60).ifBlank { "Спостерігач" })
                    val snippet = if (replyTo.isDeleted) {
                        "Повідомлення видалено"
                    } else {
                        replyTo.text.replace(Regex("\\s+"), " ").take(120)
                    }
                    put("replyToSnippet", snippet.ifBlank { "..." })
                }
                if (validAttachment != null) {
                    val safeLabel = validAttachment.label.trim().take(100).ifBlank { "Ціль на мапі" }
                    put("attachedTargetLabel", safeLabel)
                    put("attachedThreatType", validAttachment.threatType.name)
                    put("attachedLat", validAttachment.coordinate.lat)
                    put("attachedLon", validAttachment.coordinate.lon)
                }
                put("createdAt", FieldValue.serverTimestamp())
            }.filterValues { it != null }

            return try {
                docRef.set(payload).awaitResult()
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                try {
                    handleFirestoreError(e, OperationType.CREATE, path, cleanSenderId)
                } catch (logged: Exception) {
                    Result.failure(logged)
                }
            }
        }

        val rest = restClient
            ?: return Result.failure(IllegalStateException("Сервер чату недоступний"))

        return try {
            rest.sendMessage(
                roomId = validRoom,
                senderId = cleanSenderId,
                senderName = cleanSenderName,
                senderRole = cloudRoleStr,
                text = cleanText,
                replyTo = replyTo,
                attachment = validAttachment
            )
            restRefreshSignal.tryEmit(Unit)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun softDeleteMessage(
        roomId: String,
        messageId: String,
        actorName: String
    ): Result<Unit> {
        val validRoom = ChatRoom.fromId(roomId)?.id
            ?: return Result.failure(IllegalArgumentException("Невідома кімната чату"))
        val cleanMsgId = messageId.trim()
        if (cleanMsgId.isEmpty()) {
            return Result.failure(IllegalArgumentException("Некоректний ID повідомлення"))
        }
        val cleanActor = actorName.trim().take(60).ifBlank { "Адмін" }
        val firestore = db
        if (firestore != null) {
            val docRef = messagesCollection(firestore, validRoom).document(cleanMsgId)
            return try {
                docRef.update(
                    mapOf(
                        "isDeleted" to true,
                        "deletedBy" to cleanActor,
                        "text" to "[Повідомлення видалено модератором]"
                    )
                ).awaitResult()
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                try {
                    handleFirestoreError(e, OperationType.UPDATE, docRef.path)
                } catch (logged: Exception) {
                    Result.failure(logged)
                }
            }
        }
        return Result.failure(IllegalStateException("Потрібне підключення до Firestore для модерації"))
    }

    suspend fun applyModeration(
        targetSenderId: String,
        targetSenderName: String,
        muteDurationMillis: Long?,
        ban: Boolean,
        reason: String,
        moderatorUid: String,
        moderatorName: String
    ): Result<Unit> {
        val cleanTargetId = targetSenderId.trim().take(64)
        if (!cleanTargetId.matches(Regex("^[a-zA-Z0-9_\\-]{4,64}$"))) {
            return Result.failure(IllegalArgumentException("Некоректний ID користувача"))
        }
        val cleanModUid = moderatorUid.trim()
        if (cleanModUid.isEmpty()) {
            return Result.failure(IllegalArgumentException("Потрібен вхід головного адміна"))
        }
        val now = System.currentTimeMillis()
        val mutedUntil = if (!ban && muteDurationMillis != null && muteDurationMillis > 0L) {
            now + muteDurationMillis
        } else {
            0L
        }
        val firestore = db
        if (firestore != null) {
            val docRef = moderationCollection(firestore).document(cleanTargetId)
            val payload = mapOf(
                "senderId" to cleanTargetId,
                "senderName" to targetSenderName.trim().take(60).ifBlank { "Спостерігач" },
                "banned" to ban,
                "mutedUntilMillis" to mutedUntil,
                "reason" to reason.trim().take(160),
                "moderatorUid" to cleanModUid,
                "moderatorName" to moderatorName.trim().take(60).ifBlank { "Адмін" },
                "updatedAtMillis" to now,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            return try {
                docRef.set(payload).awaitResult()
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                try {
                    handleFirestoreError(e, OperationType.WRITE, docRef.path, cleanModUid)
                } catch (logged: Exception) {
                    Result.failure(logged)
                }
            }
        }
        return Result.failure(IllegalStateException("Потрібне підключення до Firestore для модерації"))
    }

    suspend fun clearModeration(targetSenderId: String): Result<Unit> {
        val cleanTargetId = targetSenderId.trim().take(64)
        if (!cleanTargetId.matches(Regex("^[a-zA-Z0-9_\\-]{4,64}$"))) {
            return Result.failure(IllegalArgumentException("Некоректний ID користувача"))
        }
        val firestore = db
        if (firestore != null) {
            val docRef = moderationCollection(firestore).document(cleanTargetId)
            return try {
                docRef.delete().awaitResult()
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                try {
                    handleFirestoreError(e, OperationType.DELETE, docRef.path)
                } catch (logged: Exception) {
                    Result.failure(logged)
                }
            }
        }
        return Result.failure(IllegalStateException("Потрібне підключення до Firestore для модерації"))
    }

    private fun LocalChatModerationRecord.toDomain() = ChatModerationStatus(
        id = senderId,
        senderId = senderId,
        senderName = senderName,
        banned = banned,
        mutedUntilMillis = mutedUntilMillis,
        reason = reason,
        moderatorUid = "",
        moderatorName = moderatorName,
        updatedAtMillis = updatedAtMillis
    )

    companion object {
        private fun resolveFirestoreOrNull(context: Context): FirebaseFirestore? {
            val appCtx = context.applicationContext ?: context
            if (!isFirebaseConfigured(appCtx)) return null
            return runCatching {
                FirebaseFirestore.getInstance(appCtx.getString(R.string.firestore_database_id))
            }.getOrNull()
        }

        private fun resolveRestClient(context: Context): FirestoreRestChatClient {
            val appCtx = context.applicationContext ?: context
            val projectId = runCatching {
                FirebaseApp.getInstance().options.projectId
            }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: appCtx.getString(R.string.abk_chat_project_id)
            val databaseId = appCtx.getString(R.string.firestore_database_id)
            return FirestoreRestChatClient(projectId = projectId, databaseId = databaseId)
        }
    }
}

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { ex ->
        if (cont.isActive) cont.resumeWithException(ex)
    }
    addOnCanceledListener {
        cont.cancel()
    }
}
