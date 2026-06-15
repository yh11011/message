package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.ChatViewModel
import com.example.ui.MainLayout
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val chatViewModel: ChatViewModel = viewModel()
      val isDarkMode = chatViewModel.darkModeEnabled.collectAsState()

      MyApplicationTheme(darkTheme = isDarkMode.value, dynamicColor = false) {
        MainLayout(
          viewModel = chatViewModel,
          modifier = Modifier.fillMaxSize()
        )
      }
    }
  }
}
