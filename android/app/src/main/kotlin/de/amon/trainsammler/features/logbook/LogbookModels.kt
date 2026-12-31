package de.amon.trainsammler.features.logbook

import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.TrainCategory
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class LogbookFilter {
    ALL,
    UNIDENTIFIED,
    LEGACY,
}

enum class LogbookEntryStatus {
    REGULAR,
    UNIDENTIFIED,
    LEGACY_UNLINKED,
    LEGACY_AMBIGUOUS,
}

data class LogbookEntryItem(
    val id: String,
    val trainCatalogId: String?,
    val train: CatalogTrain?,
    val status: LogbookEntryStatus,
    val title: String,
    val seriesCode: String?,
    val rarity: RarityTier?,
    val category: TrainCategory?,
    val spottedAtEpochMs: Long,
    val dayKey: LocalDate,
    val stationOrLocationName: String?,
    val latitude: Double?,
    val longitude: Double?,
    val normalizedTz: String?,
    val rawTzNumber: String?,
    val notes: String?,
    val photoFile: File?,
    val hasMissingOrInvalidPhoto: Boolean,
    val earnedXp: Int,
    val isCustomCover: Boolean,
) {
    val needsIdentification: Boolean
        get() = status == LogbookEntryStatus.UNIDENTIFIED ||
            status == LogbookEntryStatus.LEGACY_UNLINKED ||
            status == LogbookEntryStatus.LEGACY_AMBIGUOUS

    val hasValidPhoto: Boolean
        get() = photoFile != null
}

data class LogbookDaySection(
    val key: String,
    val date: LocalDate,
    val label: String,
    val entries: List<LogbookEntryItem>,
)

data class LogbookToastBanner(
    val id: Long,
    val title: String,
    val subtitle: String,
    val badge: String? = null,
    val isFirstCatch: Boolean = false,
)

sealed interface LogbookUiState {
    data object Loading : LogbookUiState

    data class Ready(
        val sections: List<LogbookDaySection>,
        val activeTrains: List<CatalogTrain>,
        val totalCount: Int,
        val unidentifiedCount: Int,
        val legacyCount: Int,
        val selectedFilter: LogbookFilter = LogbookFilter.ALL,
        val searchQuery: String = "",
        val isSearchExpanded: Boolean = false,
        val isIdentifying: Boolean = false,
        val identifyingSpottingId: String? = null,
        val toastBanner: LogbookToastBanner? = null,
        val errorMessage: String? = null,
    ) : LogbookUiState {
        val filteredCount: Int
            get() = sections.sumOf { it.entries.size }
    }

    data class Error(val message: String) : LogbookUiState
}

/**
 * Schnelle 3-Byte-JPEG-Header-Prüfung (`FF D8 FF`) analog `TrainCoverResolver`,
 * ohne vollständige Bilddateien in den Speicher zu laden.
 */
internal object SpottingPhotoFileValidator {
    fun resolveValidPhotoFile(
        fileName: String?,
        photoFileStore: PhotoFileStore,
    ): File? {
        if (fileName.isNullOrBlank()) return null
        val file = try {
            photoFileStore.photoFile(fileName)
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (!file.isFile || !file.canRead() || file.length() < 3L) {
            return null
        }
        val header = ByteArray(3)
        val bytesRead = try {
            FileInputStream(file).use { stream ->
                var total = 0
                while (total < header.size) {
                    val read = stream.read(header, total, header.size - total)
                    if (read <= 0) break
                    total += read
                }
                total
            }
        } catch (_: IOException) {
            return null
        }
        if (bytesRead < 3 || !PhotoFileStore.hasValidJpegHeader(header)) {
            return null
        }
        return file
    }
}

internal object LogbookDateFormatter {
    private val DAY_SAME_YEAR_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)

    private val DAY_OTHER_YEAR_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", Locale.GERMAN)

    private val DATE_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.GERMAN)

    private val TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.GERMAN)

    private val DATE_TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd.MM.yyyy · HH:mm", Locale.GERMAN)

    fun toLocalDate(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate()

    fun formatDayHeader(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "Heute"
        today.minusDays(1) -> "Gestern"
        else -> {
            if (date.year == today.year) {
                date.format(DAY_SAME_YEAR_FORMATTER)
            } else {
                date.format(DAY_OTHER_YEAR_FORMATTER)
            }
        }
    }

    fun formatDate(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).format(DATE_FORMATTER)

    fun formatTime(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).format(TIME_FORMATTER)

    fun formatDateTime(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).format(DATE_TIME_FORMATTER)

    fun formatCoordinates(latitude: Double, longitude: Double): String =
        String.format(Locale.ROOT, "%.5f, %.5f", latitude, longitude)
}
