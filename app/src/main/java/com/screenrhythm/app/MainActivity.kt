package com.screenrhythm.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.screenrhythm.app.ui.AppViewModel
import com.screenrhythm.app.ui.Root
import com.screenrhythm.app.ui.ScreenRhythmTheme

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ScreenRhythmTheme {
                Root(viewModel)
            }
        }
    }
}
