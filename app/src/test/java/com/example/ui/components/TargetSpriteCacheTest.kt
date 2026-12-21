package com.example.ui.components

import com.example.R
import com.example.data.model.ThreatType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TargetSpriteCacheTest {

    @Test
    fun resolveTargetSpriteRes_defaultsByThreatType() {
        assertEquals(R.drawable.ic_target_uav_green, resolveTargetSpriteRes(ThreatType.UAV))
        assertEquals(R.drawable.ic_target_reactive_orange, resolveTargetSpriteRes(ThreatType.REACTIVE_UAV))
        assertEquals(R.drawable.ic_target_kh101_red, resolveTargetSpriteRes(ThreatType.CRUISE_MISSILE))
        assertEquals(R.drawable.ic_target_ballistic, resolveTargetSpriteRes(ThreatType.BALLISTIC))
        assertEquals(R.drawable.ic_target_unknown_gray, resolveTargetSpriteRes(ThreatType.INFO))
    }

    @Test
    fun resolveTargetSpriteRes_matchesExactSubtypes() {
        assertEquals(R.drawable.ic_target_kalibr_purple, resolveTargetSpriteRes(ThreatType.CRUISE_MISSILE, "КР Калібр на Львів"))
        assertEquals(R.drawable.ic_target_kalibr_purple, resolveTargetSpriteRes(ThreatType.CRUISE_MISSILE, "Пуск калибр"))
        assertEquals(R.drawable.ic_target_kh101_red, resolveTargetSpriteRes(ThreatType.CRUISE_MISSILE, "Ракета Х-101"))
        assertEquals(R.drawable.ic_target_kh101_red, resolveTargetSpriteRes(ThreatType.CRUISE_MISSILE, "Іскандер-К"))
        assertEquals(R.drawable.ic_target_geran5, resolveTargetSpriteRes(ThreatType.REACTIVE_UAV, "Новий Герань-5 курс захід"))
        assertEquals(R.drawable.ic_target_reactive_orange, resolveTargetSpriteRes(ThreatType.UAV, "Герань 4 на Київ"))
        assertEquals(R.drawable.ic_target_unknown_gray, resolveTargetSpriteRes(ThreatType.UAV, "Неизвестный тип"))
        assertEquals(R.drawable.ic_target_tochka, resolveTargetSpriteRes(ThreatType.BALLISTIC, "Пуск Точка-У"))
        assertEquals(R.drawable.ic_target_kn23, resolveTargetSpriteRes(ThreatType.BALLISTIC, "Балістика KN-23"))
        assertEquals(R.drawable.ic_target_s400, resolveTargetSpriteRes(ThreatType.BALLISTIC, "С-400 на Харків"))
        assertEquals(R.drawable.ic_target_zircon, resolveTargetSpriteRes(ThreatType.CRUISE_MISSILE, "Циркон з Криму"))
        assertEquals(R.drawable.ic_target_ballistic, resolveTargetSpriteRes(ThreatType.BALLISTIC, "Іскандер-М"))
    }

    @Test
    fun resolveTargetSpriteRes_returnsNullForVectorFallbackTypes() {
        assertNull(resolveTargetSpriteRes(ThreatType.AVIATION))
        assertNull(resolveTargetSpriteRes(ThreatType.HELICOPTER))
        assertNull(resolveTargetSpriteRes(ThreatType.CAB_GLIDE_BOMB))
        assertNull(resolveTargetSpriteRes(ThreatType.RECON_DRONE))
    }
}
