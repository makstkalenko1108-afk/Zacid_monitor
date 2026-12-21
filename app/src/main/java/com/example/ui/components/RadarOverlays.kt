package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.geo.GeoMath
import com.example.data.geo.LatLon
import com.example.data.model.IconSetVariant
import com.example.data.model.RadarTarget
import com.example.data.model.ThreatType
import com.example.ui.theme.DisclaimerAmberAccent
import com.example.ui.theme.LegendPurpleAccent
import com.example.ui.theme.LocalIsLightTheme
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * One-tap Icon Legend dialog (Idea #3) showing every vector threat silhouette,
 * confirmed vs estimated states, freshness ring, and group numeric badge.
 */
@Composable
fun IconLegendDialog(
    colorblindMode: Boolean,
    iconSetVariant: IconSetVariant = IconSetVariant.REALISTIC_WHITE,
    onDismiss: () -> Unit
) {
    val isLight = LocalIsLightTheme.current
    val cs = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 460.dp)
                .testTag("icon_legend_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.65f))
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 18.dp, vertical = 14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Легенда значків",
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("legend_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Закрити легенду",
                            tint = cs.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = cs.outline.copy(alpha = 0.35f))

                // Visual preview strip: the 5 exact color-coded tactical icons on dark, light, and charcoal backgrounds
                val previewSprites = listOf<Pair<ThreatType, Int?>>(
                    ThreatType.UAV to R.drawable.ic_target_uav_green,
                    ThreatType.REACTIVE_UAV to R.drawable.ic_target_reactive_orange,
                    ThreatType.CRUISE_MISSILE to R.drawable.ic_target_kh101_red,
                    ThreatType.CRUISE_MISSILE to R.drawable.ic_target_kalibr_purple,
                    ThreatType.INFO to R.drawable.ic_target_unknown_gray
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, cs.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .testTag("icon_preview_3bg_sheet")
                ) {
                    listOf(
                        Color(0xFF000000) to false,
                        Color(0xFF111827) to false,
                        Color(0xFFE8EDF2) to true
                    ).forEach { (stripBg, stripIsLight) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(stripBg)
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            previewSprites.forEach { (t, resId) ->
                                TargetLegendGlyph(
                                    threatType = t,
                                    colorblindMode = colorblindMode,
                                    isLightSurface = stripIsLight,
                                    glyphSize = 32.dp,
                                    iconSetVariant = iconSetVariant,
                                    overrideSpriteRes = resId
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = cs.outline.copy(alpha = 0.35f))

                val items = listOf(
                    Triple(ThreatType.UAV, R.drawable.ic_target_uav_green, "БпЛА / Шахед звичайний (зелений)"),
                    Triple(ThreatType.REACTIVE_UAV, R.drawable.ic_target_reactive_orange, "Реактивний БпЛА / Герань-4 (помаранчевий)"),
                    Triple(ThreatType.CRUISE_MISSILE, R.drawable.ic_target_kh101_red, "Х-101 / Крилата ракета (червона)"),
                    Triple(ThreatType.CRUISE_MISSILE, R.drawable.ic_target_kalibr_purple, "КР «Калібр» (фіолетова)"),
                    Triple(ThreatType.INFO, R.drawable.ic_target_unknown_gray, "Невстановлений тип (сірий)"),
                    Triple(ThreatType.BALLISTIC, R.drawable.ic_target_ballistic, "Балістична ракета / Іскандер-М"),
                    Triple(ThreatType.REACTIVE_UAV, R.drawable.ic_target_geran5, "Герань-5"),
                    Triple(ThreatType.BALLISTIC, R.drawable.ic_target_tochka, "Точка-У"),
                    Triple(ThreatType.BALLISTIC, R.drawable.ic_target_kn23, "KN-23"),
                    Triple(ThreatType.BALLISTIC, R.drawable.ic_target_s400, "С-400"),
                    Triple(ThreatType.CRUISE_MISSILE, R.drawable.ic_target_zircon, "Циркон"),
                    Triple(ThreatType.RECON_DRONE, null, "Розвід-БпЛА (вектор)"),
                    Triple(ThreatType.CAB_GLIDE_BOMB, null, "КАБ / плануюча авіабомба (вектор)"),
                    Triple(ThreatType.AVIATION, null, "Літак / бойова авіація (вектор)"),
                    Triple(ThreatType.HELICOPTER, null, "Вертоліт (вектор)")
                )

                items.forEach { (type, resId, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(cs.surfaceVariant.copy(alpha = 0.65f)),
                            contentAlignment = Alignment.Center
                        ) {
                            TargetLegendGlyph(
                                threatType = type,
                                colorblindMode = colorblindMode,
                                isLightSurface = isLight,
                                glyphSize = 30.dp,
                                iconSetVariant = iconSetVariant,
                                overrideSpriteRes = resId
                            )
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurface
                        )
                    }
                }

                HorizontalDivider(color = cs.outline.copy(alpha = 0.35f))

                // Confirmed vs Estimated visual explanation
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LegendStateChip(
                        modifier = Modifier.weight(1f),
                        threatType = ThreatType.UAV,
                        title = "Підтверджена",
                        subtitle = "Без кільця",
                        isUnconfirmed = false,
                        colorblindMode = colorblindMode,
                        isLight = isLight,
                        iconSetVariant = iconSetVariant
                    )
                    LegendStateChip(
                        modifier = Modifier.weight(1f),
                        threatType = ThreatType.UAV,
                        title = "Розрахункова",
                        subtitle = "Яскрава + тонке кільце",
                        isUnconfirmed = true,
                        colorblindMode = colorblindMode,
                        isLight = isLight,
                        iconSetVariant = iconSetVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceVariant.copy(alpha = 0.55f)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Значки завжди яскраві та не тьмяніють з часом — зникають лише за таймером, по «збито», «падає» або «відбій».",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                        Text(
                            text = "Розрізняються реалістичною формою зверху; тонкий темний контур і тінь гарантують контраст на темній, світлій та супутниковій карті.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                        Text(
                            text = "Число на значку — кількість цілей у групі. Повні деталі відкриваються по тапу.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                        if (colorblindMode) {
                            Text(
                                text = "Увімкнено режим для дальтоніків (палітра Okabe-Ito + внутрішні мітки форм).",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendStateChip(
    threatType: ThreatType,
    title: String,
    subtitle: String,
    isUnconfirmed: Boolean,
    colorblindMode: Boolean,
    isLight: Boolean,
    iconSetVariant: IconSetVariant = IconSetVariant.REALISTIC_WHITE,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = cs.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TargetLegendGlyph(
                threatType = threatType,
                colorblindMode = colorblindMode,
                isLightSurface = isLight,
                isUnconfirmed = isUnconfirmed,
                glyphSize = 32.dp,
                iconSetVariant = iconSetVariant
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * One-tap "Зведення" (Summary) dialog (Idea #10):
 * active target counts by type + closest threat to user/home with instant jump button.
 */
@Composable
fun SummaryDialog(
    targets: List<RadarTarget>,
    referenceCoord: LatLon?,
    referenceLabel: String,
    colorblindMode: Boolean,
    onJumpToTarget: (RadarTarget) -> Unit,
    onDismiss: () -> Unit
) {
    val isLight = LocalIsLightTheme.current
    val cs = MaterialTheme.colorScheme
    val countsByType = remember(targets) {
        targets.filterNot { it.isDowned }
            .groupBy { it.threatType }
            .mapValues { (_, list) -> list.sumOf { it.quantity.coerceAtLeast(1) } }
            .entries
            .sortedByDescending { it.value }
    }
    val totalUnits = remember(countsByType) { countsByType.sumOf { it.value } }
    val closest = remember(targets, referenceCoord) {
        if (referenceCoord == null) null
        else targets
            .filterNot { it.isDowned }
            .map { t -> t to GeoMath.distanceKm(referenceCoord, t.coordinate) }
            .minByOrNull { it.second }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 440.dp)
                .testTag("summary_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.65f))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Зведення в повітрі",
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface
                        )
                        Text(
                            text = if (totalUnits == 0) "Чисте небо" else "Активних одиниць: $totalUnits",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (totalUnits == 0) cs.secondary else cs.error
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("summary_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Закрити зведення",
                            tint = cs.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = cs.outline.copy(alpha = 0.35f))

                if (countsByType.isEmpty()) {
                    Text(
                        text = "Наразі активних повітряних цілей немає.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    countsByType.forEach { (type, count) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TargetLegendGlyph(
                                    threatType = type,
                                    colorblindMode = colorblindMode,
                                    isLightSurface = isLight,
                                    glyphSize = 26.dp
                                )
                                Text(
                                    text = type.labelRu,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurface
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = resolveThreatColor(type, colorblindMode).copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "$count",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = resolveThreatColor(type, colorblindMode),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                if (closest != null) {
                    val (t, km) = closest
                    HorizontalDivider(color = cs.outline.copy(alpha = 0.35f))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cs.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, resolveThreatColor(t.threatType, colorblindMode).copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onJumpToTarget(t)
                                onDismiss()
                            }
                            .testTag("summary_closest_target_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Найближче до «$referenceLabel»",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                                Text(
                                    text = "${t.threatType.labelRu} • ${km.roundToInt()} км",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = cs.onSurface
                                )
                                if (t.locationLabel.isNotBlank()) {
                                    Text(
                                        text = t.locationLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = "Перейти до найближчої цілі",
                                tint = resolveThreatColor(t.threatType, colorblindMode)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * First-launch onboarding overlay (Idea #9): max 3 short screens, Skip / Next / Done.
 * Persisted via DataStore so users see it only once.
 */
@Composable
fun OnboardingOverlay(
    onComplete: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var page by remember { mutableIntStateOf(0) }
    val steps = remember {
        listOf(
            Triple(
                Icons.Outlined.Radar,
                "Чиста карта без зайвого шуму",
                "На карті лише чіткі силуети цілей із кільцем свіжості та напрямком руху. Торкніться будь-якого значка, щоб побачити деталі й маршрут."
            ),
            Triple(
                Icons.Outlined.Layers,
                "Чисті межі районів і країни",
                "За замовчуванням відображаються лише межі країни та районів (без зайвих підкладок і без поділу Києва на райони). За потреби можна підключити MapTiler із власним ключем у налаштуваннях."
            ),
            Triple(
                Icons.Outlined.NotificationsActive,
                "Синхронізація та сповіщення",
                "Отримуйте миттєві оновлення від операторів, налаштовуйте радіус вібрації/звуку та переглядайте швидке зведення в один дотик."
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD8050912))
            .testTag("onboarding_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(24.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.65f))
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AnimatedContent(
                    targetState = page,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "onboarding_step"
                ) { idx ->
                    val (icon, title, body) = steps[idx]
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(cs.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = title,
                                tint = cs.primary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = cs.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Dot indicators
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    steps.indices.forEach { i ->
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (i == page) 22.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (i == page) cs.primary else cs.outline.copy(alpha = 0.5f)
                                )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onComplete,
                        modifier = Modifier.testTag("onboarding_skip_button")
                    ) {
                        Text("Пропустити", color = cs.onSurfaceVariant)
                    }
                    Button(
                        onClick = {
                            if (page < steps.lastIndex) page++ else onComplete()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cs.primary,
                            contentColor = cs.onPrimary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("onboarding_next_button")
                    ) {
                        Text(if (page < steps.lastIndex) "Далі" else "Готово")
                    }
                }
            }
        }
    }
}

/**
 * Captures the current screen view as a PNG with watermark `"неофіційна інформація"`
 * and timestamp, then opens the system share sheet via FileProvider (zero storage permissions).
 */
fun shareMapSnapshotWithWatermark(
    context: Context,
    targetView: View,
    activeTargetCount: Int
) {
    runCatching {
        val w = targetView.width.coerceAtLeast(1)
        val h = targetView.height.coerceAtLeast(1)
        val footerH = (h * 0.055f).toInt().coerceIn(56, 110)
        val outBmp = Bitmap.createBitmap(w, h + footerH, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(outBmp)
        targetView.draw(canvas)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(242, 11, 16, 26)
        }
        canvas.drawRect(0f, h.toFloat(), w.toFloat(), (h + footerH).toFloat(), bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(140, 56, 189, 248)
            strokeWidth = 2f
        }
        canvas.drawLine(0f, h.toFloat(), w.toFloat(), h.toFloat(), borderPaint)

        val timestamp = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.US).format(Date())
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = (footerH * 0.34f).coerceIn(18f, 34f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val line = "ABK_MONITOR • неофіційна інформація • $timestamp • цілей: $activeTargetCount"
        val baseline = h + (footerH / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
        canvas.drawText(line, w / 2f, baseline, textPaint)

        val dir = File(context.cacheDir, "shared_maps").apply { mkdirs() }
        val file = File(dir, "abk_map_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { fos ->
            outBmp.compress(Bitmap.CompressFormat.PNG, 92, fos)
        }
        outBmp.recycle()

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                "ABK_MONITOR • неофіційна інформація • $timestamp"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(shareIntent, "Поділитися картою").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.onFailure {
        Toast.makeText(context, "Не вдалося створити знімок карти", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Compact dual-box tactical footer mirroring the user's black/white reference map:
 * - Left: dark disclaimer card with amber accent edge (unofficial / approximate course notice)
 * - Right: dark legend card with purple accent edge showing the 5 exact threat icons
 * Tapping the legend box opens the full [IconLegendDialog].
 */
@Composable
fun TacticalLegendDisclaimerStrip(
    onOpenFullLegend: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLight = LocalIsLightTheme.current
    val cardBg = if (isLight) Color(0xF0FFFFFF) else Color(0xE608090C)
    val textColor = if (isLight) Color(0xFF1F2937) else Color(0xFFE5E7EB)
    val mutedColor = if (isLight) Color(0xFF4B5563) else Color(0xFFD1D5DB)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("tactical_legend_disclaimer_strip"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Amber-accented Disclaimer Box
        Box(
            modifier = Modifier
                .weight(0.96f)
                .clip(RoundedCornerShape(8.dp))
                .background(cardBg)
                .border(1.dp, DisclaimerAmberAccent.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .height(32.dp)
                        .background(DisclaimerAmberAccent, RoundedCornerShape(2.dp))
                )
                Text(
                    text = "Карта неточна й має похибку. Не є офіційним джерелом ППО / ЗСУ.",
                    color = mutedColor,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    maxLines = 3
                )
            }
        }

        // Purple-accented 5-Icon Legend Box (clickable for full legend dialog)
        Box(
            modifier = Modifier
                .weight(1.24f)
                .clip(RoundedCornerShape(8.dp))
                .background(cardBg)
                .border(1.dp, LegendPurpleAccent.copy(alpha = 0.78f), RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenFullLegend)
                .padding(horizontal = 7.dp, vertical = 5.dp)
                .testTag("compact_legend_box")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .height(34.dp)
                        .background(LegendPurpleAccent, RoundedCornerShape(2.dp))
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactLegendItem(R.drawable.ic_target_uav_green, "БпЛА", textColor)
                        CompactLegendItem(R.drawable.ic_target_kh101_red, "Х-101/КР", textColor)
                        CompactLegendItem(R.drawable.ic_target_unknown_gray, "?", textColor)
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactLegendItem(R.drawable.ic_target_reactive_orange, "Реакт.", textColor)
                        CompactLegendItem(R.drawable.ic_target_kalibr_purple, "Калібр", textColor)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactLegendItem(
    resId: Int,
    label: String,
    textColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Image(
            painter = painterResource(id = resId),
            contentDescription = label,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            color = textColor,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}
