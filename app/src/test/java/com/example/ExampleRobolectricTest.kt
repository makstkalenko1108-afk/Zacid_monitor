package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.ThreatType
import com.example.ui.auth.getOrCreateChatSenderId
import com.example.ui.auth.resolveChatDisplayName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("ABK_MONITOR", appName)
  }

  @Test
  fun `chat room recommendation and attachment bounds behave as expected`() {
    assertEquals(ChatRoom.KYIV, ChatRoom.recommendForOblast("kyiv_city"))
    assertEquals(ChatRoom.SOUTH, ChatRoom.recommendForOblast("odesa"))
    assertEquals(ChatRoom.GENERAL, ChatRoom.recommendForOblast(null))

    val validMsg = ChatMessage(
      id = "m1",
      senderId = "obs_1234abcd5678",
      senderName = "Test",
      roomId = ChatRoom.KYIV.id,
      text = "Шахед біля Броварів",
      attachedTargetLabel = "Бровари",
      attachedThreatType = ThreatType.UAV.name,
      attachedLat = 50.51,
      attachedLon = 30.79
    )
    assertNotNull(validMsg.attachmentCoordinate())
    assertEquals(ThreatType.UAV, validMsg.resolvedThreatType())

    val outOfBoundsMsg = validMsg.copy(attachedLat = 10.0, attachedLon = 10.0)
    assertNull(outOfBoundsMsg.attachmentCoordinate())
  }

  @Test
  fun `passwordless chat sender id persists and nickname resolves with fallback`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val id1 = getOrCreateChatSenderId(context)
    val id2 = getOrCreateChatSenderId(context)
    assertEquals(id1, id2)
    assertTrue(id1.matches(Regex("^[a-zA-Z0-9_\\-]{4,64}$")))

    assertEquals("Позивний-Сокіл", resolveChatDisplayName("  Позивний-Сокіл  ", id1))
    val fallback = resolveChatDisplayName("   ", id1)
    assertTrue(fallback.startsWith("Спостерігач-"))
  }
}
