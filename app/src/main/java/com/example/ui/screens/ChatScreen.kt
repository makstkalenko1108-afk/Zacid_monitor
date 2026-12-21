package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TimerOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.UserRoleKind
import com.example.data.geo.LatLon
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.PendingSharedTarget
import com.example.data.model.RadarTarget
import com.example.data.repository.ChatRepository
import com.example.ui.ChatStreamState
import com.example.ui.ChatViewModel
import com.example.ui.auth.AdminIdentityGuard
import com.example.ui.auth.getOrCreateChatSenderId
import com.example.ui.auth.isMainAdminNickSpoof
import com.example.ui.auth.resolveChatDisplayName
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RadarAmber
import com.example.ui.theme.RadarBorderBright
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarGreen
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.RadarSurfaceHighlight
import com.example.ui.theme.TacticalPanelBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatUavAmber
import com.example.ui.util.formatTimeHm
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(
    chatNickname: String,
    onUpdateChatNickname: (String) -> Unit,
    onOpenSettings: () -> Unit,
    activeTargets: List<RadarTarget>,
    totalTargetUnits: Int = activeTargets.sumOf { it.quantity },
    activeAlertRaionsCount: Int = 0,
    pendingSharedTarget: PendingSharedTarget?,
    onSelectPendingTarget: (PendingSharedTarget) -> Unit,
    onClearSharedTarget: () -> Unit,
    onJumpToTargetOnRadar: (LatLon) -> Unit,
    currentUserRole: UserRoleKind = UserRoleKind.USER,
    currentAdminUid: String? = null,
    onOpenAdminConsole: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(RadarCyan.copy(alpha = 0.09f), Color.Transparent),
                        center = Offset(size.width * 0.85f, 0f),
                        radius = size.width * 0.85f
                    )
                )
            }
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        PublicChatContent(
            chatNickname = chatNickname,
            onUpdateChatNickname = onUpdateChatNickname,
            onOpenSettings = onOpenSettings,
            activeTargets = activeTargets,
            totalTargetUnits = totalTargetUnits,
            activeAlertRaionsCount = activeAlertRaionsCount,
            pendingSharedTarget = pendingSharedTarget,
            onSelectPendingTarget = onSelectPendingTarget,
            onClearSharedTarget = onClearSharedTarget,
            onJumpToTargetOnRadar = onJumpToTargetOnRadar,
            currentUserRole = currentUserRole,
            currentAdminUid = currentAdminUid,
            onOpenAdminConsole = onOpenAdminConsole
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PublicChatContent(
    chatNickname: String,
    onUpdateChatNickname: (String) -> Unit,
    onOpenSettings: () -> Unit,
    activeTargets: List<RadarTarget>,
    totalTargetUnits: Int,
    activeAlertRaionsCount: Int,
    pendingSharedTarget: PendingSharedTarget?,
    onSelectPendingTarget: (PendingSharedTarget) -> Unit,
    onClearSharedTarget: () -> Unit,
    onJumpToTargetOnRadar: (LatLon) -> Unit,
    currentUserRole: UserRoleKind,
    currentAdminUid: String?,
    onOpenAdminConsole: () -> Unit
) {
    val context = LocalContext.current
    val senderId = remember(context) { getOrCreateChatSenderId(context) }
    val isMainAdmin = currentUserRole == UserRoleKind.SUPERADMIN
    val effectiveNickname = remember(chatNickname, senderId, isMainAdmin) {
        if (isMainAdmin) AdminIdentityGuard.MAIN_ADMIN_NICKNAME
        else resolveChatDisplayName(chatNickname, senderId, isMainAdmin = false)
    }

    val chatViewModel: ChatViewModel = viewModel(
        key = senderId,
        factory = viewModelFactory {
            initializer {
                ChatViewModel(
                    repository = ChatRepository(context.applicationContext),
                    currentUserId = senderId,
                    initialUserName = effectiveNickname
                )
            }
        }
    )

    LaunchedEffect(effectiveNickname) {
        chatViewModel.updateSenderName(effectiveNickname)
    }
    LaunchedEffect(currentUserRole) {
        chatViewModel.updateUserRole(currentUserRole)
    }
    LaunchedEffect(currentAdminUid) {
        chatViewModel.updateModeratorUid(currentAdminUid)
    }

    val uiState by chatViewModel.uiState.collectAsStateWithLifecycle()
    val canModerate = currentUserRole == UserRoleKind.SUPERADMIN
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var messageDraft by remember { mutableStateOf("") }
    var showTargetPicker by remember { mutableStateOf(false) }
    var showNicknameDialog by remember { mutableStateOf(false) }
    var actionTargetMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showModerationPanel by remember { mutableStateOf(false) }
    var highlightedMessageId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pendingSharedTarget) {
        if (pendingSharedTarget != null) {
            ChatRoom.fromId(pendingSharedTarget.recommendedRoomId)?.let { room ->
                chatViewModel.selectRoom(room)
            }
            if (messageDraft.isBlank()) {
                messageDraft = "${pendingSharedTarget.threatType.labelRu}: ${pendingSharedTarget.label}"
            }
        }
    }

    val isRestricted = uiState.myModeration?.isRestricted(uiState.moderationNowMillis) == true &&
        currentUserRole != UserRoleKind.SUPERADMIN

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Glass Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(RadarAmber.copy(alpha = 0.16f))
                        .border(1.dp, RadarAmber.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Forum,
                        contentDescription = null,
                        tint = RadarAmber,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Чат ABK_MONITOR",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val modeTag = if (uiState.isRestFallback) "Cloud" else "Live"
                    Text(
                        text = "${uiState.selectedRoom.subtitleUk} • $modeTag • ${uiState.currentUserName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = RadarGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canModerate) {
                    Surface(
                        color = RadarAmber.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, RadarAmber.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .minimumInteractiveComponentSize()
                            .clickable { showModerationPanel = true }
                            .testTag("chat_moderation_panel_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = "Модерація чату",
                                tint = RadarAmber,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (uiState.activeModerations.isNotEmpty()) {
                                    "Мод (${uiState.activeModerations.size})"
                                } else {
                                    "Мод"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = RadarAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Surface(
                    color = RadarSurfaceHighlight,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .minimumInteractiveComponentSize()
                        .clickable { showNicknameDialog = true }
                        .testTag("chat_edit_nickname_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Змінити нік",
                            tint = RadarCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Нік",
                            style = MaterialTheme.typography.labelMedium,
                            color = RadarCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Live Radar Situation Mini-Ticker inside Chat
        Surface(
            color = if (totalTargetUnits > 0 || activeAlertRaionsCount > 0) {
                ThreatBallisticRed.copy(alpha = 0.12f)
            } else {
                RadarGreen.copy(alpha = 0.10f)
            },
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(
                1.dp,
                if (totalTargetUnits > 0 || activeAlertRaionsCount > 0) {
                    ThreatBallisticRed.copy(alpha = 0.38f)
                } else {
                    RadarGreen.copy(alpha = 0.35f)
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val statusColor = if (totalTargetUnits > 0 || activeAlertRaionsCount > 0) ThreatUavAmber else RadarGreen
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (totalTargetUnits > 0 || activeAlertRaionsCount > 0) {
                            "Зараз у небі: $totalTargetUnits ціл. • Тривоги (@UkraineAlarmSignal): $activeAlertRaionsCount р-нів"
                        } else {
                            "Повітряний простір чистий • Джерело: @UkraineAlarmSignal"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Regional Room Selector Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ChatRoom.entries.forEach { room ->
                val selected = uiState.selectedRoom == room
                Surface(
                    color = if (selected) RadarCyan.copy(alpha = 0.22f) else RadarSurface.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, if (selected) RadarCyan else RadarBorderSubtle),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .minimumInteractiveComponentSize()
                        .clickable { chatViewModel.selectRoom(room) }
                        .testTag("chat_room_${room.id}")
                ) {
                    Text(
                        text = room.titleUk,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) RadarCyan else TextSecondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        HorizontalDivider(
            color = RadarBorderSubtle.copy(alpha = 0.6f),
            modifier = Modifier.padding(top = 6.dp)
        )

        if (uiState.transientError != null) {
            Surface(
                color = ThreatBallisticRed.copy(alpha = 0.16f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = uiState.transientError ?: "",
                        style = MaterialTheme.typography.labelMedium,
                        color = ThreatBallisticRed,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { chatViewModel.dismissError() }) {
                        Text("ОК", color = ThreatBallisticRed)
                    }
                }
            }
        }

        if (uiState.infoMessage != null) {
            Surface(
                color = RadarCyan.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = uiState.infoMessage ?: "",
                        style = MaterialTheme.typography.labelMedium,
                        color = RadarCyan,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { chatViewModel.dismissInfo() }) {
                        Text("ОК", color = RadarCyan)
                    }
                }
            }
        }

        // Message Stream
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (val stream = uiState.streamState) {
                ChatStreamState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = RadarCyan)
                    }
                }
                is ChatStreamState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = stream.messageUk,
                                style = MaterialTheme.typography.bodyMedium,
                                color = ThreatUavAmber,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = { chatViewModel.retryStream() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RadarCyan,
                                    contentColor = RadarDeepBg
                                ),
                                modifier = Modifier.testTag("chat_retry_button")
                            ) {
                                Text("Повторити", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                is ChatStreamState.Ready -> {
                    if (stream.messages.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Forum,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = "У кімнаті «${uiState.selectedRoom.titleUk}» ще немає повідомлень",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Поділіться інформацією про напрямок цілей, відповідайте на повідомлення або прикріпіть мітку з карти.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            reverseLayout = true,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(stream.messages, key = { it.id }) { msg ->
                                ChatMessageBubble(
                                    message = msg,
                                    isOwnMessage = msg.senderId == chatViewModel.currentUserId,
                                    isHighlighted = highlightedMessageId == msg.id,
                                    canModerate = canModerate,
                                    onJumpToTarget = { coord -> onJumpToTargetOnRadar(coord) },
                                    onReplyClick = { chatViewModel.selectReplyTarget(msg) },
                                    onOpenActions = { actionTargetMessage = msg },
                                    onQuoteClick = { replyId ->
                                        val idx = stream.messages.indexOfFirst { it.id == replyId }
                                        val quoted = idx.takeIf { it >= 0 }?.let { stream.messages[it] }
                                        if (quoted == null || quoted.isDeleted) {
                                            chatViewModel.showTransientNotice("Повідомлення видалено")
                                        } else {
                                            scope.launch {
                                                listState.animateScrollToItem(idx)
                                                highlightedMessageId = quoted.id
                                                delay(1_800L)
                                                if (highlightedMessageId == quoted.id) {
                                                    highlightedMessageId = null
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Composer + Reply Preview + Moderation Restriction Banner + Optional Attached Target
        Surface(
            color = TacticalPanelBg,
            border = BorderStroke(1.dp, RadarBorderSubtle),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val activeMod = uiState.myModeration
                if (isRestricted && activeMod != null) {
                    val restrictionText = if (activeMod.banned) {
                        "Ваш пристрій заблоковано модератором${activeMod.reason.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()}"
                    } else {
                        val remSec = ((activeMod.mutedUntilMillis - uiState.moderationNowMillis) / 1000L)
                            .coerceAtLeast(1L)
                        val mins = remSec / 60L
                        val secs = remSec % 60L
                        val formatted = if (mins > 0) "${mins}хв ${secs}с" else "${secs}с"
                        "Мут у чаті: залишилось $formatted${activeMod.reason.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()}"
                    }
                    Surface(
                        color = ThreatBallisticRed.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (activeMod.banned) Icons.Default.Block else Icons.Default.VolumeOff,
                                contentDescription = null,
                                tint = ThreatBallisticRed,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = restrictionText,
                                style = MaterialTheme.typography.labelMedium,
                                color = ThreatBallisticRed,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                val replyTarget = uiState.replyTarget
                if (replyTarget != null) {
                    Surface(
                        color = RadarCyan.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Reply,
                                    contentDescription = null,
                                    tint = RadarCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Відповідь для ${replyTarget.senderName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RadarCyan,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (replyTarget.isDeleted) "Повідомлення видалено" else replyTarget.text,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = { chatViewModel.selectReplyTarget(null) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Скасувати відповідь",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                if (pendingSharedTarget != null) {
                    Surface(
                        color = pendingSharedTarget.threatType.color.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, pendingSharedTarget.threatType.color.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = Icons.Default.GpsFixed,
                                    contentDescription = null,
                                    tint = pendingSharedTarget.threatType.color,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Мітка: ${pendingSharedTarget.label} (${pendingSharedTarget.threatType.labelRu})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = onClearSharedTarget,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Прибрати мітку",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                val quickChips = remember {
                    listOf(
                        "Чисто ✅" to "Локаційно чисто, без звуків.",
                        "В укритті 🛡️" to "Пройшов в укриття, тримаємось!",
                        "Чую БпЛА 🛸" to "Чую проліт БпЛА поруч.",
                        "Робота ППО 💥" to "Чути вибухи / роботу ППО.",
                        "Пройшло далі ✈️" to "Ціль пройшла транзитом далі за курсом."
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickChips.forEachIndexed { idx, (chipLabel, templateText) ->
                        Surface(
                            color = RadarSurfaceElevated,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, RadarBorderSubtle),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .minimumInteractiveComponentSize()
                                .clickable(enabled = !isRestricted) {
                                    messageDraft = if (messageDraft.isBlank()) {
                                        templateText
                                    } else {
                                        "$messageDraft $templateText".take(600)
                                    }
                                }
                                .testTag("chat_quick_chip_$idx")
                        ) {
                            Text(
                                text = chipLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isRestricted) TextMuted else RadarAmber,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                val canSendNow = messageDraft.isNotBlank() &&
                    !uiState.isSending &&
                    !isRestricted &&
                    uiState.cooldownRemainingSec == 0

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeTargets.isNotEmpty()) {
                        Surface(
                            color = RadarSurfaceHighlight,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_attach_target_button")
                        ) {
                            IconButton(
                                onClick = { showTargetPicker = true },
                                enabled = !isRestricted,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GpsFixed,
                                    contentDescription = "Прикріпити ціль з радара",
                                    tint = if (isRestricted) TextMuted else RadarCyan
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = messageDraft,
                        onValueChange = { if (it.length <= 600) messageDraft = it },
                        enabled = !isRestricted,
                        placeholder = {
                            Text(
                                text = when {
                                    isRestricted -> "Надсилання тимчасово вимкнено"
                                    uiState.cooldownRemainingSec > 0 -> "Зачекайте ${uiState.cooldownRemainingSec} с..."
                                    else -> "Повідомлення у «${uiState.selectedRoom.titleUk}»..."
                                },
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (canSendNow) {
                                    chatViewModel.sendMessage(
                                        text = messageDraft,
                                        attachment = pendingSharedTarget
                                    ) {
                                        messageDraft = ""
                                        onClearSharedTarget()
                                    }
                                }
                            }
                        ),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RadarCyan,
                            unfocusedBorderColor = RadarBorderSubtle,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = RadarSurfaceElevated,
                            unfocusedContainerColor = RadarSurfaceElevated
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input")
                    )

                    Surface(
                        color = if (canSendNow) RadarCyan else RadarSurfaceHighlight,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("chat_send_button")
                    ) {
                        IconButton(
                            onClick = {
                                chatViewModel.sendMessage(
                                    text = messageDraft,
                                    attachment = pendingSharedTarget
                                ) {
                                    messageDraft = ""
                                    onClearSharedTarget()
                                }
                            },
                            enabled = canSendNow,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            when {
                                uiState.isSending -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = RadarDeepBg,
                                        strokeWidth = 2.dp
                                    )
                                }
                                uiState.cooldownRemainingSec > 0 -> {
                                    Text(
                                        text = "${uiState.cooldownRemainingSec}с",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily
                                        ),
                                        color = RadarAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                else -> {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Надіслати повідомлення",
                                        tint = if (canSendNow) RadarDeepBg else TextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Message Context Actions Sheet (Reply, Map Jump, Soft-Delete, Mute, Ban)
    val selectedForAction = actionTargetMessage
    if (selectedForAction != null) {
        val targetIsMainAdmin = selectedForAction.senderRole.equals("superadmin", ignoreCase = true) ||
            selectedForAction.senderName == "Адмін • ${AdminIdentityGuard.MAIN_ADMIN_NICKNAME}" ||
            AdminIdentityGuard.isReservedMainAdminNickname(selectedForAction.senderName)
        val moderatorCanTouchTarget = canModerate && !(targetIsMainAdmin && !isMainAdmin)

        ModalBottomSheet(
            onDismissRequest = { actionTargetMessage = null },
            containerColor = RadarSurface,
            contentColor = TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Дії з повідомленням • ${selectedForAction.senderName}",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = if (selectedForAction.isDeleted) "Повідомлення видалено" else selectedForAction.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                HorizontalDivider(color = RadarBorderSubtle)

                OutlinedButton(
                    onClick = {
                        chatViewModel.selectReplyTarget(selectedForAction)
                        actionTargetMessage = null
                    },
                    border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chat_action_reply")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null, tint = RadarCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Відповісти / Цитувати", color = RadarCyan)
                }

                val coord = selectedForAction.attachmentCoordinate()
                if (coord != null) {
                    OutlinedButton(
                        onClick = {
                            actionTargetMessage = null
                            onJumpToTargetOnRadar(coord)
                        },
                        border = BorderStroke(1.dp, RadarAmber.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = null, tint = RadarAmber)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Відкрити мітку на радарі", color = RadarAmber)
                    }
                }

                if (moderatorCanTouchTarget) {
                    HorizontalDivider(color = RadarBorderSubtle)
                    Text(
                        text = "Модерація",
                        style = MaterialTheme.typography.labelLarge,
                        color = RadarAmber,
                        fontWeight = FontWeight.Bold
                    )

                    if (!selectedForAction.isDeleted) {
                        OutlinedButton(
                            onClick = {
                                chatViewModel.softDeleteMessage(selectedForAction)
                                actionTargetMessage = null
                            },
                            border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chat_action_delete_global")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = ThreatBallisticRed)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Приховати повідомлення (модерація)", color = ThreatBallisticRed)
                        }
                    }

                    if (selectedForAction.senderId != chatViewModel.currentUserId) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val muteOptions = listOf(
                                Triple("Мут 10хв", 10L * 60_000L, "10 хв"),
                                Triple("Мут 1год", 60L * 60_000L, "1 год"),
                                Triple("Мут 24г", 24L * 60L * 60_000L, "24 год")
                            )
                            muteOptions.forEach { (label, durationMs, durationLabel) ->
                                OutlinedButton(
                                    onClick = {
                                        chatViewModel.muteSender(
                                            targetSenderId = selectedForAction.senderId,
                                            targetSenderName = selectedForAction.senderName,
                                            targetRole = selectedForAction.senderRole,
                                            durationMillis = durationMs,
                                            durationLabel = durationLabel
                                        )
                                        actionTargetMessage = null
                                    },
                                    border = BorderStroke(1.dp, ThreatUavAmber.copy(alpha = 0.6f)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(label, color = ThreatUavAmber, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }

                        Button(
                            onClick = {
                                chatViewModel.banSender(
                                    targetSenderId = selectedForAction.senderId,
                                    targetSenderName = selectedForAction.senderName,
                                    targetRole = selectedForAction.senderRole
                                )
                                actionTargetMessage = null
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ThreatBallisticRed,
                                contentColor = TextPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chat_action_ban_user")
                        ) {
                            Icon(Icons.Default.Block, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Заблокувати назавжди", fontWeight = FontWeight.Bold)
                        }
                    }
                } else if (canModerate && targetIsMainAdmin && !isMainAdmin) {
                    Text(
                        text = "Повідомлення та профіль головного адміна («узшник») захищені.",
                        style = MaterialTheme.typography.labelMedium,
                        color = RadarGreen
                    )
                }
            }
        }
    }

    // Active Moderation List Sheet (Unmute / Unban)
    if (showModerationPanel) {
        ModalBottomSheet(
            onDismissRequest = { showModerationPanel = false },
            containerColor = RadarSurface,
            contentColor = TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Активні обмеження чату",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    TextButton(onClick = {
                        showModerationPanel = false
                        onOpenAdminConsole()
                    }) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = RadarAmber)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Адмін", color = RadarAmber)
                    }
                }

                if (uiState.activeModerations.isEmpty()) {
                    Text(
                        text = "Немає активних мутів чи банів. Утримуйте повідомлення у чаті або натисніть «⋮», щоб видалити текст чи обмежити порушника.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                    ) {
                        items(uiState.activeModerations, key = { it.senderId }) { mod ->
                            Surface(
                                color = RadarSurfaceElevated,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, ThreatBallisticRed.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mod.senderName.ifBlank { mod.senderId },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (mod.banned) "БАН назавжди • ${mod.moderatorName}"
                                            else "Мут • ${mod.reason} • ${mod.moderatorName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ThreatUavAmber,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = {
                                            chatViewModel.clearModeration(mod.senderId, mod.senderName)
                                        },
                                        border = BorderStroke(1.dp, RadarGreen.copy(alpha = 0.6f))
                                    ) {
                                        Text(
                                            text = if (mod.banned) "Розбанити" else "Зняти мут",
                                            color = RadarGreen,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNicknameDialog) {
        var draftNick by remember(chatNickname) { mutableStateOf(chatNickname) }
        val isSpoofBlocked = isMainAdminNickSpoof(draftNick, isMainAdmin)
        AlertDialog(
            onDismissRequest = { showNicknameDialog = false },
            containerColor = RadarSurfaceElevated,
            titleContentColor = TextPrimary,
            title = { Text("Нік у чаті") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isMainAdmin) {
                            "Активний статус: Головний адмін («узшник»)."
                        } else {
                            "Змініть ім'я або позивний прямо тут чи у вкладці «Опції»."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = draftNick,
                        onValueChange = { if (it.length <= 40) draftNick = it },
                        label = { Text("Мій нік") },
                        placeholder = { Text("Напр.: Спостерігач Київ") },
                        isError = isSpoofBlocked,
                        supportingText = if (isSpoofBlocked) {
                            { Text("Нік «узшник» зарезервовано для Головного адміна", color = ThreatBallisticRed) }
                        } else null,
                        singleLine = true,
                        enabled = !isMainAdmin,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_dialog_nickname_input")
                    )
                    OutlinedButton(
                        onClick = {
                            showNicknameDialog = false
                            onOpenSettings()
                        },
                        border = BorderStroke(1.dp, RadarBorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            tint = RadarCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Відкрити в Налаштуваннях", color = RadarCyan)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!isSpoofBlocked) {
                            onUpdateChatNickname(draftNick)
                            showNicknameDialog = false
                        }
                    },
                    enabled = !isSpoofBlocked && !isMainAdmin,
                    colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarDeepBg),
                    modifier = Modifier.testTag("chat_dialog_save_nickname")
                ) {
                    Text("Зберегти", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNicknameDialog = false }) {
                    Text("Скасувати", color = TextSecondary)
                }
            }
        )
    }

    if (showTargetPicker) {
        ModalBottomSheet(
            onDismissRequest = { showTargetPicker = false },
            containerColor = RadarSurface,
            contentColor = TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Прикріпити активну ціль з радара",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(activeTargets.take(25), key = { it.id }) { target ->
                        Surface(
                            color = RadarSurfaceElevated,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, target.threatType.color.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onSelectPendingTarget(
                                        PendingSharedTarget(
                                            label = target.locationLabel,
                                            threatType = target.threatType,
                                            coordinate = target.coordinate,
                                            recommendedRoomId = ChatRoom.recommendForOblast(target.oblastId).id
                                        )
                                    )
                                    if (messageDraft.isBlank()) {
                                        messageDraft = "${target.threatType.labelRu}: ${target.locationLabel}"
                                    }
                                    showTargetPicker = false
                                }
                                .testTag("chat_pick_target_${target.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${target.threatType.labelRu} ×${target.quantity} • ${target.locationLabel}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = target.headingLabel?.let { "Курс: $it" } ?: target.latestSummary,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = target.threatType.color,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "Обрати",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RadarCyan
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    isOwnMessage: Boolean,
    isHighlighted: Boolean,
    canModerate: Boolean,
    onJumpToTarget: (LatLon) -> Unit,
    onReplyClick: () -> Unit,
    onOpenActions: () -> Unit,
    onQuoteClick: (String) -> Unit
) {
    val timeStr = remember(message.createdAt) {
        val ms = message.createdAt?.toDate()?.time ?: System.currentTimeMillis()
        formatTimeHm(ms)
    }
    val bubbleBg by animateColorAsState(
        targetValue = when {
            isHighlighted -> RadarAmber.copy(alpha = 0.24f)
            isOwnMessage -> RadarSurfaceHighlight
            else -> RadarSurfaceElevated
        },
        label = "chatBubbleHighlight"
    )
    val isMainAdminMsg = message.senderRole.equals("superadmin", ignoreCase = true) ||
        message.senderName == "Адмін • ${AdminIdentityGuard.MAIN_ADMIN_NICKNAME}" ||
        AdminIdentityGuard.isReservedMainAdminNickname(message.senderName)
    val bubbleBorder = when {
        isHighlighted -> RadarAmber
        isMainAdminMsg -> RadarAmber.copy(alpha = 0.65f)
        isOwnMessage -> RadarCyan.copy(alpha = 0.45f)
        else -> RadarBorderSubtle
    }

    val roleBadge: Pair<String, Color>? = when {
        isMainAdminMsg -> "ГОЛ. АДМІН" to RadarAmber
        else -> null
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isOwnMessage) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            color = bubbleBg,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isOwnMessage) 18.dp else 4.dp,
                bottomEnd = if (isOwnMessage) 4.dp else 18.dp
            ),
            border = BorderStroke(if (isHighlighted) 1.8.dp else 1.dp, bubbleBorder),
            modifier = Modifier
                .widthIn(min = 160.dp, max = 348.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (isOwnMessage) 18.dp else 4.dp,
                        bottomEnd = if (isOwnMessage) 4.dp else 18.dp
                    )
                )
                .combinedClickable(
                    onClick = { onReplyClick() },
                    onLongClick = { onOpenActions() }
                )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (isOwnMessage) "Ви (${message.senderName})" else message.senderName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isMainAdminMsg -> RadarAmber
                                isOwnMessage -> RadarCyan
                                else -> ThreatUavAmber
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (roleBadge != null) {
                            Surface(
                                color = roleBadge.second.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(4.dp),
                                border = BorderStroke(1.dp, roleBadge.second.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = roleBadge.first,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = roleBadge.second,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = timeStr,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            color = TextMuted
                        )
                        IconButton(
                            onClick = onOpenActions,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("chat_msg_actions_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = if (canModerate) "Дії та модерація" else "Відповісти або дії",
                                tint = TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Reply Quote Block
                val replyId = message.replyToMessageId
                if (!replyId.isNullOrBlank()) {
                    Surface(
                        color = RadarSurface.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .minimumInteractiveComponentSize()
                            .clickable { onQuoteClick(replyId) }
                            .testTag("chat_quote_${message.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(26.dp)
                                    .background(RadarCyan, RoundedCornerShape(2.dp))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = message.replyToSenderName ?: "Цитата",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RadarCyan,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = message.replyToSnippet ?: "Повідомлення",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (message.isDeleted) {
                    Text(
                        text = message.deletedBy?.let { "Повідомлення видалено ($it)" }
                            ?: "Повідомлення видалено модератором",
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = TextMuted
                    )
                } else {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }

                val coord = message.attachmentCoordinate()
                if (coord != null) {
                    val threat = message.resolvedThreatType()
                    val accent = threat?.color ?: RadarCyan
                    Surface(
                        color = accent.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onJumpToTarget(coord) }
                            .testTag("chat_jump_target_${message.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = Icons.Default.MyLocation,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = message.attachedTargetLabel ?: "Точка на мапі",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "На мапу",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }
                    }
                }
            }
        }
    }
}
