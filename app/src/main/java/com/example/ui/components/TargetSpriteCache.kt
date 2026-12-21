package com.example.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.example.R
import com.example.data.model.ThreatType
import java.util.Locale

/**
 * Resolves the exact photo-extracted drawable sprite for a target type / subtype hint.
 * Returns null for target types without a provided reference photo (falls back to crisp vector glyph).
 */
@DrawableRes
fun resolveTargetSpriteRes(threatType: ThreatType, hintText: String? = null): Int? {
    val h = hintText.orEmpty().lowercase(Locale.ROOT)
    return when {
        // Explicit user-supplied color-coded sprites:
        // Purple: КР «Калибр» / Калібр / Kalibr
        h.contains("калібр") || h.contains("калибр") || h.contains("kalibr") -> R.drawable.ic_target_kalibr_purple
        // Orange: Реактивный БпЛА / Герань-4 / Jet drone
        h.contains("реактивн") || h.contains("герань-4") || h.contains("герань 4") || h.contains("geran-4") || h.contains("рбпла") -> R.drawable.ic_target_reactive_orange
        // Explicit ballistic/special subtypes preserved
        h.contains("герань-5") || h.contains("герань 5") || h.contains("geran-5") -> R.drawable.ic_target_geran5
        h.contains("точка-у") || h.contains("точка у") || h.contains("точка") || h.contains("tochka") -> R.drawable.ic_target_tochka
        h.contains("kn-23") || h.contains("кн-23") || h.contains("kn23") || h.contains("кн23") -> R.drawable.ic_target_kn23
        h.contains("с-400") || h.contains("s-400") || h.contains("с400") || h.contains("s400") -> R.drawable.ic_target_s400
        h.contains("циркон") || h.contains("zircon") -> R.drawable.ic_target_zircon
        h.contains("іскандер-м") || h.contains("искандер-м") || h.contains("iskander-m") -> R.drawable.ic_target_ballistic
        // Red: Х-101 / Іскандер-К / generic КР
        h.contains("х-101") || h.contains("x-101") || h.contains("х101") || h.contains("іскандер-к") || h.contains("искандер-к") || h.contains("iskander-k") -> R.drawable.ic_target_kh101_red
        // Gray: Неизвестный / невстановлений тип
        h.contains("невідом") || h.contains("невстановлен") || h.contains("неизвестн") || h.contains("unknown") -> R.drawable.ic_target_unknown_gray
        // Defaults by ThreatType
        threatType == ThreatType.UAV -> R.drawable.ic_target_uav_green
        threatType == ThreatType.REACTIVE_UAV -> R.drawable.ic_target_reactive_orange
        threatType == ThreatType.CRUISE_MISSILE -> R.drawable.ic_target_kh101_red
        threatType == ThreatType.BALLISTIC -> R.drawable.ic_target_ballistic
        threatType == ThreatType.INFO -> R.drawable.ic_target_unknown_gray
        else -> null
    }
}

private val ALL_TARGET_SPRITE_RES = listOf(
    R.drawable.ic_target_uav_green,
    R.drawable.ic_target_reactive_orange,
    R.drawable.ic_target_kh101_red,
    R.drawable.ic_target_kalibr_purple,
    R.drawable.ic_target_unknown_gray,
    R.drawable.ic_target_uav,
    R.drawable.ic_target_reactive_uav,
    R.drawable.ic_target_geran5,
    R.drawable.ic_target_ballistic,
    R.drawable.ic_target_cruise_missile,
    R.drawable.ic_target_tochka,
    R.drawable.ic_target_kn23,
    R.drawable.ic_target_s400,
    R.drawable.ic_target_zircon
)

private object TargetSpriteMemoryCache {
    @Volatile
    private var cached: Map<Int, ImageBitmap>? = null

    fun get(context: Context): Map<Int, ImageBitmap> {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val appCtx = context.applicationContext
            val map = HashMap<Int, ImageBitmap>(ALL_TARGET_SPRITE_RES.size)
            for (resId in ALL_TARGET_SPRITE_RES) {
                val bmp = BitmapFactory.decodeResource(appCtx.resources, resId)
                if (bmp != null) {
                    map[resId] = bmp.asImageBitmap()
                }
            }
            cached = map
            return map
        }
    }
}

@Composable
fun rememberTargetSpriteBitmaps(): Map<Int, ImageBitmap> {
    val context = LocalContext.current
    return remember(context) { TargetSpriteMemoryCache.get(context) }
}
