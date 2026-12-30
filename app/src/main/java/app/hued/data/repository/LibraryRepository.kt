package app.hued.data.repository

import app.hued.data.local.dao.PaletteResultDao
import app.hued.data.local.dao.PeriodNameDao
import app.hued.data.local.entity.PaletteResultEntity
import app.hued.data.local.entity.PeriodNameEntity
import app.hued.data.model.TimePeriod
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** A period, as the key a name is kept under. */
data class PeriodKey(val type: TimePeriod, val startEpochDay: Long)

/** What the user has added on top of the palettes: names for periods. */
@Singleton
class LibraryRepository @Inject constructor(
    private val periodNameDao: PeriodNameDao,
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

    /** The photos already read that fall inside a stretch of time. */
    suspend fun results(startMillis: Long, endMillis: Long): List<PaletteResultEntity> =
        paletteResultDao.getResultsForPeriod(startMillis, endMillis)

    companion object {
        const val MAX_NAME_LENGTH = 40
    }
}
