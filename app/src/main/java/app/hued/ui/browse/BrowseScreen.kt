package app.hued.ui.browse

import app.hued.ui.components.opensAndCloses
import app.hued.ui.components.itemsAbreast
import app.hued.ui.components.PageShape
import androidx.compose.foundation.layout.BoxWithConstraints
import app.hued.ui.components.QuietFocus
import app.hued.ui.theme.LocalHuedRaised
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import app.hued.ui.components.SectionHeading
import app.hued.util.toHexString
import androidx.compose.foundation.shape.RoundedCornerShape
import app.hued.data.repository.LibraryRepository
import app.hued.data.repository.PeriodKey
import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.HuedRadius
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.rememberLazyListState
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
    // The full dates, for finding ("2026"), and as they are shown.
    val label: String,
    val shortLabel: String,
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
fun BrowseScreen(
    onClose: () -> Unit,
    // A colour to look for straight away ("find weeks" on a colour sheet), as "#RRGGBB".
    initialColorHex: String? = null,
) {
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
    // The one colour being looked for, as hex; null when not searching by colour.
    var pickedHex by rememberSaveable { mutableStateOf(initialColorHex) }
    // Browse may already be open, with its own state, when a colour is handed to it.
    LaunchedEffect(initialColorHex) { if (initialColorHex != null) pickedHex = initialColorHex }
    var picking by remember { mutableStateOf(false) }
    val picked = pickedHex?.toComposeColor()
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
                    shortLabel = DateUtils.formatPeriodShort(TimePeriod.WEEK, LocalDate.ofEpochDay(entity.startDate), LocalDate.now()),
                    name = names[PeriodKey(TimePeriod.WEEK, entity.startDate)],
                    colors = colors,
                    colorNames = hexes.map { colorNamer.getName(it) },
                    families = colors.mapTo(mutableSetOf()) { HueFamily.of(it) },
                )
            }
        }
    }

    val all = items
    val filtered = remember(all, query, family, picked) {
        val q = query.trim().lowercase()
        // A picked colour orders the weeks by how near they come to it, nearest first.
        val pool = if (picked != null) ColorSearch.nearest(all.orEmpty(), picked) { it.colors } else all.orEmpty()
        pool.filter { item ->
            (family == null || family in item.families) &&
                (q.isEmpty() || item.label.lowercase().contains(q) || item.name?.lowercase()?.contains(q) == true ||
                    item.colorNames.any { it.lowercase().contains(q) })
        }
    }
    // A new search starts at its best match. Left alone, the list would hold on to whichever week
    // was at the top before and end up somewhere in the middle. Not on the way back to the screen.
    val listState = rememberLazyListState()
    var shownFor by rememberSaveable { mutableStateOf("") }
    val search = "$query|$family|$pickedHex"
    LaunchedEffect(search, all != null) {
        if (all != null && search != shownFor) {
            shownFor = search
            listState.scrollToItem(0)
        }
    }
    val isFiltering = family != null || query.isNotBlank() || picked != null

    if (picking) {
        ColorPicker(
            nameOf = { color -> colorNamer.getName(color.toHexString()).lowercase() },
            onPick = { color ->
                pickedHex = color.toHexString()
                picking = false
            },
            onDismiss = { picking = false },
        )
    }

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
            Spacer(modifier = Modifier.height(12.dp))

            SearchField(query = query, onQueryChange = { query = it })
            Spacer(modifier = Modifier.height(12.dp))

            HueChips(
                selected = family,
                onSelect = { family = if (family == it) null else it },
                picked = picked,
                // Any colour at all: pick one, and the weeks that hold it come nearest first. Like
                // the others, a chosen one is let go with a second tap.
                onPick = { if (picked == null) picking = true else pickedHex = null },
            )
            Spacer(modifier = Modifier.height(4.dp))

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
            BoxWithConstraints {
            val abreast = PageShape.rowsAbreast(maxWidth)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = HuedSpacing.screen, end = HuedSpacing.screen, top = 8.dp, bottom = 48.dp),
            ) {
                itemsAbreast(filtered, abreast, key = { it.id }) { item ->
                    val isOpen = openId == item.id
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = QuietFocus.Row,
                            ) { openId = if (isOpen) null else item.id }
                            .opensAndCloses(isOpen) { openId = if (isOpen) null else item.id }
                            .padding(vertical = 9.dp),
                    ) {
                        Text(
                            text = item.name?.let { stringResource(R.string.eyebrow_with_count, it, item.shortLabel) } ?: item.shortLabel,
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
}

/** A sheet of flat swatches, a row per tone and a column per hue. Tapping one picks it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColorPicker(nameOf: (Color) -> String, onPick: (Color) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LocalHuedRaised.current,
        shape = RoundedCornerShape(topStart = HuedRadius.large, topEnd = HuedRadius.large),
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .padding(HuedSpacing.screen)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionHeading(stringResource(R.string.pick_color))
            val pickLabel = stringResource(R.string.pick_color)
            Column(
                modifier = Modifier.clip(RoundedCornerShape(HuedRadius.medium)),
            ) {
                ColorSearch.swatches.forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        row.forEach { color ->
                            // Each swatch says its colour's name, so the grid can be picked from by ear.
                            val name = nameOf(color)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .background(color)
                                    .clickable(onClickLabel = pickLabel, role = Role.Button) { onPick(color) }
                                    .semantics { contentDescription = name },
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HueChips(selected: HueFamily?, onSelect: (HueFamily) -> Unit, picked: Color?, onPick: () -> Unit) {
    // The dots, each in a 48dp target, on one line that starts at the page margin and scrolls
    // on a narrow screen rather than shrink below what a finger can hit.
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        // First, a colour of one's own: an open ring with a plus, or the colour that was picked.
        val pickLabel = stringResource(if (picked == null) R.string.pick_color else R.string.clear)
        HueDot(color = picked, isSelected = picked != null, description = pickLabel, role = Role.Button, onClick = onPick)
        HueFamily.entries.forEach { hue ->
            HueDot(
                color = hue.swatch,
                isSelected = hue == selected,
                description = stringResource(R.string.cd_filter_by_hue, stringResource(hue.labelRes)),
                role = Role.Checkbox,
            ) { onSelect(hue) }
        }
    }
}

/** A dot inside a ring that appears when chosen. Without a [color] it is an open ring with a plus. */
@Composable
private fun HueDot(color: Color?, isSelected: Boolean, description: String, role: Role, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onBackground
    val muted = LocalHuedTextMuted.current
    Box(
        modifier = Modifier
            .size(48.dp)
            .padding(top = 8.dp, bottom = 8.dp, end = 16.dp)
            .clip(CircleShape)
            .border(1.5.dp, if (isSelected) ink else Color.Transparent, CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = QuietFocus.Inside,
                role = role,
                onClick = onClick,
            )
            .semantics {
                contentDescription = description
                selected = isSelected
            },
        contentAlignment = Alignment.Center,
    ) {
        if (color != null) {
            Box(
                modifier = Modifier
                    .size(if (isSelected) 20.dp else 26.dp)
                    .clip(CircleShape)
                    .background(color),
            )
        } else {
            Canvas(modifier = Modifier.size(26.dp)) {
                val stroke = 1.25.dp.toPx()
                val arm = 5.dp.toPx()
                drawCircle(muted, radius = size.minDimension / 2 - stroke / 2, style = Stroke(stroke))
                drawLine(muted, Offset(center.x - arm, center.y), Offset(center.x + arm, center.y), stroke)
                drawLine(muted, Offset(center.x, center.y - arm), Offset(center.x, center.y + arm), stroke)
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
                val clearLabel = stringResource(R.string.clear)
                Text(
                    text = "\u00D7",
                    style = MaterialTheme.typography.titleMedium,
                    color = LocalHuedTextMuted.current,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClickLabel = stringResource(R.string.clear), role = Role.Button) { onQueryChange("") }
                        .semantics { contentDescription = clearLabel }
                        .size(48.dp)
                        .wrapContentSize(),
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
