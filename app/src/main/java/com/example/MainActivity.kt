package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.VisionLabContainer
import com.example.core.configureAppCheck
import com.example.ui.navigation.VisionRoutes
import com.example.ui.navigation.visionBottomDestinations
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.ClassificationScreen
import com.example.ui.screens.FaceAnalysisScreen
import com.example.ui.screens.GeminiAssistantScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.ImageProcessingScreen
import com.example.ui.screens.LiveCameraScreen
import com.example.ui.screens.ModelManagementScreen
import com.example.ui.screens.ObjectDetectionScreen
import com.example.ui.screens.ObjectTrackingScreen
import com.example.ui.screens.OcrScreen
import com.example.ui.screens.PoseGestureScreen
import com.example.ui.screens.SegmentationScreen
import com.example.ui.screens.VisionLabHubScreen
import com.example.ui.theme.VisionLabTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge display and launch VisionLab Compose UI.
        enableEdgeToEdge()
        val container = VisionLabContainer(applicationContext)

        setContent {
            val isDark by container.settingsRepository.isDarkTheme
                .collectAsStateWithLifecycle(initialValue = true)
            val autoDownloadModels by container.settingsRepository.autoDownloadModels
                .collectAsStateWithLifecycle(initialValue = false)
            val scope = rememberCoroutineScope()

            LaunchedEffect(autoDownloadModels) {
                if (autoDownloadModels && container.modelRegistry.missingDownloadableModels().isNotEmpty()) {
                    container.modelRegistry.downloadAllMissingModels()
                }
            }

            VisionLabTheme(darkTheme = isDark) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    VisionLabApp(
                        container = container,
                        isDarkTheme = isDark,
                        onToggleTheme = {
                            scope.launch { container.settingsRepository.setDarkTheme(!isDark) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun VisionLabApp(
    container: VisionLabContainer,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: VisionRoutes.HOME
    val topRoutes = remember { visionBottomDestinations.map { it.route }.toSet() }
    val showBottomBar = currentRoute in topRoutes

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    visionBottomDestinations.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTopLevel(dest.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label
                                )
                            },
                            label = { Text(dest.label) },
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            NavHost(
                navController = navController,
                startDestination = VisionRoutes.HOME,
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 840.dp)
            ) {
                composable(VisionRoutes.HOME) {
                    HomeDashboardScreen(
                        container = container,
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = onToggleTheme,
                        onNavigate = { route ->
                            if (route in topRoutes) navigateTopLevel(route)
                            else navController.navigate(route)
                        }
                    )
                }
                composable(VisionRoutes.CAMERA) {
                    LiveCameraScreen(container = container)
                }
                composable(VisionRoutes.LAB) {
                    VisionLabHubScreen(
                        onNavigate = { route ->
                            if (route in topRoutes) navigateTopLevel(route)
                            else navController.navigate(route)
                        }
                    )
                }
                composable(VisionRoutes.PROCESSING) {
                    ImageProcessingScreen(
                        container = container,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(VisionRoutes.CLASSIFICATION) {
                    ClassificationScreen(
                        container = container,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(VisionRoutes.DETECTION) {
                    ObjectDetectionScreen(
                        container = container,
                        onOpenModelManager = { navController.navigate(VisionRoutes.MODELS) },
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(VisionRoutes.FACE) {
                    FaceAnalysisScreen(
                        container = container,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(VisionRoutes.TRACKING) {
                    ObjectTrackingScreen(
                        container = container,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(VisionRoutes.OCR) {
                    OcrScreen(
                        container = container,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(VisionRoutes.POSE) {
                    PoseGestureScreen(
                        container = container,
                        onOpenModelManager = { navController.navigate(VisionRoutes.MODELS) },
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(VisionRoutes.SEGMENTATION) {
                    SegmentationScreen(
                        container = container,
                        onOpenModelManager = { navController.navigate(VisionRoutes.MODELS) },
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(VisionRoutes.GEMINI) {
                    GeminiAssistantScreen(container = container)
                }
                composable(VisionRoutes.MODELS) {
                    ModelManagementScreen(
                        container = container,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(VisionRoutes.ANALYTICS) {
                    AnalyticsScreen(
                        container = container,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(VisionRoutes.HISTORY) {
                    HistoryScreen(container = container)
                }
            }
        }
    }
}
