package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "channel_accounts")
data class ChannelAccount(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val platform: String, // "line", "instagram", "messenger", "discord"
    val username: String,
    val displayName: String,
    val isEnabled: Boolean = true,
    val linkedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "friends_contacts")
data class FriendContact(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val nickname: String = "",
    val avatarColorHex: String = "#3B82F6",
    val isPinned: Boolean = false,
    val sharedSecret: String = "omnichat-secure-private-seed-default",
    val lineUserId: String? = null,
    val igUsername: String? = null,
    val fbUserId: String? = null,
    val discordUserId: String? = null,
    val primaryPlatform: String = "line" // "line", "instagram", "messenger", "discord"
)

@Entity(tableName = "chat_messages")
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val contactId: Int,
    val platform: String, // "line", "instagram", "messenger", "discord"
    val senderName: String,
    val encryptedText: String, // Local E2EE ciphertext payload
    val isFromUser: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    val isRead: Boolean = false
)

@Dao
interface ChannelAccountDao {
    @Query("SELECT * FROM channel_accounts ORDER BY linkedAt DESC")
    fun getAllAccounts(): Flow<List<ChannelAccount>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccount(account: ChannelAccount)

    @Update
    suspend fun updateAccount(account: ChannelAccount)

    @Delete
    suspend fun deleteAccount(account: ChannelAccount)
}

@Dao
interface FriendContactDao {
    @Query("SELECT * FROM friends_contacts ORDER BY isPinned DESC, name ASC")
    fun getAllContacts(): Flow<List<FriendContact>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContact(contact: FriendContact)

    @Update
    suspend fun updateContact(contact: FriendContact)

    @Delete
    suspend fun deleteContact(contact: FriendContact)

    @Query("SELECT * FROM friends_contacts WHERE id = :id LIMIT 1")
    suspend fun getContactById(id: Int): FriendContact?
}

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    fun getAllMessagesFlow(): Flow<List<ChatMessage>>

    @Query("SELECT * FROM chat_messages WHERE contactId = :contactId ORDER BY timestamp ASC")
    fun getMessagesForContactFlow(contactId: Int): Flow<List<ChatMessage>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessage)

    @Query("DELETE FROM chat_messages WHERE contactId = :contactId")
    suspend fun deleteMessagesForContact(contactId: Int)
}

@Database(entities = [ChannelAccount::class, FriendContact::class, ChatMessage::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun channelAccountDao(): ChannelAccountDao
    abstract fun friendContactDao(): FriendContactDao
    abstract fun chatMessageDao(): ChatMessageDao
}
