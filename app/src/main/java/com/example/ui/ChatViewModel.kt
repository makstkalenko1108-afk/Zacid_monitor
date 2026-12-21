package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.UserRoleKind
import com.example.data.model.ChatMessage
import com.example.data.model.ChatModerationStatus
import com.example.data.model.ChatRoom
import com.example.data.model.PendingSharedTarget
import com.example.data.repository.ChatRepository
import com.example.ui.auth.AdminIdentityGuard
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface ChatStreamState {
    data object Loading : ChatStreamState
    data class Ready(val messages: List<ChatMessage>) : ChatStreamState
    data class Error(val messageUk: String) : ChatStreamState
}

data class ChatUiState(
    val selectedRoom: ChatRoom = ChatRoom.GENERAL,
    val currentUserName: String = "Спостерігач",
    val currentUserRole: UserRoleKind = UserRoleKind.USER,
    val isRestFallback: Boolean = false,
    val streamState: ChatStreamState = ChatStreamState.Loading,
    val isSending: Boolean = false,
    val transientError: String? = null,
    val infoMessage: String? = null,
    val replyTarget: ChatMessage? = null,
    val cooldownRemainingSec: Int = 0,
    val myModeration: ChatModerationStatus? = null,
    val moderationNowMillis: Long = System.currentTimeMillis(),
    val activeModerations: List<ChatModerationStatus> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val repository: ChatRepository,
    val currentUserId: String,
    initialUserName: String
) : ViewModel() {

    private val selectedRoomState = MutableStateFlow(ChatRoom.GENERAL)
    private val senderNameState = MutableStateFlow(initialUserName)
    private val currentRoleState = MutableStateFlow(UserRoleKind.USER)
    private val moderatorUidState = MutableStateFlow<String?>(null)
    private val retryTriggerState = MutableStateFlow(0)
    private val sendingState = MutableStateFlow(false)
    private val errorBannerState = MutableStateFlow<String?>(null)
    private val infoBannerState = MutableStateFlow<String?>(null)
    private val replyTargetState = MutableStateFlow<ChatMessage?>(null)
    private val cooldownRemainingSecState = MutableStateFlow(0)
    private val lastSentAtMillisState = MutableStateFlow(0L)

    private var cooldownJob: Job? = null

    private val messagesFlow = combine(selectedRoomState, retryTriggerState) { room, _ -> room }
        .flatMapLatest { room ->
            repository.observeMessages(room.id)
                .map<List<ChatMessage>, ChatStreamState> { msgs -> ChatStreamState.Ready(msgs) }
                .catch { cause ->
                    val rootFirestore = generateSequence(cause) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (cause is CancellationException && rootFirestore == null) throw cause

                    val readable = when (rootFirestore?.code) {
                        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                            "Немає доступу до чату. Спробуйте оновити повідомлення."
                        FirebaseFirestoreException.Code.UNAVAILABLE ->
                            "Сервер тимчасово недоступний. Перевірте інтернет."
                        else -> rootFirestore?.localizedMessage
                            ?: cause.localizedMessage
                            ?: "Не вдалося завантажити повідомлення чату."
                    }
                    emit(ChatStreamState.Error(readable))
                }
        }

    private val myModerationFlow = repository.observeMyModeration(currentUserId)

    private val moderationTickerFlow = myModerationFlow.flatMapLatest { mod ->
        flow {
            emit(System.currentTimeMillis())
            if (mod != null && mod.isCurrentlyMuted()) {
                while (currentCoroutineContextIsActive()) {
                    val now = System.currentTimeMillis()
                    emit(now)
                    if (now >= mod.mutedUntilMillis) break
                    delay(1_000L)
                }
            }
        }
    }

    private val allModerationsFlow = currentRoleState.flatMapLatest { role ->
        repository.observeAllModerations(role == UserRoleKind.SUPERADMIN)
    }

    private data class CoreChatSnapshot(
        val room: ChatRoom,
        val senderName: String,
        val role: UserRoleKind,
        val stream: ChatStreamState,
        val sending: Boolean
    )

    private data class ModerationBundle(
        val err: String?,
        val info: String?,
        val replyTarget: ChatMessage?,
        val cooldownSec: Int,
        val myModeration: ChatModerationStatus?,
        val moderationNowMillis: Long,
        val activeModerations: List<ChatModerationStatus>
    )

    private val coreFlow = combine(
        selectedRoomState,
        senderNameState,
        currentRoleState,
        messagesFlow,
        sendingState
    ) { room, name, role, stream, sending ->
        CoreChatSnapshot(room, name, role, stream, sending)
    }

    private val modPart1 = combine(
        errorBannerState,
        infoBannerState,
        replyTargetState,
        cooldownRemainingSecState
    ) { err, info, reply, cooldown ->
        Pair(err to info, reply to cooldown)
    }

    private val modPart2 = combine(
        myModerationFlow,
        moderationTickerFlow,
        allModerationsFlow
    ) { myMod, nowMs, allMods ->
        Triple(myMod, nowMs, allMods)
    }

    private val modBundleFlow = combine(modPart1, modPart2) { p1, p2 ->
        ModerationBundle(
            err = p1.first.first,
            info = p1.first.second,
            replyTarget = p1.second.first,
            cooldownSec = p1.second.second,
            myModeration = p2.first,
            moderationNowMillis = p2.second,
            activeModerations = p2.third
        )
    }

    val uiState: StateFlow<ChatUiState> = combine(coreFlow, modBundleFlow) { core, mod ->
        ChatUiState(
            selectedRoom = core.room,
            currentUserName = core.senderName,
            currentUserRole = core.role,
            isRestFallback = repository.isUsingRestFallback,
            streamState = core.stream,
            isSending = core.sending,
            transientError = mod.err,
            infoMessage = mod.info,
            replyTarget = mod.replyTarget,
            cooldownRemainingSec = mod.cooldownSec,
            myModeration = mod.myModeration,
            moderationNowMillis = mod.moderationNowMillis,
            activeModerations = mod.activeModerations
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ChatUiState(
            currentUserName = initialUserName,
            isRestFallback = repository.isUsingRestFallback
        )
    )

    fun updateSenderName(name: String) {
        val clean = name.trim().replace(Regex("\\s+"), " ").take(60)
        if (clean.isNotEmpty() && senderNameState.value != clean) {
            senderNameState.value = clean
        }
    }

    fun updateUserRole(role: UserRoleKind) {
        if (currentRoleState.value != role) {
            currentRoleState.value = role
        }
    }

    fun updateModeratorUid(uid: String?) {
        val clean = uid?.trim()?.takeIf { it.isNotEmpty() }
        if (moderatorUidState.value != clean) {
            moderatorUidState.value = clean
        }
    }

    fun selectRoom(room: ChatRoom) {
        selectedRoomState.value = room
        replyTargetState.value = null
    }

    fun selectReplyTarget(message: ChatMessage?) {
        replyTargetState.value = message
    }

    fun retryStream() {
        retryTriggerState.value += 1
    }

    fun sendMessage(
        text: String,
        attachment: PendingSharedTarget?,
        onSentSuccess: () -> Unit
    ) {
        if (sendingState.value) return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        val myMod = uiState.value.myModeration
        val now = System.currentTimeMillis()
        if (myMod != null && myMod.isRestricted(now) && currentRoleState.value != UserRoleKind.SUPERADMIN) {
            errorBannerState.value = if (myMod.banned) {
                "Ваш пристрій заблоковано в чаті."
            } else {
                val secLeft = ((myMod.mutedUntilMillis - now) / 1000L).coerceAtLeast(1L)
                "Вам тимчасово обмежено надсилання (ще ${secLeft}с)."
            }
            return
        }

        val elapsed = now - lastSentAtMillisState.value
        if (elapsed in 0 until ANTI_SPAM_COOLDOWN_MS) {
            val remSec = (((ANTI_SPAM_COOLDOWN_MS - elapsed) + 999L) / 1000L).toInt().coerceIn(1, 3)
            cooldownRemainingSecState.value = remSec
            errorBannerState.value = "Антиспам: зачекайте $remSec с перед наступним повідомленням."
            return
        }

        viewModelScope.launch {
            sendingState.value = true
            val targetRoomId = selectedRoomState.value.id
            val senderName = senderNameState.value
            val replyTo = replyTargetState.value
            val res = repository.sendMessage(
                roomId = targetRoomId,
                senderId = currentUserId,
                senderName = senderName,
                senderRole = currentRoleState.value,
                rawText = trimmed,
                replyTo = replyTo,
                attachment = attachment
            )
            sendingState.value = false
            res.onSuccess {
                errorBannerState.value = null
                replyTargetState.value = null
                lastSentAtMillisState.value = System.currentTimeMillis()
                startAntiSpamCooldownTicker()
                onSentSuccess()
            }.onFailure { err ->
                val firestoreCode = generateSequence(err) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()?.code
                errorBannerState.value = when (firestoreCode) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                        "Повідомлення відхилено правилами безпеки (перевірте текст або статус модерації)."
                    FirebaseFirestoreException.Code.UNAVAILABLE ->
                        "Немає зв'язку з сервером. Повторіть спробу."
                    else -> err.localizedMessage ?: "Не вдалося надіслати повідомлення"
                }
            }
        }
    }

    fun softDeleteMessage(message: ChatMessage) {
        if (currentRoleState.value != UserRoleKind.SUPERADMIN) return
        if (message.isDeleted) return
        if (isProtectedTargetMessage(message)) {
            errorBannerState.value = "Повідомлення головного адміна («узшник») захищене від видалення"
            return
        }
        viewModelScope.launch {
            val actor = resolveModeratorLabel()
            repository.softDeleteMessage(
                roomId = message.roomId.ifBlank { selectedRoomState.value.id },
                messageId = message.id,
                actorName = actor
            ).onSuccess {
                infoBannerState.value = "Повідомлення приховано головним адміном"
            }.onFailure { err ->
                errorBannerState.value = err.message ?: "Не вдалося видалити повідомлення"
            }
        }
    }

    fun muteSender(
        targetSenderId: String,
        targetSenderName: String,
        targetRole: String,
        durationMillis: Long,
        durationLabel: String
    ) {
        if (currentRoleState.value != UserRoleKind.SUPERADMIN) return
        val modUid = moderatorUidState.value
        if (modUid.isNullOrBlank()) {
            errorBannerState.value = "Увійдіть через Google як Головний адмін"
            return
        }
        if (isProtectedTargetSender(targetRole, targetSenderName)) {
            errorBannerState.value = "Головний адмін («узшник») захищений від модерації"
            return
        }
        if (targetSenderId == currentUserId) {
            errorBannerState.value = "Не можна застосувати мут до власного пристрою"
            return
        }
        viewModelScope.launch {
            repository.applyModeration(
                targetSenderId = targetSenderId,
                targetSenderName = targetSenderName,
                muteDurationMillis = durationMillis,
                ban = false,
                reason = "Мут ($durationLabel)",
                moderatorUid = modUid,
                moderatorName = resolveModeratorLabel()
            ).onSuccess {
                infoBannerState.value = "Мут на $durationLabel для $targetSenderName"
            }.onFailure { err ->
                errorBannerState.value = err.message ?: "Не вдалося видати мут"
            }
        }
    }

    fun banSender(
        targetSenderId: String,
        targetSenderName: String,
        targetRole: String
    ) {
        if (currentRoleState.value != UserRoleKind.SUPERADMIN) return
        val modUid = moderatorUidState.value
        if (modUid.isNullOrBlank()) {
            errorBannerState.value = "Увійдіть через Google як Головний адмін"
            return
        }
        if (isProtectedTargetSender(targetRole, targetSenderName)) {
            errorBannerState.value = "Головний адмін («узшник») захищений від блокування"
            return
        }
        if (targetSenderId == currentUserId) {
            errorBannerState.value = "Не можна заблокувати власний пристрій"
            return
        }
        viewModelScope.launch {
            repository.applyModeration(
                targetSenderId = targetSenderId,
                targetSenderName = targetSenderName,
                muteDurationMillis = null,
                ban = true,
                reason = "Постійний бан у чаті",
                moderatorUid = modUid,
                moderatorName = resolveModeratorLabel()
            ).onSuccess {
                infoBannerState.value = "Користувача $targetSenderName заблоковано"
            }.onFailure { err ->
                errorBannerState.value = err.message ?: "Не вдалося заблокувати користувача"
            }
        }
    }

    fun clearModeration(targetSenderId: String, targetSenderName: String) {
        if (currentRoleState.value != UserRoleKind.SUPERADMIN) return
        viewModelScope.launch {
            repository.clearModeration(targetSenderId).onSuccess {
                infoBannerState.value = "Обмеження для $targetSenderName знято"
            }.onFailure { err ->
                errorBannerState.value = err.message ?: "Не вдалося зняти обмеження"
            }
        }
    }

    fun showTransientNotice(msg: String) {
        infoBannerState.value = msg
    }

    fun dismissError() {
        errorBannerState.value = null
    }

    fun dismissInfo() {
        infoBannerState.value = null
    }

    private fun startAntiSpamCooldownTicker() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (sec in 3 downTo 1) {
                cooldownRemainingSecState.value = sec
                delay(1_000L)
            }
            cooldownRemainingSecState.value = 0
        }
    }

    private fun resolveModeratorLabel(): String {
        return if (currentRoleState.value == UserRoleKind.SUPERADMIN) {
            AdminIdentityGuard.MAIN_ADMIN_NICKNAME
        } else {
            senderNameState.value.ifBlank { "Адмін" }
        }
    }

    private fun isProtectedTargetMessage(msg: ChatMessage): Boolean {
        if (currentRoleState.value == UserRoleKind.SUPERADMIN) return false
        return isProtectedTargetSender(msg.senderRole, msg.senderName)
    }

    private fun isProtectedTargetSender(senderRole: String, senderName: String): Boolean {
        if (currentRoleState.value == UserRoleKind.SUPERADMIN) return false
        return senderRole.equals("superadmin", ignoreCase = true) ||
            senderName == "Адмін • ${AdminIdentityGuard.MAIN_ADMIN_NICKNAME}" ||
            AdminIdentityGuard.isReservedMainAdminNickname(senderName)
    }

    override fun onCleared() {
        cooldownJob?.cancel()
        super.onCleared()
    }

    private suspend fun currentCoroutineContextIsActive(): Boolean =
        kotlin.coroutines.coroutineContext.isActive

    companion object {
        private const val ANTI_SPAM_COOLDOWN_MS = 3_000L
    }
}
