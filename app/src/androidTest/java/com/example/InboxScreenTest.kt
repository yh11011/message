package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InboxScreenTest {
    @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun inboxExplainsPermissionAndPairing() {
        composeTestRule.onNodeWithText("設定通知存取權限").assertIsDisplayed()
        composeTestRule.onNodeWithText("配對這台手機").assertIsDisplayed()
    }
}
