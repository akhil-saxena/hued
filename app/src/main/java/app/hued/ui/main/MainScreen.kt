package app.hued.ui.main

import app.hued.ui.components.WideContentMaxWidth
import app.hued.ui.components.ContentMaxWidth
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import app.hued.ui.share.ShareOverlay
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.hued.BuildConfig
import app.hued.data.model.TimePeriod
import app.hued.ui.access.PhotoAccessActions
import app.hued.ui.access.PhotoAccessScreen
import app.hued.ui.browse.BrowseScreen
import app.hued.ui.components.CenteredContent
import app.hued.ui.devtools.DevToolsScreen
import app.hued.ui.insights.InsightsScreen
import app.hued.ui.recap.RecapScreen
import app.hued.ui.settings.SettingsScreen

// Screens that are palettes, which use the room of a tablet or a desktop window. The others are
// lists of settings and forms, and stay in one readable column.
private val WideScreens = setOf(Screen.HOME, Screen.BROWSE, Screen.INSIGHTS)

@Composable
fun MainScreen(
    accessActions: PhotoAccessActions,
    viewModel: MainViewModel = hiltViewModel(),
    // The year whose recap a tapped note asked for.
    openRecapYear: Int? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Where the user is, as the path that led there. Saved, so turning the phone — or Android
    // closing the app in the background — comes back to the same screen. See NavStack.
    var stack by rememberSaveable(
        stateSaver = listSaver(save = { path -> path.map { it.name } }, restore = { NavStack.restoreNames(it) }),
    ) { mutableStateOf(NavStack.start) }
    val screen = NavStack.current(stack)
    val open = { target: Screen -> stack = NavStack.open(stack, target) }
    // One step up. Every "close", "done" and "back" in the app, and the system back button, is this.
    val up = { NavStack.back(stack)?.let { stack = it }; Unit }
    // Each screen keeps its own state (a search, a section) for as long as it is on the path.
    val screenStates = rememberSaveableStateHolder()
    LaunchedEffect(stack) {
        Screen.entries.filter { it !in stack }.forEach(screenStates::removeState)
    }

    // The year the recap is showing.
    var recapYear by rememberSaveable { mutableStateOf<Int?>(null) }
    val openPhotoAccess = { open(Screen.PHOTO_ACCESS) }
    // A colour handed to browse by "find weeks" on a colour sheet.
    var browseColor by rememberSaveable { mutableStateOf<String?>(null) }
    val findColor = { hex: String ->
        browseColor = hex
        open(Screen.BROWSE)
    }
    val openRecap = { year: Int ->
        recapYear = year
        open(Screen.RECAP)
    }

    // Once: turning the phone must not reopen a recap that has been closed.
    var recapNoteHandled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openRecapYear) {
        if (openRecapYear != null && !recapNoteHandled) {
            recapNoteHandled = true
            openRecap(openRecapYear)
        }
    }

    // System back is one step up, from anywhere but home. Screens with steps of their own (a
    // settings section) are drawn later and so are asked first.
    BackHandler(enabled = screen != Screen.HOME, onBack = up)

    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            // Going deeper slides in from the right; coming back slides out the same way.
            val forward = targetState.ordinal > initialState.ordinal
            val enter = fadeIn(tween(220)) +
                slideInHorizontally(tween(260)) { if (forward) it / 10 else -it / 10 }
            val exit = fadeOut(tween(140)) +
                slideOutHorizontally(tween(200)) { if (forward) -it / 10 else it / 10 }
            enter togetherWith exit
        },
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        label = "screen",
    ) { current ->
        screenStates.SaveableStateProvider(current) {
        // The recap paints whole pages in colour, so it lays itself out edge to edge. Every other
        // screen is a column, held to a readable width on tablets and unfolded phones.
        if (current == Screen.RECAP) {
            RecapScreen(
                year = recapYear ?: java.time.LocalDate.now().year,
                onClose = up,
            )
        } else CenteredContent(maxWidth = if (current in WideScreens) WideContentMaxWidth else ContentMaxWidth) {
        when (current) {
            Screen.HOME -> HomeContent(
                state = state,
                onEvent = viewModel::onEvent,
                onOpenBrowse = { open(Screen.BROWSE) },
                onOpenInsights = { open(Screen.INSIGHTS) },
                onOpenSettings = { open(Screen.SETTINGS) },
                onOpenPhotoAccess = openPhotoAccess,
                onOpenRecap = openRecap,
            )
            Screen.BROWSE -> BrowseScreen(
                weeks = state.pages[TimePeriod.WEEK]?.let { listOfNotNull(it.current) + it.history },
                monthNames = state.pages[TimePeriod.MONTH].let { page ->
                    remember(page) {
                        (listOfNotNull(page?.current) + page?.history.orEmpty())
                            .mapNotNull { month -> month.name?.let { month.startEpochDay to it } }
                            .toMap()
                    }
                },
                useWeightedBands = state.useWeightedBands,
                onOpenColor = { id, index -> viewModel.onEvent(MainEvent.OpenColor(id, index)) },
                onShare = { id -> viewModel.onEvent(MainEvent.SharePalette(id)) },
                onClose = up,
                initialColorHex = browseColor,
                onColorTaken = { browseColor = null },
            )
            Screen.INSIGHTS -> InsightsScreen(onClose = up, onOpenRecap = openRecap)
            Screen.RECAP -> Unit // drawn full-bleed below
            Screen.PHOTO_ACCESS -> {
                // Loaded when the screen appears, however it got here — a tap, or being restored.
                LaunchedEffect(Unit) { viewModel.onEvent(MainEvent.OpenPhotoAccess) }
                PhotoAccessScreen(
                access = state.photoAccess,
                grantedFolders = state.grantedFolders,
                folders = state.folders,
                processingState = state.processingState,
                actions = accessActions,
                onRemoveFolder = { viewModel.onEvent(MainEvent.RemoveFolder(it)) },
                onToggleFolder = { path, include ->
                    viewModel.onEvent(MainEvent.ToggleFolder(path, include))
                },
                onClose = {
                    viewModel.onEvent(MainEvent.ClosePhotoAccess)
                    up()
                },
                )
            }
            Screen.SETTINGS -> SettingsScreen(
                photoAccess = state.photoAccess,
                grantedFolderCount = state.grantedFolderCount,
                onOpenPhotoAccess = openPhotoAccess,
                onDepthChange = { viewModel.onEvent(MainEvent.SetPaletteDepth(it)) },
                onClose = up,
                onOpenDevTools = if (BuildConfig.SHOW_DEV_TOOLS) {
                    { open(Screen.DEV_TOOLS) }
                } else {
                    null
                },
            )
            Screen.DEV_TOOLS -> DevToolsScreen(onClose = up)
        }
        }
        }
    }

    state.colorSheet?.let { sheet ->
        ColorSheet(
            sheet = sheet,
            onDismiss = { viewModel.onEvent(MainEvent.CloseColor) },
            onFind = {
                viewModel.onEvent(MainEvent.CloseColor)
                findColor(sheet.hex)
            },
        )
    }
}
