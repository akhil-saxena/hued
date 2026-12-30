package app.hued.ui.main

import app.hued.data.local.entity.PeriodPaletteEntity
import app.hued.data.model.TimePeriod
import app.hued.processing.ColorNamer
import app.hued.util.DateUtils
import app.hued.util.toComposeColor
import kotlinx.serialization.json.Json
import java.time.LocalDate
import javax.inject.Inject

/** Turns a stored palette into what the screens draw: colours, their names, a label. */
class PaletteUiMapper @Inject constructor(
    private val colorNamer: ColorNamer,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun toUi(entity: PeriodPaletteEntity, period: TimePeriod, name: String?, today: LocalDate): PeriodPaletteUi {
        val hexColors = try {
            json.decodeFromString<List<String>>(entity.colors)
        } catch (e: Exception) {
            emptyList()
        }
        val weights = entity.colorWeights?.let {
            try {
                json.decodeFromString<List<Float>>(it)
            } catch (e: Exception) {
                android.util.Log.w("PaletteUiMapper", "Failed to decode colorWeights for palette ${entity.id}", e)
                emptyList()
            }
        } ?: emptyList()
        val dominantName = colorNamer.getName(entity.dominantColor)
        return PeriodPaletteUi(
            id = entity.id,
            periodLabel = DateUtils.formatPeriod(period, LocalDate.ofEpochDay(entity.startDate)),
            shortLabel = DateUtils.formatPeriodShort(period, LocalDate.ofEpochDay(entity.startDate), today),
            name = name,
            colors = hexColors.map { it.toComposeColor() },
            colorNames = hexColors.map { colorNamer.getName(it) },
            hexCodes = hexColors.map { it.uppercase() },
            colorWeights = weights,
            poeticDescription = entity.poeticDescription,
            photoCount = entity.photoCount,
            dominantColorName = dominantName,
            favoriteColor = dominantName,
            isCurrentPeriod = entity.startDate == DateUtils.startOf(period, today).toEpochDay(),
            startEpochDay = entity.startDate,
            endEpochDay = entity.endDate,
        )
    }
}
