package com.example

import com.example.ui.auth.AdminIdentityGuard
import com.example.ui.auth.isMainAdminNickSpoof
import com.example.ui.auth.resolveChatDisplayName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminIdentityGuardTest {

    @Test
    fun detectsExactAndHomoglyphSpoofsOfMainAdminNickname() {
        assertTrue(AdminIdentityGuard.isReservedMainAdminNickname("узшник"))
        assertTrue(AdminIdentityGuard.isReservedMainAdminNickname("  УЗШНИК "))
        assertTrue(AdminIdentityGuard.isReservedMainAdminNickname("y3шник"))
        assertTrue(AdminIdentityGuard.isReservedMainAdminNickname("у_з_ш_н_и_к"))
        assertTrue(AdminIdentityGuard.isReservedMainAdminNickname("uzshnik"))
        assertTrue(AdminIdentityGuard.isReservedMainAdminNickname("у\u200Bзшник"))

        assertFalse(AdminIdentityGuard.isReservedMainAdminNickname("Спостерігач"))
        assertFalse(AdminIdentityGuard.isReservedMainAdminNickname("Київ-ППО"))
    }

    @Test
    fun enforcesNicknameSpoofProtectionForNonMainAdminOnly() {
        assertTrue(isMainAdminNickSpoof("узшник", isMainAdmin = false))
        assertTrue(isMainAdminNickSpoof("y3шник", isMainAdmin = false))
        assertFalse(isMainAdminNickSpoof("узшник", isMainAdmin = true))

        val resolvedSpoof = resolveChatDisplayName("y3шник", "obs_1234abcd", isMainAdmin = false)
        assertNotEquals("y3шник", resolvedSpoof)
        assertTrue(resolvedSpoof.startsWith("Спостерігач-"))

        val resolvedNormal = resolveChatDisplayName("Спостерігач Київ", "obs_1234abcd", isMainAdmin = false)
        assertEquals("Спостерігач Київ", resolvedNormal)
    }
}
