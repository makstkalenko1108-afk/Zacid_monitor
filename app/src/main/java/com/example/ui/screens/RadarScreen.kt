package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.geo.CityBoundary
import com.example.data.geo.GeoMath
import com.example.data.geo.LatLon
import com.example.data.geo.MapTilerStatus
import com.example.data.geo.OblastBoundary
import com.example.data.geo.OsmShelterPoint
import com.example.data.geo.OsmTileEngine
import com.example.data.geo.RaionBoundary
import com.example.data.model.AutoSyncHealth
import com.example.data.model.ConnectionStatusKind
import com.example.data.model.HomeLocation
import com.example.data.model.MapLayersConfig
import com.example.data.model.MapThemeMode
import com.example.data.model.RadarTarget
import com.example.data.model.RegionAlertState
import com.example.data.model.TacticalEventKind
import com.example.data.model.ThreatType
import com.example.data.telegram.TargetGeoParser
import com.example.ui.NearbySheltersUiState
import com.example.ui.RadarUiState
import com.example.ui.RadarViewModel
import com.example.ui.TimelinePlaybackState
import com.example.ui.components.ActiveThreatsDrawerSheet
import com.example.ui.components.CityDetailCard
import com.example.ui.components.HomeLocationPickerSheet
import com.example.ui.components.IconLegendDialog
import com.example.ui.components.OblastDetailCard
import com.example.ui.components.RadarMapCanvas
import com.example.ui.components.RaionDetailCard
import com.example.ui.components.ShelterDetailCard
import com.example.ui.components.SummaryDialog
import com.example.ui.components.TacticalLegendDisclaimerStrip
import com.example.ui.components.TargetDetailCard
import com.example.ui.components.resolveThreatColor
import com.example.ui.components.shareMapSnapshotWithWatermark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIsLightTheme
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
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThreatAviationPurple
import com.example.ui.theme.ThreatBallisticRed
import com.example.ui.theme.ThreatCabBlue
import com.example.ui.theme.ThreatMissileOrange
import com.example.ui.theme.ThreatUavAmber
import com.example.ui.util.compassDirectionShort
import com.example.ui.util.formatDurationClock
import com.example.ui.util.formatTimeHm
import com.example.ui.util.formatTimeHms
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

private val FilterChipOptions = listOf(
    null to "Усі",
    ThreatType.UAV to "БпЛА",
    ThreatType.CRUISE_MISSILE to "Ракети",
    ThreatType.BALLISTIC to "Балістика",
    ThreatType.CAB_GLIDE_BOMB to "КАБ",
    ThreatType.AVIATION to "Авіація",
    ThreatType.RECON_DRONE to "Розвід"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadarScreen(
    uiState: RadarUiState,
    onRefresh: () -> Unit,
    onSetFilter: (ThreatType?) -> Unit,
    onSelectTarget: (RadarTarget?) -> Unit,
    onSelectCity: (CityBoundary?) -> Unit,
    onSelectRaion: (RaionBoundary?) -> Unit,
    onSelectOblast: (OblastBoundary?) -> Unit,
    onClearSelection: () -> Unit,
    onCenterMap: () -> Unit,
    onFocusHome: () -> Unit,
    onFocusKyiv: () -> Unit,
    onQuickLocateCity: (CityBoundary) -> Unit,
    onQuickLocateRaion: (RaionBoundary) -> Unit,
    onQuickLocateOblast: (OblastBoundary) -> Unit,
    onFocusCoordinate: (LatLon, Float) -> Unit = { _, _ -> },
    onSetHomeCity: (CityBoundary) -> Unit,
    onSetHomeRaion: (RaionBoundary) -> Unit,
    onSetHomeOblast: (OblastBoundary) -> Unit,
    onClearHomeLocation: () -> Unit,
    onToggleWatchlist: (String, String, String) -> Unit,
    onUpdateLayers: ((MapLayersConfig) -> MapLayersConfig) -> Unit,
    onUpdateAnimateMotion: (Boolean) -> Unit,
    onToggleHudCollapsed: (Boolean) -> Unit = {},
    onToggleQuickMute: () -> Unit,
    onJumpToTarget: (RadarTarget) -> Unit,
    onShareTargetToChat: (RadarTarget) -> Unit,
    onToggleFollowTarget: (String?) -> Unit = {},
    onBreakFollowMode: () -> Unit = {},
    onEditTargetInAdmin: (RadarTarget) -> Unit = {},
    onOpenAdminConsole: () -> Unit = {},
    onOpenAnalytics: () -> Unit = {},
    onToggleTimelinePlaying: () -> Unit = {},
    onSeekTimeline: (Long) -> Unit = {},
    onCycleTimelineSpeed: () -> Unit = {},
    onStopTimelinePlayback: () -> Unit = {},
    onToggleHeatmap: (Boolean) -> Unit = {},
    onSetMapThemeMode: (MapThemeMode) -> Unit = {},
    onToggleEconomyMode: (Boolean) -> Unit = {},
    onMarkSafeCheckIn: () -> Unit = {},
    onMarkChangelogSeen: () -> Unit = {},
    onFetchNearbyShelters: () -> Unit = {},
    onDismissNearbyShelters: () -> Unit = {},
    onSelectShelter: (OsmShelterPoint?) -> Unit = {},
    onToggleSheltersLayer: (Boolean) -> Unit = {},
    onViewportChanged: (Double, Double, Double, Double, Float) -> Unit = { _, _, _, _, _ -> },
    onSubmitMapErrorReport: (String?, String, String, Double?, Double?) -> Unit = { _, _, _, _, _ -> },
    onSoftDeleteTarget: (RadarTarget) -> Unit = {},
    onMarkAsNotTarget: (RadarTarget) -> Unit = {},
    onUndoSoftDelete: () -> Unit = {},
    onClearLastDeletedUndo: () -> Unit = {},
    onForecastTargetWithAi: (RadarTarget) -> Unit = {},
    onToggleOnlyMyRegionsFilter: () -> Unit = {},
    onBuildShareViewUri: () -> String = { "abkmonitor://view?lat=48.6500&lon=31.2000&z=1.50" },
    onToggleLightAppTheme: (Boolean) -> Unit = {},
    onToggleColorblindMode: (Boolean) -> Unit = {},
    onCompleteOnboarding: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isLightTheme = LocalIsLightTheme.current
    val cs = MaterialTheme.colorScheme
    val colorblindMode = uiState.settings.colorblindMode
    val glassPanelBg = cs.surface.copy(alpha = if (isLightTheme) 0.90f else 0.88f)
    val glassBorder = cs.outline.copy(alpha = if (isLightTheme) 0.55f else 0.72f)
    val onPanelPrimary = cs.onSurface
    val onPanelSecondary = cs.onSurfaceVariant

    // Rounded to 0.1x so pinch-zoom does NOT recompose RadarScreen 60 times/sec!
    var displayedZoom by remember { mutableFloatStateOf(1.0f) }
    var zoomTrigger by remember { mutableFloatStateOf(0f) }
    var mapBearing by remember { mutableFloatStateOf(0f) }
    var resetBearingTrigger by remember { mutableIntStateOf(0) }
    var userGpsLocation by remember { mutableStateOf<LatLon?>(null) }
    var showLayersSheet by remember { mutableStateOf(false) }
    var showHomePicker by remember { mutableStateOf(false) }
    var showMapSearch by remember { mutableStateOf(false) }
    var showLegend by remember { mutableStateOf(false) }
    var showSummaryDialog by remember { mutableStateOf(false) }
    var showThreatsSheet by remember { mutableStateOf(false) }
    var showChangelogDialog by remember { mutableStateOf(false) }
    var showSheltersSheet by remember { mutableStateOf(false) }
    var mapReportTarget by remember { mutableStateOf<RadarTarget?>(null) }
    var showMapErrorDialog by remember { mutableStateOf(false) }
    var dismissedUrgentKey by remember { mutableStateOf<String?>(null) }
    var isRulerActive by remember { mutableStateOf(false) }
    var rulerPointA by remember { mutableStateOf<LatLon?>(null) }
    var rulerPointB by remember { mutableStateOf<LatLon?>(null) }
    var mapTilerStatus by remember { mutableStateOf(MapTilerStatus.IDLE) }
    val context = LocalContext.current
    val rootView = LocalView.current
    val clipboard = LocalClipboardManager.current

    @SuppressLint("MissingPermission")
    fun readLastKnownGpsAndFocus() {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val loc = runCatching {
            lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        }.getOrNull()
        if (loc != null) {
            val coord = LatLon(loc.latitude, loc.longitude)
            userGpsLocation = coord
            onFocusCoordinate(coord, 24.0f)
        } else {
            onFocusHome()
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            readLastKnownGpsAndFocus()
        } else {
            onFocusHome()
        }
    }

    fun handleMyLocationTap() {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            readLastKnownGpsAndFocus()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    val urgentBallisticTarget = remember(uiState.allTargets) {
        uiState.allTargets.firstOrNull { it.threatType == ThreatType.BALLISTIC }
    }
    val urgentKey = urgentBallisticTarget?.id
    val showUrgentBanner = urgentBallisticTarget != null && urgentKey != dismissedUrgentKey

    val home = uiState.homeLocation
    val homeCoord = remember(home) { TargetGeoParser.resolveHomeCoordinate(home) }
    val homeColor = when (uiState.homeSectorAlertState) {
        RegionAlertState.CRITICAL -> ThreatBallisticRed
        RegionAlertState.WARNING -> ThreatUavAmber
        RegionAlertState.WATCH -> RadarCyan
        RegionAlertState.CLEAR -> if (home.isConfigured) RadarGreen else RadarCyan
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Lag-Free Two-Layer Cartographic Radar Map
        RadarMapCanvas(
            targets = uiState.filteredTargets,
            regionStatuses = uiState.regionStatuses,
            raionStatuses = uiState.raionStatuses,
            layers = uiState.settings.layers,
            homeLocation = home,
            watchlistKeys = uiState.watchlistKeys,
            customAlertRadiusKm = uiState.settings.customAlertRadiusKm,
            savedPlaces = uiState.settings.savedPlaces,
            economyModeEnabled = uiState.settings.economyModeEnabled,
            selectedTargetId = uiState.selectedTarget?.id,
            selectedCityId = uiState.selectedCity?.id,
            selectedRaionId = uiState.selectedRaion?.id,
            selectedOblastId = uiState.selectedOblast?.id,
            focusRequest = uiState.focusRequest,
            externalZoomTrigger = zoomTrigger,
            targetScale = uiState.settings.targetScale,
            animateTargetMotion = uiState.settings.animateTargetMotion,
            tacticalEvents = uiState.tacticalEvents,
            heatmapPoints = uiState.heatmapPoints,
            approachCorridors = uiState.analyticsSnapshot.kyivApproachCorridors,
            shelters = uiState.viewportShelters,
            selectedShelterId = uiState.selectedShelter?.id,
            onShelterTap = onSelectShelter,
            onViewportChanged = onViewportChanged,
            followedTargetId = uiState.followedTargetId,
            onBreakFollowMode = onBreakFollowMode,
            onZoomChanged = { rawZoom ->
                val quantized = (rawZoom * 10f).roundToInt() / 10f
                if (quantized != displayedZoom) {
                    displayedZoom = quantized
                }
                if (zoomTrigger != 0f) {
                    zoomTrigger = 0f
                }
            },
            onTargetTap = onSelectTarget,
            onCityTap = onSelectCity,
            onRaionTap = onSelectRaion,
            onOblastTap = onSelectOblast,
            onEmptyTap = onClearSelection,
            isRulerActive = isRulerActive,
            rulerPointA = rulerPointA,
            rulerPointB = rulerPointB,
            onRulerTap = { tappedCoord ->
                when {
                    rulerPointA == null -> rulerPointA = tappedCoord
                    rulerPointB == null -> rulerPointB = tappedCoord
                    else -> {
                        rulerPointA = tappedCoord
                        rulerPointB = null
                    }
                }
            },
            isLightTheme = isLightTheme,
            colorblindMode = colorblindMode,
            userGpsLocation = userGpsLocation,
            resetBearingTrigger = resetBearingTrigger,
            onBearingChanged = { b -> mapBearing = b },
            mapTilerApiKey = uiState.settings.mapTilerApiKey,
            animationQuality = uiState.settings.animationQuality,
            iconSetVariant = uiState.settings.iconSetVariant,
            targetSpeedsByType = uiState.settings.targetSpeedsByType,
            onMapTilerStatusChanged = { st -> mapTilerStatus = st }
        )

        // Subtle loading indicator pill while initial sync completes (never blank screen)
        AnimatedVisibility(
            visible = uiState.isSyncing && uiState.allTargets.isEmpty(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .testTag("radar_initial_loading_pill")
        ) {
            Surface(
                color = glassPanelBg,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, glassBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = cs.primary
                    )
                    Text(
                        text = "Синхронізація радара…",
                        style = MaterialTheme.typography.labelMedium,
                        color = onPanelPrimary
                    )
                }
            }
        }

        // Screen-edge tactical flash effect for explosion / falling impact
        val flashAlpha = remember { Animatable(0f) }
        val latestFlash = uiState.flashEvent
        LaunchedEffect(latestFlash?.id) {
            if (latestFlash != null) {
                flashAlpha.snapTo(0f)
                flashAlpha.animateTo(0.52f, animationSpec = tween(120))
                flashAlpha.animateTo(0f, animationSpec = tween(720))
            }
        }
        if (flashAlpha.value > 0.005f && latestFlash != null) {
            val flashColor = when (latestFlash.kind) {
                TacticalEventKind.EXPLOSION_IMPACT -> ThreatBallisticRed
                TacticalEventKind.FALLING_IMPACT -> ThreatUavAmber
                else -> RadarCyan
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            listOf(
                                flashColor.copy(alpha = flashAlpha.value),
                                flashColor.copy(alpha = flashAlpha.value * 0.45f),
                                Color.Transparent
                            )
                        )
                    )
                    .testTag("tactical_flash_overlay")
            )
        }

        // Atmospheric top gradient for crisp HUD contrast without darkening half the map
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (uiState.settings.isHudCollapsed) 104.dp else 172.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            cs.background.copy(alpha = if (isLightTheme) 0.72f else 0.80f),
                            Color.Transparent
                        )
                    )
                )
        )

        // 2. Compact Fixed-Height Tactical HUD + Collapsible Drawer + Filter Pills + Optional Legend
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 12.dp)
                .padding(top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Surface(
                color = glassPanelBg,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, glassBorder),
                tonalElevation = 8.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(start = 10.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_abk_foreground_1796934475854),
                                contentDescription = "ABK_MONITOR",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .border(1.2.dp, RadarAmber.copy(alpha = 0.85f), RoundedCornerShape(9.dp))
                            )
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(RadarSurface)
                                    .padding(1.5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            uiState.totalTargetUnits > 0 || uiState.activeAlertRaionsCount > 0 -> ThreatBallisticRed
                                            uiState.isSyncing -> RadarAmber
                                            else -> RadarGreen
                                        }
                                    )
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = uiState.settings.radarTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = onPanelPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            val conn = uiState.connectionStatus
                            val connBadgeColor = when (conn.kind) {
                                ConnectionStatusKind.ONLINE -> RadarGreen
                                ConnectionStatusKind.RECONNECTING -> RadarAmber
                                ConnectionStatusKind.OFFLINE -> ThreatBallisticRed
                            }
                            val connBadgeLabel = when (conn.kind) {
                                ConnectionStatusKind.ONLINE -> if (conn.lastDataMillis > 0L) {
                                    "ОНЛАЙН ${formatTimeHm(conn.lastDataMillis)}"
                                } else {
                                    "ОНЛАЙН"
                                }
                                ConnectionStatusKind.RECONNECTING -> if (uiState.isSyncing) "СИНХР" else "ЗВ'ЯЗОК…"
                                ConnectionStatusKind.OFFLINE -> "НЕМАЄ ЗВ'ЯЗКУ"
                            }
                            val telemetryLabel = buildString {
                                append("Цілей: ${uiState.totalTargetUnits}")
                                if (uiState.settings.layers.showAlertFills && uiState.activeAlertRaionsCount > 0) {
                                    append(" • Тр:${uiState.activeAlertRaionsCount}")
                                } else if (home.isConfigured && uiState.nextThreatToHomeEtaMinutes != null) {
                                    append(" • ~${uiState.nextThreatToHomeEtaMinutes}хв")
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Surface(
                                    color = connBadgeColor.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(5.dp),
                                    border = BorderStroke(1.dp, connBadgeColor.copy(alpha = 0.52f))
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                            .testTag("auto_sync_status_badge")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(connBadgeColor)
                                        )
                                        Text(
                                            text = connBadgeLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily
                                            ),
                                            color = connBadgeColor,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                Text(
                                    text = telemetryLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isAudioEnabled = uiState.settings.alerts.soundAlertsEnabled ||
                                uiState.settings.alerts.voiceAlertsEnabled
                            HudCircleAction(
                                active = !isAudioEnabled,
                                onClick = onToggleQuickMute,
                                testTag = "quick_mute_button"
                            ) {
                                Icon(
                                    imageVector = if (isAudioEnabled) {
                                        Icons.AutoMirrored.Filled.VolumeUp
                                    } else {
                                        Icons.AutoMirrored.Filled.VolumeOff
                                    },
                                    contentDescription = if (isAudioEnabled) {
                                        "Вимкнути звук та голос"
                                    } else {
                                        "Увімкнути звук та голос"
                                    },
                                    tint = if (isAudioEnabled) RadarGreen else ThreatUavAmber,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            HudCircleAction(
                                active = isLightTheme,
                                onClick = { onToggleLightAppTheme(!isLightTheme) },
                                testTag = "theme_toggle_button"
                            ) {
                                Icon(
                                    imageVector = if (isLightTheme) Icons.Default.DarkMode else Icons.Default.LightMode,
                                    contentDescription = if (isLightTheme) "Темна тема" else "Світла тема",
                                    tint = if (isLightTheme) cs.primary else onPanelPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            HudCircleAction(
                                active = showLayersSheet,
                                onClick = { showLayersSheet = true },
                                testTag = "layers_button"
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Layers,
                                    contentDescription = stringResource(R.string.action_layers),
                                    tint = if (showLayersSheet) cs.primary else onPanelPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            HudCircleAction(
                                active = !uiState.settings.isHudCollapsed,
                                onClick = { onToggleHudCollapsed(!uiState.settings.isHudCollapsed) },
                                testTag = "hud_collapse_toggle"
                            ) {
                                Icon(
                                    imageVector = if (uiState.settings.isHudCollapsed) {
                                        Icons.Default.KeyboardArrowDown
                                    } else {
                                        Icons.Default.KeyboardArrowUp
                                    },
                                    contentDescription = if (uiState.settings.isHudCollapsed) {
                                        "Розгорнути панель"
                                    } else {
                                        "Згорнути панель"
                                    },
                                    tint = if (!uiState.settings.isHudCollapsed) RadarAmber else TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = !uiState.settings.isHudCollapsed) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            HorizontalDivider(color = RadarBorderSubtle.copy(alpha = 0.6f), thickness = 1.dp)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .clickable { showHomePicker = true }
                                    .padding(horizontal = 12.dp)
                                    .testTag("home_sector_selector_bar"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(homeColor)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (home.isConfigured) {
                                            "Мій сектор: ${home.displayLabel}"
                                        } else {
                                            "Моє місто / район: вся Україна"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    color = homeColor.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, homeColor.copy(alpha = 0.55f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = when {
                                                !home.isConfigured -> "Обрати"
                                                uiState.nextThreatToHomeEtaMinutes != null -> "~${uiState.nextThreatToHomeEtaMinutes} хв"
                                                uiState.homeSectorAlertState == RegionAlertState.CRITICAL -> "ТРИВОГА"
                                                uiState.homeSectorAlertState == RegionAlertState.WARNING -> "ЗАГРОЗА"
                                                else -> "Чисто"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = homeColor
                                        )
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = homeColor,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = RadarBorderSubtle.copy(alpha = 0.45f), thickness = 1.dp)
                            TelemetryBreakdownStrip(uiState = uiState)

                            HorizontalDivider(color = RadarBorderSubtle.copy(alpha = 0.45f), thickness = 1.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PrecisionClockBadge()
                                    SyncAgeChip(
                                        lastSyncMillis = uiState.lastSyncMillis,
                                        intervalSeconds = uiState.settings.refreshIntervalSeconds,
                                        isAutoActive = uiState.autoSyncHealth == AutoSyncHealth.ACTIVE
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    HudUtilityPill(
                                        label = if (uiState.isSyncing) "Синхр…" else "Оновити",
                                        icon = Icons.Default.Refresh,
                                        accent = RadarAmber,
                                        active = uiState.isSyncing,
                                        testTag = "refresh_radar_button",
                                        onClick = onRefresh
                                    )
                                    HudUtilityPill(
                                        label = "Легенда",
                                        icon = Icons.Default.Info,
                                        accent = RadarCyan,
                                        active = showLegend,
                                        testTag = "map_legend_button",
                                        onClick = { showLegend = !showLegend }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Sleek Fixed-Height Threat Filter Pills powered by precomputed ViewModel counts
            val typeCounts = uiState.targetCountsByType
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChipOptions.forEach { (type, label) ->
                    val selected = uiState.activeThreatFilter == type
                    val accent = type?.let { resolveThreatColor(it, colorblindMode) } ?: cs.primary
                    val count = if (type == null) uiState.allTargets.size else (typeCounts[type] ?: 0)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onSetFilter(type) }
                            .testTag("filter_chip_${type?.name ?: "ALL"}")
                    ) {
                        Surface(
                            color = if (selected) accent.copy(alpha = 0.22f) else glassPanelBg,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, if (selected) accent else glassBorder),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (type != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(accent)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                }
                                Text(
                                    text = if (count > 0 || type == null) "$label ($count)" else label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) TextPrimary else TextSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Follow Mode Pill (only visible while actively following a target)
            val followedTarget = remember(uiState.followedTargetId, uiState.allTargets) {
                uiState.followedTargetId?.let { fid -> uiState.allTargets.firstOrNull { it.id == fid } }
            }
            if (followedTarget != null) {
                Surface(
                    color = RadarCyan.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, RadarCyan),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onToggleFollowTarget(null) }
                        .testTag("follow_mode_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GpsFixed,
                            contentDescription = "Вимкнути стеження",
                            tint = RadarCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Стеження: ${followedTarget.locationLabel} ✕",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Expandable Quick Tactical Actions Strip (visible only when top HUD is expanded)
            AnimatedVisibility(visible = !uiState.settings.isHudCollapsed) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Surface(
                            color = TacticalPanelBg,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, RadarBorderSubtle),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onOpenAnalytics)
                                .testTag("open_analytics_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Analytics,
                                    contentDescription = "Аналітика та теплова карта",
                                    tint = RadarCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Аналітика",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary
                                )
                            }
                        }
                    }

                    // Compact Horizontal Quick Utility Pills Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val currentTheme = uiState.settings.layers.themeMode
                        val nextTheme = MapThemeMode.entries[
                            (MapThemeMode.entries.indexOf(currentTheme) + 1) % MapThemeMode.entries.size
                        ]
                        HudUtilityPill(
                            label = when (currentTheme) {
                                MapThemeMode.VIRAZH_GREEN -> "Планшет"
                                MapThemeMode.DARK_TACTICAL -> "Темна"
                                MapThemeMode.LOW_LIGHT -> "Ніч"
                                MapThemeMode.TABLO_BIG_SCREEN -> "Табло"
                            },
                            icon = Icons.Default.Palette,
                            accent = RadarCyan,
                            active = currentTheme == MapThemeMode.TABLO_BIG_SCREEN,
                            testTag = "cycle_theme_pill",
                            onClick = { onSetMapThemeMode(nextTheme) }
                        )

                        HudUtilityPill(
                            label = if (uiState.settings.onlyMyRegionsFilter) "Мої райони: ВКЛ" else "Мої райони",
                            icon = Icons.Default.MyLocation,
                            accent = RadarGreen,
                            active = uiState.settings.onlyMyRegionsFilter,
                            testTag = "only_my_regions_pill",
                            onClick = onToggleOnlyMyRegionsFilter
                        )

                        HudUtilityPill(
                            label = if (uiState.settings.economyModeEnabled) "Економ: ВКЛ" else "Економ",
                            icon = Icons.Default.BatterySaver,
                            accent = RadarAmber,
                            active = uiState.settings.economyModeEnabled,
                            testTag = "economy_mode_pill",
                            onClick = { onToggleEconomyMode(!uiState.settings.economyModeEnabled) }
                        )

                        val safeTime = uiState.settings.lastSafeCheckInMillis
                        HudUtilityPill(
                            label = if (safeTime != null) "В безпеці ${formatTimeHm(safeTime)}" else "Я в безпеці",
                            icon = Icons.Default.VerifiedUser,
                            accent = RadarGreen,
                            active = safeTime != null,
                            testTag = "safe_checkin_pill",
                            onClick = onMarkSafeCheckIn
                        )

                        val sheltersPillLabel = when {
                            uiState.isLoadingShelters -> "Укриття…"
                            uiState.settings.layers.showShelters && uiState.viewportShelters.isNotEmpty() ->
                                "Укриття (${uiState.viewportShelters.size})"
                            uiState.settings.layers.showShelters && !uiState.sheltersError.isNullOrBlank() ->
                                "Укриття !"
                            else -> "Укриття"
                        }
                        HudUtilityPill(
                            label = sheltersPillLabel,
                            icon = Icons.Default.Shield,
                            accent = if (!uiState.sheltersError.isNullOrBlank() && uiState.viewportShelters.isEmpty()) ThreatUavAmber else RadarCyan,
                            active = uiState.settings.layers.showShelters || uiState.nearbySheltersState is NearbySheltersUiState.Success,
                            testTag = "nearby_shelters_pill",
                            onClick = {
                                if (!uiState.settings.layers.showShelters) {
                                    onToggleSheltersLayer(true)
                                }
                                showSheltersSheet = true
                                onFetchNearbyShelters()
                            }
                        )

                        HudUtilityPill(
                            label = "Поділитись",
                            icon = Icons.Default.Share,
                            accent = onPanelPrimary,
                            active = false,
                            testTag = "share_radar_view_pill",
                            onClick = {
                                shareMapSnapshotWithWatermark(
                                    context = context,
                                    targetView = rootView,
                                    activeTargetCount = uiState.totalTargetUnits
                                )
                            }
                        )

                        HudUtilityPill(
                            label = "Помилка",
                            icon = Icons.Default.Flag,
                            accent = ThreatUavAmber,
                            active = false,
                            testTag = "report_map_error_pill",
                            onClick = {
                                mapReportTarget = uiState.selectedTarget
                                showMapErrorDialog = true
                            }
                        )

                        val hasUnseenChangelog = uiState.settings.lastSeenChangelogVersion < RadarViewModel.CURRENT_CHANGELOG_VERSION
                        HudUtilityPill(
                            label = if (hasUnseenChangelog) "Що нового •" else "Що нового",
                            icon = Icons.Default.AutoAwesome,
                            accent = if (hasUnseenChangelog) RadarAmber else TextSecondary,
                            active = hasUnseenChangelog,
                            testTag = "changelog_pill",
                            onClick = { showChangelogDialog = true }
                        )
                    }
                }
            }

            // Небосхил-style Urgent Ballistic Launch Banner
            AnimatedVisibility(
                visible = showUrgentBanner,
                enter = slideInVertically(animationSpec = spring()) { -it } + fadeIn(),
                exit = fadeOut()
            ) {
                urgentBallisticTarget?.let { bt ->
                    val originText = bt.launchOriginLabel?.let { "Пуск з: $it" } ?: "Фіксація пуску БР"
                    val destText = bt.destinationLabel?.let { " • Напрямок: $it" }
                        ?: " • Сектор: ${bt.locationLabel}"
                    Surface(
                        color = Color(0xEC240A10),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.2.dp, ThreatBallisticRed.copy(alpha = 0.85f)),
                        tonalElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectTarget(bt) }
                            .testTag("urgent_ballistic_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(ThreatBallisticRed.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = "Загроза балістики",
                                        tint = ThreatBallisticRed,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "ЗАГРОЗА БАЛІСТИКИ",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = ThreatBallisticRed
                                    )
                                    Text(
                                        text = "$originText$destText",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = { dismissedUrgentKey = bt.id },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Сховати попередження",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

        }

        // Icon Legend Dialog (Idea #3)
        if (showLegend) {
            IconLegendDialog(
                colorblindMode = colorblindMode,
                iconSetVariant = uiState.settings.iconSetVariant,
                onDismiss = { showLegend = false }
            )
        }

        // One-tap Summary Dialog (Idea #10)
        if (showSummaryDialog) {
            SummaryDialog(
                targets = uiState.allTargets,
                referenceCoord = userGpsLocation ?: homeCoord,
                referenceLabel = if (userGpsLocation != null) "GPS" else home.displayLabel.ifBlank { "Центр" },
                colorblindMode = colorblindMode,
                onJumpToTarget = onJumpToTarget,
                onDismiss = { showSummaryDialog = false }
            )
        }

        // 3. Bottom Stack: Attribution Badge + Floating Map Controls + Bottom Dock Card
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (uiState.settings.layers.showOsmBaseMap && uiState.settings.mapTilerApiKey.isNotBlank()) {
                Surface(
                    color = glassPanelBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, glassBorder),
                    modifier = Modifier.testTag("maptiler_attribution_badge")
                ) {
                    Text(
                        text = if (mapTilerStatus == MapTilerStatus.ERROR_FALLBACK) {
                            "${OsmTileEngine.MAPTILER_ATTRIBUTION} • резервна карта"
                        } else {
                            OsmTileEngine.MAPTILER_ATTRIBUTION
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = onPanelSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                // Bottom-Left: єТривога-style (+ / - pill) + Center / Home circles
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        color = TacticalPanelBg,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, RadarBorderSubtle)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = { zoomTrigger = 1.38f },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("zoom_in_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.action_zoom_in), tint = TextPrimary)
                            }
                            Text(
                                text = String.format(Locale.US, "%.1fx", displayedZoom),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = RadarAmber
                            )
                            IconButton(
                                onClick = { zoomTrigger = 0.72f },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("zoom_out_button")
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.action_zoom_out), tint = TextPrimary)
                            }
                        }
                    }

                    // Compass / North Up button (rotates with map bearing, resets to 0° on tap — Idea #5)
                    if (kotlin.math.abs(mapBearing) > 1.0f) {
                        Surface(
                            color = glassPanelBg,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.72f))
                        ) {
                            IconButton(
                                onClick = { resetBearingTrigger++ },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("compass_north_up_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Explore,
                                    contentDescription = "Повернути на північ",
                                    tint = cs.primary,
                                    modifier = Modifier.graphicsLayer { rotationZ = mapBearing }
                                )
                            }
                        }
                    }

                    // My Location (live GPS dot with fallback to home sector — Idea #4)
                    Surface(
                        color = glassPanelBg,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, if (userGpsLocation != null) cs.primary else glassBorder)
                    ) {
                        IconButton(
                            onClick = { handleMyLocationTap() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("my_location_gps_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MyLocation,
                                contentDescription = "Моє місцезнаходження",
                                tint = if (userGpsLocation != null) cs.primary else onPanelPrimary
                            )
                        }
                    }

                    Surface(
                        color = glassPanelBg,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, glassBorder)
                    ) {
                        IconButton(
                            onClick = onCenterMap,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("center_map_button")
                        ) {
                            Icon(Icons.Default.GpsFixed, contentDescription = stringResource(R.string.action_center_map), tint = onPanelPrimary)
                        }
                    }

                    if (home.isConfigured) {
                        Surface(
                            color = glassPanelBg,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, RadarGreen.copy(alpha = 0.75f))
                        ) {
                            IconButton(
                                onClick = onFocusHome,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("focus_home_button")
                            ) {
                                Icon(Icons.Default.Home, contentDescription = "До мого міста", tint = RadarGreen)
                            }
                        }
                    }
                }

                // Bottom-Right: Active Threats Drawer, 1-Tap Map Theme, Search + Київ focus
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val hasBallistic = uiState.allTargets.any { it.threatType == ThreatType.BALLISTIC }
                    val drawerAccent = when {
                        hasBallistic -> ThreatBallisticRed
                        uiState.totalTargetUnits > 0 -> ThreatUavAmber
                        else -> RadarCyan
                    }
                    Surface(
                        color = TacticalPanelBg,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(
                            1.dp,
                            if (uiState.totalTargetUnits > 0) drawerAccent.copy(alpha = 0.72f) else RadarBorderSubtle
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .clickable { showThreatsSheet = true }
                            .testTag("active_targets_drawer_button")
                    ) {
                        Column(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Radar,
                                contentDescription = "Список активних цілей та тривог",
                                tint = drawerAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "${uiState.totalTargetUnits}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                fontWeight = FontWeight.Bold,
                                color = drawerAccent
                            )
                        }
                    }

                    Surface(
                        color = if (isRulerActive) RadarCyan.copy(alpha = 0.22f) else TacticalPanelBg,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, if (isRulerActive) RadarCyan else RadarBorderSubtle)
                    ) {
                        IconButton(
                            onClick = {
                                if (isRulerActive) {
                                    isRulerActive = false
                                    rulerPointA = null
                                    rulerPointB = null
                                } else {
                                    isRulerActive = true
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pvo_ruler_toggle_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Straighten,
                                contentDescription = "Тактична лінійка ППО (відстань та азимут)",
                                tint = if (isRulerActive) RadarCyan else TextPrimary
                            )
                        }
                    }

                    Surface(
                        color = TacticalPanelBg,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, RadarBorderSubtle)
                    ) {
                        IconButton(
                            onClick = { showMapSearch = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("map_search_button")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Знайти село або місто", tint = TextPrimary)
                        }
                    }

                    // One-tap Summary button ("Зведення" — Idea #10)
                    Surface(
                        color = glassPanelBg,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, glassBorder)
                    ) {
                        IconButton(
                            onClick = { showSummaryDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("summary_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Summarize,
                                contentDescription = "Зведення цілей у повітрі",
                                tint = cs.primary
                            )
                        }
                    }

                    Surface(
                        color = glassPanelBg,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, RadarAmber.copy(alpha = 0.58f)),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onFocusKyiv)
                            .testTag("kyiv_focus_button")
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Київ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = RadarAmber
                            )
                        }
                    }
                }
            }

            // Interactive PVO Tactical Ruler Telemetry Bar (Distance + Azimuth + Flight Times)
            AnimatedVisibility(
                visible = isRulerActive,
                enter = slideInVertically(animationSpec = spring()) { it } + fadeIn(),
                exit = fadeOut()
            ) {
                VirazhRulerBar(
                    pointA = rulerPointA,
                    pointB = rulerPointB,
                    homeCoord = homeCoord,
                    onUseHomeAsA = {
                        if (homeCoord != null) {
                            rulerPointA = homeCoord
                            rulerPointB = null
                        }
                    },
                    onReset = {
                        rulerPointA = null
                        rulerPointB = null
                    },
                    onClose = {
                        isRulerActive = false
                        rulerPointA = null
                        rulerPointB = null
                    }
                )
            }

            // 24h Historical Timeline Playback Scrubber
            AnimatedVisibility(
                visible = uiState.timelineState.isActive,
                enter = slideInVertically(animationSpec = spring()) { it } + fadeIn(),
                exit = fadeOut()
            ) {
                TimelinePlaybackBar(
                    timeline = uiState.timelineState,
                    onTogglePlay = onToggleTimelinePlaying,
                    onSeek = onSeekTimeline,
                    onCycleSpeed = onCycleTimelineSpeed,
                    onClose = onStopTimelinePlayback
                )
            }

            // Soft-Delete Undo Banner (visible strictly for superadmin after hiding a target)
            val isSuperadmin = uiState.currentUserRole == com.example.data.firebase.UserRoleKind.SUPERADMIN
            AnimatedVisibility(
                visible = isSuperadmin && uiState.lastDeletedTrackId != null,
                enter = slideInVertically(animationSpec = spring()) { it } + fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    color = TacticalPanelBg,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, RadarAmber.copy(alpha = 0.72f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("undo_soft_delete_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Ціль прибрано з планшета",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = onUndoSoftDelete,
                                modifier = Modifier.testTag("undo_soft_delete_button")
                            ) {
                                Icon(Icons.Default.Undo, contentDescription = null, tint = RadarAmber, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Скасувати", color = RadarAmber, fontWeight = FontWeight.Bold)
                            }
                            IconButton(
                                onClick = onClearLastDeletedUndo,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Закрити", tint = TextSecondary)
                            }
                        }
                    }
                }
            }

            // Clickable Recent Parsed Messages Strip (when no target card covers the dock)
            val recentFeed = remember(uiState.parsedMessages) {
                uiState.parsedMessages
                    .filter { it.threatType != ThreatType.INFO }
                    .take(5)
            }
            if (uiState.selectedTarget == null &&
                uiState.selectedCity == null &&
                uiState.selectedRaion == null &&
                uiState.selectedOblast == null &&
                uiState.selectedShelter == null &&
                !isRulerActive &&
                !uiState.timelineState.isActive &&
                recentFeed.isNotEmpty()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    recentFeed.forEach { msg ->
                        val locLabel = msg.cityNameRu ?: msg.targetCityNameRu ?: msg.channelTitle
                        Surface(
                            color = TacticalPanelBg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, msg.threatType.color.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val matchingTarget = uiState.allTargets.firstOrNull { t ->
                                        t.messageIds.contains(msg.id) ||
                                            (msg.cityId != null && t.cityId == msg.cityId && t.threatType == msg.threatType)
                                    }
                                    if (matchingTarget != null) {
                                        onJumpToTarget(matchingTarget)
                                    } else if (msg.coordinate != null) {
                                        onFocusCoordinate(msg.coordinate, 2.7f)
                                    }
                                }
                                .testTag("recent_message_chip_${msg.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = formatTimeHm(msg.timestampMillis),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = TextSecondary
                                )
                                Text(
                                    text = msg.threatType.shortCode,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = msg.threatType.color
                                )
                                Text(
                                    text = locLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 4. Bottom Dock: Inspector Cards OR Home Sector Live Summary
            Box(modifier = Modifier.fillMaxWidth()) {
                val hasSelection = uiState.selectedTarget != null ||
                    uiState.selectedCity != null ||
                    uiState.selectedRaion != null ||
                    uiState.selectedOblast != null ||
                    uiState.selectedShelter != null

                androidx.compose.animation.AnimatedVisibility(
                    visible = hasSelection,
                    enter = slideInVertically(animationSpec = spring()) { it } + fadeIn(),
                    exit = slideOutVertically(animationSpec = spring()) { it } + fadeOut()
                ) {
                    when {
                        uiState.selectedTarget != null -> TargetDetailCard(
                            target = uiState.selectedTarget,
                            homeLocation = home,
                            customAlertRadiusKm = uiState.settings.customAlertRadiusKm,
                            savedPlaces = uiState.settings.savedPlaces,
                            isFollowed = uiState.followedTargetId == uiState.selectedTarget.id,
                            isSuperadmin = isSuperadmin,
                            isAiForecasting = uiState.aiForecastingTargetId == uiState.selectedTarget.id,
                            onToggleFollow = { onToggleFollowTarget(it.id) },
                            onEditTarget = onEditTargetInAdmin,
                            onShareToChat = onShareTargetToChat,
                            onForecastWithAi = onForecastTargetWithAi,
                            onReportMapError = { tgt ->
                                mapReportTarget = tgt
                                showMapErrorDialog = true
                            },
                            onSoftDeleteTarget = onSoftDeleteTarget,
                            onMarkAsNotTarget = onMarkAsNotTarget,
                            colorblindMode = colorblindMode,
                            onClose = onClearSelection
                        )
                        uiState.selectedCity != null -> CityDetailCard(
                            city = uiState.selectedCity,
                            targetsInCity = uiState.allTargets.filter { it.cityId == uiState.selectedCity.id },
                            raionStatus = uiState.raionStatuses[uiState.selectedCity.raionId],
                            isHomeCity = home.cityId == uiState.selectedCity.id,
                            isWatchlisted = uiState.watchlistKeys.contains("city:${uiState.selectedCity.id}"),
                            onSetAsHome = { onSetHomeCity(uiState.selectedCity) },
                            onToggleWatchlist = {
                                onToggleWatchlist("city", uiState.selectedCity.id, uiState.selectedCity.nameUk)
                            },
                            onClose = onClearSelection
                        )
                        uiState.selectedRaion != null -> RaionDetailCard(
                            raion = uiState.selectedRaion,
                            status = uiState.raionStatuses[uiState.selectedRaion.id],
                            isHomeRaion = home.raionId == uiState.selectedRaion.id && home.cityId == null,
                            isWatchlisted = uiState.watchlistKeys.contains("raion:${uiState.selectedRaion.id}"),
                            onSetAsHome = { onSetHomeRaion(uiState.selectedRaion) },
                            onToggleWatchlist = {
                                onToggleWatchlist("raion", uiState.selectedRaion.id, uiState.selectedRaion.nameUk)
                            },
                            onClose = onClearSelection
                        )
                        uiState.selectedOblast != null -> OblastDetailCard(
                            oblast = uiState.selectedOblast,
                            status = uiState.regionStatuses[uiState.selectedOblast.id],
                            isHomeOblast = home.oblastId == uiState.selectedOblast.id && home.raionId == null && home.cityId == null,
                            isWatchlisted = uiState.watchlistKeys.contains("oblast:${uiState.selectedOblast.id}"),
                            onSetAsHome = { onSetHomeOblast(uiState.selectedOblast) },
                            onToggleWatchlist = {
                                onToggleWatchlist("oblast", uiState.selectedOblast.id, uiState.selectedOblast.nameUk)
                            },
                            onClose = onClearSelection
                        )
                        uiState.selectedShelter != null -> ShelterDetailCard(
                            shelter = uiState.selectedShelter,
                            homeLocation = home,
                            onClose = onClearSelection
                        )
                    }
                }

                if (!hasSelection) {
                    val nearestDistKm = remember(uiState.allTargets, userGpsLocation, homeCoord) {
                        val ref = userGpsLocation ?: homeCoord ?: return@remember null
                        uiState.allTargets
                            .filterNot { it.isDowned }
                            .minOfOrNull { GeoMath.distanceKm(ref, it.coordinate) }
                            ?.roundToInt()
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (nearestDistKm != null) {
                            Surface(
                                color = glassPanelBg,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, glassBorder),
                                modifier = Modifier
                                    .align(Alignment.Start)
                                    .clickable { showSummaryDialog = true }
                                    .testTag("nearest_target_distance_pill")
                            ) {
                                Text(
                                    text = "Найближча ціль: $nearestDistKm км",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (nearestDistKm <= 40) ThreatBallisticRed else cs.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        TacticalLegendDisclaimerStrip(
                            onOpenFullLegend = { showLegend = true }
                        )
                        HomeSectorDockCard(
                            uiState = uiState,
                            onPickHome = { showHomePicker = true }
                        )
                    }
                }
            }
        }
    }

    if (showHomePicker) {
        HomeLocationPickerSheet(
            currentHome = home,
            onSelectCity = onSetHomeCity,
            onSelectRaion = onSetHomeRaion,
            onSelectOblast = onSetHomeOblast,
            onClearHome = onClearHomeLocation,
            onDismiss = { showHomePicker = false }
        )
    }

    if (showMapSearch) {
        HomeLocationPickerSheet(
            currentHome = HomeLocation(),
            onSelectCity = onQuickLocateCity,
            onSelectRaion = onQuickLocateRaion,
            onSelectOblast = onQuickLocateOblast,
            onClearHome = {},
            onDismiss = { showMapSearch = false },
            title = "Швидкий пошук на мапі",
            subtitle = "Оберіть село, місто або район Києва для переходу на мапі",
            showCurrentHomeBanner = false
        )
    }

    if (showThreatsSheet) {
        ActiveThreatsDrawerSheet(
            targets = uiState.allTargets,
            regionStatuses = uiState.regionStatuses,
            homeLocation = home,
            onJumpToTarget = onJumpToTarget,
            onJumpToOblast = onQuickLocateOblast,
            onDismiss = { showThreatsSheet = false }
        )
    }

    if (showLayersSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLayersSheet = false },
            containerColor = cs.surface,
            contentColor = cs.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Шари та вигляд мапи", style = MaterialTheme.typography.headlineSmall)
                val layers = uiState.settings.layers
                LayerSwitchRow("Світла тема (день)", isLightTheme) { checked ->
                    onToggleLightAppTheme(checked)
                }
                LayerSwitchRow("Супутникова підкладка (Esri)", layers.showSatelliteBase) { checked ->
                    onUpdateLayers { it.copy(showSatelliteBase = checked) }
                }
                LayerSwitchRow("Карта вулиць і будинків (до z=20)", layers.showOsmBaseMap) { checked ->
                    onUpdateLayers { it.copy(showOsmBaseMap = checked) }
                }
                LayerSwitchRow("Режим для дальтоніків (Okabe-Ito)", colorblindMode) { checked ->
                    onToggleColorblindMode(checked)
                }
                HorizontalDivider(color = cs.outline.copy(alpha = 0.35f))
                LayerSwitchRow("Укриття на мапі (Київ / Ірпінь / OSM)", layers.showShelters) { checked ->
                    onToggleSheltersLayer(checked)
                }
                LayerSwitchRow("Живий рух цілей на мапі", uiState.settings.animateTargetMotion) { checked ->
                    onUpdateAnimateMotion(checked)
                }
                LayerSwitchRow("Конус напрямку та невизначеності", layers.showPredictionCones) { checked ->
                    onUpdateLayers { it.copy(showPredictionCones = checked) }
                }
                HorizontalDivider(color = cs.outline.copy(alpha = 0.35f))
                LayerSwitchRow("Державний кордон", layers.showNationalBorder) { checked ->
                    onUpdateLayers { it.copy(showNationalBorder = checked) }
                }
                LayerSwitchRow("Межі областей (26 регіонів)", layers.showOblastBorders) { checked ->
                    onUpdateLayers { it.copy(showOblastBorders = checked) }
                }
                LayerSwitchRow("Межі районів", layers.showRaionBorders) { checked ->
                    onUpdateLayers { it.copy(showRaionBorders = checked) }
                }
                LayerSwitchRow("Підписи міст і сіл", layers.showCityLabels) { checked ->
                    onUpdateLayers { it.copy(showCityLabels = checked) }
                }
                LayerSwitchRow("Координатна сітка та річки", layers.showRiversAndGrid) { checked ->
                    onUpdateLayers { it.copy(showRiversAndGrid = checked) }
                }
                LayerSwitchRow("Автошляхи України (М-/Н-)", layers.showHighways) { checked ->
                    onUpdateLayers { it.copy(showHighways = checked) }
                }
                LayerSwitchRow("Часті коридори підльоту", layers.showApproachCorridors) { checked ->
                    onUpdateLayers { it.copy(showApproachCorridors = checked) }
                }
                LayerSwitchRow("Підсвітка зон тривоги на мапі", layers.showAlertFills) { checked ->
                    onUpdateLayers { it.copy(showAlertFills = checked) }
                }
                LayerSwitchRow("Маршрути (при натисканні) та БР", layers.showTrajectoryVectors) { checked ->
                    onUpdateLayers { it.copy(showTrajectoryVectors = checked) }
                }
                LayerSwitchRow("Теплова карта за 7 днів", layers.showWeeklyHeatmap) { checked ->
                    onToggleHeatmap(checked)
                }
            }
        }
    }

    if (showSheltersSheet) {
        ModalBottomSheet(
            onDismissRequest = {
                showSheltersSheet = false
                onDismissNearbyShelters()
            },
            containerColor = RadarSurface,
            contentColor = TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Найближчі укриття (Київ / Ірпінь / OSM)", style = MaterialTheme.typography.headlineSmall, color = RadarCyan)
                when (val st = uiState.nearbySheltersState) {
                    NearbySheltersUiState.Idle, NearbySheltersUiState.Loading -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = RadarCyan, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Пошук укриттів у радіусі 3.5 км...", color = TextSecondary)
                        }
                    }
                    is NearbySheltersUiState.Error -> {
                        Text(st.message, color = ThreatBallisticRed, style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(
                            onClick = onFetchNearbyShelters,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("Спробувати знову", color = RadarCyan)
                        }
                    }
                    is NearbySheltersUiState.Success -> {
                        Text(
                            text = "Сектор: ${st.centerLabel} • Знайдено: ${st.shelters.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        if (st.shelters.isEmpty()) {
                            Text(
                                text = "Поруч не знайдено позначених укриттів у джерелах КМДА / Ірпеня / OpenStreetMap (радіус 3.5 км).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.heightIn(max = 320.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(st.shelters, key = { it.id }) { shelter ->
                                    Surface(
                                        color = RadarSurfaceElevated,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, RadarBorderSubtle),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                if (!uiState.settings.layers.showShelters) {
                                                    onToggleSheltersLayer(true)
                                                }
                                                onSelectShelter(shelter)
                                                onFocusCoordinate(shelter.coordinate, 3.8f)
                                                showSheltersSheet = false
                                            }
                                            .testTag("shelter_item_${shelter.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(shelter.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                                if (shelter.address.isNotBlank()) {
                                                    Text(shelter.address, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                                Text(
                                                    text = "${shelter.categoryLabel} • ${shelter.sourceAttribution}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (shelter.isOfficialSource) RadarCyan else RadarGreen
                                                )
                                            }
                                            Text(
                                                text = String.format(Locale.US, "%.1f км", shelter.distanceKm),
                                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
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
        }
    }

    if (showMapErrorDialog) {
        val target = mapReportTarget
        var locationText by remember(target?.id) {
            mutableStateOf(target?.locationLabel ?: home.displayLabel.ifBlank { "Поточний огляд мапи" })
        }
        var commentText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showMapErrorDialog = false },
            containerColor = RadarSurfaceElevated,
            titleContentColor = TextPrimary,
            title = { Text("Повідомити про неточність на мапі") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Оператори отримають сигнал і перевірять мітку в черзі модерації.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = locationText,
                        onValueChange = { if (it.length <= 80) locationText = it },
                        label = { Text("Населений пункт / сектор") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("map_error_location_input")
                    )
                    OutlinedTextField(
                        value = commentText,
                        onValueChange = { if (it.length <= 280) commentText = it },
                        label = { Text("Що не так? (курс, збиття, дубль)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("map_error_comment_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSubmitMapErrorReport(
                            target?.id,
                            locationText.ifBlank { "Без вказівки точки" },
                            commentText.trim(),
                            target?.coordinate?.lat,
                            target?.coordinate?.lon
                        )
                        showMapErrorDialog = false
                    },
                    enabled = commentText.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = ThreatUavAmber, contentColor = RadarDeepBg),
                    modifier = Modifier.testTag("submit_map_error_button")
                ) {
                    Text("Надіслати")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMapErrorDialog = false }) {
                    Text("Скасувати", color = TextSecondary)
                }
            }
        )
    }

    if (showChangelogDialog) {
        AlertDialog(
            onDismissRequest = {
                showChangelogDialog = false
                onMarkChangelogSeen()
            },
            containerColor = RadarSurfaceElevated,
            titleContentColor = RadarAmber,
            title = { Text("Що нового в ABK_MONITOR") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("• Нові теми мапи: Тактичний зелений, Темний планшет, Нічний огляд і режим «Табло»", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    Text("• Пунктир для непідтверджених цілей і бейдж «змінено оператором»", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    Text("• Мульти-точки («Дім», «Робота», «Рідні»), кастомний радіус тривоги та найближчі укриття OSM", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    Text("• ІІ-аналітика ночі, експорт CSV та розширені права Головного адміна в чаті й пульті", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showChangelogDialog = false
                        onMarkChangelogSeen()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = RadarDeepBg)
                ) {
                    Text("Зрозуміло")
                }
            }
        )
    }
}

@Composable
private fun HudUtilityPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = if (active) accent.copy(alpha = 0.2f) else TacticalPanelBg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, if (active) accent else RadarBorderSubtle),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(13.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) TextPrimary else TextSecondary
            )
        }
    }
}

@Composable
private fun TimelinePlaybackBar(
    timeline: TimelinePlaybackState,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
    onClose: () -> Unit
) {
    val span = (timeline.windowEndMillis - timeline.windowStartMillis).coerceAtLeast(1L)
    val fraction = ((timeline.timestampMillis - timeline.windowStartMillis).toFloat() / span.toFloat()).coerceIn(0f, 1f)

    Surface(
        color = TacticalPanelBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.78f)),
        tonalElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("timeline_playback_bar")
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("timeline_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (timeline.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (timeline.isPlaying) "Пауза" else "Відтворити",
                            tint = RadarCyan
                        )
                    }
                    Column {
                        Text(
                            text = "ТАЙМЛАЙН 24 ГОД • ${formatTimeHm(timeline.timestampMillis)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = RadarCyan
                        )
                        Text(
                            text = "${formatTimeHm(timeline.windowStartMillis)} — ${formatTimeHm(timeline.windowEndMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        color = RadarAmber.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, RadarAmber.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onCycleSpeed)
                            .testTag("timeline_speed_button")
                    ) {
                        Text(
                            text = "${timeline.speedMultiplier}x",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = RadarAmber,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("timeline_close_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Вийти з таймлайну", tint = TextSecondary)
                    }
                }
            }
            Slider(
                value = fraction,
                onValueChange = { f ->
                    val targetTs = timeline.windowStartMillis + (span * f).toLong()
                    onSeek(targetTs)
                },
                colors = SliderDefaults.colors(
                    thumbColor = RadarCyan,
                    activeTrackColor = RadarCyan,
                    inactiveTrackColor = RadarBorderSubtle
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("timeline_slider")
            )
        }
    }
}

@Composable
private fun VirazhRulerBar(
    pointA: LatLon?,
    pointB: LatLon?,
    homeCoord: LatLon?,
    onUseHomeAsA: () -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit
) {
    val metrics = remember(pointA, pointB) {
        if (pointA != null && pointB != null) {
            val km = GeoMath.distanceKm(pointA, pointB)
            val az = ((GeoMath.bearingDegrees(pointA, pointB).roundToInt() % 360) + 360) % 360
            val dir = compassDirectionShort(az.toFloat())
            val uavMin = ((km / 185.0) * 60.0).roundToInt().coerceAtLeast(1)
            val krMin = ((km / 850.0) * 60.0).roundToInt().coerceAtLeast(1)
            val blsSec = ((km / 3200.0) * 3600.0).roundToInt().coerceAtLeast(1)
            val blsStr = if (blsSec >= 60) "${blsSec / 60}хв ${blsSec % 60}с" else "${blsSec}с"
            Triple(
                "${km.roundToInt()} км • Азимут ${String.format(Locale.US, "%03d°", az)} ($dir)",
                "Підліт: БпЛА ~${uavMin}хв • КР ~${krMin}хв • БЛС ~$blsStr",
                true
            )
        } else null
    }

    Surface(
        color = TacticalPanelBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.72f)),
        tonalElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("virazh_ruler_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        metrics != null -> metrics.first
                        pointA == null -> "Лінійка ППО: торкніться точок А і Б"
                        else -> "Точка А зафіксована • торкніться точки Б"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = RadarCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metrics?.second ?: "Вимірювання дальності, азимута та часу підльоту",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (pointA == null && homeCoord != null) {
                    TextButton(onClick = onUseHomeAsA) {
                        Text("Від мене", color = RadarGreen, style = MaterialTheme.typography.labelSmall)
                    }
                } else if (pointA != null) {
                    TextButton(onClick = onReset) {
                        Text("Скинути", color = RadarAmber, style = MaterialTheme.typography.labelSmall)
                    }
                }
                IconButton(onClick = onClose, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.Close, contentDescription = "Закрити лінійку", tint = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun PrecisionClockBadge() {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }
    Surface(
        color = RadarSurfaceHighlight.copy(alpha = 0.85f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.42f))
    ) {
        Text(
            text = formatTimeHms(nowMillis),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily
            ),
            fontWeight = FontWeight.SemiBold,
            color = RadarCyan,
            modifier = Modifier
                .padding(horizontal = 6.dp, vertical = 1.dp)
                .testTag("precision_clock_badge")
        )
    }
}

@Composable
private fun TelemetryBreakdownStrip(uiState: RadarUiState) {
    val breakdown = remember(uiState.allTargets) {
        listOf(
            ThreatType.BALLISTIC,
            ThreatType.CRUISE_MISSILE,
            ThreatType.CAB_GLIDE_BOMB,
            ThreatType.AVIATION,
            ThreatType.HELICOPTER,
            ThreatType.REACTIVE_UAV,
            ThreatType.UAV,
            ThreatType.RECON_DRONE
        ).mapNotNull { type ->
            val sum = uiState.allTargets.filter { it.threatType == type }.sumOf { it.quantity }
            if (sum > 0) type to sum else null
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (uiState.settings.layers.showAlertFills) {
            Surface(
                color = RadarSurfaceHighlight.copy(alpha = 0.68f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, RadarBorderSubtle)
            ) {
                Text(
                    text = "Обл: ${uiState.activeAlertRegionsCount} • Р-н: ${uiState.activeAlertRaionsCount}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    color = if (uiState.activeAlertRaionsCount > 0) ThreatUavAmber else RadarGreen,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        if (breakdown.isEmpty()) {
            Text(
                text = "ПОВІТРЯНИЙ ПРОСТІР • МОНІТОРИНГ 24/7",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily
                ),
                color = TextSecondary
            )
        } else {
            breakdown.forEach { (type, units) ->
                Surface(
                    color = type.color.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, type.color.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "${type.shortCode} $units",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        fontWeight = FontWeight.Bold,
                        color = type.color,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncAgeChip(
    lastSyncMillis: Long,
    intervalSeconds: Int,
    isAutoActive: Boolean
) {
    var nowMillis by remember(lastSyncMillis) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lastSyncMillis) {
        if (lastSyncMillis <= 0L) return@LaunchedEffect
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val label = if (lastSyncMillis <= 0L) {
        "очік."
    } else {
        val elapsedSec = ((nowMillis - lastSyncMillis).coerceAtLeast(0L) / 1000L).toInt()
        when {
            isAutoActive && elapsedSec < intervalSeconds -> {
                val remain = (intervalSeconds - elapsedSec).coerceAtLeast(0)
                "${elapsedSec}с • -${remain}с"
            }
            elapsedSec < 60 -> "${elapsedSec}с"
            else -> "${elapsedSec / 60}хв"
        }
    }
    Surface(
        color = RadarSurfaceHighlight.copy(alpha = 0.85f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, RadarBorderSubtle)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily
            ),
            color = TextSecondary,
            modifier = Modifier
                .padding(horizontal = 5.dp, vertical = 1.dp)
                .testTag("sync_age_chip")
        )
    }
}

@Composable
private fun HudCircleAction(
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    ) {
        Surface(
            color = if (active) RadarAmber.copy(alpha = 0.22f) else RadarSurfaceHighlight.copy(alpha = 0.78f),
            shape = CircleShape,
            border = BorderStroke(1.dp, if (active) RadarAmber else RadarBorderSubtle),
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                content()
            }
        }
    }
}

@Composable
private fun MapLegendCard(onDismiss: () -> Unit) {
    Surface(
        color = TacticalPanelBg,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, RadarBorderBright),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("map_legend_card")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Умовні позначення карти", style = MaterialTheme.typography.titleSmall, color = RadarAmber)
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Закрити легенду",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                LegendDotItem("Балістика", ThreatBallisticRed)
                LegendDotItem("Крилаті КР", ThreatMissileOrange)
                LegendDotItem("БпЛА", ThreatUavAmber)
                LegendDotItem("КАБ", ThreatCabBlue)
                LegendDotItem("Авіація", ThreatAviationPurple)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                LegendDotItem("Тривога / КАБ", ThreatBallisticRed.copy(alpha = 0.75f))
                LegendDotItem("Загроза БпЛА", ThreatUavAmber.copy(alpha = 0.75f))
                LegendDotItem("Проліт / ETA", RadarCyan.copy(alpha = 0.75f))
                LegendDotItem("Мій сектор", RadarGreen)
            }
            Text(
                text = "Дані: Telegram-канали • Межі та укриття: КМДА, Ірпінь, © OpenStreetMap",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun LegendDotItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

@Composable
private fun HomeSectorDockCard(
    uiState: RadarUiState,
    onPickHome: () -> Unit
) {
    val home = uiState.homeLocation
    val sectorState = uiState.homeSectorAlertState
    val etaMin = uiState.nextThreatToHomeEtaMinutes
    val relevantCount = remember(uiState.homeRelevantTargets) {
        uiState.homeRelevantTargets.sumOf { it.quantity }
    }
    val alertUpdatedMs = uiState.homeRaionStatus?.lastUpdateMillis?.takeIf { it > 0L }
        ?: uiState.homeOblastStatus?.lastUpdateMillis?.takeIf { it > 0L }
    var nowSecMillis by remember(alertUpdatedMs, sectorState) {
        mutableLongStateOf(System.currentTimeMillis())
    }
    LaunchedEffect(alertUpdatedMs, sectorState) {
        if (home.isConfigured &&
            (sectorState == RegionAlertState.CRITICAL || sectorState == RegionAlertState.WARNING) &&
            alertUpdatedMs != null
        ) {
            while (true) {
                nowSecMillis = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }
    val elapsedClock = if (home.isConfigured &&
        (sectorState == RegionAlertState.CRITICAL || sectorState == RegionAlertState.WARNING) &&
        alertUpdatedMs != null
    ) {
        formatDurationClock(nowSecMillis - alertUpdatedMs)
    } else null
    val durationSuffix = if (elapsedClock != null) " • $elapsedClock" else ""

    val showAlertsUi = uiState.settings.layers.showAlertFills
    val accent = when {
        !home.isConfigured && showAlertsUi && uiState.activeAlertRaionsCount > 0 -> ThreatBallisticRed
        !home.isConfigured -> RadarAmber
        sectorState == RegionAlertState.CRITICAL && showAlertsUi -> ThreatBallisticRed
        sectorState == RegionAlertState.WARNING || etaMin != null -> ThreatUavAmber
        sectorState == RegionAlertState.WATCH -> RadarCyan
        else -> RadarGreen
    }

    Surface(
        color = TacticalPanelBg,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.58f)),
        tonalElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accent)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onPickHome() }
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if ((showAlertsUi && sectorState == RegionAlertState.CRITICAL) || sectorState == RegionAlertState.WARNING) {
                                Icons.Default.Warning
                            } else {
                                Icons.Default.Shield
                            },
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                !home.isConfigured && showAlertsUi && uiState.activeAlertRaionsCount > 0 ->
                                    "Тривога у ${uiState.activeAlertRaionsCount} районах України"
                                !home.isConfigured ->
                                    "Оберіть ваше місто або район"
                                etaMin != null ->
                                    "${home.displayLabel}: підліт загрози ~$etaMin хв"
                                showAlertsUi && sectorState == RegionAlertState.CRITICAL ->
                                    "${home.displayLabel}: ПОВІТРЯНА ТРИВОГА"
                                sectorState == RegionAlertState.WARNING ->
                                    "${home.displayLabel}: загроза у секторі ($relevantCount)"
                                else ->
                                    "${home.displayLabel}: у вашому секторі чисто"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                !home.isConfigured ->
                                    "Щоб отримувати сповіщення лише для вашого сектора"
                                relevantCount > 0 ->
                                    "Загроз у вашому напрямку: $relevantCount • Всього: ${uiState.totalTargetUnits}$durationSuffix"
                                showAlertsUi ->
                                    "По Україні: цілей ${uiState.totalTargetUnits}, тривог у ${uiState.activeAlertRaionsCount} р-нах$durationSuffix"
                                else ->
                                    "По Україні: активних цілей у повітрі ${uiState.totalTargetUnits}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = onPickHome,
                    modifier = Modifier.testTag("pick_home_sector_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.MyLocation,
                        contentDescription = "Обрати місто чи район",
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LayerSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
