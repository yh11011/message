package com.example

import android.app.Notification
import android.os.Bundle
import android.os.UserHandle
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.test.core.app.ApplicationProvider
import android.service.notification.StatusBarNotification
import com.example.inbox.NotificationParser
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@ConscryptMode(ConscryptMode.Mode.OFF)
class NotificationParserTest {
    private fun notification(
        pkg: String = "jp.naver.line.android",
        time: Long = 1000,
        summary: Boolean = false,
    ): StatusBarNotification {
        val n =
            Notification().apply {
                `when` = 1000
                extras =
                    Bundle().apply {
                        putCharSequence(Notification.EXTRA_TITLE, "Alice")
                        putCharSequence(Notification.EXTRA_TEXT, "hello")
                    }
                if (summary) flags = Notification.FLAG_GROUP_SUMMARY
            }
        return StatusBarNotification(
            pkg,
            pkg,
            1,
            null,
            1000,
            0,
            0,
            n,
            UserHandle.getUserHandleForUid(1000),
            time,
        )
    }

    @Test
    fun ignoresOtherAppsAndGroupSummaries() {
        assertTrue(NotificationParser.parse(notification("other.app")).isEmpty())
        assertTrue(NotificationParser.parse(notification(summary = true)).isEmpty())
    }

    @Test
    fun repostedNotificationKeepsIdentityAndPlatform() {
        val first = NotificationParser.parse(notification()).single()
        val updated = NotificationParser.parse(notification(time = 2000)).single()
        assertEquals(first.getString("id"), updated.getString("id"))
        assertEquals("line", first.getString("platform"))
        assertEquals("hello", first.getString("text"))
        assertFalse(first.getBoolean("outgoing"))
    }

    @Test
    fun sameNotificationIdAcrossAppsDoesNotMergeConversations() {
        val line = NotificationParser.parse(notification()).single()
        val discord = NotificationParser.parse(notification("com.discord")).single()
        assertNotEquals(line.getString("conversation"), discord.getString("conversation"))
    }

    @Test
    @Config(sdk = [24, 28, 34])
    fun messagingStylePreservesSendersAttachmentsAndOutgoingAcrossSupportedVersions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val me = Person.Builder().setName("Me").build()
        val alice = Person.Builder().setName("Alice").build()
        val style = NotificationCompat.MessagingStyle(me)
            .setConversationTitle("Synthetic group").setGroupConversation(true)
            .addMessage("incoming", 1000, alice)
            .addMessage("outgoing", 2000, null as Person?)
            .addMessage(NotificationCompat.MessagingStyle.Message("", 3000, alice)
                .setData("image/png", android.net.Uri.parse("content://synthetic/image")))
        val n = NotificationCompat.Builder(context, "test").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setStyle(style).build()
        val sbn = StatusBarNotification("jp.naver.line.android", "jp.naver.line.android", 1, null,
            1000, 0, 0, n, UserHandle.getUserHandleForUid(1000), 3000)
        val parsed = NotificationParser.parse(sbn)
        assertEquals(3, parsed.size)
        assertEquals("Alice", parsed[0].getString("sender"))
        assertEquals("incoming", parsed[0].getString("text"))
        assertTrue(parsed[1].getBoolean("outgoing"))
        assertEquals("[附件／非文字訊息]", parsed[2].getString("text"))
        assertEquals("group", parsed[0].getString("kind"))
    }
}
