package app.hued.ui.collections

import app.hued.ui.theme.LocalHuedRaised
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.hued.R
import app.hued.ui.components.ChoiceRow
import app.hued.ui.components.HuedTextField
import app.hued.ui.components.PaletteStrip
import app.hued.ui.components.PillButton
import app.hued.ui.components.ScreenHeader
import app.hued.ui.components.ValueRow
import app.hued.ui.theme.HuedRadius
import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.LocalHuedTextMuted

/**
 * The form for a new collection: a palette for any stretch of dates, one folder, or both. Saved
 * collections live on their own tab on home.
 *
 * @param startWith the dates or folder to begin from, such as those of the week being saved
 */
@Composable
fun NewCollectionScreen(
    startWith: CollectionQuery,
    startName: String,
    onClose: () -> Unit,
    onSaved: () -> Unit,
    viewModel: CollectionsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Only when the form opens: turning the phone must not put back dates that were changed.
    var started by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!started) viewModel.setDraft(startWith)
        started = true
    }
    BackHandler(onBack = onClose)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = HuedSpacing.screen)
            .verticalScroll(rememberScrollState()),
    ) {
        NewCollection(
            state = state,
            onChange = viewModel::setDraft,
            initialName = startName,
            focusName = startName.isEmpty(),
            onSave = { name ->
                viewModel.saveDraft(name)
                onSaved()
            },
            onCancel = onClose,
        )
    }
}

/** The words a collection's summary is built from, in the app's own language. */
@Composable
fun collectionWords(): CollectionWords = CollectionWords(
    anyDates = stringResource(R.string.collection_any_dates),
    from = stringResource(R.string.collection_from),
    until = stringResource(R.string.collection_until),
)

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
