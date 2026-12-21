package com.example.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.AlertSettings
import com.example.data.model.AlertSoundProfile
import com.example.data.model.HomeLocation
import com.example.data.model.RadarTarget
import com.example.data.model.RegionAlertState
import com.example.data.model.TacticalEventKind
import com.example.data.model.TacticalEventMarker
import com.example.data.model.ThreatType
import com.example.data.telegram.TargetGeoParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class ThreatAudioKind {
    SHAHED,
    MISSILE,
    FALLING,
    EXPLOSION,
    PVO_DOWNED,
    HOME_ALERT,
    ALL_CLEAR
}

class RadarAlertEngine(private val context: Context) {

    companion object {
        const val CHANNEL_EMERGENCY = "skyradar_emergency"
        const val CHANNEL_TARGETS = "skyradar_targets"
        const val CHANNEL_MONITOR_STATUS = "skyradar_monitor_status"

        const val PHRASE_REACTIVE_UAV = "Загроза застосування Реактивних БпЛА"
        const val PHRASE_HIGH_SPEED = "Загроза застосування Високошвидкісних цілей"

        fun isHourInQuietWindow(hour: Int, startHour: Int, endHour: Int): Boolean {
            val h = ((hour % 24) + 24) % 24
            val s = startHour.coerceIn(0, 23)
            val e = endHour.coerceIn(0, 23)
            return when {
                s == e -> true
                s < e -> h in s until e
                else -> h >= s || h < e
            }
        }

        fun isWithinQuietHours(
            settings: AlertSettings,
            nowMillis: Long = System.currentTimeMillis(),
            isCritical: Boolean = false
        ): Boolean {
            if (!settings.quietHoursEnabled) return false
            if (isCritical && settings.quietHoursAllowCritical) return false
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }
            val currentHour = cal.get(java.util.Calendar.HOUR_OF_DAY)
            return isHourInQuietWindow(currentHour, settings.quietHoursStartHour, settings.quietHoursEndHour)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastAudioPlayMillis = 0L
    private var lastVoicePlayMillis = 0L
    private var lastVoicePhrase: String? = null

    private val ttsReady = AtomicBoolean(false)
    private val pendingSpeech = ConcurrentLinkedQueue<Pair<String, Float>>()
    private var tts: TextToSpeech? = null
    private var activeFocusRequest: Any? = null
    private val activeUtteranceIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    init {
        ensureNotificationChannels()
        initTextToSpeech(preferGoogleEngine = true)
    }

    private fun initTextToSpeech(preferGoogleEngine: Boolean) {
        runCatching {
            val appCtx = context.applicationContext
            var engineRef: TextToSpeech? = null
            val listener = TextToSpeech.OnInitListener { status ->
                if (status == TextToSpeech.SUCCESS) {
                    runCatching {
                        val instance = engineRef ?: return@runCatching
                        val ukUa = Locale("uk", "UA")
                        val uk = Locale("uk")
                        val langResult = when {
                            instance.isLanguageAvailable(ukUa) >= TextToSpeech.LANG_AVAILABLE ->
                                instance.setLanguage(ukUa)
                            instance.isLanguageAvailable(uk) >= TextToSpeech.LANG_AVAILABLE ->
                                instance.setLanguage(uk)
                            else -> instance.setLanguage(Locale.getDefault())
                        }
                        if (langResult != TextToSpeech.LANG_NOT_SUPPORTED) {
                            selectBestUkrainianVoice(instance)
                            // Natural, calm, human-like prosody
                            instance.setSpeechRate(0.98f)
                            instance.setPitch(1.03f)
                            instance.setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                    .build()
                            )
                            instance.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) {}
                                override fun onDone(utteranceId: String?) {
                                    if (utteranceId != null) activeUtteranceIds.remove(utteranceId)
                                    if (activeUtteranceIds.isEmpty()) abandonSpeechAudioFocus()
                                }
                                @Deprecated("Deprecated in Java")
                                override fun onError(utteranceId: String?) {
                                    if (utteranceId != null) activeUtteranceIds.remove(utteranceId)
                                    if (activeUtteranceIds.isEmpty()) abandonSpeechAudioFocus()
                                }
                            })
                            ttsReady.set(true)
                            drainPendingSpeech()
                        } else if (preferGoogleEngine) {
                            runCatching { instance.shutdown() }
                            initTextToSpeech(preferGoogleEngine = false)
                        }
                    }
                } else if (preferGoogleEngine) {
                    runCatching { engineRef?.shutdown() }
                    initTextToSpeech(preferGoogleEngine = false)
                }
            }
            engineRef = if (preferGoogleEngine) {
                TextToSpeech(appCtx, listener, "com.google.android.tts")
            } else {
                TextToSpeech(appCtx, listener)
            }
            tts = engineRef
        }.onFailure {
            if (preferGoogleEngine) initTextToSpeech(preferGoogleEngine = false)
        }
    }

    private fun selectBestUkrainianVoice(instance: TextToSpeech) {
        runCatching {
            val voices = instance.voices ?: return@runCatching
            val ukVoices = voices.filter { v ->
                v.locale?.language.equals("uk", ignoreCase = true)
            }
            if (ukVoices.isEmpty()) return@runCatching

            val best = ukVoices.maxByOrNull { v ->
                var score = 0
                if (v.locale?.country.equals("UA", ignoreCase = true)) score += 200
                if (!v.isNetworkConnectionRequired) score += 160
                score += when (v.quality) {
                    android.speech.tts.Voice.QUALITY_VERY_HIGH -> 120
                    android.speech.tts.Voice.QUALITY_HIGH -> 90
                    android.speech.tts.Voice.QUALITY_NORMAL -> 45
                    else -> 10
                }
                val lowerName = v.name.lowercase(Locale.US)
                if (lowerName.contains("-x-") || lowerName.contains("neural") ||
                    lowerName.contains("wavenet") || lowerName.contains("network")
                ) {
                    score += 30
                }
                if (v.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true) {
                    score -= 120
                }
                score
            }
            if (best != null) {
                instance.voice = best
            }
        }
    }

    private fun drainPendingSpeech() {
        val engine = tts ?: return
        if (!ttsReady.get()) return
        while (true) {
            val item = pendingSpeech.poll() ?: break
            speakInternal(engine, item.first, item.second)
        }
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ttsReady.set(false)
        pendingSpeech.clear()
        activeUtteranceIds.clear()
        abandonSpeechAudioFocus()
    }

    fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val emergencyChannel = NotificationChannel(
                CHANNEL_EMERGENCY,
                "Екстрені повітряні загрози",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Критичні попередження про балістику, ракети, тривоги та курс на ваш сектор"
                enableVibration(true)
                setSound(null, null)
            }

            val targetChannel = NotificationChannel(
                CHANNEL_TARGETS,
                "Повітряні цілі та оновлення",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Сповіщення про нові БпЛА, КАБ та відбій тривог"
                setSound(null, null)
            }

            val monitorChannel = NotificationChannel(
                CHANNEL_MONITOR_STATUS,
                "Фоновий радар 24/7",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Постійний фоновий моніторинг Telegram-каналів і тривог"
                setShowBadge(false)
                setSound(null, null)
            }

            nm.createNotificationChannel(emergencyChannel)
            nm.createNotificationChannel(targetChannel)
            nm.createNotificationChannel(monitorChannel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun dispatchTargetAlerts(
        newTargets: List<RadarTarget>,
        activatedHomeAlerts: List<Pair<String, RegionAlertState>>,
        clearedRegions: List<String>,
        settings: AlertSettings,
        homeLocation: HomeLocation,
        radarTitle: String
    ) {
        if (newTargets.isEmpty() && activatedHomeAlerts.isEmpty() && clearedRegions.isEmpty()) return

        val explicitReactiveUav = newTargets.firstOrNull {
            it.isReactiveUav && TargetGeoParser.matchesExplicitHomeCityDestination(it, homeLocation)
        }
        val explicitHighSpeed = newTargets.firstOrNull {
            (it.isHighSpeed || it.threatType == ThreatType.BALLISTIC) &&
                TargetGeoParser.matchesExplicitHomeCityDestination(it, homeLocation)
        }
        val ballisticTarget = newTargets.firstOrNull { it.threatType == ThreatType.BALLISTIC }

        val hasCriticalTarget = newTargets.any {
            it.threatType == ThreatType.BALLISTIC ||
                it.threatType == ThreatType.CRUISE_MISSILE ||
                it.threatType == ThreatType.AVIATION
        } || explicitReactiveUav != null || explicitHighSpeed != null
        val hasCriticalRegion = activatedHomeAlerts.any { it.second == RegionAlertState.CRITICAL }
        val hasCritical = hasCriticalTarget || hasCriticalRegion

        // Build calm voice announcement per strict rules
        val voicePhrase: String? = when {
            explicitReactiveUav != null -> PHRASE_REACTIVE_UAV
            explicitHighSpeed != null -> PHRASE_HIGH_SPEED
            ballisticTarget != null -> {
                val origin = ballisticTarget.launchOriginLabel
                if (!origin.isNullOrBlank()) {
                    "Увага. Загроза балістики з району $origin. Пройдіть в укриття."
                } else {
                    "Увага. Загроза балістики. Пройдіть в укриття."
                }
            }
            activatedHomeAlerts.isNotEmpty() -> {
                val (regionName, state) = activatedHomeAlerts.first()
                if (state == RegionAlertState.CRITICAL) {
                    "Повітряна тривога, $regionName. Пройдіть в укриття."
                } else {
                    "Увага, загроза у секторі $regionName."
                }
            }
            clearedRegions.isNotEmpty() -> "Відбій тривоги, ${clearedRegions.first()}."
            else -> null
        }

        // 1. Play gentle tone / sound profile + calm voice announcement (suppressed during quiet hours)
        val quietSuppressed = isWithinQuietHours(settings = settings, isCritical = hasCritical)
        val shouldPlayTone = !quietSuppressed &&
            settings.soundAlertsEnabled &&
            settings.soundProfile != AlertSoundProfile.SILENT &&
            (newTargets.isNotEmpty() || activatedHomeAlerts.isNotEmpty() || clearedRegions.isNotEmpty())
        val shouldSpeak = !quietSuppressed && settings.voiceAlertsEnabled && voicePhrase != null

        if (shouldPlayTone || shouldSpeak) {
            scope.launch {
                var playedTone = false
                if (shouldPlayTone) {
                    val audioKind = when {
                        newTargets.any { it.isFalling } -> ThreatAudioKind.FALLING
                        newTargets.any {
                            it.threatType == ThreatType.BALLISTIC ||
                                it.threatType == ThreatType.CRUISE_MISSILE ||
                                it.threatType == ThreatType.AVIATION ||
                                it.threatType == ThreatType.CAB_GLIDE_BOMB
                        } -> ThreatAudioKind.MISSILE
                        newTargets.any { it.threatType == ThreatType.UAV || it.threatType == ThreatType.RECON_DRONE } ->
                            ThreatAudioKind.SHAHED
                        newTargets.isEmpty() && activatedHomeAlerts.isEmpty() && clearedRegions.isNotEmpty() ->
                            ThreatAudioKind.ALL_CLEAR
                        else -> ThreatAudioKind.HOME_ALERT
                    }
                    val profile = if (audioKind == ThreatAudioKind.ALL_CLEAR) {
                        AlertSoundProfile.SOFT_CHIME
                    } else {
                        settings.soundProfile
                    }
                    val vol = if (audioKind == ThreatAudioKind.ALL_CLEAR) {
                        (settings.alertVolumePercent * 0.7f).toInt().coerceAtLeast(20)
                    } else {
                        settings.alertVolumePercent
                    }
                    playedTone = playThreatAudioSync(
                        audioKind = audioKind,
                        profile = profile,
                        volumePercent = vol,
                        respectSilentMode = settings.respectSilentMode,
                        urgent = hasCritical
                    )
                }
                if (shouldSpeak && voicePhrase != null) {
                    if (playedTone) delay(320L)
                    speakCalm(
                        phrase = voicePhrase,
                        volumePercent = settings.alertVolumePercent,
                        respectSilentMode = settings.respectSilentMode
                    )
                }
            }
        }

        // 2. Post Android system notifications immediately (both foreground & background)
        if (settings.notificationsEnabled && hasNotificationPermission()) {
            activatedHomeAlerts.forEach { (regionName, state) ->
                postRegionAlertNotification(regionName, state, radarTitle)
            }
            newTargets.take(4).forEach { target ->
                postTargetNotification(target, homeLocation, radarTitle)
            }
            if (clearedRegions.isNotEmpty()) {
                postAllClearNotification(clearedRegions, radarTitle)
            }
        }
    }

    fun dispatchTacticalTransitions(
        raionEnteredTargets: List<RadarTarget>,
        turningTowardTargets: List<RadarTarget>,
        movingAwayTargets: List<RadarTarget>,
        exitedOblastTargets: List<RadarTarget>,
        clearedTargetLabels: List<String>,
        newTacticalEvents: List<TacticalEventMarker>,
        settings: AlertSettings,
        homeLocation: HomeLocation,
        radarTitle: String
    ) {
        val explosionEvt = newTacticalEvents.firstOrNull { it.kind == TacticalEventKind.EXPLOSION_IMPACT }
        val fallingEvt = newTacticalEvents.firstOrNull { it.kind == TacticalEventKind.FALLING_IMPACT }
        val downedEvt = newTacticalEvents.firstOrNull {
            it.kind == TacticalEventKind.DOWNED || it.kind == TacticalEventKind.AIR_DEFENSE_WORK
        }

        val audioKind = when {
            explosionEvt != null -> ThreatAudioKind.EXPLOSION
            fallingEvt != null -> ThreatAudioKind.FALLING
            raionEnteredTargets.any {
                it.threatType == ThreatType.BALLISTIC || it.threatType == ThreatType.CRUISE_MISSILE
            } -> ThreatAudioKind.MISSILE
            raionEnteredTargets.isNotEmpty() -> ThreatAudioKind.SHAHED
            turningTowardTargets.isNotEmpty() -> ThreatAudioKind.MISSILE
            downedEvt != null -> ThreatAudioKind.PVO_DOWNED
            clearedTargetLabels.isNotEmpty() || exitedOblastTargets.isNotEmpty() || movingAwayTargets.isNotEmpty() ->
                ThreatAudioKind.ALL_CLEAR
            else -> null
        }

        val voicePhrase = when {
            explosionEvt != null -> "Увага! Зафіксовано вибух у районі ${explosionEvt.locationLabel}. Будьте в укритті."
            fallingEvt != null -> "Увага! Падіння цілі у районі ${fallingEvt.locationLabel}."
            raionEnteredTargets.isNotEmpty() -> {
                val t = raionEnteredTargets.first()
                "Увага! ${t.threatType.labelRu} увійшла у ваш район, ${t.locationLabel}."
            }
            turningTowardTargets.isNotEmpty() -> {
                val t = turningTowardTargets.first()
                "Увага, ціль ${t.threatType.labelRu} повернула до вас."
            }
            movingAwayTargets.isNotEmpty() -> {
                val t = movingAwayTargets.first()
                "Ціль ${t.threatType.labelRu} віддаляється."
            }
            exitedOblastTargets.isNotEmpty() -> {
                val sector = homeLocation.displayLabel.ifBlank { "вашої області" }
                "Ціль вийшла за межі $sector."
            }
            clearedTargetLabels.isNotEmpty() -> "Відбій по цілі у районі ${clearedTargetLabels.first()}."
            else -> null
        }

        val isCriticalTransition = audioKind == ThreatAudioKind.EXPLOSION || audioKind == ThreatAudioKind.MISSILE
        val quietSuppressed = isWithinQuietHours(settings = settings, isCritical = isCriticalTransition)

        if (audioKind != null && !quietSuppressed && (settings.soundAlertsEnabled || settings.voiceAlertsEnabled)) {
            scope.launch {
                var played = false
                if (settings.soundAlertsEnabled && settings.soundProfile != AlertSoundProfile.SILENT) {
                    played = playThreatAudioSync(
                        audioKind = audioKind,
                        profile = settings.soundProfile,
                        volumePercent = settings.alertVolumePercent,
                        respectSilentMode = settings.respectSilentMode,
                        urgent = audioKind == ThreatAudioKind.EXPLOSION || audioKind == ThreatAudioKind.MISSILE
                    )
                }
                if (settings.voiceAlertsEnabled && voicePhrase != null) {
                    if (played) delay(280L)
                    speakCalm(
                        phrase = voicePhrase,
                        volumePercent = settings.alertVolumePercent,
                        respectSilentMode = settings.respectSilentMode
                    )
                }
            }
        }

        if (settings.notificationsEnabled && hasNotificationPermission()) {
            raionEnteredTargets.take(2).forEach { t ->
                postCustomTacticalNotification(
                    idSeed = "raion_enter_${t.id}",
                    title = "ЦІЛЬ У ВАШОМУ РАЙОНІ: ${t.threatType.labelRu}",
                    body = "${t.locationLabel} • Швидкість ${t.calculatedSpeedKmh} км/год • $radarTitle",
                    urgent = true
                )
            }
            if (explosionEvt != null) {
                postCustomTacticalNotification(
                    idSeed = "expl_${explosionEvt.id}",
                    title = "ВИБУХ / ПРИЛІТ: ${explosionEvt.locationLabel}",
                    body = "${explosionEvt.summary} • Будьте в укритті!",
                    urgent = true
                )
            } else if (fallingEvt != null) {
                postCustomTacticalNotification(
                    idSeed = "fall_${fallingEvt.id}",
                    title = "ПАДІННЯ ЦІЛІ: ${fallingEvt.locationLabel}",
                    body = "${fallingEvt.summary} • Можливі уламки!",
                    urgent = true
                )
            } else if (turningTowardTargets.isNotEmpty()) {
                val t = turningTowardTargets.first()
                postCustomTacticalNotification(
                    idSeed = "turn_${t.id}",
                    title = "ЦІЛЬ ПОВЕРНУЛА ДО ВАС",
                    body = "${t.threatType.labelRu} поблизу ${t.locationLabel}",
                    urgent = true
                )
            } else if (exitedOblastTargets.isNotEmpty() || clearedTargetLabels.isNotEmpty()) {
                val label = clearedTargetLabels.firstOrNull() ?: exitedOblastTargets.first().locationLabel
                val title = if (exitedOblastTargets.isNotEmpty()) "Ціль вийшла з області" else "Відбій по цілі"
                postCustomTacticalNotification(
                    idSeed = "clr_$label",
                    title = "$radarTitle: $title",
                    body = "Сектор: $label",
                    urgent = false
                )
            }
        }
    }

    fun sendTestNotification(radarTitle: String, homeLabel: String? = null) {
        if (!hasNotificationPermission()) return
        ensureNotificationChannels()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            9001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val sectorText = homeLabel?.takeIf { it.isNotBlank() }?.let { " Сектор: $it." }.orEmpty()
        val notification = NotificationCompat.Builder(context, CHANNEL_EMERGENCY)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$radarTitle: Тест сповіщення")
            .setContentText("Сповіщення, фон та голосовий сигнал готові.$sectorText")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(9001, notification)
        }
    }

    fun playPreview(profile: AlertSoundProfile, volumePercent: Int) {
        if (profile == AlertSoundProfile.SILENT) return
        scope.launch {
            playSoundSync(
                profile = profile,
                volumePercent = volumePercent,
                respectSilentMode = false,
                urgent = profile == AlertSoundProfile.AIR_SIREN,
                bypassCooldown = true
            )
        }
    }

    fun previewVoicePhrase(phrase: String, volumePercent: Int) {
        scope.launch {
            speakCalm(
                phrase = phrase,
                volumePercent = volumePercent,
                respectSilentMode = false,
                bypassCooldown = true
            )
        }
    }

    private fun isDeviceSilent(): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return am.ringerMode != AudioManager.RINGER_MODE_NORMAL
    }

    private fun speakCalm(
        phrase: String,
        volumePercent: Int,
        respectSilentMode: Boolean,
        bypassCooldown: Boolean = false
    ) {
        if (respectSilentMode && isDeviceSilent()) return
        val now = System.currentTimeMillis()
        if (!bypassCooldown && phrase == lastVoicePhrase && now - lastVoicePlayMillis < 10_000L) return
        if (!bypassCooldown && now - lastVoicePlayMillis < 3_500L) return
        lastVoicePlayMillis = now
        lastVoicePhrase = phrase

        val gain = (volumePercent.coerceIn(20, 100) / 100f)
        val engine = tts
        if (engine != null && ttsReady.get()) {
            speakInternal(engine, phrase, gain)
        } else {
            pendingSpeech.offer(phrase to gain)
            if (tts == null) initTextToSpeech(preferGoogleEngine = true)
        }
    }

    private fun speakInternal(engine: TextToSpeech, phrase: String, gain: Float) {
        runCatching {
            requestSpeechAudioFocus()
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, gain)
            }
            val segments = phrase.split(Regex("(?<=[.!?;])\\s+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .ifEmpty { listOf(phrase) }
            val baseId = "abk_${System.currentTimeMillis()}"
            segments.forEachIndexed { idx, segment ->
                val uttId = "${baseId}_$idx"
                activeUtteranceIds.add(uttId)
                engine.speak(segment, TextToSpeech.QUEUE_ADD, params, uttId)
                if (idx < segments.lastIndex) {
                    engine.playSilentUtterance(150L, TextToSpeech.QUEUE_ADD, "${baseId}_pause_$idx")
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun requestSpeechAudioFocus() {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = (activeFocusRequest as? android.media.AudioFocusRequest)
                    ?: android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        .build()
                        .also { activeFocusRequest = it }
                am.requestAudioFocus(req)
            } else {
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun abandonSpeechAudioFocus() {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = activeFocusRequest as? android.media.AudioFocusRequest
                if (req != null) am.abandonAudioFocusRequest(req)
            } else {
                am.abandonAudioFocus(null)
            }
        }
    }

    private fun postRegionAlertNotification(
        regionName: String,
        alertState: RegionAlertState,
        radarTitle: String
    ) {
        val isCritical = alertState == RegionAlertState.CRITICAL
        val channelId = if (isCritical) CHANNEL_EMERGENCY else CHANNEL_TARGETS
        val title = if (isCritical) {
            "ПОВІТРЯНА ТРИВОГА ($regionName)"
        } else {
            "ЗАГРОЗА У СЕКТОРІ ($regionName)"
        }
        val body = "${alertState.labelRu} • Пройдіть в укриття • t.me/UkraineAlarmSignal"
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val notifId = ("region_alert_$regionName").hashCode()
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(if (isCritical) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    private fun postTargetNotification(
        target: RadarTarget,
        homeLocation: HomeLocation,
        radarTitle: String
    ) {
        val relevance = TargetGeoParser.evaluateHomeRelevance(target, homeLocation)
        val explicitDestMatch = TargetGeoParser.matchesExplicitHomeCityDestination(target, homeLocation)
        val isEmergency = target.threatType == ThreatType.BALLISTIC ||
            target.threatType == ThreatType.CRUISE_MISSILE ||
            target.threatType == ThreatType.AVIATION ||
            relevance.isDirectHit ||
            explicitDestMatch

        val channelId = if (isEmergency) CHANNEL_EMERGENCY else CHANNEL_TARGETS
        val cityNoticePrefix = when {
            explicitDestMatch && target.isReactiveUav -> PHRASE_REACTIVE_UAV
            explicitDestMatch && (target.isHighSpeed || target.threatType == ThreatType.BALLISTIC) -> PHRASE_HIGH_SPEED
            relevance.isDirectHit && homeLocation.isConfigured -> "ДЛЯ ${homeLocation.displayLabel.uppercase()}"
            relevance.isRelevant && homeLocation.isConfigured && relevance.etaMinutes != null ->
                "КУРС НА ${homeLocation.displayLabel.uppercase()} (~${relevance.etaMinutes}хв)"
            target.threatType == ThreatType.BALLISTIC -> "ЗАГРОЗА БАЛІСТИКИ"
            isEmergency -> "ЕКСТРЕНО"
            else -> "ЦІЛЬ"
        }
        val qtyStr = if (target.quantity > 1) " ×${target.quantity}" else ""
        val originStr = target.launchOriginLabel?.let { " • Пуск: $it" }.orEmpty()
        val courseStr = target.headingLabel?.let { " • Курс: $it" }.orEmpty()
        val etaStr = when {
            homeLocation.isConfigured && relevance.reasonRu != null -> " • ${relevance.reasonRu}"
            target.nextApproachingEtaMinutes != null -> {
                val lbl = target.nextApproachingRegionLabel ?: "наступний район"
                " • Курс на $lbl (~${target.nextApproachingEtaMinutes} хв)"
            }
            else -> ""
        }
        val demoTag = if (target.isSimulated) " [ДЕМО]" else ""

        val title = "$cityNoticePrefix$demoTag: ${target.threatType.labelRu}$qtyStr — ${target.locationLabel}"
        val body = "$radarTitle$originStr$courseStr$etaStr"

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val notifId = target.id.hashCode()
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$body\n${target.latestSummary}"))
            .setPriority(if (isEmergency) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        }
    }

    private fun postAllClearNotification(regions: List<String>, radarTitle: String) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val notifId = 7700 + regions.hashCode()
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val joined = regions.take(3).joinToString(", ")
        val notification = NotificationCompat.Builder(context, CHANNEL_TARGETS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$radarTitle: Відбій тривоги")
            .setContentText("Локаційно чисто: $joined")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    private fun postCustomTacticalNotification(
        idSeed: String,
        title: String,
        body: String,
        urgent: Boolean
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val notifId = idSeed.hashCode()
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(
            context,
            if (urgent) CHANNEL_EMERGENCY else CHANNEL_TARGETS
        )
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(if (urgent) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    private fun playThreatAudioSync(
        audioKind: ThreatAudioKind,
        profile: AlertSoundProfile,
        volumePercent: Int,
        respectSilentMode: Boolean,
        urgent: Boolean
    ): Boolean {
        val now = System.currentTimeMillis()
        val cooldown = if (audioKind == ThreatAudioKind.EXPLOSION || audioKind == ThreatAudioKind.FALLING) 1800L else 3200L
        if (now - lastAudioPlayMillis < cooldown) return false
        if (respectSilentMode && isDeviceSilent()) return false
        if (profile == AlertSoundProfile.SILENT) return false
        lastAudioPlayMillis = now

        val gain = (volumePercent.coerceIn(20, 100) / 100f)
        if (profile == AlertSoundProfile.AIR_SIREN) {
            return runCatching {
                playSynthesizedSiren(gain)
                true
            }.getOrDefault(false)
        }

        return runCatching {
            when (audioKind) {
                ThreatAudioKind.EXPLOSION -> playExplosionBlast(gain)
                ThreatAudioKind.FALLING -> playFallingTone(gain)
                ThreatAudioKind.MISSILE -> playMissileTone(gain)
                ThreatAudioKind.SHAHED -> playShahedTone(gain)
                ThreatAudioKind.PVO_DOWNED -> playSynthesizedPing(gain, doublePulse = false)
                ThreatAudioKind.HOME_ALERT -> if (profile == AlertSoundProfile.TACTICAL_BEEP) {
                    playSynthesizedPing(gain, doublePulse = urgent)
                } else {
                    playSoftChime(gain, urgent = urgent)
                }
                ThreatAudioKind.ALL_CLEAR -> playSoftChime(gain, urgent = false)
            }
            true
        }.getOrDefault(false)
    }

    private fun playSoundSync(
        profile: AlertSoundProfile,
        volumePercent: Int,
        respectSilentMode: Boolean,
        urgent: Boolean,
        bypassCooldown: Boolean = false
    ): Boolean {
        val now = System.currentTimeMillis()
        if (!bypassCooldown && now - lastAudioPlayMillis < 3500L) return false
        if (respectSilentMode && isDeviceSilent()) return false
        lastAudioPlayMillis = now

        val gain = (volumePercent.coerceIn(20, 100) / 100f)

        return runCatching {
            when (profile) {
                AlertSoundProfile.SOFT_CHIME -> {
                    playSoftChime(gain, urgent = urgent)
                    true
                }
                AlertSoundProfile.SYSTEM_ALARM -> {
                    val uri = RingtoneManager.getDefaultUri(
                        if (urgent) RingtoneManager.TYPE_ALARM else RingtoneManager.TYPE_NOTIFICATION
                    ) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    val ringtone = RingtoneManager.getRingtone(context, uri)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && ringtone != null) {
                        ringtone.volume = gain
                    }
                    ringtone?.play()
                    true
                }
                AlertSoundProfile.TACTICAL_BEEP -> {
                    playSynthesizedPing(gain, doublePulse = urgent)
                    true
                }
                AlertSoundProfile.AIR_SIREN -> {
                    playSynthesizedSiren(gain)
                    true
                }
                AlertSoundProfile.SILENT -> false
            }
        }.getOrDefault(false)
    }

    private fun playShahedTone(gain: Float) {
        // Distinct low-mid pulsed drone rotor buzz + amber warning chime
        val sampleRate = 22050
        val durationMs = 640
        val totalSamples = (sampleRate * durationMs) / 1000
        val buffer = ShortArray(totalSamples)
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val buzzMod = 0.55 + 0.45 * sin(2.0 * PI * 14.0 * t)
            val buzz = (sin(2.0 * PI * 240.0 * t) + 0.45 * sin(2.0 * PI * 480.0 * t)) * buzzMod * exp(-t * 3.2) * 0.40
            val ping = if (t >= 0.14) {
                val pt = t - 0.14
                sin(2.0 * PI * 740.0 * pt) * exp(-pt * 6.5) * 0.52
            } else 0.0
            val sample = ((buzz + ping) * gain * Short.MAX_VALUE * 0.65).toInt()
            buffer[i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        playPcmBuffer(sampleRate, buffer, urgent = false)
    }

    private fun playMissileTone(gain: Float) {
        // Sharp triple ascending tactical radar lock tones
        val sampleRate = 22050
        val durationMs = 700
        val totalSamples = (sampleRate * durationMs) / 1000
        val buffer = ShortArray(totalSamples)
        var phase = 0.0
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val active = (t in 0.0..0.16) || (t in 0.22..0.38) || (t in 0.44..0.64)
            val freq = when {
                t < 0.20 -> 940.0 + (t / 0.16) * 280.0
                t < 0.42 -> 1080.0 + ((t - 0.22) / 0.16) * 340.0
                else -> 1220.0 + ((t - 0.44) / 0.20) * 380.0
            }
            phase += 2.0 * PI * freq / sampleRate
            val env = if (active) 0.72 else 0.0
            val sample = (sin(phase) * env * gain * Short.MAX_VALUE * 0.62).toInt()
            buffer[i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        playPcmBuffer(sampleRate, buffer, urgent = true)
    }

    private fun playFallingTone(gain: Float) {
        // Distinct falling descending pitch slide + impact thud
        val sampleRate = 22050
        val durationMs = 740
        val totalSamples = (sampleRate * durationMs) / 1000
        val buffer = ShortArray(totalSamples)
        var phase = 0.0
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val p = (t / 0.60).coerceIn(0.0, 1.0)
            val whistle = if (t <= 0.60) {
                val freq = 1260.0 - 980.0 * p
                phase += 2.0 * PI * freq / sampleRate
                sin(phase) * (1.0 - p * 0.45) * 0.55
            } else 0.0
            val thud = if (t >= 0.56) {
                val tt = t - 0.56
                sin(2.0 * PI * 92.0 * tt) * exp(-tt * 14.0) * 0.85
            } else 0.0
            val sample = ((whistle + thud) * gain * Short.MAX_VALUE * 0.68).toInt()
            buffer[i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        playPcmBuffer(sampleRate, buffer, urgent = true)
    }

    private fun playExplosionBlast(gain: Float) {
        // Deep low-frequency blast impulse + sharp high alert marker beep
        val sampleRate = 22050
        val durationMs = 760
        val totalSamples = (sampleRate * durationMs) / 1000
        val buffer = ShortArray(totalSamples)
        var subPhase = 0.0
        var rnd = 0x5A3C19
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            rnd = (rnd * 1664525 + 1013904223)
            val whiteNoise = ((rnd ushr 16) and 0xFFFF) / 32768.0 - 1.0
            val subFreq = 110.0 - 68.0 * (t / 0.55).coerceIn(0.0, 1.0)
            subPhase += 2.0 * PI * subFreq / sampleRate
            val bass = sin(subPhase) * exp(-t * 5.2) * 0.85
            val crackle = whiteNoise * exp(-t * 11.5) * 0.45
            val alertBeep = if (t in 0.36..0.52) sin(2.0 * PI * 1420.0 * t) * 0.35 else 0.0
            val sample = ((bass + crackle + alertBeep) * gain * Short.MAX_VALUE * 0.72).toInt()
            buffer[i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        playPcmBuffer(sampleRate, buffer, urgent = true)
    }

    private fun playSoftChime(gain: Float, urgent: Boolean) {
        val sampleRate = 22050
        val durationMs = if (urgent) 720 else 560
        val totalSamples = (sampleRate * durationMs) / 1000
        val buffer = ShortArray(totalSamples)

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            // Two soft ascending harmonic notes (C5 -> E5 / G5), gentle exponential bell decay
            val note1 = sin(2.0 * PI * 523.25 * t) * exp(-t * 5.2) * 0.65 +
                sin(2.0 * PI * 1046.5 * t) * exp(-t * 8.0) * 0.20
            val t2 = (t - 0.16).coerceAtLeast(0.0)
            val note2 = if (t >= 0.16) {
                sin(2.0 * PI * 659.25 * t2) * exp(-t2 * 4.6) * 0.72 +
                    sin(2.0 * PI * 1318.5 * t2) * exp(-t2 * 7.5) * 0.18
            } else 0.0
            val note3 = if (urgent && t >= 0.34) {
                val t3 = t - 0.34
                sin(2.0 * PI * 783.99 * t3) * exp(-t3 * 4.5) * 0.65
            } else 0.0

            val fadeIn = (t / 0.015).coerceIn(0.0, 1.0)
            val combined = (note1 + note2 + note3) * fadeIn * 0.45
            val sample = (combined * gain * Short.MAX_VALUE).toInt()
            buffer[i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        playPcmBuffer(sampleRate, buffer, urgent = false)
    }

    private fun playSynthesizedPing(gain: Float, doublePulse: Boolean) {
        val sampleRate = 22050
        val durationMs = if (doublePulse) 620 else 420
        val totalSamples = (sampleRate * durationMs) / 1000
        val buffer = ShortArray(totalSamples)

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val freq = when {
                t < 0.14 -> 1180.0
                t < 0.21 -> 0.0
                t < 0.36 -> 1560.0
                doublePulse && t in 0.43..0.58 -> 1560.0
                else -> 0.0
            }
            val env = if (freq > 0.0) {
                val localPos = when {
                    t < 0.14 -> t / 0.14
                    t < 0.36 -> (t - 0.21) / 0.15
                    else -> (t - 0.43) / 0.15
                }.coerceIn(0.0, 1.0)
                sin(PI * localPos)
            } else 0.0

            val sample = (sin(2.0 * PI * freq * t) * env * gain * Short.MAX_VALUE * 0.65).toInt()
            buffer[i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        playPcmBuffer(sampleRate, buffer, urgent = doublePulse)
    }

    private fun playSynthesizedSiren(gain: Float) {
        val sampleRate = 22050
        val durationMs = 1250
        val totalSamples = (sampleRate * durationMs) / 1000
        val buffer = ShortArray(totalSamples)
        var phase = 0.0

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val progress = t / (durationMs / 1000.0)
            val sweep = 0.5 - 0.5 * kotlin.math.cos(2.0 * PI * 1.6 * progress)
            val freq = 460.0 + 400.0 * sweep
            phase += 2.0 * PI * freq / sampleRate

            val fade = when {
                progress < 0.08 -> progress / 0.08
                progress > 0.90 -> (1.0 - progress) / 0.10
                else -> 1.0
            }.coerceIn(0.0, 1.0)

            val sample = (sin(phase) * fade * gain * Short.MAX_VALUE * 0.60).toInt()
            buffer[i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        playPcmBuffer(sampleRate, buffer, urgent = true)
    }

    private fun playPcmBuffer(sampleRate: Int, buffer: ShortArray, urgent: Boolean) {
        val byteLen = buffer.size * 2
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(if (urgent) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(byteLen)
            .build()

        try {
            track.write(buffer, 0, buffer.size)
            track.play()
            val sleepMs = (buffer.size * 1000L / sampleRate) + 60L
            Thread.sleep(sleepMs)
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }
}
