package app.hued.ui.collections

import app.hued.ui.theme.LocalHuedRaised
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.hued.R
import app.hued.data.model.TimePeriod
import app.hued.ui.components.ChoiceRow
import app.hued.ui.components.HuedDialog
import app.hued.ui.components.HuedTextField
import app.hued.ui.components.PaletteStrip
import app.hued.ui.components.PillButton
import app.hued.ui.components.ScreenHeader
import app.hued.ui.components.ValueRow
import app.hued.ui.main.ColorSheet
import app.hued.ui.main.PeriodPaletteUi
import app.hued.ui.share.ShareOverlay
import app.hued.ui.theme.HuedRadius
import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.LocalHuedTextMuted

/**
 * Palettes the user asked for: any stretch of dates, one folder, or both. The list, one
 * collection opened up, and the form for a new one are three states of this one screen.
 */
@Composable
fun CollectionsScreen(
    onClose: () -> Unit,
    onFindColor: (hex: String) -> Unit = {},
    // When given, the screen opens straight on the form for a new collection, filled in with
    // these dates or folder (and [startName]); saving or cancelling then leaves the screen.
    startWith: CollectionQuery? = null,
    startName: String = "",
    onSaved: () -> Unit = {},
    viewModel: CollectionsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var creating by rememberSaveable { mutableStateOf(startWith != null) }
    LaunchedEffect(Unit) { if (startWith != null) viewModel.setDraft(startWith) }
    var sharing by remember { mutableStateOf<PeriodPaletteUi?>(null) }
    val opened = state.collections.firstOrNull { it.id == openId }

    val back = {
        when {
            creating && startWith != null -> onClose()
            creating -> creating = false
            openId != null -> openId = null
            else -> onClose()
        }
    }
    BackHandler(onBack = back)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = HuedSpacing.screen)
                .verticalScroll(rememberScrollState()),
        ) {
            when {
                creating -> NewCollection(
                    state = state,
                    onChange = viewModel::setDraft,
                    initialName = startName,
                    focusName = startName.isEmpty() && (startWith == null || startWith == CollectionQuery()),
                    onSave = { name ->
                        viewModel.saveDraft(name)
                        onSaved()
                        if (startWith != null) onClose() else creating = false
                    },
                    onCancel = back,
                )
                opened != null -> OpenCollection(
                    collection = opened,
                    onOpenColor = { viewModel.openColor(opened, it) },
                    onShare = { sharing = opened.palette },
                    onDelete = {
                        viewModel.delete(opened.id)
                        openId = null
                    },
                    onBack = back,
                )
                else -> CollectionList(
                    state = state,
                    onOpen = { openId = it },
                    onNew = {
                        viewModel.startDraft()
                        creating = true
                    },
                    onClose = onClose,
                )
            }
        }

        state.colorSheet?.let { sheet ->
            ColorSheet(
                sheet = sheet,
                onDismiss = viewModel::closeColor,
                onFind = {
                    viewModel.closeColor()
                    onFindColor(sheet.hex)
                },
            )
        }
        sharing?.let { palette ->
            ShareOverlay(palette = palette, period = TimePeriod.MONTH, isCurrent = false, onDismiss = { sharing = null })
        }
    }
}

/** The words a collection's summary is built from, in the app's own language. */
@Composable
fun collectionWords(): CollectionWords = CollectionWords(
    anyDates = stringResource(R.string.collection_any_dates),
    from = stringResource(R.string.collection_from),
    until = stringResource(R.string.collection_until),
)

@Composable
private fun CollectionList(
    state: CollectionsUiState,
    onOpen: (Long) -> Unit,
    onNew: () -> Unit,
    onClose: () -> Unit,
) {
    ScreenHeader(
        title = stringResource(R.string.collections),
        actionLabel = stringResource(R.string.close),
        onAction = onClose,
    )
    Spacer(modifier = Modifier.height(16.dp))
    if (state.loaded && state.collections.isEmpty()) {
        Text(
            text = stringResource(R.string.collections_empty),
            style = MaterialTheme.typography.bodyLarge,
            color = LocalHuedTextMuted.current,
        )
        Spacer(modifier = Modifier.height(20.dp))
    }
    val words = collectionWords()
    state.collections.forEach { collection ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onOpen(collection.id) }
                .padding(vertical = 10.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(collection.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
                Text(
                    text = CollectionMath.summary(collection.query, words),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalHuedTextFaint.current,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            val palette = collection.palette
            if (palette != null) {
                PaletteStrip(
                    colors = palette.colors,
                    height = 32.dp,
                    cornerRadius = HuedRadius.small,
                    colorNames = palette.colorNames,
                    colorWeights = palette.colorWeights,
                )
            } else {
                Text(
                    text = stringResource(R.string.collection_no_photos),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalHuedTextFaint.current,
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(16.dp))
    PillButton(text = stringResource(R.string.collection_new), onClick = onNew, filled = true)
    Spacer(modifier = Modifier.height(32.dp))
}

@Composable
private fun OpenCollection(
    collection: CollectionUi,
    onOpenColor: (Int) -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) {
        HuedDialog(
            title = stringResource(R.string.collection_delete_question),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = { confirmDelete = false; onDelete() },
            dismissLabel = stringResource(R.string.cancel),
            onDismiss = { confirmDelete = false },
        )
    }

    ScreenHeader(title = collection.name, actionLabel = stringResource(R.string.back), onAction = onBack)
    Spacer(modifier = Modifier.height(16.dp))

    val palette = collection.palette
    val summary = CollectionMath.summary(collection.query, collectionWords())
    if (palette == null) {
        Text(summary, style = MaterialTheme.typography.labelSmall, color = LocalHuedTextMuted.current)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.collection_no_photos),
            style = MaterialTheme.typography.bodyLarge,
            color = LocalHuedTextMuted.current,
        )
    } else {
        Text(
            text = stringResource(
                R.string.eyebrow_with_count,
                summary,
                pluralStringResource(R.plurals.images_count, palette.photoCount, palette.photoCount),
            ),
            style = MaterialTheme.typography.labelSmall,
            color = LocalHuedTextMuted.current,
        )
        Spacer(modifier = Modifier.height(10.dp))
        PaletteStrip(
            colors = palette.colors,
            height = 248.dp,
            cornerRadius = HuedRadius.medium,
            colorNames = palette.colorNames,
            colorWeights = palette.colorWeights,
            bandLabels = palette.colorNames,
            onBandClick = onOpenColor,
            onBandClickLabel = stringResource(R.string.cd_open_color),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = palette.poeticDescription,
            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
            color = LocalHuedTextMuted.current,
        )
    }
    Spacer(modifier = Modifier.height(20.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (palette != null) PillButton(text = stringResource(R.string.share), onClick = onShare, filled = true)
        PillButton(
            text = stringResource(R.string.delete),
            onClick = { confirmDelete = true },
            color = LocalHuedTextMuted.current,
        )
    }
    Spacer(modifier = Modifier.height(32.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewCollection(
    state: CollectionsUiState,
    onChange: (CollectionQuery) -> Unit,
    onSave: (name: String) -> Unit,
    onCancel: () -> Unit,
    initialName: String = "",
    focusName: Boolean = false,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var pickingDates by remember { mutableStateOf(false) }
    val draft = state.draft

    if (pickingDates) {
        val picker = rememberDateRangePickerState()
        val canvas = LocalHuedRaised.current
        DatePickerDialog(
            onDismissRequest = { pickingDates = false },
            colors = DatePickerDefaults.colors(containerColor = canvas),
            confirmButton = {
                PillButton(
                    text = stringResource(R.string.done),
                    onClick = {
                        val start = picker.selectedStartDateMillis?.let(CollectionMath::epochDayOfUtcMillis)
                        // One tap picks a single day.
                        val end = picker.selectedEndDateMillis?.let(CollectionMath::epochDayOfUtcMillis) ?: start
                        onChange(draft.copy(startDay = start, endDay = end))
                        pickingDates = false
                    },
                    filled = true,
                    modifier = Modifier.padding(end = 12.dp, bottom = 8.dp),
                )
            },
            dismissButton = {
                PillButton(
                    text = stringResource(R.string.collection_any_dates),
                    onClick = {
                        onChange(draft.copy(startDay = null, endDay = null))
                        pickingDates = false
                    },
                    color = LocalHuedTextMuted.current,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            },
        ) {
            DateRangePicker(
                state = picker,
                title = null,
                showModeToggle = false,
                colors = DatePickerDefaults.colors(containerColor = canvas),
                modifier = Modifier.height(460.dp),
            )
        }
    }

    ScreenHeader(
        title = stringResource(R.string.collection_new),
        actionLabel = stringResource(R.string.cancel),
        onAction = onCancel,
    )
    Spacer(modifier = Modifier.height(16.dp))
    HuedTextField(
        value = name,
        onValueChange = { name = it },
        placeholder = stringResource(R.string.name_placeholder),
        // Opened empty, the name is the first thing to do; opened from a week, it may be done.
        focusOnOpen = focusName,
    )
    Spacer(modifier = Modifier.height(8.dp))

    ValueRow(
        title = stringResource(R.string.collection_dates),
        value = CollectionMath.datesLabel(draft, collectionWords()) ?: stringResource(R.string.collection_any_dates),
        onClick = { pickingDates = true },
    )
    val folderOptions = listOf(stringResource(R.string.collection_any_folder)) + state.folders.map(CollectionMath::folderLabel)
    ChoiceRow(
        title = stringResource(R.string.collection_folder),
        options = folderOptions,
        selectedIndex = state.folders.indexOf(draft.folderPath) + 1,
        onSelect = { index -> onChange(draft.copy(folderPath = state.folders.getOrNull(index - 1))) },
    )
    Spacer(modifier = Modifier.height(16.dp))

    // What it would look like, straight away.
    val palette = state.draftPalette
    if (palette != null) {
        PaletteStrip(
            colors = palette.colors,
            height = 120.dp,
            cornerRadius = HuedRadius.medium,
            colorNames = palette.colorNames,
            colorWeights = palette.colorWeights,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = pluralStringResource(R.plurals.images_count, palette.photoCount, palette.photoCount),
            style = MaterialTheme.typography.labelSmall,
            color = LocalHuedTextFaint.current,
        )
    } else {
        Text(
            text = stringResource(R.string.collection_no_photos),
            style = MaterialTheme.typography.bodyLarge,
            color = LocalHuedTextMuted.current,
        )
    }
    Spacer(modifier = Modifier.height(20.dp))
    // Always there; greyed until there is a name and at least one photo to make a palette from.
    val canSave = palette != null && name.isNotBlank()
    val needsName = stringResource(R.string.collection_needs_name)
    PillButton(
        text = stringResource(R.string.save),
        onClick = { onSave(name) },
        filled = true,
        enabled = canSave,
        modifier = Modifier.semantics { if (!canSave && name.isBlank()) stateDescription = needsName },
    )
    Spacer(modifier = Modifier.height(32.dp))
}
