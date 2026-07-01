package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import com.example.ui.screens.CameraScanScreen
import com.example.ui.screens.MainAppContainer
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ShareReceiverBottomSheet
import com.example.ui.theme.FileHarborTheme
import com.example.ui.viewmodel.FileHarborViewModel

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: FileHarborViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Instantiate ViewModel
        viewModel = ViewModelProvider(this)[FileHarborViewModel::class.java]

        // Handle intent on launch
        handleIntent(intent)

        setContent {
            FileHarborTheme {
                val onboardingCompleted by viewModel.onboardingCompleted.collectAsState()
                val sharedUris by viewModel.sharedUris.collectAsState()
                var showScanner by remember { mutableStateOf(false) }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (!onboardingCompleted) {
                        OnboardingScreen(
                            onFinished = { viewModel.completeOnboarding() }
                        )
                    } else {
                        // Main App Screens Layout Container
                        MainAppContainer(
                            viewModel = viewModel,
                            onOpenScanner = { showScanner = true }
                        )

                        // Full screen dynamic Camera Document Scanner overlay
                        if (showScanner) {
                            CameraScanScreen(
                                viewModel = viewModel,
                                onFinished = { showScanner = false }
                            )
                        }

                        // Shared intent received inline sheet overlay
                        if (sharedUris.isNotEmpty()) {
                            ShareReceiverBottomSheet(
                                viewModel = viewModel,
                                sharedUris = sharedUris,
                                onDismiss = { viewModel.clearSharedUris() }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        val type = intent.type

        if (Intent.ACTION_SEND == action && type != null) {
            intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let { uri ->
                viewModel.handleIncomingSharedUris(listOf(uri))
            }
        } else if (Intent.ACTION_SEND_MULTIPLE == action && type != null) {
            intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let { uris ->
                viewModel.handleIncomingSharedUris(uris.filterNotNull())
            }
        }
    }
}
