package com.aheggy.tvremote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import com.aheggy.tvremote.ui.AppScreen
import com.aheggy.tvremote.ui.theme.RemoteColors
import com.aheggy.tvremote.ui.theme.TVRemoteTheme

class MainActivity : ComponentActivity() {
    // The same TvManager the screen uses (one per activity).
    private val manager: TvManager by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Always dark: a remote is mostly used in a dim room.
            TVRemoteTheme(darkTheme = true) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = RemoteColors.Background,
                    // Keep everything clear of the status bar, the gesture bar and camera cutouts.
                    contentWindowInsets = WindowInsets.safeDrawing,
                ) { innerPadding ->
                    // The TV card and the remote. The TV manager behind it picks the brand's driver.
                    AppScreen(modifier = Modifier.padding(innerPadding), manager = manager)
                }
            }
        }
    }

    // The app is back on screen (switched back to it, or the phone was unlocked):
    // if the TV connection failed meanwhile, try again.
    override fun onStart() {
        super.onStart()
        manager.onAppVisible()
    }
}
