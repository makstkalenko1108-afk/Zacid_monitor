package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.DynamicFeed
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.activity.compose.BackHandler
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.model.ChatRoom
import com.example.data.model.PendingSharedTarget
import com.example.data.model.RadarTarget
import com.example.ui.RadarViewModel
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.ChannelsScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.FeedScreen
import com.example.data.firebase.UserRoleKind
import com.example.ui.screens.AdminConsoleScreen
import com.example.ui.screens.RadarScreen
import com.example.ui.screens.RegionsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.RadarAmber
import com.example.ui.theme.RadarAmberDim
import com.example.ui.theme.RadarBorderBright
import com.example.ui.theme.RadarBorderSubtle
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RadarDeepBg
import com.example.ui.theme.RadarSurface
import com.example.ui.theme.RadarSurfaceElevated
import com.example.ui.theme.SkyRadarTheme
import com.example.ui.theme.TacticalPanelBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.ThreatBallisticRed
import kotlinx.serialization.Serializable

@Serializable data object RouteRadar
@Serializable data object RouteFeed
@Serializable data object RouteChat
@Serializable data object RouteChannels
@Serializable data object RouteRegions
@Serializable data object RouteSettings
@Serializable data object RouteAnalytics
@Serializable data object RouteAdmin

private data class NavTabItem(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.example.data.firebase.configureAppCheck(this, intent)
        enableEdgeToEdge()
        val initialLat = intent?.data?.getQueryParameter("lat")?.toDoubleOrNull()
        val initialLon = intent?.data?.getQueryParameter("lon")?.toDoubleOrNull()
        val initialZoom = intent?.data?.getQueryParameter("z")?.toFloatOrNull()
        setContent {
            val sharedVm: RadarViewModel = viewModel()
            val appState by sharedVm.uiState.collectAsStateWithLifecycle()
            SkyRadarTheme(isLightTheme = appState.settings.isLightAppTheme) {
                SkyRadarApp(
                    viewModel = sharedVm,
                    initialDeepLinkLat = initialLat,
                    initialDeepLinkLon = initialLon,
                    initialDeepLinkZoom = initialZoom
                )
            }
        }
    }
}

@Composable
fun SkyRadarApp(
    viewModel: RadarViewModel = viewModel(),
    initialDeepLinkLat: Double? = null,
    initialDeepLinkLon: Double? = null,
    initialDeepLinkZoom: Float? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingSharedTarget by remember { mutableStateOf<PendingSharedTarget?>(null) }
    var pendingEditTarget by remember { mutableStateOf<RadarTarget?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onForegroundResumed()
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(currentDestination) {
        val screenName = when {
            currentDestination?.hasRoute(RouteRadar::class) == true -> "radar"
            currentDestination?.hasRoute(RouteFeed::class) == true -> "feed"
            currentDestination?.hasRoute(RouteChat::class) == true -> "chat"
            currentDestination?.hasRoute(RouteRegions::class) == true -> "regions"
            currentDestination?.hasRoute(RouteChannels::class) == true -> "channels"
            currentDestination?.hasRoute(RouteAdmin::class) == true -> "admin"
            currentDestination?.hasRoute(RouteSettings::class) == true -> "settings"
            currentDestination?.hasRoute(RouteAnalytics::class) == true -> "analytics"
            else -> "radar"
        }
        viewModel.onActiveScreenChanged(screenName)
    }

    LaunchedEffect(initialDeepLinkLat, initialDeepLinkLon, initialDeepLinkZoom) {
        viewModel.consumeDeepLink(initialDeepLinkLat, initialDeepLinkLon, initialDeepLinkZoom)
    }

    LaunchedEffect(uiState.statusBanner) {
        val msg = uiState.statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    val isSuperadmin = uiState.currentUserRole == UserRoleKind.SUPERADMIN
    val tabs = remember(isSuperadmin) {
        buildList {
            add(NavTabItem(RouteRadar, R.string.nav_radar, Icons.Filled.Radar, Icons.Outlined.Radar, "nav_radar"))
            add(NavTabItem(RouteFeed, R.string.nav_feed, Icons.Filled.DynamicFeed, Icons.Outlined.DynamicFeed, "nav_feed"))
            add(NavTabItem(RouteChat, R.string.nav_chat, Icons.Filled.Forum, Icons.Outlined.Forum, "nav_chat"))
            add(NavTabItem(RouteRegions, R.string.nav_regions, Icons.Filled.Map, Icons.Outlined.Map, "nav_regions"))
            add(NavTabItem(RouteChannels, R.string.nav_channels, Icons.Filled.RssFeed, Icons.Outlined.RssFeed, "nav_channels"))
            if (isSuperadmin) {
                add(NavTabItem(RouteAdmin, R.string.nav_admin, Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings, "nav_admin"))
            }
            add(NavTabItem(RouteSettings, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings"))
        }
    }

    fun navigateToTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun exitToRadar() {
        val popped = navController.popBackStack(RouteRadar, inclusive = false)
        if (!popped) {
            navigateToTab(RouteRadar)
        }
    }

    val radarBadgeCount = remember(uiState.homeLocation, uiState.homeRelevantTargets, uiState.totalTargetUnits) {
        if (uiState.homeLocation.isConfigured) {
            uiState.homeRelevantTargets.sumOf { it.quantity }
        } else {
            uiState.totalTargetUnits
        }
    }

    val isOnSecondaryScreen = currentDestination != null && currentDestination.hasRoute(RouteRadar::class) == false
    if (isOnSecondaryScreen) {
        BackHandler { exitToRadar() }
    }

    val cs = MaterialTheme.colorScheme
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.Escape && isOnSecondaryScreen) {
                    exitToRadar()
                    true
                } else {
                    false
                }
            }
    ) {
        val isWideScreen = maxWidth >= 720.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = cs.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = cs.surfaceVariant,
                        contentColor = cs.onSurface,
                        actionColor = cs.primary,
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            },
            bottomBar = {
                if (!isWideScreen) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Surface(
                            color = cs.surface.copy(alpha = 0.90f),
                            shape = RoundedCornerShape(26.dp),
                            tonalElevation = 10.dp,
                            shadowElevation = 12.dp,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                cs.outline.copy(alpha = 0.65f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            NavigationBar(
                                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                                contentColor = cs.onSurface,
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets(0, 0, 0, 0),
                                modifier = Modifier.height(64.dp)
                            ) {
                                tabs.forEach { tab ->
                                    val selected = currentDestination?.hasRoute(tab.route::class) == true
                                    val adminBadgeCount = uiState.pendingDisputesCount +
                                        uiState.pendingNeedsReviewCount +
                                        uiState.pendingMapReportsCount
                                    val badgeCount = when (tab.route) {
                                        RouteRadar -> radarBadgeCount
                                        RouteAdmin -> adminBadgeCount
                                        else -> 0
                                    }
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToTab(tab.route) },
                                        icon = {
                                            NavTabIcon(
                                                icon = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                label = stringResource(tab.labelRes),
                                                badgeCount = badgeCount
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(tab.labelRes),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 9.sp,
                                                    letterSpacing = 0.sp
                                                ),
                                                softWrap = false,
                                                maxLines = 1,
                                                overflow = TextOverflow.Clip
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = cs.primary,
                                            selectedTextColor = cs.primary,
                                            indicatorColor = cs.primary.copy(alpha = 0.16f),
                                            unselectedIconColor = cs.onSurfaceVariant,
                                            unselectedTextColor = cs.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag(tab.testTag)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail(
                        containerColor = cs.surface,
                        contentColor = cs.onSurface
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            val adminBadgeCount = uiState.pendingDisputesCount +
                                uiState.pendingNeedsReviewCount +
                                uiState.pendingMapReportsCount
                            val badgeCount = when (tab.route) {
                                RouteRadar -> radarBadgeCount
                                RouteAdmin -> adminBadgeCount
                                else -> 0
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    NavTabIcon(
                                        icon = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        label = stringResource(tab.labelRes),
                                        badgeCount = badgeCount
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = cs.primary,
                                    selectedTextColor = cs.primary,
                                    indicatorColor = cs.primaryContainer,
                                    unselectedIconColor = cs.onSurfaceVariant,
                                    unselectedTextColor = cs.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = cs.outline.copy(alpha = 0.35f))
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = RouteRadar,
                        enterTransition = { fadeIn(animationSpec = tween(180)) },
                        exitTransition = { fadeOut(animationSpec = tween(140)) }
                    ) {
                        composable<RouteRadar> {
                            RadarScreen(
                                uiState = uiState,
                                onRefresh = { viewModel.refreshNow() },
                                onSetFilter = { viewModel.setThreatFilter(it) },
                                onSelectTarget = { viewModel.selectTarget(it) },
                                onSelectCity = { viewModel.selectCity(it) },
                                onSelectRaion = { viewModel.selectRaion(it) },
                                onSelectOblast = { viewModel.selectOblast(it) },
                                onClearSelection = { viewModel.clearSelection() },
                                onCenterMap = { viewModel.resetMapFocus() },
                                onFocusHome = { viewModel.focusOnHomeLocation() },
                                onFocusKyiv = { viewModel.focusOnKyivDistricts() },
                                onQuickLocateCity = { viewModel.focusAndSelectCity(it) },
                                onQuickLocateRaion = { viewModel.focusAndSelectRaion(it) },
                                onQuickLocateOblast = { viewModel.focusAndSelectOblast(it) },
                                onFocusCoordinate = { coord, zoom -> viewModel.focusOnCoordinate(coord, zoom) },
                                onSetHomeCity = { viewModel.setHomeCity(it) },
                                onSetHomeRaion = { viewModel.setHomeRaion(it) },
                                onSetHomeOblast = { viewModel.setHomeOblast(it) },
                                onClearHomeLocation = { viewModel.clearHomeLocation() },
                                onToggleWatchlist = { k, id, name -> viewModel.toggleWatchlist(k, id, name) },
                                onUpdateLayers = { viewModel.updateLayers(it) },
                                onUpdateAnimateMotion = { viewModel.updateAnimateTargetMotion(it) },
                                onToggleHudCollapsed = { viewModel.updateHudCollapsed(it) },
                                onToggleQuickMute = { viewModel.toggleQuickAudioMute() },
                                onJumpToTarget = { target ->
                                    viewModel.selectTarget(target)
                                    viewModel.focusOnCoordinate(target.coordinate, zoom = 2.6f)
                                },
                                onShareTargetToChat = { target ->
                                    pendingSharedTarget = PendingSharedTarget(
                                        label = target.locationLabel,
                                        threatType = target.threatType,
                                        coordinate = target.coordinate,
                                        recommendedRoomId = ChatRoom.recommendForOblast(target.oblastId).id
                                    )
                                    navigateToTab(RouteChat)
                                },
                                onToggleFollowTarget = { viewModel.toggleFollowTarget(it) },
                                onBreakFollowMode = { viewModel.breakFollowMode() },
                                onEditTargetInAdmin = { target ->
                                    if (isSuperadmin) {
                                        pendingEditTarget = target
                                        navigateToTab(RouteAdmin)
                                    }
                                },
                                onOpenAdminConsole = {
                                    if (isSuperadmin) {
                                        pendingEditTarget = null
                                        navigateToTab(RouteAdmin)
                                    }
                                },
                                onOpenAnalytics = {
                                    navController.navigate(RouteAnalytics) { launchSingleTop = true }
                                },
                                onToggleTimelinePlaying = { viewModel.toggleTimelinePlaying() },
                                onSeekTimeline = { viewModel.seekTimeline(it) },
                                onCycleTimelineSpeed = { viewModel.cycleTimelineSpeed() },
                                onStopTimelinePlayback = { viewModel.stopTimelinePlayback() },
                                onToggleHeatmap = { viewModel.toggleWeeklyHeatmap(it) },
                                onSetMapThemeMode = { viewModel.setMapThemeMode(it) },
                                onToggleEconomyMode = { viewModel.toggleEconomyMode(it) },
                                onMarkSafeCheckIn = { viewModel.markSafeCheckIn() },
                                onMarkChangelogSeen = { viewModel.markChangelogSeen() },
                                onFetchNearbyShelters = { viewModel.fetchNearbySheltersAroundHome() },
                                onDismissNearbyShelters = { viewModel.dismissNearbyShelters() },
                                onSelectShelter = { viewModel.selectShelter(it) },
                                onToggleSheltersLayer = { viewModel.toggleSheltersLayer(it) },
                                onViewportChanged = { minLat, minLon, maxLat, maxLon, zoom ->
                                    viewModel.onMapViewportChanged(minLat, minLon, maxLat, maxLon, zoom)
                                },
                                onSubmitMapErrorReport = { targetId, locLabel, comment, lat, lon ->
                                    viewModel.submitMapErrorReport(targetId, locLabel, comment, lat, lon)
                                },
                                onSoftDeleteTarget = { target -> viewModel.softDeleteTrack(target.id) },
                                onMarkAsNotTarget = { target -> viewModel.markTargetAsNotTarget(target) },
                                onUndoSoftDelete = { viewModel.undoSoftDeleteTrack() },
                                onClearLastDeletedUndo = { viewModel.clearLastDeletedUndoPrompt() },
                                onForecastTargetWithAi = { target -> viewModel.forecastTargetDestinationsWithAi(target) },
                                onToggleOnlyMyRegionsFilter = { viewModel.toggleOnlyMyRegionsFilter() },
                                onBuildShareViewUri = { viewModel.buildShareViewUri() },
                                onToggleLightAppTheme = { viewModel.setLightAppTheme(it) },
                                onToggleColorblindMode = { viewModel.setColorblindMode(it) },
                                onCompleteOnboarding = { viewModel.completeOnboarding() }
                            )
                        }
                        composable<RouteFeed> {
                            FeedScreen(
                                uiState = uiState,
                                onRefresh = { viewModel.refreshNow() },
                                onLocateOnRadar = { coord ->
                                    viewModel.focusOnCoordinate(coord, zoom = 2.8f)
                                    navigateToTab(RouteRadar)
                                }
                            )
                        }
                        composable<RouteChat> {
                            ChatScreen(
                                chatNickname = uiState.settings.chatNickname,
                                onUpdateChatNickname = { viewModel.updateChatNickname(it) },
                                onOpenSettings = { navigateToTab(RouteSettings) },
                                activeTargets = uiState.allTargets,
                                totalTargetUnits = uiState.totalTargetUnits,
                                activeAlertRaionsCount = uiState.activeAlertRaionsCount,
                                pendingSharedTarget = pendingSharedTarget,
                                onSelectPendingTarget = { pendingSharedTarget = it },
                                onClearSharedTarget = { pendingSharedTarget = null },
                                onJumpToTargetOnRadar = { coord ->
                                    viewModel.focusOnCoordinate(coord, zoom = 2.8f)
                                    navigateToTab(RouteRadar)
                                },
                                currentUserRole = uiState.currentUserRole,
                                currentAdminUid = uiState.authSession?.uid,
                                onOpenAdminConsole = {
                                    if (isSuperadmin) {
                                        pendingEditTarget = null
                                        navigateToTab(RouteAdmin)
                                    }
                                }
                            )
                        }
                        composable<RouteRegions> {
                            RegionsScreen(
                                uiState = uiState,
                                onSetHomeCity = { viewModel.setHomeCity(it) },
                                onSetHomeRaion = { viewModel.setHomeRaion(it) },
                                onSetHomeOblast = { viewModel.setHomeOblast(it) },
                                onClearHomeLocation = { viewModel.clearHomeLocation() },
                                onToggleWatchlist = { k, id, name -> viewModel.toggleWatchlist(k, id, name) },
                                onFocusOnMap = { coord, zoom ->
                                    viewModel.focusOnCoordinate(coord, zoom)
                                    navigateToTab(RouteRadar)
                                }
                            )
                        }
                        composable<RouteChannels> {
                            ChannelsScreen(
                                uiState = uiState,
                                onRefresh = { viewModel.refreshNow() },
                                onToggleChannel = { user, enabled -> viewModel.toggleChannel(user, enabled) },
                                onEnableAllPopular = { viewModel.enableAllPopularChannels() },
                                onAddChannel = { user, title -> viewModel.addCustomChannel(user, title) },
                                onRemoveCustomChannel = { user -> viewModel.removeCustomChannel(user) }
                            )
                        }
                        composable<RouteSettings> {
                            SettingsScreen(
                                uiState = uiState,
                                onSetHomeCity = { viewModel.setHomeCity(it) },
                                onSetHomeRaion = { viewModel.setHomeRaion(it) },
                                onSetHomeOblast = { viewModel.setHomeOblast(it) },
                                onClearHomeLocation = { viewModel.clearHomeLocation() },
                                onSetAlertScopeMode = { viewModel.setAlertScopeMode(it) },
                                onUpdateChatNickname = { viewModel.updateChatNickname(it) },
                                onUpdateTitle = { viewModel.updateRadarTitle(it) },
                                onUpdateRefreshInterval = { viewModel.updateRefreshInterval(it) },
                                onUpdateRetentionMinutes = { viewModel.updateRetentionMinutes(it) },
                                onUpdateVibrateWatchlist = { viewModel.updateVibrateWatchlist(it) },
                                onUpdateTargetScale = { viewModel.updateTargetScale(it) },
                                onUpdateAnimateTargetMotion = { viewModel.updateAnimateTargetMotion(it) },
                                onUpdateAlertSettings = { viewModel.updateAlertSettings(it) },
                                onTestAudioAlert = { viewModel.testAudioAlert() },
                                onPreviewVoicePhrase = { viewModel.previewVoice(it) },
                                onTestNotification = { viewModel.testNotification() },
                                onExportChannelsJson = { viewModel.exportChannelsJson() },
                                onImportChannelsJson = { viewModel.importChannelsJson(it) },
                                onUpdateCustomAlertRadiusKm = { viewModel.updateCustomAlertRadiusKm(it) },
                                onAddSavedPlace = { viewModel.addSavedPlace(it) },
                                onRemoveSavedPlace = { viewModel.removeSavedPlace(it) },
                                onSetMapThemeMode = { viewModel.setMapThemeMode(it) },
                                onToggleEconomyMode = { viewModel.toggleEconomyMode(it) },
                                onSetAppLanguage = { viewModel.setAppLanguage(it) },
                                onGoogleSignIn = { viewModel.signInWithGoogle(context) },
                                onGoogleSignOut = { viewModel.signOutGoogle(context) },
                                onSetLightAppTheme = { viewModel.setLightAppTheme(it) },
                                onSetColorblindMode = { viewModel.setColorblindMode(it) },
                                onSetMapTilerApiKey = { viewModel.setMapTilerApiKey(it) },
                                onSetAnimationQuality = { viewModel.setAnimationQuality(it) },
                                onSetIconSetVariant = { viewModel.setIconSetVariant(it) }
                            )
                        }
                        composable<RouteAnalytics> {
                            AnalyticsScreen(
                                uiState = uiState,
                                onToggleHeatmap = { viewModel.toggleWeeklyHeatmap(it) },
                                onOpenHeatmapOnMap = {
                                    viewModel.toggleWeeklyHeatmap(true)
                                    exitToRadar()
                                },
                                onStartTimelinePlayback = {
                                    viewModel.startTimelinePlayback()
                                    exitToRadar()
                                },
                                onFocusCoordinate = { coord, zoom ->
                                    viewModel.focusOnCoordinate(coord, zoom)
                                    exitToRadar()
                                },
                                onBackToRadar = { exitToRadar() },
                                onGenerateAiNightSummary = { viewModel.generateAiNightSummary() },
                                onExportCsv = { viewModel.exportAnalyticsCsv() }
                            )
                        }
                        composable<RouteAdmin> {
                            if (!isSuperadmin) {
                                LaunchedEffect(Unit) { exitToRadar() }
                            } else {
                                val adminHistory by viewModel.adminConfigHistoryState.collectAsStateWithLifecycle()
                                val unknownWords by viewModel.unrecognizedWordsState.collectAsStateWithLifecycle()
                                AdminConsoleScreen(
                                    uiState = uiState,
                                    initialEditTarget = pendingEditTarget,
                                    onClearInitialEdit = { pendingEditTarget = null },
                                    onSaveTarget = { target, notes, isExplosion, isAirDefense ->
                                        viewModel.saveManualTarget(target, notes, isExplosion, isAirDefense)
                                    },
                                    onDeleteManualTarget = { viewModel.deleteManualTarget(it) },
                                    onResolveDispute = { id, status -> viewModel.resolveDispute(id, status) },
                                    onLocateOnMap = { target ->
                                        viewModel.selectTarget(target)
                                        viewModel.focusOnCoordinate(target.coordinate, zoom = 2.8f)
                                        exitToRadar()
                                    },
                                    onBackToRadar = { exitToRadar() },
                                    onAppendWaypoint = { trackId, city, destCity, alt, notes ->
                                        viewModel.appendWaypointToTrack(trackId, city, destCity, alt, notes)
                                    },
                                    onMergeTracks = { primaryId, secondaryId ->
                                        viewModel.mergeTracks(primaryId, secondaryId)
                                    },
                                    onSplitTrack = { trackId -> viewModel.splitTrack(trackId) },
                                    onSoftDeleteTrack = { trackId -> viewModel.softDeleteTrack(trackId) },
                                    onUndoSoftDelete = { viewModel.undoSoftDeleteTrack() },
                                    onClearLastDeletedUndo = { viewModel.clearLastDeletedUndoPrompt() },
                                    onConfirmNeedsReview = { msgId, city, attachId, threatType ->
                                        viewModel.confirmNeedsReview(msgId, city, attachId, threatType)
                                    },
                                    onDismissNeedsReview = { msgId -> viewModel.dismissNeedsReview(msgId) },
                                    onParseNeedsReviewWithAi = { item -> viewModel.parseNeedsReviewWithAi(item) },
                                    onCheckAiMergeSuggestion = { viewModel.checkAiMergeSuggestion() },
                                    onDismissAiMergeSuggestion = { viewModel.dismissAiMergeSuggestion() },
                                    onResolveMapErrorReport = { reportId, status ->
                                        viewModel.resolveMapErrorReport(reportId, status)
                                    },
                                    onForcePromoteRejected = { item -> viewModel.forcePromoteRejectedMessage(item) },
                                    onGoogleSignIn = { viewModel.signInWithGoogle(context) },
                                    onGoogleSignOut = { viewModel.signOutGoogle(context) },
                                    onUpdateReactiveTriggerWords = { words ->
                                        viewModel.updateReactiveTriggerWords(words)
                                    },
                                    onUpdateTargetSpeedsByType = { speeds ->
                                        viewModel.updateTargetSpeedsByType(speeds)
                                    },
                                    onSetIconSetVariant = { variant ->
                                        viewModel.setIconSetVariant(variant)
                                    },
                                    adminConfigHistory = adminHistory,
                                    unrecognizedWords = unknownWords,
                                    onAddDictionaryWord = { t, w -> viewModel.addTriggerWord(t, w) },
                                    onRemoveDictionaryWord = { t, w -> viewModel.removeTriggerWord(t, w) },
                                    onAssignUnrecognizedWord = { item, t -> viewModel.assignUnrecognizedWord(item, t) },
                                    onDismissUnrecognizedWord = { w -> viewModel.dismissUnrecognizedWord(w) },
                                    onUpdateTypePhysics = { t, s, r, ttl -> viewModel.updateTypePhysics(t, s, r, ttl) },
                                    onUpdateVisualSettings = { sc, lt, et, aq -> viewModel.updateAdminVisualSettings(sc, lt, et, aq) },
                                    onRollbackAdminConfig = { id -> viewModel.rollbackAdminConfig(id) },
                                    onRunBenchmark = { viewModel.runRealWorldBenchmark() }
                                )
                            }
                        }
                    }
                }
            }
        }

        // First-launch 3-screen onboarding overlay (Idea #9)
        if (!uiState.settings.hasCompletedOnboarding) {
            com.example.ui.components.OnboardingOverlay(
                onComplete = { viewModel.completeOnboarding() }
            )
        }
    }
}

@Composable
private fun NavTabIcon(
    icon: ImageVector,
    label: String,
    badgeCount: Int
) {
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = ThreatBallisticRed, contentColor = TextPrimary) {
                    Text(if (badgeCount > 99) "99+" else badgeCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label)
    }
}
