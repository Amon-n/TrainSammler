package de.amon.trainsammler.data.media

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import de.amon.trainsammler.data.storage.PhotoFileStore
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SpottingImageProcessorTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var processor: AndroidSpottingImageProcessor

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        processor = AndroidSpottingImageProcessor(context, ioDispatcher = Dispatchers.Unconfined)
        File(context.cacheDir, AndroidSpottingImageProcessor.CAMERA_CAPTURES_DIR_NAME).deleteRecursively()
    }

    @Test
    fun computeInSampleSize_returnsExpectedPowersOfTwo() {
        assertEquals(1, AndroidSpottingImageProcessor.computeInSampleSize(800, 600, 1800))
        assertEquals(1, AndroidSpottingImageProcessor.computeInSampleSize(1800, 1200, 1800))
        assertEquals(1, AndroidSpottingImageProcessor.computeInSampleSize(3000, 2000, 1800))
        assertEquals(2, AndroidSpottingImageProcessor.computeInSampleSize(3600, 2400, 1800))
        assertEquals(2, AndroidSpottingImageProcessor.computeInSampleSize(4032, 3024, 1800)) // ~12 MP
        assertEquals(4, AndroidSpottingImageProcessor.computeInSampleSize(8160, 6120, 1800)) // ~50 MP
        assertEquals(1, AndroidSpottingImageProcessor.computeInSampleSize(0, 100, 1800))
        assertEquals(1, AndroidSpottingImageProcessor.computeInSampleSize(100, -5, 1800))
        assertEquals(1, AndroidSpottingImageProcessor.computeInSampleSize(1000, 1000, 0))
    }

    @Test
    fun computeTargetSize_scalesProportionallyWithoutUpscaling() {
        assertEquals(800 to 600, AndroidSpottingImageProcessor.computeTargetSize(800, 600, 1800))
        assertEquals(1800 to 1200, AndroidSpottingImageProcessor.computeTargetSize(1800, 1200, 1800))
        assertEquals(1800 to 1200, AndroidSpottingImageProcessor.computeTargetSize(3600, 2400, 1800))
        assertEquals(1200 to 1800, AndroidSpottingImageProcessor.computeTargetSize(2400, 3600, 1800))
        assertEquals(1800 to 1800, AndroidSpottingImageProcessor.computeTargetSize(4000, 4000, 1800))
    }

    @Test
    fun exifOrientationSwapsDimensions_matchesAllExifConstants() {
        assertTrue(AndroidSpottingImageProcessor.exifOrientationSwapsDimensions(ExifInterface.ORIENTATION_ROTATE_90))
        assertTrue(AndroidSpottingImageProcessor.exifOrientationSwapsDimensions(ExifInterface.ORIENTATION_ROTATE_270))
        assertTrue(AndroidSpottingImageProcessor.exifOrientationSwapsDimensions(ExifInterface.ORIENTATION_TRANSPOSE))
        assertTrue(AndroidSpottingImageProcessor.exifOrientationSwapsDimensions(ExifInterface.ORIENTATION_TRANSVERSE))
        assertFalse(AndroidSpottingImageProcessor.exifOrientationSwapsDimensions(ExifInterface.ORIENTATION_NORMAL))
        assertFalse(AndroidSpottingImageProcessor.exifOrientationSwapsDimensions(ExifInterface.ORIENTATION_ROTATE_180))
        assertFalse(AndroidSpottingImageProcessor.exifOrientationSwapsDimensions(ExifInterface.ORIENTATION_FLIP_HORIZONTAL))
        assertFalse(AndroidSpottingImageProcessor.exifOrientationSwapsDimensions(ExifInterface.ORIENTATION_FLIP_VERTICAL))
    }

    @Test
    fun processImageFile_downsamplesLargeJpegAndPreservesOriginal() = runTest {
        val sourceFile = writeTestJpeg(width = 2400, height = 1600, name = "large.jpg")
        val originalLength = sourceFile.length()

        val result = processor.processImageFile(sourceFile, maxDimensionPx = 1800, jpegQuality = 80)
        assertTrue("Erwartete Success, war $result", result is ImageProcessingResult.Success)
        val success = result as ImageProcessingResult.Success

        assertTrue(PhotoFileStore.hasValidJpegHeader(success.jpegBytes))
        assertEquals(1800, success.width)
        assertEquals(1200, success.height)

        val decoded = BitmapFactory.decodeByteArray(success.jpegBytes, 0, success.jpegBytes.size)
        assertEquals(1800, decoded.width)
        assertEquals(1200, decoded.height)
        decoded.recycle()

        // Originaldatei bleibt unverändert
        assertTrue(sourceFile.exists())
        assertEquals(originalLength, sourceFile.length())
    }

    @Test
    fun processImageFile_appliesExifRotate90Orientation() = runTest {
        val sourceFile = writeTestJpeg(width = 1600, height = 1000, name = "rotated.jpg")
        val exif = ExifInterface(sourceFile.absolutePath)
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
        exif.saveAttributes()

        val result = processor.processImageFile(sourceFile, maxDimensionPx = 1800, jpegQuality = 80)
        assertTrue("Erwartete Success, war $result", result is ImageProcessingResult.Success)
        val success = result as ImageProcessingResult.Success

        assertEquals(1000, success.width)
        assertEquals(1600, success.height)
        assertTrue(PhotoFileStore.hasValidJpegHeader(success.jpegBytes))
    }

    @Test
    fun processImageFile_returnsUnsupportedForCorruptedBytes_andNotFoundForMissingFile() = runTest {
        val corruptFile = tempFolder.newFile("corrupt.jpg").apply {
            writeBytes(byteArrayOf(0x00, 0x11, 0x22, 0x33, 0x44))
        }
        val corruptResult = processor.processImageFile(corruptFile)
        assertEquals(
            ImageProcessingResult.Failure(ImageProcessingError.UNSUPPORTED_OR_CORRUPTED),
            corruptResult,
        )

        val missingFile = File(tempFolder.root, "does_not_exist.jpg")
        val missingResult = processor.processImageFile(missingFile)
        assertEquals(
            ImageProcessingResult.Failure(ImageProcessingError.FILE_NOT_FOUND),
            missingResult,
        )

        val missingUriResult = processor.processImageUri(Uri.fromFile(missingFile))
        assertEquals(
            ImageProcessingResult.Failure(ImageProcessingError.FILE_NOT_FOUND),
            missingUriResult,
        )
    }

    @Test
    fun deleteTemporaryCapture_onlyDeletesFilesInsideCameraCapturesDir() {
        val insideFile = processor.createTemporaryCameraCaptureFile().apply {
            writeBytes(byteArrayOf(1, 2, 3))
        }
        val outsideFile = tempFolder.newFile("user_original.jpg").apply {
            writeBytes(byteArrayOf(4, 5, 6))
        }
        val cacheSiblingFile = File(context.cacheDir, "other_cache_file.jpg").apply {
            writeBytes(byteArrayOf(7, 8, 9))
        }
        val traversalFile = File(
            File(context.cacheDir, AndroidSpottingImageProcessor.CAMERA_CAPTURES_DIR_NAME),
            "../other_cache_file.jpg",
        )

        processor.deleteTemporaryCapture(outsideFile)
        assertTrue("Originaldatei außerhalb darf nicht gelöscht werden", outsideFile.exists())

        processor.deleteTemporaryCapture(cacheSiblingFile)
        assertTrue("Datei im übergeordneten Cache darf nicht gelöscht werden", cacheSiblingFile.exists())

        processor.deleteTemporaryCapture(traversalFile)
        assertTrue("Pfad-Traversal darf Datei außerhalb nicht löschen", cacheSiblingFile.exists())

        processor.deleteTemporaryCapture(insideFile)
        assertFalse("Temp-Datei in camera_captures/ muss gelöscht werden", insideFile.exists())

        cacheSiblingFile.delete()
    }

    @Test
    fun cleanupStaleCameraCaptures_deletesOnlyFilesOlderThanThreshold() {
        val staleFile = processor.createTemporaryCameraCaptureFile().apply {
            writeBytes(byteArrayOf(1, 2, 3))
            setLastModified(System.currentTimeMillis() - 7_200_000L)
        }
        val freshFile = processor.createTemporaryCameraCaptureFile().apply {
            writeBytes(byteArrayOf(4, 5, 6))
            setLastModified(System.currentTimeMillis())
        }

        processor.cleanupStaleCameraCaptures(maxAgeMs = 3_600_000L)

        assertFalse("Veraltete Temp-Datei muss bereinigt werden", staleFile.exists())
        assertTrue("Frische Temp-Datei muss erhalten bleiben", freshFile.exists())
    }

    @Test
    fun cleanupStaleCameraCaptures_preservesExcludedActiveDraftPathsEvenWhenOlderThanThreshold() {
        val protectedDraftFile = processor.createTemporaryCameraCaptureFile().apply {
            writeBytes(byteArrayOf(7, 8, 9))
            setLastModified(System.currentTimeMillis() - 10_800_000L)
        }
        val unprotectedStaleFile = processor.createTemporaryCameraCaptureFile().apply {
            writeBytes(byteArrayOf(1, 2, 3))
            setLastModified(System.currentTimeMillis() - 10_800_000L)
        }

        processor.cleanupStaleCameraCaptures(
            maxAgeMs = 3_600_000L,
            excludedPaths = setOf(protectedDraftFile.absolutePath),
        )

        assertTrue(
            "Aktives wiederhergestelltes Entwurfsfoto darf trotz Alter > 1h nicht gelöscht werden",
            protectedDraftFile.exists(),
        )
        assertFalse(
            "Unreferenzierte veraltete Nachbardatei muss weiterhin gelöscht werden",
            unprotectedStaleFile.exists(),
        )
        protectedDraftFile.delete()
    }

    private fun writeTestJpeg(width: Int, height: Int, name: String): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.rgb(20, 80, 140))
        val file = File(tempFolder.root, name)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        bitmap.recycle()
        return file
    }
}
