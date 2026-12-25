package de.amon.trainsammler.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import de.amon.trainsammler.data.local.dao.BingoDao
import de.amon.trainsammler.data.local.dao.SpottingDao
import de.amon.trainsammler.data.local.dao.TrainDao
import de.amon.trainsammler.data.local.entity.BingoCellEntity
import de.amon.trainsammler.data.local.entity.BingoGameEntity
import de.amon.trainsammler.data.local.entity.SpottingEntity
import de.amon.trainsammler.data.local.entity.TrainEntity
import java.io.File

/**
 * Lokale Room-Datenbank (Schema v1) für TrainSammler Android.
 * Bewusst OHNE `fallbackToDestructiveMigration`, um Nutzerdaten bei jedem Upgrade zu schützen.
 */
@Database(
    entities = [
        TrainEntity::class,
        SpottingEntity::class,
        BingoGameEntity::class,
        BingoCellEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class TrainSammlerDatabase : RoomDatabase() {
    abstract fun trainDao(): TrainDao
    abstract fun spottingDao(): SpottingDao
    abstract fun bingoDao(): BingoDao

    companion object {
        const val DATABASE_NAME = "trainsammler.db"

        fun build(context: Context, databaseName: String = DATABASE_NAME): TrainSammlerDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                TrainSammlerDatabase::class.java,
                databaseName,
            ).build()

        fun buildAtFile(context: Context, dbFile: File): TrainSammlerDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                TrainSammlerDatabase::class.java,
                dbFile.absolutePath,
            ).build()

        fun buildInMemory(context: Context): TrainSammlerDatabase =
            Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                TrainSammlerDatabase::class.java,
            ).build()
    }
}
