package com.example

import android.content.Context
import android.graphics.RectF
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.ImageUtils
import com.example.core.PermissionStatus
import com.example.core.VisionPermissions
import com.example.data.local.AnalysisRepository
import com.example.data.local.VisionLabDatabase
import com.example.domain.model.DetectedBox
import com.example.domain.model.FilterParameters
import com.example.domain.model.ImageFilterType
import com.example.domain.model.ModelStatus
import com.example.domain.model.ModelTask
import com.example.domain.model.MorphOperation
import com.example.vision.models.ModelCompatibilityValidator
import com.example.vision.models.ModelRegistry
import com.example.vision.processing.KotlinImageProcessor
import com.example.vision.tracking.SortObjectTracker
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VisionLabRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: VisionLabDatabase
    private lateinit var repository: AnalysisRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, VisionLabDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = AnalysisRepository(db.analysisDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun appName_isVisionLab() {
        assertEquals("VisionLab", context.getString(R.string.app_name))
    }

    @Test
    fun cameraPermission_defaultsToDeniedInUnitTestEnv() {
        assertEquals(PermissionStatus.DENIED, VisionPermissions.cameraStatus(context))
    }

    @Test
    fun imageProcessor_runsAllEightFiltersSuccessfully() = runTest {
        val processor = KotlinImageProcessor()
        val pattern = ImageUtils.generateCalibrationPattern(96, 72)

        for (filter in ImageFilterType.entries) {
            val out = processor.apply(
                source = pattern,
                filter = filter,
                params = FilterParameters(kernelRadius = 1, morphOperation = MorphOperation.DILATE)
            )
            assertEquals("Width mismatch for $filter", 96, out.bitmap.width)
            assertEquals("Height mismatch for $filter", 72, out.bitmap.height)
            assertTrue("Duration should be positive for $filter", out.durationMs >= 1L)
            assertTrue("Summary should not be blank for $filter", out.summary.isNotBlank())
        }
    }

    @Test
    fun imageProcessor_contourDetectionFindsCalibrationShapes() = runTest {
        val processor = KotlinImageProcessor()
        val pattern = ImageUtils.generateCalibrationPattern(240, 180)
        val out = processor.apply(pattern, ImageFilterType.CONTOUR_DETECTION)
        assertTrue("Expected at least 1 contour on calibration target", out.contourCount >= 1)
    }

    @Test
    fun sortTracker_persistsIdsAndCountsUniqueObjects() {
        val tracker = SortObjectTracker(iouThreshold = 0.25f)
        val frame1 = tracker.update(
            listOf(DetectedBox("Laptop", 0.9f, RectF(10f, 10f, 60f, 60f)))
        )
        assertEquals(1, frame1.totalUniqueCount)
        val firstId = frame1.activeTracks.first().id

        // Slightly shifted box -> should preserve same track ID
        val frame2 = tracker.update(
            listOf(
                DetectedBox("Laptop", 0.92f, RectF(14f, 12f, 64f, 62f)),
                DetectedBox("Cup", 0.8f, RectF(150f, 150f, 190f, 190f))
            )
        )
        assertEquals(2, frame2.totalUniqueCount)
        assertEquals(2, frame2.activeTracks.size)
        val laptopTrack = frame2.activeTracks.first { it.label == "Laptop" }
        assertEquals(firstId, laptopTrack.id)
        assertEquals(2, laptopTrack.trajectory.size)

        tracker.reset()
        val frame3 = tracker.update(emptyList())
        assertEquals(0, frame3.totalUniqueCount)
        assertEquals(0, frame3.activeTracks.size)
    }

    @Test
    fun modelValidator_acceptsValidTfliteAndRejectsBadFiles() {
        val validHeader = byteArrayOf(0, 0, 0, 0, 'T'.code.toByte(), 'F'.code.toByte(), 'L'.code.toByte(), '3'.code.toByte())
        val (ok, _) = ModelCompatibilityValidator.validate("yolo11n.tflite", 4_000_000L, validHeader)
        assertTrue(ok)
        assertEquals(ModelTask.OBJECT_DETECTION, ModelCompatibilityValidator.inferTaskFromName("yolo11n.tflite"))

        val (badExt, _) = ModelCompatibilityValidator.validate("weights.bin", 4_000_000L, validHeader)
        assertFalse(badExt)

        val badHeader = ByteArray(16) { 1 }
        val (badMagic, _) = ModelCompatibilityValidator.validate("broken.tflite", 4_000_000L, badHeader)
        assertFalse(badMagic)

        val (tooSmall, _) = ModelCompatibilityValidator.validate("tiny.task", 12L, badHeader)
        assertFalse(tooSmall)
    }

    @Test
    fun roomRepository_insertsAggregatesAndDeletesRecords() = runTest {
        val id1 = repository.recordAnalysis(
            moduleType = "Detection",
            algorithmName = "Object Detection",
            modelName = "ML Kit",
            detectionResults = "Laptop, Cup",
            detectionCount = 2,
            avgConfidence = 0.85f,
            processingDurationMs = 40L,
            fps = 25f
        )
        val id2 = repository.recordAnalysis(
            moduleType = "OCR",
            algorithmName = "Latin Text",
            modelName = "ML Kit OCR",
            detectionResults = "VISION LAB",
            detectionCount = 1,
            avgConfidence = 0.95f,
            processingDurationMs = 60L,
            fps = 16.6f
        )
        assertTrue(id1 > 0 && id2 > 0)

        val all = repository.allRecords.first()
        assertEquals(2, all.size)

        val summary = repository.analyticsSummary.first()
        assertEquals(2, summary.totalAnalyses)
        assertEquals(3, summary.totalObjectsDetected)
        assertNotNull(summary.avgInferenceMs)
        assertEquals(50f, summary.avgInferenceMs, 0.1f)

        repository.deleteById(id1)
        assertEquals(1, repository.allRecords.first().size)

        repository.clearAll()
        assertEquals(0, repository.allRecords.first().size)
    }

    @Test
    fun modelRegistry_downloadableCatalogHasValidHttpsMetadata() {
        val registry = ModelRegistry(context)
        val downloadable = registry.downloadableCatalog
        assertEquals(6, downloadable.size)

        downloadable.forEach { spec ->
            assertTrue("URL must be https for ${spec.id}", spec.downloadUrl!!.startsWith("https://"))
            assertTrue("Expected size must be positive for ${spec.id}", spec.expectedSizeBytes > 100_000L)
            val fileName = spec.downloadFileName!!
            val ext = fileName.substringAfterLast('.', "").lowercase()
            assertTrue("Unexpected extension '$ext' for ${spec.id}", ext == "tflite" || ext == "task")
        }
        assertTrue("Total downloadable bytes should exceed 20 MB", registry.totalDownloadableBytes() > 20_000_000L)
    }

    @Test
    fun modelRegistry_detectsDownloadedCatalogFileWithoutDuplicating() = runTest {
        val modelsDir = File(context.filesDir, "models").apply { mkdirs() }
        val testFile = File(modelsDir, "efficientdet_lite0.tflite")
        try {
            val bytes = ByteArray(128)
            bytes[4] = 'T'.code.toByte()
            bytes[5] = 'F'.code.toByte()
            bytes[6] = 'L'.code.toByte()
            bytes[7] = '3'.code.toByte()
            testFile.writeBytes(bytes)

            val registry = ModelRegistry(context)
            registry.refresh()
            val allModels = registry.models.first()

            val detSpec = allModels.firstOrNull { it.id == "efficientdet_lite0_litert" }
            assertNotNull(detSpec)
            assertEquals(ModelStatus.DOWNLOADED, detSpec!!.status)
            assertEquals(testFile.absolutePath, detSpec.filePath)

            // Ensure the cached catalog file is NOT duplicated as an imported model
            val duplicates = allModels.filter { it.id == "imported_efficientdet_lite0.tflite" }
            assertTrue("Catalog model must not appear as duplicate imported model", duplicates.isEmpty())

            registry.deleteDownloadedModel(detSpec)
            val afterDelete = registry.models.first().first { it.id == "efficientdet_lite0_litert" }
            assertEquals(ModelStatus.NOT_INSTALLED, afterDelete.status)
        } finally {
            if (testFile.exists()) testFile.delete()
        }
    }
}
