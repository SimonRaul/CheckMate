package com.checkmate

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.checkmate.ui.AppRoot
import com.checkmate.ui.AppState
import com.checkmate.ui.AppViewModel
import com.checkmate.ui.theme.CheckMateTheme
import dagger.hilt.android.AndroidEntryPoint

/** Single Activity. The splash screen stays until we know whether someone is signed in. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { appViewModel.state.value == AppState.Loading }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CheckMateTheme {
                AppRoot(appViewModel)
            }
        }
    }
}
