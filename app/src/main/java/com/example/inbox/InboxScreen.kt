package com.example.inbox

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.*
import org.json.JSONObject

@Composable
fun InboxScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember { InboxStore(context) }
    val prefs = remember { context.getSharedPreferences("inbox", Context.MODE_PRIVATE) }
    var code by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(InboxListener.status) }
    var messages by remember { mutableStateOf(emptyList<JSONObject>()) }
    var draft by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<JSONObject?>(null) }
    var result by remember { mutableStateOf("") }
    var conversations by remember { mutableStateOf(emptyList<JSONObject>()) }
    var person by remember { mutableStateOf("") }
    var platformFilter by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var paired by remember { mutableStateOf(prefs.contains("token")) }
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) { onDispose { store.close() } }
    LaunchedEffect(Unit) {
        while (isActive) {
            val local = withContext(Dispatchers.IO) { store.messages() }
            val cache = withContext(Dispatchers.IO) { store.cache() }
            if (cache != null) {
                val conv = cache.getJSONArray("conversations")
                conversations = (0 until conv.length()).map { conv.getJSONObject(it) }
                val server = cache.getJSONArray("messages")
                messages =
                    (0 until server.length())
                        .map { i ->
                            val m = server.getJSONObject(i)
                            val c =
                                conversations.firstOrNull {
                                    it.getString("id") == m.getString("conversation")
                                }
                            JSONObject(m.toString())
                                .put("text", m.getString("body"))
                                .put("platform", c?.getString("platform") ?: "未知")
                                .put(
                                    "title",
                                    c?.optString("person_name")?.takeIf {
                                        it.isNotBlank() && it != "null"
                                    } ?: c?.getString("title") ?: "未知",
                                )
                                .put(
                                    "conversation",
                                    store.raw(m.getString("conversation")) ?: "unavailable",
                                )
                                .put("serverConversation", m.getString("conversation"))
                                .put(
                                    "contactKey",
                                    c?.optString("person")?.takeIf {
                                        it.isNotBlank() && it != "null"
                                    } ?: m.getString("conversation"),
                                )
                        }
                        .sortedByDescending { it.getDouble("time") }
                val pending = withContext(Dispatchers.IO) { store.messages(true) }
                messages =
                    (messages +
                            pending.map { m ->
                                val c =
                                    conversations.firstOrNull {
                                        it.getString("id") ==
                                            store.server(m.getString("conversation"))
                                    }
                                JSONObject(m.toString())
                                    .put(
                                        "contactKey",
                                        c?.optString("person")?.takeIf {
                                            it.isNotBlank() && it != "null"
                                        } ?: c?.getString("id") ?: m.getString("conversation"),
                                    )
                                    .put(
                                        "title",
                                        c?.optString("person_name")?.takeIf {
                                            it.isNotBlank() && it != "null"
                                        } ?: m.getString("title"),
                                    )
                            })
                        .sortedByDescending { it.getDouble("time") }
            } else
                messages =
                    local.map {
                        JSONObject(it.toString()).put("contactKey", it.getString("conversation"))
                    }
            paired = prefs.contains("token")
            status = InboxListener.status
            delay(2000)
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            Surface {
                Column(Modifier.padding(20.dp)) {
                    Text("NEX11 訊息中心", style = MaterialTheme.typography.headlineSmall)
                    Text(status)
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).padding(16.dp)) {
            Button(
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
            ) {
                Text("設定通知存取權限")
            }
            Text("LINE · Instagram · Discord。只收集通知提供的內容，歷史匯入及跨平台合併請使用電腦網頁。")
            if (!paired) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("網頁產生的五分鐘配對碼") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    enabled = code.isNotBlank(),
                    onClick = {
                        scope.launch {
                            result = "配對中…"
                            try {
                                val pairing =
                                    withContext(Dispatchers.IO) {
                                        val c =
                                            URL("https://message.nex11.me/api/v1/device/pair")
                                                .openConnection() as HttpURLConnection
                                        try {
                                            c.requestMethod = "POST"
                                            c.connectTimeout = 10000
                                            c.readTimeout = 10000
                                            c.doOutput = true
                                            c.setRequestProperty("Content-Type", "application/json")
                                            c.outputStream.use {
                                                it.write(
                                                    JSONObject()
                                                        .put("code", code.trim())
                                                        .put("owner", prefs.getString("owner", ""))
                                                        .put("name", android.os.Build.MODEL)
                                                        .toString()
                                                        .toByteArray()
                                                )
                                            }
                                            if (c.responseCode != 200)
                                                error("配對失敗：${c.responseCode}，請檢查配對碼或解除舊手機")
                                            JSONObject(
                                                c.inputStream.bufferedReader().use { it.readText() }
                                            )
                                        } finally {
                                            c.disconnect()
                                        }
                                    }
                                prefs
                                    .edit()
                                    .putString("token", pairing.getString("token"))
                                    .putString("owner", pairing.getString("user"))
                                    .apply()
                                paired = true
                                code = ""
                                result = "配對完成"
                            } catch (e: Exception) {
                                result = e.message ?: "配對失敗"
                            }
                        }
                    },
                ) {
                    Text("配對這台手機")
                }
            } else {
                Text("已配對 · message.nex11.me")
                TextButton(
                    onClick = {
                        prefs.edit().remove("token").apply()
                        paired = false
                        result = "本機配對已解除，資料仍保留。重新配對前，請先到網頁解除舊手機綁定。"
                    }
                ) {
                    Text("解除本機配對")
                }
            }
            if (result.isNotBlank()) Text(result)
            selected?.let { m ->
                Text("回覆 ${m.getString("platform")} · ${m.getString("title")}")
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("文字回覆") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row {
                    Button(
                        enabled =
                            draft.isNotBlank() &&
                                InboxListener.action(m.getString("conversation")) != null,
                        onClick = {
                            result = InboxListener.reply(m.getString("conversation"), draft)
                            if (result.startsWith("已交給")) {
                                val text = draft
                                scope.launch(Dispatchers.IO) {
                                    store.save(
                                        JSONObject()
                                            .put("id", "reply:" + java.util.UUID.randomUUID())
                                            .put("conversation", m.getString("conversation"))
                                            .put("platform", m.getString("platform"))
                                            .put("title", m.getString("title"))
                                            .put("sender", "我")
                                            .put("text", text)
                                            .put("time", System.currentTimeMillis() / 1000.0)
                                            .put("outgoing", true)
                                            .put("source", "reply")
                                    )
                                }
                                draft = ""
                            }
                        },
                    ) {
                        Text("回覆")
                    }
                    TextButton(
                        onClick = {
                            if (!InboxListener.open(m.getString("conversation"))) {
                                val pkg =
                                    InboxListener.platforms.entries
                                        .firstOrNull { it.value == m.getString("platform") }
                                        ?.key
                                val intent =
                                    pkg?.let {
                                        context.packageManager.getLaunchIntentForPackage(it)
                                    }
                                if (intent != null) context.startActivity(intent)
                                else result = "原 app 不可用"
                            }
                        }
                    ) {
                        Text("開啟原 app")
                    }
                    TextButton(onClick = { selected = null }) { Text("關閉") }
                }
            }
            var expanded by remember { mutableStateOf(false) }
            Box {
                TextButton(onClick = { expanded = true }) {
                    Text(
                        if (person.isBlank()) "所有聯絡人與群組 ▾"
                        else
                            (messages
                                .firstOrNull { it.optString("contactKey") == person }
                                ?.getString("title") ?: "選擇對話") + " ▾"
                    )
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(
                        text = { Text("所有訊息") },
                        onClick = {
                            person = ""
                            expanded = false
                        },
                    )
                    messages
                        .groupBy { it.getString("contactKey") }
                        .forEach { (key, group) ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        group.first().getString("title") +
                                            " · " +
                                            group
                                                .map { it.getString("platform") }
                                                .distinct()
                                                .joinToString("／")
                                    )
                                },
                                onClick = {
                                    person = key
                                    expanded = false
                                },
                            )
                        }
                }
            }
            Row {
                listOf("", "line", "instagram", "discord").forEach { p ->
                    TextButton(onClick = { platformFilter = p }) {
                        Text(if (p.isBlank()) "全部" else p)
                    }
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("搜尋聯絡人或訊息") },
                modifier = Modifier.fillMaxWidth(),
            )
            LazyColumn(Modifier.weight(1f)) {
                if (messages.isEmpty())
                    item { Text("尚未收到訊息。完成授權後，請使用測試對話傳送一則新訊息。", Modifier.padding(20.dp)) }
                items(
                    messages.filter {
                        (person.isBlank() || it.getString("contactKey") == person) &&
                            (platformFilter.isBlank() ||
                                it.getString("platform") == platformFilter) &&
                            (query.isBlank() ||
                                it.getString("title").contains(query, true) ||
                                it.getString("text").contains(query, true))
                    },
                    key = { it.getString("id") },
                ) { m ->
                    Card(
                        onClick = { selected = m },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(
                                "${m.getString("platform")} · ${m.getString("title")}",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                m.getString("sender") +
                                    if (m.optString("source") == "import") " · 歷史匯入" else ""
                            )
                            Text(m.getString("text"))
                            Text(
                                java.util.Date((m.getDouble("time") * 1000).toLong()).toString(),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
}
