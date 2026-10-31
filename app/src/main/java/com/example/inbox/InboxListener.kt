package com.example.inbox

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject

class InboxListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loop: Job? = null
    private val syncLock = Mutex()
    private val http =
        OkHttpClient.Builder().pingInterval(20, java.util.concurrent.TimeUnit.SECONDS).build()
    private var socket: WebSocket? = null
    private var socketToken: String? = null
    private val store by lazy { InboxStore(this) }
    private val prefs by lazy { getSharedPreferences("inbox", MODE_PRIVATE) }

    companion object {
        val platforms =
            mapOf(
                "jp.naver.line.android" to "line",
                "com.instagram.android" to "instagram",
                "com.discord" to "discord",
            )
        private val handles =
            java.util.concurrent.ConcurrentHashMap<String, StatusBarNotification>()
        @Volatile var status = "等待通知存取授權"

        fun action(raw: String): Notification.Action? =
            handles[raw]?.notification?.actions?.firstOrNull { a ->
                a.remoteInputs?.any { it.allowFreeFormInput } == true
            }

        fun reply(raw: String, text: String): String {
            val a = action(raw) ?: return "通知已失效或不支援直接回覆"
            return try {
                val intent = Intent()
                val values = android.os.Bundle()
                a.remoteInputs
                    .filter { it.allowFreeFormInput }
                    .forEach { values.putCharSequence(it.resultKey, text) }
                RemoteInput.addResultsToIntent(a.remoteInputs, intent, values)
                a.actionIntent.send(null, 0, intent)
                "已交給來源 app（未確認送達）"
            } catch (_: PendingIntent.CanceledException) {
                "通知回覆動作已失效"
            } catch (_: SecurityException) {
                "來源 app 拒絕回覆，請開啟原 app"
            } catch (_: IllegalArgumentException) {
                "回覆動作格式不相容，請開啟原 app"
            }
        }

        fun open(raw: String): Boolean {
            return try {
                val intent = handles[raw]?.notification?.contentIntent ?: return false
                intent.send()
                true
            } catch (_: PendingIntent.CanceledException) {
                false
            } catch (_: SecurityException) {
                false
            }
        }
    }

    override fun onListenerConnected() {
        status = "通知監聽已連線"
        activeNotifications?.forEach(::capture)
        loop?.cancel()
        loop =
            scope.launch {
                while (isActive) {
                    try {
                        connectEvents()
                        syncLock.withLock { synchronize() }
                    } catch (_: Exception) {
                        status = "同步暫停，訊息保留本機並稍後重試"
                    }
                    delay(5000)
                }
            }
    }

    override fun onListenerDisconnected() {
        status = "通知監聽已中斷"
        loop?.cancel()
        socket?.close(1000, "Notification access disconnected")
        socket = null
        handles.clear()
        requestRebind(android.content.ComponentName(this, InboxListener::class.java))
    }

    override fun onDestroy() {
        socket?.close(1000, "Service stopped")
        scope.cancel()
        handles.clear()
        store.close()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        capture(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        handles.entries.removeIf { it.value.key == sbn.key }
        scope.launch {
            try {
                syncLock.withLock { synchronize() }
            } catch (_: Exception) {}
        }
    }

    private fun capture(sbn: StatusBarNotification) {
        val messages = NotificationParser.parse(sbn)
        if (messages.isEmpty()) return
        val raw = messages.first().getString("conversation")
        handles[raw] = sbn
        handles.entries.removeIf { it.key != raw && it.value.key == sbn.key }
        scope.launch { messages.forEach { store.save(it) } }
    }

    private fun connectEvents() {
        val token =
            prefs.getString("token", null)
                ?: run {
                    socket?.close(1000, "Unpaired")
                    socket = null
                    return
                }
        if (socket != null && socketToken == token) return
        socket?.close(1000, "Reconnect")
        socketToken = token
        socket =
            http.newWebSocket(
                Request.Builder()
                    .url("wss://message.nex11.me/api/v1/device/events")
                    .header("Authorization", "Bearer $token")
                    .build(),
                object : WebSocketListener() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        scope.launch {
                            try {
                                syncLock.withLock { synchronize() }
                            } catch (_: Exception) {}
                        }
                    }

                    override fun onFailure(
                        webSocket: WebSocket,
                        t: Throwable,
                        response: Response?,
                    ) {
                        socket = null
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        socket = null
                    }
                },
            )
    }

    private fun request(path: String, body: JSONObject?, token: String): JSONObject {
        val conn = URL("https://message.nex11.me/api/v1$path").openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = if (body == null) "GET" else "POST"
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            conn.doOutput = body != null
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) conn.outputStream.use { it.write(body.toString().toByteArray()) }
            if (conn.responseCode == 401) prefs.edit().remove("token").apply()
            if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }

    private fun synchronize() {
        val token =
            prefs.getString("token", null)
                ?: run {
                    socket?.close(1000, "Unpaired")
                    socket = null
                    return
                }
        val pending = store.messages(true)
        val caps = JSONObject()
        handles.forEach { (raw, sbn) ->
            caps.put(platforms[sbn.packageName] + ":" + raw, action(raw) != null)
        }
        val result =
            request(
                "/device/sync",
                JSONObject().put("messages", JSONArray(pending)).put("capabilities", caps),
                token,
            )
        store.uploaded(pending.map { it.getString("id") })
        val mappings = result.optJSONObject("mappings") ?: JSONObject()
        mappings.keys().forEach { store.map(it, mappings.getString(it)) }
        val commands = result.getJSONArray("commands")
        for (i in 0 until commands.length()) {
            val command = commands.getJSONObject(i)
            val id = command.getString("id")
            if (!store.claim(id)) continue
            val raw = store.raw(command.getString("conversation"))
            val outcome = if (raw == null) "找不到原始對話" else reply(raw, command.getString("text"))
            store.complete(id, if (outcome.startsWith("已交給")) "handed_off" else "failed", outcome)
        }
        store.reports().forEach { report ->
            request("/device/commands/" + report.getString("id"), report, token)
            store.reported(report.getString("id"))
        }
        val cached = store.cache()?.optJSONArray("messages") ?: JSONArray()
        var after =
            (0 until cached.length()).maxOfOrNull { cached.getJSONObject(it).getLong("seq") } ?: 0L
        val all = JSONArray(cached.toString())
        while (true) {
            val inbox = request("/device/inbox?after=$after", null, token)
            val page = inbox.getJSONArray("messages")
            for (i in 0 until page.length()) all.put(page.getJSONObject(i))
            if (page.length() < 1000) {
                val conversations = inbox.getJSONArray("conversations")
                val valid =
                    (0 until conversations.length())
                        .map { conversations.getJSONObject(it).getString("id") }
                        .toSet()
                val retained = JSONArray()
                for (i in 0 until all.length()) {
                    val m = all.getJSONObject(i)
                    if (m.getString("conversation") in valid) retained.put(m)
                }
                store.pruneUploaded(valid)
                inbox.put("messages", retained)
                store.cache(inbox)
                break
            }
            after = page.getJSONObject(page.length() - 1).getLong("seq")
        }
        status =
            "已同步至 VPS · ${java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.TAIWAN).format(java.util.Date())}"
    }
}
