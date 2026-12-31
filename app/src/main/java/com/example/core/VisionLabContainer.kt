package com.example.core

import android.content.Context
import com.example.data.local.AnalysisRepository
import com.example.data.local.SettingsRepository
import com.example.data.local.VisionLabDatabase
import com.example.data.security.BiometricVault
import com.example.domain.interfaces.AiVisionAssistant
import com.example.domain.interfaces.FaceAnalyzer
import com.example.domain.interfaces.ImageClassifier
import com.example.domain.interfaces.ImageProcessor
import com.example.domain.interfaces.ImageSegmenter
import com.example.domain.interfaces.ObjectDetector
import com.example.domain.interfaces.PoseEstimator
import com.example.domain.interfaces.TextRecognizerEngine
import com.example.vision.ai.GeminiVisionRepository
import com.example.vision.mlkit.MlKitFaceAnalyzer
import com.example.vision.mlkit.MlKitImageClassifier
import com.example.vision.mlkit.MlKitImageSegmenter
import com.example.vision.mlkit.MlKitObjectDetector
import com.example.vision.mlkit.MlKitPoseEstimator
import com.example.vision.mlkit.MlKitTextRecognizer
import com.example.vision.models.ModelRegistry
import com.example.vision.processing.KotlinImageProcessor

/**
 * Manual dependency injection container holding singleton repositories, database,
 * biometric vault, model registry, and pluggable computer vision engines.
 */
class VisionLabContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: VisionLabDatabase by lazy { VisionLabDatabase.getInstance(appContext) }
    val analysisRepository: AnalysisRepository by lazy { AnalysisRepository(database.analysisDao()) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }
    val biometricVault: BiometricVault by lazy { BiometricVault(appContext) }
    val modelRegistry: ModelRegistry by lazy { ModelRegistry(appContext) }

    val imageProcessor: ImageProcessor by lazy { KotlinImageProcessor() }
    val imageClassifier: ImageClassifier by lazy { MlKitImageClassifier() }
    val objectDetector: ObjectDetector by lazy { MlKitObjectDetector() }
    val faceAnalyzer: FaceAnalyzer by lazy { MlKitFaceAnalyzer() }
    val textRecognizer: TextRecognizerEngine by lazy { MlKitTextRecognizer() }
    val poseEstimator: PoseEstimator by lazy { MlKitPoseEstimator() }
    val imageSegmenter: ImageSegmenter by lazy { MlKitImageSegmenter() }
    val aiAssistant: AiVisionAssistant by lazy { GeminiVisionRepository() }
}
