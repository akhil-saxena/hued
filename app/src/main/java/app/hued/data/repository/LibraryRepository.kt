package app.hued.data.repository

import app.hued.data.local.dao.CollectionDao
import app.hued.data.local.dao.PaletteResultDao
import app.hued.data.local.dao.PeriodNameDao
import app.hued.data.local.entity.CollectionEntity
import app.hued.data.local.entity.PaletteResultEntity
import app.hued.data.local.entity.PeriodNameEntity
import app.hued.data.model.TimePeriod
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import app.hued.processing.FolderPath

/** A period, as the key a name is kept under. */
data class PeriodKey(val type: TimePeriod, val startEpochDay: Long)

/** What the user has added on top of the palettes: names for periods, and saved collections. */
@Singleton
class LibraryRepository @Inject constructor(
    private val periodNameDao: PeriodNameDao,
    private val collectionDao: CollectionDao,
    private val paletteResultDao: PaletteResultDao,
) {
    /** Every name given so far, by period. */
    val periodNames: Flow<Map<PeriodKey, String>> = periodNameDao.observeAll().map { names ->
        names.mapNotNull { entity ->
            TimePeriod.entries.firstOrNull { it.name == entity.periodType }
                ?.let { PeriodKey(it, entity.startDate) to entity.name }
        }.toMap()
    }

    /** Names a period, or takes its name away when [name] is blank. */
    suspend fun namePeriod(key: PeriodKey, name: String?) {
        val clean = name?.trim().orEmpty().take(MAX_NAME_LENGTH)
        if (clean.isEmpty()) {
            periodNameDao.delete(key.type.name, key.startEpochDay)
        } else {
            periodNameDao.save(PeriodNameEntity(key.type.name, key.startEpochDay, clean))
        }
    }

    val collections: Flow<List<CollectionEntity>> = collectionDao.observeAll()

    suspend fun saveCollection(collection: CollectionEntity): Long = collectionDao.insert(collection)

    suspend fun deleteCollection(id: Long) = collectionDao.delete(id)

    /** The photos already read that fall inside a stretch of time and, optionally, one folder. */
    suspend fun results(startMillis: Long, endMillis: Long, folderPath: String?): List<PaletteResultEntity> =
        paletteResultDao.getResultsIn(startMillis, endMillis, folderPath?.let(FolderPath::relative))

    companion object {
        const val MAX_NAME_LENGTH = 40
    }
}
