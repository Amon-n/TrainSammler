package de.amon.trainsammler.data.storage

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

sealed interface PhotoReadResult {
    data class Found(val bytes: ByteArray) : PhotoReadResult {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Found) return false
            return bytes.contentEquals(other.bytes)
        }

        override fun hashCode(): Int = bytes.contentHashCode()
    }

    data object Missing : PhotoReadResult

    data class Corrupted(val reason: String) : PhotoReadResult
}

data class StagedPhoto(
    val fileName: String,
    val tempFile: File,
    val stagingId: String,
)

data class PreparedPhoto(
    val fileName: String,
    val file: File,
)

data class OrphanCleanupResult(
    val deletedOrphanPhotos: List<String>,
    val deletedTempFiles: List<String>,
)

/**
 * Transaktionssichere Batch-Vorbereitung für zukünftige Backup-Importe (WP7).
 */
class PhotoBackupBatch internal constructor(
    val batchId: String,
    val stagedPhotos: List<StagedPhoto>,
    internal val backupDir: File,
    internal val replacedOriginals: MutableMap<String, File> = LinkedHashMap(),
    internal val newlyCreatedFiles: MutableList<String> = mutableListOf(),
)

/**
 * Datei-Speicher für persönliche Sichtungsfotos unter `filesDir/spotting_photos/`.
 *
 * Sicherheits- und Konsistenzgarantien:
 * - Strikte Dateinamen-Sanitisierung gegen Path Traversal (`/`, `\`, `..`, Null-Bytes, Leerstring).
 * - Strikte JPEG-Header-Prüfung (`FF D8 FF`) bereits vor dem Schreiben.
 * - Atomares Schreiben über `<fileName>.tmp.<nonce>` + `fd.sync()` + atomares Umbenennen.
 * - Reservierungsgeschütztes Vorab-Schreiben eindeutiger Dateinamen (`preparePhotoForTransaction`)
 *   vor der Room-Transaktion verhindert dauerhaft ungültige DB-Referenzen bei Absturz, I/O-Fehler
 *   oder Coroutine-Cancellation.
 * - `reconcileOrphans` bereinigt verwaiste `.jpg`- und veraltete `.tmp.*`-Dateien, ohne laufende
 *   Staging- oder reservierte Transaktionsdateien anzufassen.
 * - Batch-Staging-Hooks (`stageBatch`, `commitBatch`, `rollbackBatch`) für WP7-Backup-Importe.
 */
class PhotoFileStore(
    baseFilesDir: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    val photosDir: File = File(baseFilesDir, PHOTOS_DIR_NAME)

    private val activeStagedTempNames = ConcurrentHashMap.newKeySet<String>()
    private val activeReservedFileNames = ConcurrentHashMap.newKeySet<String>()

    constructor(
        context: Context,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) : this(context.applicationContext.filesDir, ioDispatcher)

    private fun ensureDir(): File {
        if (!photosDir.exists() && !photosDir.mkdirs()) {
            throw IOException("Konnte Fotoverzeichnis nicht anlegen: ${photosDir.absolutePath}")
        }
        return photosDir
    }

    /**
     * Validiert einen relativen Foto-Dateinamen strikt und verhindert Path Traversal.
     */
    fun validateFileName(fileName: String): String {
        require(fileName.isNotEmpty()) { "Foto-Dateiname darf nicht leer sein." }
        require(fileName == fileName.trim()) { "Foto-Dateiname darf keine führenden/abschließenden Leerzeichen enthalten." }
        require('\u0000' !in fileName) { "Foto-Dateiname enthält unzulässige Null-Bytes." }
        require('/' !in fileName && '\\' !in fileName) {
            "Foto-Dateiname darf keine Pfadtrenner enthalten: '$fileName'"
        }
        require(".." !in fileName) {
            "Foto-Dateiname darf kein '..' enthalten: '$fileName'"
        }
        require(SAFE_FILENAME_REGEX.matches(fileName)) {
            "Foto-Dateiname enthält unzulässige Zeichen oder keine .jpg-Endung: '$fileName'"
        }
        val canonicalParent = photosDir.canonicalFile
        val canonicalTarget = File(photosDir, fileName).canonicalFile
        require(canonicalTarget.parentFile == canonicalParent) {
            "Foto-Dateiname zeigt außerhalb des Zielverzeichnisses: '$fileName'"
        }
        return fileName
    }

    /**
     * Erzeugt einen kanonischen Dateinamen `<lowercase-uuid>.jpg` (z. B. für Backup-Importe).
     */
    fun photoFileNameForSpotting(spottingId: String): String {
        val parsed = UUID.fromString(spottingId.trim())
        return validateFileName("${parsed.toString().lowercase()}.jpg")
    }

    /**
     * Erzeugt einen eindeutigen, unveränderlichen Dateinamen `<lowercase-uuid>_<revision>.jpg`
     * für neue oder ersetzte Fotos, sodass bestehende Dateien niemals in-place überschrieben werden.
     */
    fun allocateUniquePhotoFileName(spottingId: String): String {
        val parsed = UUID.fromString(spottingId.trim()).toString().lowercase()
        val revision = UUID.randomUUID().toString().replace("-", "").take(12).lowercase()
        return validateFileName("${parsed}_$revision.jpg")
    }

    fun photoFile(fileName: String): File {
        val safeName = validateFileName(fileName)
        return File(photosDir, safeName)
    }

    fun exists(fileName: String): Boolean {
        val target = photoFile(fileName)
        return target.isFile
    }

    /**
     * Schreibt ein Foto unter aktivem Reservierungsschutz (`activeReservedFileNames`) vollständig
     * inklusive `fd.sync()` und atomarem Rename an seinen eindeutigen Zielpfad, BEVOR die
     * Datenbanktransaktion startet.
     *
     * Nach erfolgreichem DB-Commit muss [releasePreparedPhotoReservation] aufgerufen werden;
     * bei DB-Rollback oder Cancellation entfernt [rollbackPreparedPhoto] die Datei rückstandsfrei.
     */
    suspend fun preparePhotoForTransaction(fileName: String, bytes: ByteArray): PreparedPhoto {
        val safeName = validateFileName(fileName)
        validateJpegPayload(bytes)
        require(activeReservedFileNames.add(safeName)) {
            "Foto-Dateiname ist bereits durch eine laufende Transaktion reserviert: '$safeName'"
        }
        return try {
            val target = writePhotoAtomic(safeName, bytes)
            PreparedPhoto(fileName = safeName, file = target)
        } catch (t: Throwable) {
            withContext(NonCancellable + ioDispatcher) {
                try {
                    File(photosDir, safeName).delete()
                } finally {
                    activeReservedFileNames.remove(safeName)
                }
            }
            throw t
        }
    }

    /**
     * Gibt die Transaktionsreservierung nach erfolgreichem DB-Commit synchron (ohne Suspension-Point) frei.
     */
    fun releasePreparedPhotoReservation(prepared: PreparedPhoto) {
        activeReservedFileNames.remove(prepared.fileName)
    }

    /**
     * Entfernt ein vorab geschriebenes, aber nicht in der DB committetes Foto cancellationssicher.
     */
    suspend fun rollbackPreparedPhoto(prepared: PreparedPhoto) = withContext(NonCancellable + ioDispatcher) {
        try {
            val safeName = validateFileName(prepared.fileName)
            val target = File(photosDir, safeName)
            if (target.exists()) {
                target.delete()
            }
        } finally {
            activeReservedFileNames.remove(prepared.fileName)
        }
    }

    /**
     * Schreibt ein Foto zunächst in eine eindeutige Temp-Datei (`fd.sync()` inklusive).
     */
    suspend fun stagePhoto(fileName: String, bytes: ByteArray): StagedPhoto = withContext(ioDispatcher) {
        val safeName = validateFileName(fileName)
        validateJpegPayload(bytes)
        val dir = ensureDir()
        val stagingId = UUID.randomUUID().toString().lowercase()
        val tempFileName = "$safeName$TEMP_MARKER$stagingId"
        val tempFile = File(dir, tempFileName)
        activeStagedTempNames.add(tempFileName)
        try {
            FileOutputStream(tempFile).use { fos ->
                fos.write(bytes)
                fos.flush()
                fos.fd.sync()
            }
            StagedPhoto(
                fileName = safeName,
                tempFile = tempFile,
                stagingId = stagingId,
            )
        } catch (t: Throwable) {
            activeStagedTempNames.remove(tempFileName)
            tempFile.delete()
            throw t
        }
    }

    /**
     * Überführt eine vorbereitete Temp-Datei cancellationssicher und atomar an ihren finalen Zielpfad.
     */
    suspend fun commitStagedPhoto(staged: StagedPhoto): File = withContext(NonCancellable + ioDispatcher) {
        val safeName = validateFileName(staged.fileName)
        val dir = ensureDir()
        val target = File(dir, safeName)
        val expectedParent = dir.canonicalFile
        val tempCanonical = staged.tempFile.canonicalFile
        require(tempCanonical.parentFile == expectedParent) {
            "Staging-Datei liegt außerhalb des Fotoverzeichnisses: '${staged.tempFile.name}'"
        }
        try {
            if (!staged.tempFile.isFile) {
                throw IOException("Staging-Datei fehlt oder ist nicht lesbar: '${staged.tempFile.name}'")
            }
            moveAtomically(staged.tempFile, target)
            target
        } catch (t: Throwable) {
            staged.tempFile.delete()
            throw t
        } finally {
            activeStagedTempNames.remove(staged.tempFile.name)
        }
    }

    /**
     * Verwirft eine vorbereitete Temp-Datei rückstandsfrei und cancellationssicher (idempotent).
     */
    suspend fun discardStagedPhoto(staged: StagedPhoto) = withContext(NonCancellable + ioDispatcher) {
        try {
            if (staged.tempFile.exists()) {
                staged.tempFile.delete()
            }
        } finally {
            activeStagedTempNames.remove(staged.tempFile.name)
        }
    }

    /**
     * Schreibt ein Foto atomar an seinen endgültigen Zielpfad.
     */
    suspend fun writePhotoAtomic(fileName: String, bytes: ByteArray): File {
        val staged = stagePhoto(fileName, bytes)
        return try {
            commitStagedPhoto(staged)
        } catch (t: Throwable) {
            discardStagedPhoto(staged)
            throw t
        }
    }

    /**
     * Liest ein Foto sicher aus dem Speicher und unterscheidet zwischen [PhotoReadResult.Found],
     * [PhotoReadResult.Missing] und [PhotoReadResult.Corrupted].
     */
    suspend fun readPhoto(fileName: String): PhotoReadResult = withContext(ioDispatcher) {
        val safeName = validateFileName(fileName)
        val target = File(photosDir, safeName)
        if (!target.exists()) {
            return@withContext PhotoReadResult.Missing
        }
        if (!target.isFile || !target.canRead()) {
            return@withContext PhotoReadResult.Corrupted("Datei ist nicht lesbar.")
        }
        val bytes = try {
            target.readBytes()
        } catch (e: IOException) {
            return@withContext PhotoReadResult.Corrupted("Lesefehler: ${e.message ?: "unbekannt"}")
        }
        if (bytes.isEmpty()) {
            return@withContext PhotoReadResult.Corrupted("Fotodatei ist leer (0 Bytes).")
        }
        if (!hasValidJpegHeader(bytes)) {
            return@withContext PhotoReadResult.Corrupted("Ungültiger JPEG-Header (FF D8 FF erwartet).")
        }
        PhotoReadResult.Found(bytes)
    }

    /**
     * Löscht eine Fotodatei cancellationssicher (erst NACH erfolgreichem DB-Commit aufrufen!).
     */
    suspend fun deletePhoto(fileName: String): Boolean = withContext(NonCancellable + ioDispatcher) {
        val safeName = validateFileName(fileName)
        val target = File(photosDir, safeName)
        if (!target.exists()) return@withContext false
        target.delete()
    }

    /**
     * Bereinigt verwaiste `.jpg`-Dateien (nicht in [referencedFileNames]) sowie alte `.tmp.*`-Dateien.
     * Aktive in-flight Staging-Dateien und reservierte Transaktionsdateien werden niemals gelöscht.
     */
    suspend fun reconcileOrphans(
        referencedFileNames: Set<String>,
        minTempAgeMs: Long = 0L,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): OrphanCleanupResult = withContext(ioDispatcher) {
        if (!photosDir.isDirectory) {
            return@withContext OrphanCleanupResult(emptyList(), emptyList())
        }
        val validRefs = referencedFileNames.mapNotNull { candidate ->
            try {
                validateFileName(candidate)
            } catch (_: IllegalArgumentException) {
                null
            }
        }.toSet()

        val deletedOrphans = mutableListOf<String>()
        val deletedTemps = mutableListOf<String>()

        val entries = photosDir.listFiles().orEmpty().sortedBy { it.name }
        for (file in entries) {
            if (!file.isFile) continue
            val name = file.name
            when {
                TEMP_MARKER in name -> {
                    if (name !in activeStagedTempNames) {
                        val ageMs = nowEpochMs - file.lastModified()
                        if (ageMs >= minTempAgeMs && file.delete()) {
                            deletedTemps.add(name)
                        }
                    }
                }
                name.endsWith(".jpg") -> {
                    if (name !in validRefs && name !in activeReservedFileNames && file.delete()) {
                        deletedOrphans.add(name)
                    }
                }
            }
        }
        OrphanCleanupResult(
            deletedOrphanPhotos = deletedOrphans,
            deletedTempFiles = deletedTemps,
        )
    }

    /**
     * WP7-Hook: Bereitet einen Batch von Fotos atomar vor. Bei einem Fehler werden alle bereits
     * gestagten Dateien sofort verworfen.
     */
    suspend fun stageBatch(photos: Map<String, ByteArray>): PhotoBackupBatch = withContext(ioDispatcher) {
        val dir = ensureDir()
        val batchId = UUID.randomUUID().toString().lowercase()
        val backupDir = File(dir, "$BATCH_BACKUP_PREFIX$batchId")
        val stagedList = mutableListOf<StagedPhoto>()
        try {
            for ((fileName, bytes) in photos) {
                stagedList.add(stagePhoto(fileName, bytes))
            }
            PhotoBackupBatch(
                batchId = batchId,
                stagedPhotos = stagedList,
                backupDir = backupDir,
            )
        } catch (t: Throwable) {
            stagedList.forEach { staged ->
                activeStagedTempNames.remove(staged.tempFile.name)
                staged.tempFile.delete()
            }
            backupDir.deleteRecursively()
            throw t
        }
    }

    /**
     * WP7-Hook: Überführt einen gestagten Batch vollständig. Bei Teilfehlern werden bereits
     * ersetzte Originaldateien wiederhergestellt und neu erstellte Dateien entfernt.
     */
    suspend fun commitBatch(batch: PhotoBackupBatch) = withContext(NonCancellable + ioDispatcher) {
        val dir = ensureDir()
        try {
            if (batch.stagedPhotos.isEmpty()) return@withContext
            if (!batch.backupDir.exists() && !batch.backupDir.mkdirs()) {
                throw IOException("Konnte Rollback-Verzeichnis nicht anlegen: ${batch.backupDir.absolutePath}")
            }
            for (staged in batch.stagedPhotos) {
                val safeName = validateFileName(staged.fileName)
                val target = File(dir, safeName)
                if (target.isFile && safeName !in batch.replacedOriginals) {
                    val backupFile = File(batch.backupDir, safeName)
                    moveAtomically(target, backupFile)
                    batch.replacedOriginals[safeName] = backupFile
                } else if (!target.exists()) {
                    batch.newlyCreatedFiles.add(safeName)
                }
                commitStagedPhoto(staged)
            }
            batch.backupDir.deleteRecursively()
        } catch (t: Throwable) {
            rollbackBatchInternal(batch)
            throw t
        }
    }

    /**
     * WP7-Hook: Verwirft einen vorbereiteten oder fehlgeschlagenen Batch und stellt gesicherte
     * Originaldateien wieder her.
     */
    suspend fun rollbackBatch(batch: PhotoBackupBatch) = withContext(NonCancellable + ioDispatcher) {
        rollbackBatchInternal(batch)
    }

    private fun rollbackBatchInternal(batch: PhotoBackupBatch) {
        for (staged in batch.stagedPhotos) {
            try {
                if (staged.tempFile.exists()) {
                    staged.tempFile.delete()
                }
            } finally {
                activeStagedTempNames.remove(staged.tempFile.name)
            }
        }
        val dir = photosDir
        for (createdName in batch.newlyCreatedFiles) {
            try {
                val safeName = validateFileName(createdName)
                File(dir, safeName).delete()
            } catch (_: IllegalArgumentException) {
                // ignore invalid entry during rollback
            }
        }
        batch.newlyCreatedFiles.clear()

        for ((fileName, backupFile) in batch.replacedOriginals) {
            if (backupFile.isFile) {
                try {
                    val target = File(dir, validateFileName(fileName))
                    moveAtomically(backupFile, target)
                } catch (_: Exception) {
                    // Best-effort restore
                }
            }
        }
        batch.replacedOriginals.clear()
        if (batch.backupDir.exists()) {
            batch.backupDir.deleteRecursively()
        }
    }

    private fun moveAtomically(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    private fun validateJpegPayload(bytes: ByteArray) {
        require(bytes.isNotEmpty()) { "Foto-Bytes dürfen nicht leer sein." }
        require(hasValidJpegHeader(bytes)) { "Ungültiger JPEG-Header (FF D8 FF erwartet)." }
    }

    companion object {
        const val PHOTOS_DIR_NAME = "spotting_photos"
        const val TEMP_MARKER = ".tmp."
        private const val BATCH_BACKUP_PREFIX = ".batch_backup_"
        private val SAFE_FILENAME_REGEX = Regex("^[A-Za-z0-9._-]+\\.jpg$")

        fun hasValidJpegHeader(bytes: ByteArray): Boolean =
            bytes.size >= 3 &&
                (bytes[0].toInt() and 0xFF) == 0xFF &&
                (bytes[1].toInt() and 0xFF) == 0xD8 &&
                (bytes[2].toInt() and 0xFF) == 0xFF
    }
}
