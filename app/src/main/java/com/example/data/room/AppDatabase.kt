package com.example.data.room

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PresetEntity::class,
        AppEventEntity::class,
        AimDrillSessionEntity::class,
        GameLoadoutEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun presetDao(): PresetDao
    abstract fun appEventDao(): AppEventDao
    abstract fun aimDrillSessionDao(): AimDrillSessionDao
    abstract fun gameLoadoutDao(): GameLoadoutDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `app_events` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `eventName` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `screen` TEXT NOT NULL,
                        `metadataJson` TEXT NOT NULL,
                        `timestampMs` INTEGER NOT NULL,
                        `sessionId` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `aim_drill_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `drillMode` TEXT NOT NULL,
                        `difficulty` TEXT NOT NULL,
                        `score` INTEGER NOT NULL,
                        `targetsHit` INTEGER NOT NULL,
                        `totalTargets` INTEGER NOT NULL,
                        `accuracyPercent` INTEGER NOT NULL,
                        `avgReactionTimeMs` INTEGER NOT NULL,
                        `headshots` INTEGER NOT NULL,
                        `bestStreak` INTEGER NOT NULL,
                        `dateIso` TEXT NOT NULL,
                        `timestampMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `game_loadouts` (
                        `id` TEXT NOT NULL,
                        `gameName` TEXT NOT NULL,
                        `tag` TEXT NOT NULL,
                        `isStarter` INTEGER NOT NULL,
                        `arConfigJson` TEXT NOT NULL,
                        `sniperConfigJson` TEXT NOT NULL,
                        `smgConfigJson` TEXT NOT NULL,
                        `shotgunConfigJson` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "crosshair_pro_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
