package de.amon.trainsammler.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Lokale Room-Entität für ein DB-Bingo-Spiel (Schema v1).
 */
@Entity(
    tableName = "bingo_games",
    indices = [
        Index(value = ["started_at_epoch_ms"]),
        Index(value = ["is_archived"]),
    ],
)
data class BingoGameEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "started_at_epoch_ms")
    val startedAtEpochMs: Long,
    @ColumnInfo(name = "completed_at_epoch_ms")
    val completedAtEpochMs: Long?,
    @ColumnInfo(name = "grid_size")
    val gridSize: Int,
    @ColumnInfo(name = "travel_title")
    val travelTitle: String?,
    @ColumnInfo(name = "is_bingo_achieved")
    val isBingoAchieved: Boolean,
    @ColumnInfo(name = "is_archived")
    val isArchived: Boolean,
)
