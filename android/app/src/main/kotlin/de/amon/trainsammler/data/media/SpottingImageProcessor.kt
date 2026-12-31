package de.amon.trainsammler.data.media

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

enum class ImageProcessingError {
    FILE_NOT_FOUND,
    UNSUPPORTED_OR_CORRUPTED,
    OUT_OF_MEMORY,
    IO_ERROR,
}

sealed interface ImageProcessingResult {
    data class Success(
        val jpegBytes: ByteArray,
        val width: Int,
        val height: Int,
    ) : ImageProcessingResult {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Success) return false
            return width == other.width &&
                height == other.height &&
                jpegBytes.contentEquals(other.jpegBytes)
        }

        override fun hashCode(): Int {
            var result = jpegBytes.contentHashCode()
            result = 31 * result + width
            result = 31 * result + height
            return result
        }
    }

    data class Failure(
        val reason: ImageProcessingError,
    ) : ImageProcessingResult
}

interface SpottingImageProcessorContract {
    fun isCameraAppAvailable(): Boolean
    fun createTemporaryCameraCaptureFile(): File
    fun getUriForCameraCapture(file: File): Uri
    fun deleteTemporaryCapture(file: File)
    fun cleanupStaleCameraCaptures(
        maxAgeMs: Long = DEFAULT_STALE_CAPTURE_MAX_AGE_MS,
        excludedPaths: Set<String> = emptySet(),
    )
    suspend fun processImageUri(
        uri: Uri,
        maxDimensionPx: Int = DEFAULT_MAX_DIMENSION_PX,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY,
    ): ImageProcessingResult

    suspend fun processImageFile(
        file: File,
        maxDimensionPx: Int = DEFAULT_MAX_DIMENSION_PX,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY,
    ): ImageProcessingResult

    companion object {
        const val DEFAULT_MAX_DIMENSION_PX = 1800
        const val DEFAULT_JPEG_QUALITY = 80
        const val DEFAULT_STALE_CAPTURE_MAX_AGE_MS = 3_600_000L
    }
}

/**
 * Speicherschonende Aufbereitung von Kamera- und Galeriebildern für Sichtungen.
 *
 * - Nutzt `inJustDecodeBounds = true` + Zweierpotenz-`inSampleSize` vor der Pixel-Dekodierung.
 * - Korrigiert EXIF-Orientierung (inkl. Spiegelungen) über `androidx.exifinterface.media.ExifInterface(InputStream)`.
 * - Kombiniert Rotation/Spiegelung und Skalierung auf max. `maxDimensionPx` in einem Schritt.
 * - Verändert oder löscht niemals Originaldateien des Nutzers.
 * - Löscht temporäre Kamera-Dateien strikt nur innerhalb von `cacheDir/camera_captures/`.
 */
class AndroidSpottingImageProcessor(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SpottingImageProcessorContract {

    private val appContext: Context = context.applicationContext
    private val capturesDir: File
        get() = File(appContext.cacheDir, CAMERA_CAPTURES_DIR_NAME)

    override fun isCameraAppAvailable(): Boolean {
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        return intent.resolveActivity(appContext.packageManager) != null
    }

    override fun createTemporaryCameraCaptureFile(): File {
        val dir = ensureCapturesDir()
        return File.createTempFile("capture_", ".jpg", dir)
    }

    override fun getUriForCameraCapture(file: File): Uri {
        val authority = "${appContext.packageName}.fileprovider"
        return FileProvider.getUriForFile(appContext, authority, file)
    }

    override fun deleteTemporaryCapture(file: File) {
        try {
            if (!isInsideCapturesDir(file)) return
            val canonicalTarget = file.canonicalFile
            if (canonicalTarget.isFile) {
                canonicalTarget.delete()
            }
        } catch (_: IOException) {
            // Best-effort Bereinigung temporärer Dateien.
        } catch (_: SecurityException) {
            // Best-effort Bereinigung temporärer Dateien.
        }
    }

    override fun cleanupStaleCameraCaptures(
        maxAgeMs: Long,
        excludedPaths: Set<String>,
    ) {
        try {
            val dir = capturesDir
            if (!dir.isDirectory) return
            val effectiveMaxAgeMs = maxAgeMs.coerceAtLeast(0L)
            val excludedCanonicalPaths = excludedPaths.mapNotNullTo(HashSet()) { rawPath ->
                rawPath.takeIf { it.isNotBlank() }?.let { path ->
                    runCatching { File(path).canonicalPath }.getOrNull()
                }
            }
            val nowMs = System.currentTimeMillis()
            val files = dir.listFiles() ?: return
            for (candidate in files) {
                if (!isInsideCapturesDir(candidate)) continue
                val canonical = candidate.canonicalFile
                if (!canonical.isFile) continue
                if (canonical.path in excludedCanonicalPaths) continue
                val ageMs = nowMs - canonical.lastModified()
                if (ageMs >= effectiveMaxAgeMs) {
                    canonical.delete()
                }
            }
        } catch (_: IOException) {
            // Best-effort Bereinigung temporärer Dateien.
        } catch (_: SecurityException) {
            // Best-effort Bereinigung temporärer Dateien.
        }
    }

    override suspend fun processImageUri(
        uri: Uri,
        maxDimensionPx: Int,
        jpegQuality: Int,
    ): ImageProcessingResult = withContext(ioDispatcher) {
        require(maxDimensionPx > 0) { "maxDimensionPx muss > 0 sein." }
        require(jpegQuality in 1..100) { "jpegQuality muss zwischen 1 und 100 liegen." }
        processStream(
            openStream = { appContext.contentResolver.openInputStream(uri) },
            maxDimensionPx = maxDimensionPx,
            jpegQuality = jpegQuality,
        )
    }

    override suspend fun processImageFile(
        file: File,
        maxDimensionPx: Int,
        jpegQuality: Int,
    ): ImageProcessingResult = withContext(ioDispatcher) {
        require(maxDimensionPx > 0) { "maxDimensionPx muss > 0 sein." }
        require(jpegQuality in 1..100) { "jpegQuality muss zwischen 1 und 100 liegen." }
        if (!file.exists() || !file.isFile) {
            return@withContext ImageProcessingResult.Failure(ImageProcessingError.FILE_NOT_FOUND)
        }
        processStream(
            openStream = { FileInputStream(file) },
            maxDimensionPx = maxDimensionPx,
            jpegQuality = jpegQuality,
        )
    }

    private suspend fun processStream(
        openStream: () -> InputStream?,
        maxDimensionPx: Int,
        jpegQuality: Int,
    ): ImageProcessingResult {
        var decoded: Bitmap? = null
        var transformed: Bitmap? = null
        var output: Bitmap? = null
        return try {
            coroutineContext.ensureActive()
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            val boundsStream = openStream()
                ?: return ImageProcessingResult.Failure(ImageProcessingError.FILE_NOT_FOUND)
            boundsStream.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }
            val rawWidth = boundsOptions.outWidth
            val rawHeight = boundsOptions.outHeight
            if (rawWidth <= 0 || rawHeight <= 0) {
                return ImageProcessingResult.Failure(ImageProcessingError.UNSUPPORTED_OR_CORRUPTED)
            }

            coroutineContext.ensureActive()
            val orientation = readExifOrientation(openStream)

            coroutineContext.ensureActive()
            val sampleSize = computeInSampleSize(rawWidth, rawHeight, maxDimensionPx)
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decodeStream = openStream()
                ?: return ImageProcessingResult.Failure(ImageProcessingError.FILE_NOT_FOUND)
            decoded = decodeStream.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return ImageProcessingResult.Failure(ImageProcessingError.UNSUPPORTED_OR_CORRUPTED)

            coroutineContext.ensureActive()
            val sourceBitmap = decoded
            val swapsDimensions = exifOrientationSwapsDimensions(orientation)
            val orientedWidth = if (swapsDimensions) sourceBitmap.height else sourceBitmap.width
            val orientedHeight = if (swapsDimensions) sourceBitmap.width else sourceBitmap.height
            val (targetWidth, targetHeight) = computeTargetSize(orientedWidth, orientedHeight, maxDimensionPx)

            val transformMatrix = buildTransformMatrix(
                orientation = orientation,
                orientedWidth = orientedWidth,
                orientedHeight = orientedHeight,
                targetWidth = targetWidth,
                targetHeight = targetHeight,
            )

            output = if (transformMatrix != null) {
                val created = Bitmap.createBitmap(
                    sourceBitmap,
                    0,
                    0,
                    sourceBitmap.width,
                    sourceBitmap.height,
                    transformMatrix,
                    true,
                )
                transformed = created
                if (created.width != targetWidth || created.height != targetHeight) {
                    created.scale(targetWidth, targetHeight)
                } else {
                    created
                }
            } else {
                sourceBitmap
            }

            coroutineContext.ensureActive()
            val finalBitmap = output
            val bytes = ByteArrayOutputStream().use { baos ->
                if (!finalBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, baos)) {
                    return ImageProcessingResult.Failure(ImageProcessingError.IO_ERROR)
                }
                baos.toByteArray()
            }
            ImageProcessingResult.Success(
                jpegBytes = bytes,
                width = finalBitmap.width,
                height = finalBitmap.height,
            )
        } catch (_: OutOfMemoryError) {
            ImageProcessingResult.Failure(ImageProcessingError.OUT_OF_MEMORY)
        } catch (_: FileNotFoundException) {
            ImageProcessingResult.Failure(ImageProcessingError.FILE_NOT_FOUND)
        } catch (_: SecurityException) {
            ImageProcessingResult.Failure(ImageProcessingError.IO_ERROR)
        } catch (_: IOException) {
            ImageProcessingResult.Failure(ImageProcessingError.IO_ERROR)
        } finally {
            if (output != null && output !== transformed && output !== decoded && !output.isRecycled) {
                output.recycle()
            }
            if (transformed != null && transformed !== decoded && !transformed.isRecycled) {
                transformed.recycle()
            }
            if (decoded != null && !decoded.isRecycled) {
                decoded.recycle()
            }
        }
    }

    private fun readExifOrientation(openStream: () -> InputStream?): Int {
        return try {
            openStream()?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: IOException) {
            ExifInterface.ORIENTATION_NORMAL
        } catch (_: SecurityException) {
            ExifInterface.ORIENTATION_NORMAL
        } catch (_: RuntimeException) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun ensureCapturesDir(): File {
        val dir = capturesDir
        if (!dir.exists() && !dir.mkdirs()) {
            throw IOException("Konnte Kamera-Cache-Verzeichnis nicht anlegen: ${dir.absolutePath}")
        }
        if (!dir.isDirectory) {
            throw IOException("Kamera-Cache-Pfad ist kein Verzeichnis: ${dir.absolutePath}")
        }
        return dir
    }

    private fun isInsideCapturesDir(file: File): Boolean {
        val dirCanonical = capturesDir.canonicalFile
        val targetCanonical = file.canonicalFile
        val prefix = dirCanonical.path.let { path ->
            if (path.endsWith(File.separator)) path else path + File.separator
        }
        return targetCanonical.path.startsWith(prefix)
    }

    companion object {
        const val CAMERA_CAPTURES_DIR_NAME = "camera_captures"

        /**
         * Berechnet den größten Zweierpotenz-`inSampleSize`-Wert (>= 1), sodass die größere
         * dekodierte Kante nach Möglichkeit `>= maxDimensionPx` bleibt (falls das Original so groß ist).
         */
        fun computeInSampleSize(rawWidth: Int, rawHeight: Int, maxDimensionPx: Int): Int {
            if (rawWidth <= 0 || rawHeight <= 0 || maxDimensionPx <= 0) return 1
            var sampleSize = 1
            val largestDim = maxOf(rawWidth, rawHeight)
            while (sampleSize <= Int.MAX_VALUE / 2 && (largestDim / (sampleSize * 2)) >= maxDimensionPx) {
                sampleSize *= 2
            }
            return sampleSize
        }

        /**
         * Berechnet die proportionale Zielgröße ohne Hochskalierung, begrenzt auf `maxDimensionPx`.
         */
        fun computeTargetSize(width: Int, height: Int, maxDimensionPx: Int): Pair<Int, Int> {
            if (width <= 0 || height <= 0 || maxDimensionPx <= 0) {
                return width.coerceAtLeast(1) to height.coerceAtLeast(1)
            }
            val largestDim = maxOf(width, height)
            if (largestDim <= maxDimensionPx) {
                return width to height
            }
            val scale = maxDimensionPx.toDouble() / largestDim.toDouble()
            val targetWidth = (width * scale).roundToInt().coerceIn(1, maxDimensionPx)
            val targetHeight = (height * scale).roundToInt().coerceIn(1, maxDimensionPx)
            return targetWidth to targetHeight
        }

        internal fun exifOrientationSwapsDimensions(orientation: Int): Boolean {
            return when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90,
                ExifInterface.ORIENTATION_ROTATE_270,
                ExifInterface.ORIENTATION_TRANSPOSE,
                ExifInterface.ORIENTATION_TRANSVERSE,
                -> true

                else -> false
            }
        }

        private fun buildTransformMatrix(
            orientation: Int,
            orientedWidth: Int,
            orientedHeight: Int,
            targetWidth: Int,
            targetHeight: Int,
        ): Matrix? {
            val matrix = Matrix()
            var modified = false

            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> {
                    matrix.postRotate(90f)
                    modified = true
                }

                ExifInterface.ORIENTATION_ROTATE_180 -> {
                    matrix.postRotate(180f)
                    modified = true
                }

                ExifInterface.ORIENTATION_ROTATE_270 -> {
                    matrix.postRotate(270f)
                    modified = true
                }

                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> {
                    matrix.postScale(-1f, 1f)
                    modified = true
                }

                ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                    matrix.postScale(1f, -1f)
                    modified = true
                }

                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.postRotate(90f)
                    matrix.postScale(-1f, 1f)
                    modified = true
                }

                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.postRotate(270f)
                    matrix.postScale(-1f, 1f)
                    modified = true
                }

                else -> Unit
            }

            if (orientedWidth > 0 && orientedHeight > 0 &&
                (targetWidth != orientedWidth || targetHeight != orientedHeight)
            ) {
                val scaleX = targetWidth.toFloat() / orientedWidth.toFloat()
                val scaleY = targetHeight.toFloat() / orientedHeight.toFloat()
                matrix.postScale(scaleX, scaleY)
                modified = true
            }

            return if (modified) matrix else null
        }
    }
}
