package com.example.ui

import android.app.Application
import android.content.Context
import android.os.Vibrator
import android.os.Build
import android.os.VibrationEffect
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.example.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InAppNotification(
    val id: Long = System.currentTimeMillis(),
    val senderName: String,
    val text: String,
    val platform: String,
    val timestamp: Long = System.currentTimeMillis()
)

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val db: AppDatabase by lazy {
        Room.databaseBuilder(
            application,
            AppDatabase::class.java,
            "omnichat_database.db"
        )
        .fallbackToDestructiveMigration()
        .build()
    }

    private val accountDao = db.channelAccountDao()
    private val contactDao = db.friendContactDao()
    private val messageDao = db.chatMessageDao()

    // Exposed Flows
    val accounts: StateFlow<List<ChannelAccount>> = accountDao.getAllAccounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val contacts: StateFlow<List<FriendContact>> = contactDao.getAllContacts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Active Chat Selection State
    val activeContact = MutableStateFlow<FriendContact?>(null)
    
    // Typing state for friends (friendContactId -> status text or boolean)
    private val _isTypingMap = MutableStateFlow<Map<Int, Boolean>>(emptyMap())
    val isTypingMap: StateFlow<Map<Int, Boolean>> = _isTypingMap.asStateFlow()

    // Real-Time In-App Alert Banner
    private val _liveNotification = MutableStateFlow<InAppNotification?>(null)
    val liveNotification: StateFlow<InAppNotification?> = _liveNotification.asStateFlow()

    // Current Messages filtered/derived
    val currentMessages: StateFlow<List<ChatMessage>> = activeContact
        .flatMapLatest { contact ->
            if (contact != null) {
                messageDao.getMessagesForContactFlow(contact.id)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // UI Dark Mode state
    val darkModeEnabled = MutableStateFlow(true)

    init {
        // Prepopulate with elegant mock accounts & contacts on first install
        viewModelScope.launch {
            contacts.first() // wait for flow load
            val existingContacts = contactDao.getAllContacts().first()
            if (existingContacts.isEmpty()) {
                prepopulateDatabase()
            }
        }
    }

    private suspend fun prepopulateDatabase() = withContext(Dispatchers.IO) {
        // Mock Accounts representing imported platform credentials
        val lineAcc = ChannelAccount(platform = "line", username = "@yenhsin1101", displayName = "麥延新 (LINE)")
        val igAcc = ChannelAccount(platform = "instagram", username = "yen_hsin_mai", displayName = "Yen-Hsin (IG)")
        val discordAcc = ChannelAccount(platform = "discord", username = "antigrav_agent_9", displayName = "YenHsin (Discord)")
        val msgAcc = ChannelAccount(platform = "messenger", username = "yenhsin.mai.messenger", displayName = "麥先生 (Messenger)")
        
        accountDao.insertAccount(lineAcc)
        accountDao.insertAccount(igAcc)
        accountDao.insertAccount(discordAcc)
        accountDao.insertAccount(msgAcc)

        // Mock Contacts representing closely contacted friends for unified inbox
        val friend1 = FriendContact(
            name = "安德森 Anderson",
            nickname = "安卓大師",
            avatarColorHex = "#10B981", // Emerald
            isPinned = true,
            sharedSecret = "anderson-e2ee-key-2026",
            lineUserId = "anderson_line_idx",
            igUsername = "anderson_dev",
            primaryPlatform = "line"
        )
        val friend2 = FriendContact(
            name = "艾蜜莉 Emily",
            nickname = "小蜜莉",
            avatarColorHex = "#EC4899", // Pink
            isPinned = true,
            sharedSecret = "emily-personal-secure-hash",
            igUsername = "emily_yolo",
            discordUserId = "emily#4492",
            primaryPlatform = "instagram"
        )
        val friend3 = FriendContact(
            name = "林哲宇 Alex",
            nickname = "歐米加哲宇",
            avatarColorHex = "#8B5CF6", // Purple
            isPinned = false,
            sharedSecret = "alex-unified-messenger-secret",
            fbUserId = "alex.lin.fb",
            lineUserId = "alex_lin_line",
            primaryPlatform = "messenger"
        )
        val friend4 = FriendContact(
            name = "莎拉 Sarah",
            nickname = "Discord學妹",
            avatarColorHex = "#F59E0B", // Amber
            isPinned = false,
            sharedSecret = "sarah-discord-gamers-crypto",
            discordUserId = "sarah_gamer_99",
            primaryPlatform = "discord"
        )

        contactDao.insertContact(friend1)
        contactDao.insertContact(friend2)
        contactDao.insertContact(friend3)
        contactDao.insertContact(friend4)

        // Fetch back contacts to get primary auto-allocated IDs
        val contactsList = contactDao.getAllContacts().first()
        val anderson = contactsList.find { it.name.contains("安德森") }
        val emily = contactsList.find { it.name.contains("艾蜜莉") }

        if (anderson != null) {
            val key = EncryptionHelper.deriveKey(anderson.sharedSecret)
            val msg1 = ChatMessage(contactId = anderson.id, platform = "line", senderName = "安德森 Anderson", encryptedText = EncryptionHelper.encrypt("嗨！我們終於把對話全部加密備份整合在 OmniChat 了！以後不用在每個地方切換了真的很省電 ⚡", key), isFromUser = false, timestamp = System.currentTimeMillis() - 3600000)
            val msg2 = ChatMessage(contactId = anderson.id, platform = "line", senderName = "You", encryptedText = EncryptionHelper.encrypt("對啊，而且這裡面所有紀錄都支援本地 AES-256 端對端加密，隱私滿分！", key), isFromUser = true, timestamp = System.currentTimeMillis() - 1800000)
            messageDao.insertMessage(msg1)
            messageDao.insertMessage(msg2)
        }

        if (emily != null) {
            val key = EncryptionHelper.deriveKey(emily.sharedSecret)
            val msg1 = ChatMessage(contactId = emily.id, platform = "instagram", senderName = "艾蜜莉 Emily", encryptedText = EncryptionHelper.encrypt("嘿！你有看到我 IG 發的貼文嗎？超好笑的 🤣", key), isFromUser = false, timestamp = System.currentTimeMillis() - 1200000)
            messageDao.insertMessage(msg1)
        }
    }

    /**
     * Toggles App Dynamic Color Theme / Dark Mode Preference.
     */
    fun toggleDarkMode() {
        darkModeEnabled.value = !darkModeEnabled.value
    }

    /**
     * Adds an imported social channel account.
     */
    fun addChannelAccount(platform: String, username: String, displayName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            accountDao.insertAccount(
                ChannelAccount(
                    platform = platform.lowercase(),
                    username = username.trim(),
                    displayName = displayName.trim()
                )
            )
        }
    }

    /**
     * Disables or toggles platform channel sync.
     */
    fun toggleChannelAccount(account: ChannelAccount) {
        viewModelScope.launch(Dispatchers.IO) {
            accountDao.updateAccount(account.copy(isEnabled = !account.isEnabled))
        }
    }

    /**
     * Delete channel integration.
     */
    fun removeChannelAccount(account: ChannelAccount) {
        viewModelScope.launch(Dispatchers.IO) {
            accountDao.deleteAccount(account)
        }
    }

    /**
     * Creates/Saves a new Contact / Friend with multidrop integration.
     */
    fun addContact(
        name: String,
        nickname: String,
        avatarColor: String,
        sharedSecret: String,
        lineId: String?,
        igId: String?,
        fbId: String?,
        discordId: String?,
        primaryPlatform: String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            contactDao.insertContact(
                FriendContact(
                    name = name.trim(),
                    nickname = nickname.trim(),
                    avatarColorHex = avatarColor,
                    sharedSecret = if (sharedSecret.isBlank()) "seed-${System.nanoTime()}" else sharedSecret.trim(),
                    lineUserId = lineId?.takeIf { it.isNotBlank() },
                    igUsername = igId?.takeIf { it.isNotBlank() },
                    fbUserId = fbId?.takeIf { it.isNotBlank() },
                    discordUserId = discordId?.takeIf { it.isNotBlank() },
                    primaryPlatform = primaryPlatform
                )
            )
        }
    }

    /**
     * Deletes contact and its associated chat history.
     */
    fun removeContact(contact: FriendContact) {
        viewModelScope.launch(Dispatchers.IO) {
            if (activeContact.value?.id == contact.id) {
                activeContact.value = null
            }
            messageDao.deleteMessagesForContact(contact.id)
            contactDao.deleteContact(contact)
        }
    }

    /**
     * Pin or unpin contact on Home list.
     */
    fun togglePinContact(contact: FriendContact) {
        viewModelScope.launch(Dispatchers.IO) {
            contactDao.updateContact(contact.copy(isPinned = !contact.isPinned))
            if (activeContact.value?.id == contact.id) {
                activeContact.value = activeContact.value?.copy(isPinned = !contact.isPinned)
            }
        }
    }

    /**
     * Update custom shared secret of the contact.
     */
    fun updateContactSecret(contact: FriendContact, newSecret: String) {
        viewModelScope.launch(Dispatchers.IO) {
            contactDao.updateContact(contact.copy(sharedSecret = newSecret))
            if (activeContact.value?.id == contact.id) {
                activeContact.value = activeContact.value?.copy(sharedSecret = newSecret)
            }
        }
    }

    /**
     * Clear all chat database history for current selected contact.
     */
    fun clearChatHistory(contactId: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            messageDao.deleteMessagesForContact(contactId)
        }
    }

    /**
     * Formats encrypted ciphertext to beautiful output screen.
     */
    fun getDecryptedText(chatMessage: ChatMessage, secret: String): String {
        val key = EncryptionHelper.deriveKey(secret)
        return EncryptionHelper.decrypt(chatMessage.encryptedText, key)
    }

    /**
     * Triggers a small tactile feedback (vibration) for incoming notifications.
     */
    private fun triggerVibration() {
        try {
            val vibrator = getApplication<Application>().getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    vibrator.vibrate(120)
                }
            }
        } catch (e: Exception) {
            // Unrestricted fallback
        }
    }

    /**
     * Clear the active live notification alert.
     */
    fun dismissLiveNotification() {
        _liveNotification.value = null
    }

    /**
     * Sends user message securely, does encrypt, saves state, and dispatches AI friend response simulation.
     */
    fun sendUserMessage(contact: FriendContact, text: String, platform: String) {
        if (text.isBlank()) return

        viewModelScope.launch {
            val timestamp = System.currentTimeMillis()
            val derivedSecretKey = EncryptionHelper.deriveKey(contact.sharedSecret)

            // 1. Encrypt User message text on-device
            val encryptedUserText = EncryptionHelper.encrypt(text, derivedSecretKey)

            // 2. Persist in secure SQLite local Database
            val userMsg = ChatMessage(
                contactId = contact.id,
                platform = platform,
                senderName = "You",
                encryptedText = encryptedUserText,
                isFromUser = true,
                timestamp = timestamp
            )
            withContext(Dispatchers.IO) {
                messageDao.insertMessage(userMsg)
            }

            // 3. Mark contact as typing "..." to represent transmission
            val currentTyping = _isTypingMap.value.toMutableMap()
            currentTyping[contact.id] = true
            _isTypingMap.value = currentTyping

            // Retrieve conversation history for context (up to 10 entries)
            val fullHistory = withContext(Dispatchers.IO) {
                messageDao.getMessagesForContactFlow(contact.id).first()
            }
            val decryptedHistory = fullHistory.map {
                val decText = EncryptionHelper.decrypt(it.encryptedText, derivedSecretKey)
                decText to it.isFromUser
            }

            // 4. Fire Async Response fetcher (retrieving real Gemini or robust on-device response)
            launch {
                val replyText = GeminiService.generateChatReply(
                    friendName = contact.name,
                    platform = platform,
                    dialogHistory = decryptedHistory,
                    latestUserMessage = text
                )

                // Encrypt Response text
                val encryptedResponseText = EncryptionHelper.encrypt(replyText, derivedSecretKey)

                // Save Response to database
                val replyMsg = ChatMessage(
                    contactId = contact.id,
                    platform = platform,
                    senderName = contact.name,
                    encryptedText = encryptedResponseText,
                    isFromUser = false,
                    timestamp = System.currentTimeMillis()
                )
                withContext(Dispatchers.IO) {
                    messageDao.insertMessage(replyMsg)
                }

                // Stop typing indication
                val endTyping = _isTypingMap.value.toMutableMap()
                endTyping[contact.id] = false
                _isTypingMap.value = endTyping

                // 5. Fire global in-app alert banner if the user isn't actively monitoring this screen!
                val active = activeContact.value
                if (active == null || active.id != contact.id) {
                    _liveNotification.value = InAppNotification(
                        senderName = contact.name,
                        text = replyText,
                        platform = platform
                    )
                    triggerVibration()
                }
            }
        }
    }
}
