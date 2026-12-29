package io.commitship.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import io.commitship.app.ui.CommitShipApp
import io.commitship.app.ui.CommitShipViewModel
import io.commitship.app.ui.theme.CommitShipTheme

class MainActivity : ComponentActivity() {

    private val viewModel: CommitShipViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val uiState by viewModel.uiState.collectAsState()
            CommitShipTheme(themePreference = uiState.themePreference) {
                CommitShipApp(
                    uiState = uiState,
                    viewModel = viewModel,
                )
            }
        }
    }
}
