package com.omniexplorer.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.omniexplorer.mobile.ui.screens.DesktopSyncScreen
import com.omniexplorer.mobile.ui.screens.DocumentViewerScreen
import com.omniexplorer.mobile.ui.screens.ScanCleanupScreen
import com.omniexplorer.mobile.ui.screens.VaultScreen
import com.omniexplorer.mobile.ui.theme.OmniExplorerTheme
import com.omniexplorer.mobile.ui.viewmodel.VaultViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OmniExplorerTheme {
                val navController = rememberNavController()
                val viewModel: VaultViewModel = viewModel()
                val state by viewModel.uiState.collectAsState()

                NavHost(navController = navController, startDestination = "vault") {
                    composable("vault") {
                        VaultScreen(
                            viewModel = viewModel,
                            onOpenFile = { file, siblings ->
                                viewModel.openFile(file, siblings)
                                navController.navigate("viewer")
                            },
                            onOpenSync = {
                                navController.navigate("sync")
                            },
                            onOpenScanCleanup = { pageUris ->
                                viewModel.setPendingScanPages(pageUris)
                                navController.navigate("scan_cleanup")
                            }
                        )
                    }

                    composable("scan_cleanup") {
                        val pageUris = state.pendingScanPageUris
                        if (pageUris.isNotEmpty()) {
                            ScanCleanupScreen(
                                pageUris = pageUris,
                                onCancel = {
                                    viewModel.clearPendingScanPages()
                                    navController.popBackStack()
                                },
                                onExportCleanedFiles = { cleanedFiles ->
                                    viewModel.savePdfFromCleanedFiles(
                                        pageFiles = cleanedFiles,
                                        docName = null,
                                        description = null
                                    )
                                    navController.popBackStack()
                                }
                            )
                        } else {
                            LaunchedEffect(Unit) {
                                navController.popBackStack()
                            }
                        }
                    }

                    composable("viewer") {
                        val file = state.selectedFile
                        if (file != null) {
                            DocumentViewerScreen(
                                file = file,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        } else {
                            LaunchedEffect(Unit) {
                                navController.popBackStack()
                            }
                        }
                    }

                    composable("sync") {
                        DesktopSyncScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
