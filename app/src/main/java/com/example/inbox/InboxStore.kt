package com.example.inbox

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

/** Separate store preserves the legacy Room database without destructive migration. */
class InboxStore(context: Context) : SQLiteOpenHelper(context, "notification_inbox.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE messages(id TEXT PRIMARY KEY, conversation TEXT, payload TEXT, uploaded INTEGER DEFAULT 0)"
        )
        db.execSQL(
            "CREATE TABLE commands(id TEXT PRIMARY KEY, state TEXT, detail TEXT, reported INTEGER DEFAULT 0)"
        )
        db.execSQL("CREATE TABLE cache(id TEXT PRIMARY KEY,payload TEXT)")
        db.execSQL("CREATE TABLE mappings(raw TEXT PRIMARY KEY, server TEXT)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion == 1 && newVersion == 2)
            db.execSQL("CREATE TABLE cache(id TEXT PRIMARY KEY,payload TEXT)")
        else error("Migration required")
    }

    companion object {
        private val keyLock = Any()
    }

    private fun key(): SecretKey =
        synchronized(keyLock) {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getKey("message-inbox", null) as? SecretKey)?.let {
                return it
            }
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                .apply {
                    init(
                        KeyGenParameterSpec.Builder(
                                "message-inbox",
                                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                            )
                            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                            .build()
                    )
                }
                .generateKey()
        }

    private fun encrypt(text: String): String {
        val cipher =
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(text: String): String {
        val raw = Base64.decode(text, Base64.NO_WRAP)
        return String(
            Cipher.getInstance("AES/GCM/NoPadding")
                .apply {
                    init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw.copyOfRange(0, 12)))
                }
                .doFinal(raw.copyOfRange(12, raw.size))
        )
    }

    @Synchronized
    fun save(message: JSONObject) {
        writableDatabase.execSQL(
            "INSERT OR IGNORE INTO messages(id,conversation,payload) VALUES (?,?,?)",
            arrayOf(
                message.getString("id"),
                message.getString("conversation"),
                encrypt(message.toString()),
            ),
        )
    }

    fun messages(pending: Boolean = false): List<JSONObject> {
        val result = mutableListOf<JSONObject>()
        readableDatabase
            .rawQuery(
                "SELECT payload FROM messages WHERE payload IS NOT NULL ${if (pending) "AND uploaded=0" else ""} ORDER BY rowid ${if(pending) "LIMIT 200" else "DESC LIMIT 500"}",
                null,
            )
            .use { c -> while (c.moveToNext()) result.add(JSONObject(decrypt(c.getString(0)))) }
        return result
    }

    fun uploaded(ids: List<String>) {
        writableDatabase.beginTransaction()
        try {
            ids.forEach {
                writableDatabase.execSQL("UPDATE messages SET uploaded=1 WHERE id=?", arrayOf(it))
            }
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    fun map(raw: String, server: String) {
        writableDatabase.execSQL(
            "INSERT OR REPLACE INTO mappings VALUES (?,?)",
            arrayOf(raw, server),
        )
    }

    fun raw(server: String): String? =
        readableDatabase.rawQuery("SELECT raw FROM mappings WHERE server=?", arrayOf(server)).use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    fun server(raw: String): String? =
        readableDatabase.rawQuery("SELECT server FROM mappings WHERE raw=?", arrayOf(raw)).use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    @Synchronized
    fun claim(id: String): Boolean {
        val values =
            android.content.ContentValues().apply {
                put("id", id)
                put("state", "unknown")
                put("detail", "手機處理結果尚未確認")
            }
        return writableDatabase.insertWithOnConflict(
            "commands",
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE,
        ) != -1L
    }

    fun complete(id: String, state: String, detail: String) {
        writableDatabase.execSQL(
            "UPDATE commands SET state=?,detail=?,reported=0 WHERE id=?",
            arrayOf(state, detail, id),
        )
    }

    fun reports(): List<JSONObject> =
        readableDatabase
            .rawQuery("SELECT id,state,detail FROM commands WHERE reported=0", null)
            .use { c ->
                buildList {
                    while (c.moveToNext()) add(
                        JSONObject()
                            .put("id", c.getString(0))
                            .put("state", c.getString(1))
                            .put("detail", c.getString(2))
                    )
                }
            }

    fun pruneUploaded(valid: Set<String>) {
        val removed =
            readableDatabase.rawQuery("SELECT raw,server FROM mappings", null).use { c ->
                buildList {
                    while (c.moveToNext()) if (c.getString(1) !in valid) add(c.getString(0))
                }
            }
        removed.forEach {
            writableDatabase.execSQL(
                "UPDATE messages SET payload=NULL WHERE conversation=? AND uploaded=1",
                arrayOf(it),
            )
        }
    }

    fun cache(data: JSONObject) {
        writableDatabase.execSQL(
            "INSERT OR REPLACE INTO cache VALUES ('inbox',?)",
            arrayOf(encrypt(data.toString())),
        )
    }

    fun cache(): JSONObject? =
        readableDatabase.rawQuery("SELECT payload FROM cache WHERE id='inbox'", null).use {
            if (it.moveToFirst()) JSONObject(decrypt(it.getString(0))) else null
        }

    fun reported(id: String) {
        writableDatabase.execSQL("UPDATE commands SET reported=1 WHERE id=?", arrayOf(id))
    }
}
