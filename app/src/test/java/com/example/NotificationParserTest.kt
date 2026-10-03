package com.example

import android.app.Notification
import android.os.Bundle
import android.os.UserHandle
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
}
