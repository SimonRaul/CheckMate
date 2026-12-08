package com.checkmate

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.checkmate.ui.navigation.CheckMateNavHost
import com.checkmate.ui.theme.CheckMateTheme
import dagger.hilt.android.AndroidEntryPoint

/** Single Activity; every screen is a Compose destination in [CheckMateNavHost]. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CheckMateTheme {
                CheckMateNavHost()
            }
        }
    }
}
