package de.amon.trainsammler.features.catalog

import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.TrainPhoto
import de.amon.trainsammler.domain.spotting.PersistedTrainState
import de.amon.trainsammler.domain.spotting.SpottingRecord
import java.io.File
import java.io.FileInputStream

sealed interface TrainCoverSource {
    data class CatalogPhoto(val photo: TrainPhoto) : TrainCoverSource

    data class UserPhoto(
        val file: File,
        val spottingId: String,
        val fallbackCatalogPhoto: TrainPhoto,
    ) : TrainCoverSource
}

/**
 * Löst das anzuzeigende Titelbild einer Baureihe auf:
 * Ein gesetztes Benutzer-Titelbild wird nur dann verwendet, wenn die zugehörige Datei existiert,
 * den `PhotoFileStore`-Dateinamenregeln entspricht und einen gültigen JPEG-Header (`FF D8 FF`) besitzt.
 * Prüft nur die ersten 3 Bytes ohne vollständige Datei- oder Bitmap-Kopien im Speicher zu halten.
 */
object TrainCoverResolver {
    fun resolveCover(
        train: CatalogTrain,
        persistedState: PersistedTrainState?,
        spottingsForTrain: List<SpottingRecord>,
        photoFileStore: PhotoFileStore,
    ): TrainCoverSource {
        val coverSpottingId = persistedState?.customCoverSpottingId?.takeIf { it.isNotBlank() }
            ?: return TrainCoverSource.CatalogPhoto(train.primaryPhoto)

        val matchingSpotting = spottingsForTrain.firstOrNull { spotting ->
            spotting.id.equals(coverSpottingId, ignoreCase = true) &&
                spotting.trainCatalogId == train.catalogId
        } ?: return TrainCoverSource.CatalogPhoto(train.primaryPhoto)

        val fileName = matchingSpotting.photoFileName?.takeIf { it.isNotBlank() }
            ?: return TrainCoverSource.CatalogPhoto(train.primaryPhoto)

        val resolvedFile = runCatching { photoFileStore.photoFile(fileName) }.getOrNull()
            ?: return TrainCoverSource.CatalogPhoto(train.primaryPhoto)

        if (!isValidJpegFileOnDisk(resolvedFile)) {
            return TrainCoverSource.CatalogPhoto(train.primaryPhoto)
        }

        return TrainCoverSource.UserPhoto(
            file = resolvedFile,
            spottingId = matchingSpotting.id,
            fallbackCatalogPhoto = train.primaryPhoto,
        )
    }

    internal fun isValidJpegFileOnDisk(file: File): Boolean {
        if (!file.isFile || !file.canRead()) return false
        return runCatching {
            val header = ByteArray(3)
            FileInputStream(file).use { input ->
                var totalRead = 0
                while (totalRead < header.size) {
                    val read = input.read(header, totalRead, header.size - totalRead)
                    if (read <= 0) break
                    totalRead += read
                }
                totalRead == header.size && PhotoFileStore.hasValidJpegHeader(header)
            }
        }.getOrDefault(false)
    }
}
