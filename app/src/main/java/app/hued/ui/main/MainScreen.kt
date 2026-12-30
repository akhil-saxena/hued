package app.hued.ui.main

import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import app.hued.ui.collections.CollectionQuery
import app.hued.ui.collections.CollectionsViewModel
import app.hued.ui.share.ShareOverlay
import androidx.compose.runtime.LaunchedEffect
import app.hued.ui.collections.CollectionsScreen
import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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

// A half-made collection survives the phone being turned: its dates, folder and name.
private val NewCollectionSaver = listSaver<Pair<CollectionQuery, String>?, Any?>(
    save = { draft ->
        if (draft == null) emptyList() else listOf(draft.first.startDay, draft.first.endDay, draft.first.folderPath, draft.second)
    },
    restore = { saved ->
        if (saved.size < 4) {
            null
        } else {
            CollectionQuery(saved[0] as Long?, saved[1] as Long?, saved[2] as String?) to (saved[3] as? String).orEmpty()
        }
    },
)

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
    // Collections: shown on home as a fourth tab, and made from several places.
    val collectionsViewModel: CollectionsViewModel = hiltViewModel()
    val collections by collectionsViewModel.state.collectAsStateWithLifecycle()
    // Whether home is on the collections tab. Saved as two flags; the rules are in
    // CollectionsTabChoice.
    var tabChosen by rememberSaveable { mutableStateOf(false) }
    var tabAwaitingSaved by rememberSaveable { mutableStateOf(false) }
    val tabChoice = CollectionsTabChoice(tabChosen, tabAwaitingSaved)
    val setTabChoice = { choice: CollectionsTabChoice ->
        tabChosen = choice.chosen
        tabAwaitingSaved = choice.awaitingSaved
    }
    // Collections come and go: go to the tab once a saved one appears, and fall back to the
    // year when the last one is deleted while its tab is showing.
    LaunchedEffect(tabChoice, collections.loaded, collections.collections.size) {
        val next = tabChoice.given(collections.loaded, collections.collections.size)
        if (next != tabChoice) {
            if (tabChoice.fellBack(next)) viewModel.onEvent(MainEvent.SelectPeriod(TimePeriod.YEAR))
            setTabChoice(next)
        }
    }
    // The form for a new collection, opened straight from home or browse: what it starts with,
    // and the screen to go back to.
    var newCollection by rememberSaveable(stateSaver = NewCollectionSaver) {
        mutableStateOf<Pair<CollectionQuery, String>?>(null)
    }
    val startCollection = { query: CollectionQuery, name: String ->
        newCollection = query to name
        open(Screen.COLLECTIONS)
    }
    var sharingCollection by remember { mutableStateOf<PeriodPaletteUi?>(null) }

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

    // The Monday notification is offered by a card on the home screen; only a "yes" there
    // brings up the system's own permission dialog.
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* either answer is fine — the notification is optional */ }

    // Once: turning the phone must not reopen a recap that has been closed.
    var recapNoteHandled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openRecapYear) {
        if (openRecapYear != null && !recapNoteHandled) {
            recapNoteHandled = true
            openRecap(openRecapYear)
        }
    }

    // System back is one step up, from anywhere but home. Screens with steps of their own (a
    // settings section, the collection form) are drawn later and so are asked first.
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
        } else CenteredContent {
        when (current) {
            Screen.HOME -> HomeContent(
                state = state,
                onEvent = viewModel::onEvent,
                onOpenBrowse = { open(Screen.BROWSE) },
                onOpenInsights = { open(Screen.INSIGHTS) },
                onOpenSettings = { open(Screen.SETTINGS) },
                onOpenPhotoAccess = openPhotoAccess,
                collections = collections,
                onCollectionsTab = tabChosen,
                onShowCollectionsTab = { setTabChoice(tabChoice.select(it)) },
                onNewCollection = startCollection,
                onOpenCollectionColor = collectionsViewModel::openColor,
                onShareCollection = { sharingCollection = it },
                onDeleteCollection = collectionsViewModel::delete,
                onOpenRecap = openRecap,
                onAcceptNotifications = {
                    viewModel.onEvent(MainEvent.NotificationNudgeAnswered(accepted = true))
                    if (Build.VERSION.SDK_INT >= 33) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
            )
            Screen.BROWSE -> BrowseScreen(
                onClose = {
                    browseColor = null
                    up()
                },
                onOpenCollections = {
                    newCollection = null
                    open(Screen.COLLECTIONS)
                },
                hasCollections = collections.collections.isNotEmpty(),
                onNewCollection = { startCollection(CollectionQuery(), "") },
                initialColorHex = browseColor,
            )
            Screen.COLLECTIONS -> CollectionsScreen(
                onClose = up,
                onFindColor = findColor,
                startWith = newCollection?.first,
                startName = newCollection?.second.orEmpty(),
                // A collection just made is the thing to look at next: home, on its tab.
                onSaved = {
                    if (newCollection != null) {
                        setTabChoice(tabChoice.saved())
                        stack = NavStack.home()
                    }
                },
                viewModel = collectionsViewModel,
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
                permissionRefused = state.photosPermissionRefused,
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
                onReprocess = {
                    // Which screen is showing is decided here, not in the view model. Confirming
                    // the re-read used to raise the event and nothing else, so settings stayed
                    // up, still holding the same unsaved changes, and asked again on every "done".
                    // Home is where the progress is shown.
                    viewModel.onEvent(MainEvent.ReprocessGallery)
                    stack = NavStack.home()
                },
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

    // The colour sheet and the share overlay for a collection shown on the home tab — the same
    // ones a collection's own screen uses.
    if (screen == Screen.HOME) {
        collections.colorSheet?.let { sheet ->
            ColorSheet(
                sheet = sheet,
                onDismiss = collectionsViewModel::closeColor,
                onFind = {
                    collectionsViewModel.closeColor()
                    findColor(sheet.hex)
                },
            )
        }
    }
    sharingCollection?.let { palette ->
        ShareOverlay(palette = palette, period = TimePeriod.MONTH, isCurrent = false, onDismiss = { sharingCollection = null })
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
