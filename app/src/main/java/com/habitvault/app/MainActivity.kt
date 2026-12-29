package com.habitvault.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.habitvault.app.presentation.navigation.HabitVaultNavHost
import com.habitvault.app.presentation.theme.HabitVaultTheme

class MainActivity : ComponentActivity() {
    private lateinit var appContainer: com.habitvault.app.core.di.AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appContainer = (application as HabitVaultApplication).container

        setContent {
            HabitVaultTheme {
                HabitVaultNavHost(
                    appContainer = appContainer
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        appContainer.currentDateProvider.refreshNow()
    }
}
