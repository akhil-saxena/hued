package app.hued.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.hued.data.local.dao.ExcludedFolderDao
import app.hued.data.local.dao.PaletteResultDao
import app.hued.data.local.dao.PeriodPaletteDao
import app.hued.data.local.dao.ProcessingCheckpointDao
import app.hued.data.local.entity.ExcludedFolderEntity
import app.hued.data.local.entity.PaletteResultEntity
import app.hued.data.local.entity.PeriodPaletteEntity
import app.hued.data.local.entity.ProcessingCheckpointEntity

@Database(
    entities = [
        PaletteResultEntity::class,
        PeriodPaletteEntity::class,
        ProcessingCheckpointEntity::class,
        ExcludedFolderEntity::class,
    ],
    version = 8,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class HuedDatabase : RoomDatabase() {

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE PeriodPalette ADD COLUMN colorWeights TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ProcessingCheckpoint ADD COLUMN currentYearDone INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // DATE_ADDED watermark so incremental scans don't reprocess the whole gallery
                db.execSQL("ALTER TABLE ProcessingCheckpoint ADD COLUMN lastDateAdded INTEGER NOT NULL DEFAULT 0")
                // Earlier versions could insert the same image many times (no unique key on imageUri),
                // double-counting colors. Collapse duplicates (keep the earliest row) before enforcing uniqueness.
                db.execSQL(
                    "DELETE FROM PaletteResult WHERE id NOT IN " +
                        "(SELECT MIN(id) FROM PaletteResult GROUP BY imageUri)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_PaletteResult_imageUri " +
                        "ON PaletteResult(imageUri)",
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // StreakData, DelightState and ColorNameCache were declared and wired all the way
                // through DAOs and repositories but never read or written by any feature — streaks
                // are derived from PeriodPalette week rows and delight messages are computed in the
                // ViewModel. Dropping the tables reclaims the space they occupied on every install.
                db.execSQL("DROP TABLE IF EXISTS StreakData")
                db.execSQL("DROP TABLE IF EXISTS DelightState")
                db.execSQL("DROP TABLE IF EXISTS ColorNameCache")
            }
        }

        // Kept as constants so a unit test can hold them against the exported schema.
        const val CREATE_PERIOD_NAME =
            "CREATE TABLE IF NOT EXISTS `PeriodName` (`periodType` TEXT NOT NULL, `startDate` INTEGER NOT NULL, " +
                "`name` TEXT NOT NULL, PRIMARY KEY(`periodType`, `startDate`))"
        const val CREATE_COLLECTION =
            "CREATE TABLE IF NOT EXISTS `Collection` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `startDate` INTEGER, `endDate` INTEGER, `folderPath` TEXT, " +
                "`createdAt` INTEGER NOT NULL)"

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Two new tables — names for periods, and saved collections. Nothing existing is
                // touched, so every palette and every photo's colours carry over as they are.
                db.execSQL(CREATE_PERIOD_NAME)
                db.execSQL(CREATE_COLLECTION)
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Collections were taken out again before they were ever released.
                db.execSQL("DROP TABLE IF EXISTS Collection")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // So were names for periods.
                db.execSQL("DROP TABLE IF EXISTS PeriodName")
            }
        }

        val ALL_MIGRATIONS = arrayOf(
            MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7,
            MIGRATION_7_8,
        )
    }

    abstract fun paletteResultDao(): PaletteResultDao
    abstract fun periodPaletteDao(): PeriodPaletteDao
    abstract fun processingCheckpointDao(): ProcessingCheckpointDao
    abstract fun excludedFolderDao(): ExcludedFolderDao
}
