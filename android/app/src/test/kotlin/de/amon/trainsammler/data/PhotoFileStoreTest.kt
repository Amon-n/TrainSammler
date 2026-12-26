package de.amon.trainsammler.data

import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.data.storage.PhotoReadResult
import java.io.File
import java.util.UUID
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PhotoFileStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var store: PhotoFileStore

    private val validJpegA = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x11, 0x22)
    private val validJpegB = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte(), 0x33, 0x44)

    @Before
    fun setUp() {
        store = PhotoFileStore(tempFolder.newFolder("app_files"))
    }

    @Test
    fun validateFileName_rejectsTraversalAndInvalidNames() {
        val invalid = listOf(
            "",
            "   ",
            "../secret.jpg",
            "sub/photo.jpg",
            "sub\\photo.jpg",
            "photo.png",
            "a..b.jpg",
            "photo\u0000.jpg",
            " photo.jpg",
        )
        for (name in invalid) {
            var rejected = false
            try {
                store.validateFileName(name)
            } catch (_: IllegalArgumentException) {
                rejected = true
            }
            assertTrue("Expected rejection for '$name'", rejected)
        }

        val valid = "${UUID.randomUUID().toString().lowercase()}.jpg"
        assertEquals(valid, store.validateFileName(valid))
    }

    @Test
    fun atomicWriteStageCommitDiscardAndReadStates() = runTest {
        val fileName = "${UUID.randomUUID().toString().lowercase()}.jpg"

        assertEquals(PhotoReadResult.Missing, store.readPhoto(fileName))

        store.writePhotoAtomic(fileName, validJpegA)
        assertEquals(PhotoReadResult.Found(validJpegA), store.readPhoto(fileName))

        // Discarding staged replacement leaves original untouched.
        val discarded = store.stagePhoto(fileName, validJpegB)
        assertTrue(discarded.tempFile.isFile)
        store.discardStagedPhoto(discarded)
        assertFalse(discarded.tempFile.exists())
        assertEquals(PhotoReadResult.Found(validJpegA), store.readPhoto(fileName))

        // Committing staged replacement swaps atomically.
        val staged = store.stagePhoto(fileName, validJpegB)
        store.commitStagedPhoto(staged)
        assertFalse(staged.tempFile.exists())
        assertEquals(PhotoReadResult.Found(validJpegB), store.readPhoto(fileName))

        // Corrupted empty file and non-JPEG garbage file.
        val emptyName = "${UUID.randomUUID().toString().lowercase()}.jpg"
        store.photoFile(emptyName).writeBytes(ByteArray(0))
        assertTrue(store.readPhoto(emptyName) is PhotoReadResult.Corrupted)

        val badHeaderName = "${UUID.randomUUID().toString().lowercase()}.jpg"
        store.photoFile(badHeaderName).writeBytes("not a jpeg".toByteArray())
        assertTrue(store.readPhoto(badHeaderName) is PhotoReadResult.Corrupted)
    }

    @Test
    fun reconcileOrphans_cleansUnreferencedAndStaleTempsButKeepsActiveStaging() = runTest {
        val keepName = "${UUID.randomUUID().toString().lowercase()}.jpg"
        val orphanName = "${UUID.randomUUID().toString().lowercase()}.jpg"
        val activeName = "${UUID.randomUUID().toString().lowercase()}.jpg"

        store.writePhotoAtomic(keepName, validJpegA)
        store.writePhotoAtomic(orphanName, validJpegB)

        val staleTemp = File(store.photosDir, "$orphanName.tmp.stale-123")
        staleTemp.writeBytes(validJpegA)
        val activeStaged = store.stagePhoto(activeName, validJpegB)

        val result = store.reconcileOrphans(referencedFileNames = setOf(keepName))
        assertEquals(listOf(orphanName), result.deletedOrphanPhotos)
        assertEquals(listOf(staleTemp.name), result.deletedTempFiles)
        assertTrue(store.exists(keepName))
        assertFalse(store.exists(orphanName))
        assertFalse(staleTemp.exists())
        assertTrue(activeStaged.tempFile.isFile)

        store.discardStagedPhoto(activeStaged)
    }

    @Test
    fun batchStagingAndRollback_preserveExistingPhotos() = runTest {
        val existingName = "${UUID.randomUUID().toString().lowercase()}.jpg"
        val newName = "${UUID.randomUUID().toString().lowercase()}.jpg"
        store.writePhotoAtomic(existingName, validJpegA)

        // Stage failure cleans up previously staged files.
        var failed = false
        try {
            store.stageBatch(
                mapOf(
                    newName to validJpegB,
                    "../bad.jpg" to validJpegB,
                ),
            )
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
        assertTrue(store.photosDir.listFiles().orEmpty().none { ".tmp." in it.name })

        // Full stage -> commit -> rollback restores originals and removes newly created file.
        val batch = store.stageBatch(
            mapOf(
                existingName to validJpegB,
                newName to validJpegB,
            ),
        )
        store.rollbackBatch(batch)
        assertEquals(PhotoReadResult.Found(validJpegA), store.readPhoto(existingName))
        assertEquals(PhotoReadResult.Missing, store.readPhoto(newName))

        val commitBatch = store.stageBatch(
            mapOf(
                existingName to validJpegB,
                newName to validJpegB,
            ),
        )
        store.commitBatch(commitBatch)
        assertEquals(PhotoReadResult.Found(validJpegB), store.readPhoto(existingName))
        assertEquals(PhotoReadResult.Found(validJpegB), store.readPhoto(newName))
    }

    @Test
    fun stageAndPrepare_rejectNonJpegPayloadsBeforeTouchingDisk() = runTest {
        val fileName = store.allocateUniquePhotoFileName(UUID.randomUUID().toString())
        val invalidPayloads = listOf(
            ByteArray(0),
            byteArrayOf(0xFF.toByte(), 0xD8.toByte()),
            "not-a-jpeg-payload".toByteArray(),
        )

        for (payload in invalidPayloads) {
            var stageRejected = false
            try {
                store.stagePhoto(fileName, payload)
            } catch (_: IllegalArgumentException) {
                stageRejected = true
            }
            assertTrue(stageRejected)

            var prepareRejected = false
            try {
                store.preparePhotoForTransaction(fileName, payload)
            } catch (_: IllegalArgumentException) {
                prepareRejected = true
            }
            assertTrue(prepareRejected)
        }

        assertTrue(store.photosDir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun preparePhotoForTransaction_protectsReservedFileFromReconcileAndRollsBackCleanly() = runTest {
        val spotId = UUID.randomUUID().toString()
        val reservedName = store.allocateUniquePhotoFileName(spotId)
        val prepared = store.preparePhotoForTransaction(reservedName, validJpegA)
        assertEquals(PhotoReadResult.Found(validJpegA), store.readPhoto(reservedName))

        // While transaction is in flight (not yet in DB referencedFileNames), reconcileOrphans must NOT delete it!
        val midTxCleanup = store.reconcileOrphans(referencedFileNames = emptySet())
        assertTrue(midTxCleanup.deletedOrphanPhotos.isEmpty())
        assertEquals(PhotoReadResult.Found(validJpegA), store.readPhoto(reservedName))

        // Simulated DB rollback removes the prepared file and releases its reservation.
        store.rollbackPreparedPhoto(prepared)
        assertEquals(PhotoReadResult.Missing, store.readPhoto(reservedName))

        // Prepared + released without DB reference is cleaned up normally on subsequent reconcile.
        val secondName = store.allocateUniquePhotoFileName(spotId)
        val secondPrepared = store.preparePhotoForTransaction(secondName, validJpegB)
        store.releasePreparedPhotoReservation(secondPrepared)
        val afterReleaseCleanup = store.reconcileOrphans(referencedFileNames = emptySet())
        assertEquals(listOf(secondName), afterReleaseCleanup.deletedOrphanPhotos)
        assertEquals(PhotoReadResult.Missing, store.readPhoto(secondName))
    }
}
