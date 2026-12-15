package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.ui.MainViewModel
import com.example.ui.VoiceCraftApp
import com.example.ui.theme.VoiceCraftTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or ViewModel initialization
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            VoiceCraftTheme(darkTheme = true) {
                val mainViewModel: MainViewModel = viewModel(
                    factory = MainViewModel.Factory(applicationContext)
                )
                VoiceCraftApp(viewModel = mainViewModel)
            }
        }
    }
}
