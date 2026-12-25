package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.inbox.InboxStore
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Run only on the disposable Message_Test emulator: fixtures replace its inbox database. */
@RunWith(AndroidJUnit4::class)
class InboxStoreTest {
    private lateinit var context: Context
    private lateinit var store: InboxStore

    @Before fun setup() {
        requireDisposableTestDevice()
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase("notification_inbox.db")
        store = InboxStore(context)
    }

    @After fun cleanup() {
        if (!::store.isInitialized) return
        store.close()
        context.deleteDatabase("notification_inbox.db")
    }

    private fun message(id: String = "synthetic-one") = JSONObject()
        .put("id", id).put("conversation", "line:test")
        .put("platform", "line").put("title", "Synthetic contact")
        .put("sender", "Test sender").put("text", "synthetic secret")
        .put("time", 1.0).put("source", "notification").put("outgoing", false)

    @Test fun encryptedMessagesDeduplicateAndSurviveReopening() {
        store.save(message())
        store.save(message())
        assertEquals(1, store.messages(true).size)
        store.readableDatabase.rawQuery("SELECT payload FROM messages", null).use {
            assertTrue(it.moveToFirst())
            assertFalse(it.getString(0).contains("synthetic secret"))
        }
        store.close()
        store = InboxStore(context)
        assertEquals("synthetic secret", store.messages().single().getString("text"))
        store.uploaded(listOf("synthetic-one"))
        assertTrue(store.messages(true).isEmpty())
        assertEquals(1, store.messages().size)
    }

    @Test fun commandClaimsPreventDuplicateRepliesAndReportsPersist() {
        assertTrue(store.claim("test-command"))
        assertFalse(store.claim("test-command"))
        assertEquals("unknown", store.reports().single().getString("state"))
        store.complete("test-command", "handed_off", "synthetic result")
        store.close()
        store = InboxStore(context)
        assertFalse(store.claim("test-command"))
        assertEquals("handed_off", store.reports().single().getString("state"))
        store.reported("test-command")
        assertTrue(store.reports().isEmpty())
    }

    @Test fun cacheMappingsAndDeletionKeepPendingMessages() {
        store.save(message())
        store.save(message("synthetic-two"))
        store.uploaded(listOf("synthetic-one"))
        store.map("line:test", "server-test")
        assertEquals("server-test", store.server("line:test"))
        assertEquals("line:test", store.raw("server-test"))
        val cache = JSONObject().put("conversations", JSONArray()).put("messages", JSONArray())
        store.cache(cache)
        assertEquals(cache.toString(), store.cache()!!.toString())
        store.pruneUploaded(emptySet())
        assertEquals("synthetic-two", store.messages().single().getString("id"))
    }

    @Test fun versionOneMigrationPreservesHistoricalMessagesAndMappings() {
        store.save(message())
        store.map("line:test", "server-test")
        store.writableDatabase.execSQL("DROP TABLE cache")
        store.writableDatabase.version = 1
        store.close()
        store = InboxStore(context)
        assertEquals("synthetic secret", store.messages().single().getString("text"))
        assertEquals("server-test", store.server("line:test"))
        assertNull(store.cache())
        assertEquals(2, store.readableDatabase.version)
    }
}
