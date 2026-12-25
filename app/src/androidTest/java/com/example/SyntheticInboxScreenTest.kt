package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.inbox.InboxScreen
import com.example.inbox.InboxStore
import com.example.ui.theme.MyApplicationTheme
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Run only on a disposable emulator with `-e syntheticData true`. */
@RunWith(AndroidJUnit4::class)
class SyntheticInboxScreenTest {
    @get:Rule val composeTestRule = createComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var syntheticDataAllowed = false

    @Before fun prepareSyntheticInbox() {
        requireDisposableTestDevice()
        syntheticDataAllowed = true
        context.getSharedPreferences("inbox", Context.MODE_PRIVATE).edit().clear().commit()
        context.deleteDatabase("notification_inbox.db")
    }

    @After fun clearSyntheticInbox() {
        if (!syntheticDataAllowed) return
        context.getSharedPreferences("inbox", Context.MODE_PRIVATE).edit().clear().commit()
        context.deleteDatabase("notification_inbox.db")
    }

    @Test
    fun inboxExplainsPermissionAndPairing() {
        composeTestRule.setContent { MyApplicationTheme { InboxScreen() } }
        composeTestRule.onNodeWithText("設定通知存取權限").assertIsDisplayed()
        composeTestRule.onNodeWithText("配對這台手機").assertIsDisplayed()
        composeTestRule.onNodeWithText("配對這台手機").assertIsNotEnabled()
    }

    @Test fun localMessagesSupportSearchPlatformFilterAndUnavailableReply() {
        InboxStore(context).use { store ->
            listOf("line", "discord").forEach { platform ->
                store.save(JSONObject().put("id", "test-$platform")
                    .put("conversation", "test-$platform").put("platform", platform)
                    .put("title", "Synthetic $platform").put("sender", "Test sender")
                    .put("text", "Body $platform").put("time", 1.0))
            }
        }
        composeTestRule.setContent { MyApplicationTheme { InboxScreen() } }
        composeTestRule.waitUntil(10000) {
            composeTestRule.onAllNodesWithText("Body line").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Body discord").assertIsDisplayed()
        composeTestRule.onNodeWithText("line", useUnmergedTree = true).performClick()
        composeTestRule.onNodeWithText("Body discord").assertDoesNotExist()
        composeTestRule.onNodeWithText("全部").performClick()
        composeTestRule.onNodeWithText("搜尋聯絡人或訊息").performTextInput("Body line")
        composeTestRule.onNodeWithText("Body discord").assertDoesNotExist()
        composeTestRule.onNodeWithText("Test sender").performClick()
        composeTestRule.onNodeWithText("文字回覆").performTextInput("synthetic reply")
        composeTestRule.onNodeWithText("回覆", substring = false).assertIsNotEnabled()
        composeTestRule.onNodeWithText("開啟原 app").performClick()
        composeTestRule.onNodeWithText("原 app 不可用").assertIsDisplayed()
        composeTestRule.onNodeWithText("關閉").performClick()
        composeTestRule.onNodeWithText("文字回覆").assertDoesNotExist()
    }

    @Test fun unpairingKeepsLocalHistory() {
        context.getSharedPreferences("inbox", Context.MODE_PRIVATE).edit()
            .putString("token", "synthetic-not-used").putString("owner", "test-owner").commit()
        composeTestRule.setContent { MyApplicationTheme { InboxScreen() } }
        composeTestRule.onNodeWithText("已配對 · message.nex11.me").assertIsDisplayed()
        composeTestRule.onNodeWithText("解除本機配對").performClick()
        composeTestRule.onNodeWithText("配對這台手機").assertIsDisplayed()
        org.junit.Assert.assertFalse(context.getSharedPreferences("inbox", Context.MODE_PRIVATE).contains("token"))
        org.junit.Assert.assertEquals("test-owner", context.getSharedPreferences("inbox", Context.MODE_PRIVATE).getString("owner", null))
    }
}
