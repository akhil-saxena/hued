package app.hued.ui.browse

import app.hued.ui.components.ValueRow
import app.hued.data.repository.LibraryRepository
import app.hued.data.repository.PeriodKey
import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.HuedRadius
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.hued.R
import app.hued.data.model.TimePeriod
import app.hued.data.repository.PaletteRepository
import app.hued.processing.ColorNamer
import app.hued.ui.components.PaletteStrip
import app.hued.ui.components.ScreenHeader
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.LocalHuedTextMuted
import app.hued.util.DateUtils
import app.hued.util.toComposeColor
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.time.LocalDate

@EntryPoint
@InstallIn(SingletonComponent::class)
interface BrowseEntryPoint {
    fun paletteRepository(): PaletteRepository
    fun colorNamer(): ColorNamer
    fun libraryRepository(): LibraryRepository
}

private data class BrowseItem(
    val id: Long,
    val label: String,
    val name: String?,
    val colors: List<Color>,
    val colorNames: List<String>,
    val families: Set<HueFamily>,
)

private val browseJson = Json { ignoreUnknownKeys = true }

/**
 * Find weeks by what they looked like: pick a colour family, type a colour name or a date, or
 * both. Tap a week to read its colour names.
 */
@Composable
fun BrowseScreen(onClose: () -> Unit, onOpenCollections: () -> Unit = {}) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val entryPoint = remember {
        EntryPointAccessors.fromApplication(context, BrowseEntryPoint::class.java)
    }
    val paletteRepository = remember { entryPoint.paletteRepository() }
    val colorNamer = remember { entryPoint.colorNamer() }

    var query by rememberSaveable { mutableStateOf("") }
    var family by rememberSaveable { mutableStateOf<HueFamily?>(null) }
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var items by remember { mutableStateOf<List<BrowseItem>?>(null) }

    LaunchedEffect(Unit) {
        items = withContext(Dispatchers.IO) {
            val names = entryPoint.libraryRepository().periodNames.first()
            paletteRepository.getAllPalettes(TimePeriod.WEEK).first().map { entity ->
                val hexes = runCatching { browseJson.decodeFromString<List<String>>(entity.colors) }
                    .getOrDefault(emptyList())
                val colors = hexes.map { it.toComposeColor() }
                BrowseItem(
                    id = entity.id,
                    label = DateUtils.formatWeek(LocalDate.ofEpochDay(entity.startDate)),
                    name = names[PeriodKey(TimePeriod.WEEK, entity.startDate)],
                    colors = colors,
                    colorNames = hexes.map { colorNamer.getName(it) },
                    families = colors.mapTo(mutableSetOf()) { HueFamily.of(it) },
                )
            }
        }
    }

    val all = items
    val filtered = remember(all, query, family) {
        val q = query.trim().lowercase()
        all.orEmpty().filter { item ->
            (family == null || family in item.families) &&
                (q.isEmpty() || item.label.lowercase().contains(q) || item.name?.lowercase()?.contains(q) == true ||
                    item.colorNames.any { it.lowercase().contains(q) })
        }
    }
    val isFiltering = family != null || query.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Column(modifier = Modifier.padding(horizontal = HuedSpacing.screen)) {
            ScreenHeader(
                title = stringResource(R.string.browse),
                actionLabel = stringResource(R.string.close),
                onAction = onClose,
            )
            // Palettes made to order — a trip, a folder — live one tap away from the weeks.
            ValueRow(
                title = stringResource(R.string.collections),
                value = "",
                onClick = onOpenCollections,
            )
            Spacer(modifier = Modifier.height(12.dp))

            HueChips(selected = family, onSelect = { family = if (family == it) null else it })
            Spacer(modifier = Modifier.height(20.dp))

            SearchField(query = query, onQueryChange = { query = it })
            Spacer(modifier = Modifier.height(10.dp))

            // Say how much the filters matched, so an empty or short list is explained.
            Text(
                text = if (all != null && isFiltering && filtered.isNotEmpty()) {
                    pluralStringResource(R.plurals.weeks_count, filtered.size, filtered.size)
                } else {
                    ""
                },
                style = MaterialTheme.typography.labelSmall,
                color = LocalHuedTextFaint.current,
            )
        }

        if (all != null && filtered.isEmpty()) {
            Text(
                text = stringResource(R.string.no_results),
                style = MaterialTheme.typography.bodyLarge,
                color = LocalHuedTextMuted.current,
                modifier = Modifier.padding(horizontal = HuedSpacing.screen, vertical = 48.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = HuedSpacing.screen, end = HuedSpacing.screen, top = 8.dp, bottom = 48.dp),
            ) {
                items(items = filtered, key = { it.id }) { item ->
                    val isOpen = openId == item.id
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { openId = if (isOpen) null else item.id }
                            .padding(vertical = 9.dp),
                    ) {
                        Text(
                            text = item.name?.let { stringResource(R.string.eyebrow_with_count, it, item.label) } ?: item.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isOpen) MaterialTheme.colorScheme.onBackground else LocalHuedTextMuted.current,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        PaletteStrip(
                            colors = item.colors,
                            height = if (isOpen) 168.dp else 32.dp,
                            cornerRadius = HuedRadius.small,
                            colorNames = item.colorNames,
                            bandLabels = if (isOpen) item.colorNames else emptyList(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HueChips(selected: HueFamily?, onSelect: (HueFamily) -> Unit) {
    val ink = MaterialTheme.colorScheme.onBackground
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        HueFamily.entries.forEach { hue ->
            val isSelected = hue == selected
            val description = stringResource(R.string.cd_filter_by_hue, stringResource(hue.labelRes))
            // A 28dp dot inside a ring that appears when chosen; the row spreads nine of them
            // across the width so each keeps a comfortable gap for the finger.
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, if (isSelected) ink else Color.Transparent, CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Checkbox,
                    ) { onSelect(hue) }
                    .semantics {
                        contentDescription = description
                        this.selected = isSelected
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isSelected) 20.dp else 26.dp)
                        .clip(CircleShape)
                        .background(hue.swatch),
                )
            }
        }
    }
}

/** A single underlined line in the app's own type, not a boxed Material field. */
@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val ink = MaterialTheme.colorScheme.onBackground
    val faint = LocalHuedTextFaint.current
    var focused by remember { mutableStateOf(false) }

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = ink),
                cursorBrush = SolidColor(ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focused = it.isFocused }
                    .padding(vertical = 10.dp),
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.search_hint),
                                style = MaterialTheme.typography.bodyLarge,
                                color = faint,
                            )
                        }
                        inner()
                    }
                },
            )
            if (query.isNotEmpty()) {
                Text(
                    text = "\u00D7",
                    style = MaterialTheme.typography.titleMedium,
                    color = LocalHuedTextMuted.current,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClickLabel = stringResource(R.string.close)) { onQueryChange("") }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(if (focused) ink else faint.copy(alpha = 0.5f)),
        )
    }
}
