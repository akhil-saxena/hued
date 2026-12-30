package app.hued.data

import app.hued.data.local.HuedDatabase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Holds the 5 → 6 migration against the schema Room exported. If the SQL a migration runs differs
 * from what Room expects, the app crashes on upgrade for everyone who had the old version; this
 * catches that without a device. (MigrationTest, on a device, also checks that rows survive.)
 */
class MigrationSqlTest {

    private fun schema(version: Int): Map<String, String> {
        val file = File("schemas/app.hued.data.local.HuedDatabase/$version.json")
        assertTrue(file.exists(), "exported schema for version $version is missing at ${file.absolutePath}")
        val entities = Json.parseToJsonElement(file.readText())
            .jsonObject.getValue("database").jsonObject.getValue("entities").jsonArray
        return entities.associate { entity ->
            val table = entity.jsonObject.getValue("tableName").jsonPrimitive.content
            table to entity.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table)
        }
    }

    @Test
    fun `the tables the migration creates are exactly the ones Room expects`() {
        val expected = schema(6)
        assertEquals(expected.getValue("PeriodName"), HuedDatabase.CREATE_PERIOD_NAME)
        assertEquals(expected.getValue("Collection"), HuedDatabase.CREATE_COLLECTION)
    }

    @Test
    fun `the migration adds two tables and changes no existing one`() {
        val before = schema(5)
        val after = schema(6)
        assertEquals(setOf("PeriodName", "Collection"), after.keys - before.keys)
        before.forEach { (table, sql) -> assertEquals(sql, after[table], "$table changed between 5 and 6") }
    }

    @Test
    fun `taking collections out again leaves everything else as it was`() {
        assertEquals(schema(6) - "Collection", schema(7))
    }

    @Test
    fun `after names are gone too, the tables are those of the last release`() {
        assertEquals(schema(5), schema(8))
    }

    @Test
    fun `every version has a migration to the next`() {
        val steps = HuedDatabase.ALL_MIGRATIONS.map { it.startVersion to it.endVersion }
        assertEquals((1..7).map { it to it + 1 }, steps)
    }
}
