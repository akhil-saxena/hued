package app.hued.ui.collections

import android.content.Context
import app.hued.R
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hued.data.SettingsStore
import app.hued.data.local.entity.CollectionEntity
import app.hued.data.model.TimePeriod
import app.hued.data.repository.LibraryRepository
import app.hued.data.repository.PaletteRepository
import app.hued.processing.ColorAggregator
import app.hued.processing.ColorNamer
import app.hued.ui.main.ColorPhotoFinder
import app.hued.ui.main.ColorSheetUi
import app.hued.ui.main.PeriodPaletteUi
import app.hued.util.toComposeColor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** A saved collection with its palette built. [palette] is null when no photo falls inside it. */
data class CollectionUi(
    val id: Long,
    val name: String,
    val query: CollectionQuery,
    val palette: PeriodPaletteUi?,
    // Its colours are still being worked out, so a missing palette does not mean there is none.
    val building: Boolean = false,
)

data class CollectionsUiState(
    val loaded: Boolean = false,
    val collections: List<CollectionUi> = emptyList(),
    // Folders that have photos read from them, for the folder choice.
    val folders: List<String> = emptyList(),
    // The collection being put together, and the palette it would make.
    val draft: CollectionQuery = CollectionQuery(),
    val draftPalette: PeriodPaletteUi? = null,
    val colorSheet: ColorSheetUi? = null,
)

private const val PHOTOS_SETTLE_MILLIS = 1000L

/**
 * Collections are built from the colours already read out of each photo — no photo is opened
 * again — so making or opening one is quick, and it stays right as photos arrive or go.
 */
@OptIn(kotlinx.coroutines.FlowPreview::class)
@HiltViewModel
class CollectionsViewModel @Inject constructor(
    private val library: LibraryRepository,
    private val paletteRepository: PaletteRepository,
    private val aggregator: ColorAggregator,
    private val colorNamer: ColorNamer,
    private val settings: SettingsStore,
    @ApplicationContext private val context: Context,
    private val photoFinder: ColorPhotoFinder,
) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow(CollectionsUiState())
    val state: StateFlow<CollectionsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val folders = withContext(Dispatchers.IO) { paletteRepository.getFolderCounts().map { it.folderPath } }
            _state.update { it.copy(folders = folders) }
        }
        viewModelScope.launch {
            // Worked out again when the number of colours changes, and when photos have been read or
            // dropped: once it settles, not after every handful of a long read.
            val depth = settings.settingsFlow.map { it.paletteDepth }.distinctUntilChanged()
            var first = true
            val photos = paletteRepository.getTotalResultCount().distinctUntilChanged()
                .debounce { if (first) 0L.also { first = false } else PHOTOS_SETTLE_MILLIS }
            combine(library.collections, depth, photos) { saved, _, _ -> saved }.collectLatest { saved ->
                // They are all there at once, by name, so their tab does not turn up late; each
                // one's colours follow as they are worked out.
                val before = _state.value.collections.associateBy { it.id }
                val listed = saved.map { entity ->
                    val query = CollectionQuery(entity.startDate, entity.endDate, entity.folderPath)
                    CollectionUi(entity.id, entity.name, query, before[entity.id]?.palette, building = true)
                }
                _state.update { it.copy(loaded = true, collections = listed) }
                listed.forEach { collection ->
                    val built = collection.copy(palette = build(collection.query, collection.name), building = false)
                    _state.update { state ->
                        state.copy(collections = state.collections.map { if (it.id == built.id) built else it })
                    }
                }
            }
        }
    }

    fun setDraft(query: CollectionQuery) {
        _state.update { it.copy(draft = query) }
        viewModelScope.launch {
            val palette = build(query, name = null)
            // Only if the draft is still the one this palette was built for.
            _state.update { if (it.draft == query) it.copy(draftPalette = palette) else it }
        }
    }

    fun saveDraft(name: String) {
        val query = _state.value.draft
        viewModelScope.launch {
            library.saveCollection(
                CollectionEntity(
                    name = name.trim().take(LibraryRepository.MAX_NAME_LENGTH),
                    startDate = query.startDay,
                    endDate = query.endDay,
                    folderPath = query.folderPath,
                    createdAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch { library.deleteCollection(id) }
    }

    /** Opens the colour sheet for one band of a collection's palette. */
    fun openColor(collection: CollectionUi, index: Int) {
        val palette = collection.palette ?: return
        val color = palette.colors.getOrNull(index) ?: return
        _state.update {
            it.copy(
                colorSheet = ColorSheetUi(
                    name = palette.colorNames.getOrElse(index) { "" },
                    hex = palette.hexCodes.getOrElse(index) { "" },
                    color = color,
                    periodLabel = collection.name,
                ),
            )
        }
        viewModelScope.launch {
            val (start, end) = CollectionMath.millisRange(collection.query, ZoneId.systemDefault())
            val uris = photoFinder.photosWith(color, start, end, collection.query.folderPath)
            _state.update { current ->
                val sheet = current.colorSheet
                if (sheet != null && sheet.color == color) current.copy(colorSheet = sheet.copy(photoUris = uris)) else current
            }
        }
    }

    fun closeColor() = _state.update { it.copy(colorSheet = null) }

    private suspend fun build(query: CollectionQuery, name: String?): PeriodPaletteUi? = withContext(Dispatchers.Default) {
        val zone = ZoneId.systemDefault()
        val (start, end) = CollectionMath.millisRange(query, zone)
        val results = library.results(start, end, query.folderPath)
        if (results.isEmpty()) return@withContext null

        // The aggregator wants dates; an open-ended side takes them from the photos themselves.
        fun dayOf(millis: Long) = java.time.Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        val first = query.startDay?.let(LocalDate::ofEpochDay) ?: dayOf(results.minOf { it.timestamp })
        val last = query.endDay?.let(LocalDate::ofEpochDay) ?: dayOf(results.maxOf { it.timestamp })
        val entity = aggregator.aggregate(results, TimePeriod.MONTH, first, last.plusDays(1), settings.getCurrent().paletteDepth)
        val hexes = runCatching { json.decodeFromString<List<String>>(entity.colors) }.getOrDefault(emptyList())
        if (hexes.isEmpty()) return@withContext null
        PeriodPaletteUi(
            id = 0,
            // On a share card the dates are the small line; "all dates" there would say nothing.
            periodLabel = CollectionMath.summary(
                query,
                CollectionWords(
                    anyDates = "",
                    from = context.getString(R.string.collection_from),
                    until = context.getString(R.string.collection_until),
                ),
            ),
            name = name,
            colors = hexes.map { it.toComposeColor() },
            colorNames = hexes.map { colorNamer.getName(it) },
            hexCodes = hexes.map { it.uppercase() },
            colorWeights = entity.colorWeights
                ?.let { runCatching { json.decodeFromString<List<Float>>(it) }.getOrNull() }.orEmpty(),
            poeticDescription = entity.poeticDescription,
            photoCount = entity.photoCount,
            dominantColorName = colorNamer.getName(entity.dominantColor),
            startEpochDay = first.toEpochDay(),
            endEpochDay = last.plusDays(1).toEpochDay(),
        )
    }
}
