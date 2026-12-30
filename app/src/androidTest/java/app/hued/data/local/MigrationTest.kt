package app.hued.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TEST_DB = "migration-test"

/**
 * Exercises the real migration chain against real SQLite. A migration that compiles can still drop
 * a user's palette history on upgrade, and the exported schema JSON only proves the *end* state
 * matches — not that existing rows survive the trip.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        HuedDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun migrate4To5_dropsUnusedTablesAndKeepsPaletteData() {
        helper.createDatabase(TEST_DB, 4).use { db ->
            db.execSQL(
                "INSERT INTO PeriodPalette " +
                    "(periodType, startDate, endDate, colors, photoCount, dominantColor, poeticDescription, colorWeights) " +
                    "VALUES ('WEEK', 20000, 20007, '[\"#CB6D51\"]', 12, '#CB6D51', 'dust and gold', '[1.0]')",
            )
            db.execSQL(
                "INSERT INTO PaletteResult (imageUri, timestamp, colors, folderPath) " +
                    "VALUES ('content://media/1', 1700000000000, '[\"#CB6D51\"]', '/DCIM/Camera')",
            )
            // Rows in the tables the migration removes.
            db.execSQL(
                "INSERT INTO StreakData (startDate, endDate, toneFamily, dayCount, isActive) " +
                    "VALUES (20000, 20007, 'warm', 7, 1)",
            )
            db.execSQL("INSERT INTO ColorNameCache (hexValue, colorName) VALUES ('#CB6D51', 'Burnt Sienna')")
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 5, true, HuedDatabase.MIGRATION_4_5)

        // User-visible data survives the upgrade.
        db.query("SELECT dominantColor, photoCount FROM PeriodPalette").use { c ->
            assertTrue("palette row should survive", c.moveToFirst())
            assertEquals("#CB6D51", c.getString(0))
            assertEquals(12, c.getInt(1))
        }
        db.query("SELECT COUNT(*) FROM PaletteResult").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }

        // The dead tables are gone.
        val tables = mutableSetOf<String>()
        db.query("SELECT name FROM sqlite_master WHERE type='table'").use { c ->
            while (c.moveToNext()) tables.add(c.getString(0))
        }
        assertFalse("StreakData should be dropped", "StreakData" in tables)
        assertFalse("DelightState should be dropped", "DelightState" in tables)
        assertFalse("ColorNameCache should be dropped", "ColorNameCache" in tables)
    }

    @Test
    fun migrateAllTheWayFrom1_preservesPaletteHistory() {
        helper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL(
                "INSERT INTO PeriodPalette " +
                    "(periodType, startDate, endDate, colors, photoCount, dominantColor, poeticDescription) " +
                    "VALUES ('MONTH', 19700, 19730, '[\"#3B6B8A\"]', 40, '#3B6B8A', 'quiet blue')",
            )
            // v1 had no unique index on imageUri, so the same image could be stored twice.
            // MIGRATION_3_4 is supposed to collapse those duplicates.
            db.execSQL(
                "INSERT INTO PaletteResult (imageUri, timestamp, colors, folderPath) " +
                    "VALUES ('content://media/7', 1600000000000, '[\"#3B6B8A\"]', '/DCIM/Camera')",
            )
            db.execSQL(
                "INSERT INTO PaletteResult (imageUri, timestamp, colors, folderPath) " +
                    "VALUES ('content://media/7', 1600000000000, '[\"#3B6B8A\"]', '/DCIM/Camera')",
            )
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 5, true, *HuedDatabase.ALL_MIGRATIONS)

        db.query("SELECT dominantColor FROM PeriodPalette").use { c ->
            assertTrue("month palette should survive a 1→5 upgrade", c.moveToFirst())
            assertEquals("#3B6B8A", c.getString(0))
        }
        db.query("SELECT COUNT(*) FROM PaletteResult WHERE imageUri = 'content://media/7'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("duplicate rows should be collapsed to one", 1, c.getInt(0))
        }
    }

    @Test
    fun migrate5To6_addsNamesAndCollectionsAndKeepsEverything() {
        helper.createDatabase(TEST_DB, 5).use { db ->
            db.execSQL(
                "INSERT INTO PeriodPalette " +
                    "(periodType, startDate, endDate, colors, photoCount, dominantColor, poeticDescription, colorWeights) " +
                    "VALUES ('WEEK', 20000, 20007, '[\"#CB6D51\"]', 12, '#CB6D51', 'dust and gold', '[1.0]')",
            )
            db.execSQL(
                "INSERT INTO PaletteResult (imageUri, timestamp, colors, folderPath) " +
                    "VALUES ('content://media/1', 1700000000000, '[\"#CB6D51\"]', '/DCIM/Camera')",
            )
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 6, true, HuedDatabase.MIGRATION_5_6)

        db.query("SELECT COUNT(*) FROM PeriodPalette").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        db.query("SELECT COUNT(*) FROM PaletteResult").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        // The new tables exist and take rows.
        db.execSQL("INSERT INTO PeriodName (periodType, startDate, name) VALUES ('WEEK', 20000, 'lisbon')")
        db.execSQL("INSERT INTO Collection (name, startDate, endDate, folderPath, createdAt) VALUES ('trip', 20000, 20010, NULL, 1)")
    }

    @Test
    fun migrate6To7_dropsCollectionsAndKeepsNames() {
        helper.createDatabase(TEST_DB, 6).use { db ->
            db.execSQL("INSERT INTO PeriodName (periodType, startDate, name) VALUES ('WEEK', 20000, 'lisbon')")
            db.execSQL("INSERT INTO Collection (name, startDate, endDate, folderPath, createdAt) VALUES ('trip', 20000, 20010, NULL, 1)")
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 7, true, HuedDatabase.MIGRATION_6_7)
        db.query("SELECT name FROM PeriodName").use {
            it.moveToFirst()
            assertEquals("lisbon", it.getString(0))
        }
    }

    @Test
    fun migrate7To8_dropsNamesAndKeepsPalettes() {
        helper.createDatabase(TEST_DB, 7).use { db ->
            db.execSQL("INSERT INTO PeriodName (periodType, startDate, name) VALUES ('WEEK', 20000, 'lisbon')")
            db.execSQL(
                "INSERT INTO PeriodPalette " +
                    "(periodType, startDate, endDate, colors, photoCount, dominantColor, poeticDescription, colorWeights) " +
                    "VALUES ('WEEK', 20000, 20007, '[\"#CB6D51\"]', 12, '#CB6D51', 'dust and gold', '[1.0]')",
            )
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 8, true, HuedDatabase.MIGRATION_7_8)
        db.query("SELECT photoCount FROM PeriodPalette").use {
            it.moveToFirst()
            assertEquals(12, it.getInt(0))
        }
    }
}
