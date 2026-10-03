package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.inbox.InboxScreen
import com.example.ui.theme.MyApplicationTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InboxScreenTest {
    @get:Rule val composeTestRule = createComposeRule()

    @Test
    fun inboxExplainsPermissionAndPairing() {
        composeTestRule.setContent { MyApplicationTheme { InboxScreen() } }
        composeTestRule.onNodeWithText("設定通知存取權限").assertIsDisplayed()
        composeTestRule.onNodeWithText("配對這台手機").assertIsDisplayed()
    }
}
