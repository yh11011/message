package com.example.data

import android.util.Log
import com.example.BuildConfig
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GeminiRequest(
    val contents: List<Content>,
    val systemInstruction: Content? = null,
    val generationConfig: GenerationConfig? = null
)

@JsonClass(generateAdapter = true)
data class Content(
    val parts: List<Part>
)

@JsonClass(generateAdapter = true)
data class Part(
    val text: String
)

@JsonClass(generateAdapter = true)
data class GenerationConfig(
    val temperature: Double? = 0.7,
    val maxOutputTokens: Int? = 200
)

@JsonClass(generateAdapter = true)
data class GeminiResponse(
    val candidates: List<Candidate>?
)

@JsonClass(generateAdapter = true)
data class Candidate(
    val content: Content?
)

interface GeminiApiService {
    @POST("v1beta/models/gemini-3.5-flash:generateContent")
    suspend fun generateContent(
        @Query("key") apiKey: String,
        @Body request: GeminiRequest
    ): GeminiResponse
}

object GeminiService {
    private const val TAG = "GeminiService"
    private const val BASE_URL = "https://generativelanguage.googleapis.com/"

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val api: GeminiApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GeminiApiService::class.java)
    }

    /**
     * Gets the key securely from BuildConfig. If empty or placeholder, returns null.
     */
    private fun getApiKey(): String? {
        return try {
            val key = BuildConfig.GEMINI_API_KEY
            if (key.isNullOrBlank() || key == "MY_GEMINI_API_KEY") null else key
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Generates a realistic response from a contact based on their platform and character.
     */
    suspend fun generateChatReply(
        friendName: String,
        platform: String,
        dialogHistory: List<Pair<String, Boolean>>, // Pair of <Message, isFromUser>
        latestUserMessage: String
    ): String {
        val key = getApiKey()
        if (key == null) {
            Log.d(TAG, "No valid Gemini API key found, using local simulated dialog generator.")
            return generateLocalSimulation(friendName, platform, latestUserMessage)
        }

        val platformTone = when (platform.lowercase()) {
            "line" -> "You represent a close friend on LINE. Use a warm, cute tone, occasionally mentioning LINE stickers or emojis (e.g., 😊, 👍, 💖), and use natural Taiwanese conversational particles like 啦, 唷, 呢, 哈."
            "instagram" -> "You represent a friend on Instagram DM. Keep it highly trendy, informal, very short, lower case, use aesthetic formatting, and perhaps short emojis or Instagram slang."
            "messenger" -> "You represent a friend on Facebook Messenger. Speak in a standard casual style, friendly, and normal spacing."
            "discord" -> "You represent a friend on Discord. Use gamer or tech-friendly conversational slang, occasionally use custom emojis like :eyes: or text formatting like nested code block or emphasis, and sound chill."
            else -> "A friendly conversational chat style."
        }

        val systemSystem = "You are $friendName. $platformTone. Respond naturally as a close friend of the user. " +
                "Do NOT give artificial assistant-like responses. Keep your output under 2 sentences, brief, warm, and highly engaging."

        // Convert the dialog history into Gemini's Content format
        val previousContents = dialogHistory.takeLast(10).map { (msg, isFromUser) ->
            Content(parts = listOf(Part(text = "${if (isFromUser) "User" else friendName}: $msg")))
        }

        val currentTurn = Content(parts = listOf(Part(text = "User: $latestUserMessage")))
        val allContents = previousContents + currentTurn

        val request = GeminiRequest(
            contents = allContents,
            systemInstruction = Content(parts = listOf(Part(text = systemSystem))),
            generationConfig = GenerationConfig(temperature = 0.8)
        )

        return try {
            val response = api.generateContent(key, request)
            var reply = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            if (reply != null) {
                // Strip redundant Speaker prefix if AI generated it
                val prefix = "$friendName:"
                if (reply.startsWith(prefix, ignoreCase = true)) {
                    reply = reply.substring(prefix.length).trim()
                }
                reply
            } else {
                generateLocalSimulation(friendName, platform, latestUserMessage)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Gemini API error: ${e.localizedMessage}", e)
            generateLocalSimulation(friendName, platform, latestUserMessage)
        }
    }

    /**
     * Elegant offline rule-based generator that looks like real replies to make the app always functional.
     */
    fun generateLocalSimulation(friendName: String, platform: String, messageText: String): String {
        val cleanMsg = messageText.trim()
        val replies = when {
            cleanMsg.contains("哈囉") || cleanMsg.contains("hi") || cleanMsg.contains("hello") || cleanMsg.contains("你好") -> listOf(
                "哈囉！最近過得怎樣呀？✨",
                "嗨！找我有什麼事嗎？😆",
                "Hi~ 剛好在看手機，怎麼啦？"
            )
            cleanMsg.contains("去哪") || cleanMsg.contains("玩") || cleanMsg.contains("旅遊") -> listOf(
                "這週末超想去露營包包，你要一起嗎？⛰️",
                "我正打算去宜蘭吃蔥油餅耶！🤤",
                "去陽明山看夜景好了！最近天氣比較好。"
            )
            cleanMsg.contains("吃") || cleanMsg.contains("晚餐") || cleanMsg.contains("午餐") -> listOf(
                "我想吃拉麵！那間熱門的都要排隊 😰",
                "今天想吃火鍋，要約嗎？🍲",
                "剛吃飽了，今天自煮。你呢，吃什麼？"
            )
            cleanMsg.contains("加密") || cleanMsg.contains("安全") || cleanMsg.contains("金鑰") -> listOf(
                "我有注意到我們聊天的鎖頭圖案耶，真的很安全 🔒",
                "這就是端對端加密 (E2EE) 的保護，訊息直接在我的裝置上解密！",
                "沒錯！這樣就不怕別的 App 偷看我們的悄悄話了 🕶️"
            )
            else -> listOf(
                "哇！真的嗎？超酷的！🤩",
                "哈哈真的假的那改天再聊聊！",
                "太好玩了吧！對了你週末有空嗎？",
                "收到囉！剛好在忙，待會細聊 😊"
            )
        }

        val baseReply = replies.random()
        return when (platform.lowercase()) {
            "line" -> "[$friendName LINE] $baseReply 啦～ (貼圖傳送: 😊)"
            "instagram" -> "$baseReply.. details later"
            "discord" -> "**$friendName**: $baseReply :eyes::sparkles:"
            else -> baseReply
        }
    }
}
