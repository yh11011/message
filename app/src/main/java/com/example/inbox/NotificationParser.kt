package com.example.inbox

import android.app.Notification
import android.os.Build
import android.service.notification.StatusBarNotification
import java.security.MessageDigest
import org.json.JSONObject

object NotificationParser {
    private fun hash(s: String) =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") {
            "%02x".format(it)
        }

    fun parse(sbn: StatusBarNotification): List<JSONObject> {
        val platform = InboxListener.platforms[sbn.packageName] ?: return emptyList()
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return emptyList()
        val e = n.extras
        val title =
            e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
                ?: e.getCharSequence(Notification.EXTRA_TITLE)?.toString()
                ?: platform
        // Shortcut IDs are scoped to their source app. Notification keys are the conservative
        // fallback.
        val raw =
            platform +
                ":" +
                ((if (Build.VERSION.SDK_INT >= 26) n.shortcutId else null)?.takeIf {
                    it.isNotBlank()
                } ?: sbn.key)
        val kind =
            if (e.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)) "group"
            else "unknown"
        fun message(sender: String, text: String, time: Long, outgoing: Boolean) =
            JSONObject()
                .put("id", hash("$platform:$raw:$time:$sender:$text"))
                .put("conversation", raw)
                .put("platform", platform)
                .put("title", title)
                .put("kind", kind)
                .put("sender", sender)
                .put("text", text)
                .put("time", time / 1000.0)
                .put("outgoing", outgoing)
                .put("source", "notification")
        val messages =
            Notification.MessagingStyle.Message.getMessagesFromBundleArray(
                e.getParcelableArray(Notification.EXTRA_MESSAGES)
            )
        if (messages.isNotEmpty())
            return messages.map { m ->
                val sender =
                    if (Build.VERSION.SDK_INT >= 28) m.senderPerson?.name?.toString()
                    else m.sender?.toString()
                message(
                    sender ?: "我",
                    m.text?.toString() ?: "[附件／非文字訊息]",
                    m.timestamp,
                    sender == null,
                )
            }
        val text =
            e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
                ?: e.getCharSequence(Notification.EXTRA_TEXT)?.toString()
                ?: "[內容未提供]"
        return listOf(message(title, text, n.`when`.takeIf { it > 0 } ?: sbn.postTime, false))
    }
}
