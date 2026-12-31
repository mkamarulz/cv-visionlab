package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Science
import androidx.compose.ui.graphics.vector.ImageVector

object VisionRoutes {
    const val HOME = "home_dashboard"
    const val CAMERA = "live_camera"
    const val LAB = "vision_lab_hub"
    const val PROCESSING = "image_processing"
    const val CLASSIFICATION = "image_classification"
    const val DETECTION = "object_detection"
    const val FACE = "face_analysis"
    const val TRACKING = "object_tracking"
    const val OCR = "ocr_scanner"
    const val POSE = "pose_and_gesture"
    const val SEGMENTATION = "image_segmentation"
    const val GEMINI = "gemini_assistant"
    const val MODELS = "model_management"
    const val ANALYTICS = "analytics_dashboard"
    const val HISTORY = "analysis_history"
}

data class TopLevelDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

val visionBottomDestinations = listOf(
    TopLevelDestination(
        route = VisionRoutes.HOME,
        label = "Home",
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_home"
    ),
    TopLevelDestination(
        route = VisionRoutes.CAMERA,
        label = "Camera",
        selectedIcon = Icons.Filled.CameraAlt,
        unselectedIcon = Icons.Outlined.CameraAlt,
        testTag = "nav_camera"
    ),
    TopLevelDestination(
        route = VisionRoutes.LAB,
        label = "Lab",
        selectedIcon = Icons.Filled.Science,
        unselectedIcon = Icons.Outlined.Science,
        testTag = "nav_lab"
    ),
    TopLevelDestination(
        route = VisionRoutes.GEMINI,
        label = "Gemini",
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_gemini"
    ),
    TopLevelDestination(
        route = VisionRoutes.HISTORY,
        label = "History",
        selectedIcon = Icons.Filled.History,
        unselectedIcon = Icons.Outlined.History,
        testTag = "nav_history"
    )
)
