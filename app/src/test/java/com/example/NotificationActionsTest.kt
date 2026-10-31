package com.example

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.UserHandle
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import com.example.inbox.InboxListener
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@ConscryptMode(ConscryptMode.Mode.OFF)
class NotificationActionsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    @Suppress("UNCHECKED_CAST")
    private val handles = InboxListener::class.java.getDeclaredField("handles").let {
        it.isAccessible = true
        it.get(null) as MutableMap<String, StatusBarNotification>
    }

    @After fun cleanup() { handles.clear() }

    private fun register(notification: Notification) {
        handles["synthetic"] = StatusBarNotification("jp.naver.line.android", "jp.naver.line.android",
            1, null, 1000, 0, 0, notification, UserHandle.getUserHandleForUid(1000), 1000)
    }

    @Test fun absentOrMissingContentIntentAllowsAppFallback() {
        assertFalse(InboxListener.open("synthetic"))
        register(Notification())
        assertFalse(InboxListener.open("synthetic"))
        assertEquals("通知已失效或不支援直接回覆", InboxListener.reply("synthetic", "test"))
    }

    @Test fun canceledOpenAndReplyActionsFailSafely() {
        val intent = PendingIntent.getBroadcast(context, 0, Intent("synthetic.reply").setPackage(context.packageName),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val action = Notification.Action.Builder(null, "Reply", intent)
            .addRemoteInput(RemoteInput.Builder("text").build()).build()
        register(Notification.Builder(context, "test").setContentIntent(intent).addAction(action).build())
        assertNotNull(InboxListener.action("synthetic"))
        intent.cancel()
        assertFalse(InboxListener.open("synthetic"))
        assertEquals("通知回覆動作已失效", InboxListener.reply("synthetic", "test"))
    }

    @Test fun validReplyHandsOffWithoutClaimingDelivery() {
        val intent = PendingIntent.getBroadcast(context, 1, Intent("synthetic.reply").setPackage(context.packageName),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val action = Notification.Action.Builder(null, "Reply", intent)
            .addRemoteInput(RemoteInput.Builder("text").build()).build()
        register(Notification.Builder(context, "test").setContentIntent(intent).addAction(action).build())
        assertTrue(InboxListener.open("synthetic"))
        assertEquals("已交給來源 app（未確認送達）", InboxListener.reply("synthetic", "test"))
    }
}
