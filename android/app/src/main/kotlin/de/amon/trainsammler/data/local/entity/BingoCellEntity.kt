package de.amon.trainsammler.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Lokale Room-Entität für ein einzelnes Feld eines DB-Bingo-Spiels (Schema v1).
 */
@Entity(
    tableName = "bingo_cells",
    foreignKeys = [
        ForeignKey(
            entity = BingoGameEntity::class,
            parentColumns = ["id"],
            childColumns = ["game_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["game_id"]),
        Index(value = ["game_id", "position_index"], unique = true),
    ],
)
data class BingoCellEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "game_id")
    val gameId: String,
    @ColumnInfo(name = "position_index")
    val positionIndex: Int,
    @ColumnInfo(name = "catalog_id")
    val catalogId: String?,
    @ColumnInfo(name = "text")
    val text: String,
    @ColumnInfo(name = "rule")
    val rule: String?,
    @ColumnInfo(name = "icon_key")
    val iconKey: String,
    @ColumnInfo(name = "icon_name")
    val iconName: String,
    @ColumnInfo(name = "rarity_raw")
    val rarityRaw: String,
    @ColumnInfo(name = "category")
    val category: String,
    @ColumnInfo(name = "is_checked")
    val isChecked: Boolean,
    @ColumnInfo(name = "is_joker")
    val isJoker: Boolean,
    @ColumnInfo(name = "did_celebrate_rare")
    val didCelebrateRare: Boolean,
    @ColumnInfo(name = "likelihood_percent")
    val likelihoodPercent: Int,
)
