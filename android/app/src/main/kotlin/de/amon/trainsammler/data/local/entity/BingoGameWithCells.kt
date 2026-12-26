package de.amon.trainsammler.data.local.entity

import androidx.room.Embedded
import androidx.room.Relation

/**
 * Relation zwischen einem Bingo-Spiel und seinen zugehörigen Feldern.
 */
data class BingoGameWithCells(
    @Embedded
    val game: BingoGameEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "game_id",
    )
    val cells: List<BingoCellEntity>,
)
