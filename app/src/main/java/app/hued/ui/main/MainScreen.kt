package app.hued.ui.main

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

/** The screens reachable from home. Order matters: a later screen slides in from the right. */
internal enum class Screen { HOME, BROWSE, COLLECTIONS, INSIGHTS, RECAP, SETTINGS, PHOTO_ACCESS, DEV_TOOLS }

@Composable
fun MainScreen(
    accessActions: PhotoAccessActions,
    viewModel: MainViewModel = hiltViewModel(),
    // The year whose recap a tapped note asked for.
    openRecapYear: Int? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    // The year the recap is showing, and the screen to go back to when it closes.
    var recapYear by rememberSaveable { mutableStateOf<Int?>(null) }
    var recapFrom by rememberSaveable { mutableStateOf(Screen.HOME) }
    // Photo access opens from settings and from the empty home screen; it closes back to either.
    var accessFrom by rememberSaveable { mutableStateOf(Screen.SETTINGS) }
    val openPhotoAccess = {
        viewModel.onEvent(MainEvent.OpenPhotoAccess)
        accessFrom = screen
        screen = Screen.PHOTO_ACCESS
    }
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
    var newCollection by remember { mutableStateOf<Pair<CollectionQuery, String>?>(null) }
    var collectionsFrom by rememberSaveable { mutableStateOf(Screen.BROWSE) }
    val startCollection = { query: CollectionQuery, name: String ->
        newCollection = query to name
        collectionsFrom = screen
        screen = Screen.COLLECTIONS
    }
    var sharingCollection by remember { mutableStateOf<PeriodPaletteUi?>(null) }

    // A colour handed to browse by "find weeks" on a colour sheet.
    var browseColor by rememberSaveable { mutableStateOf<String?>(null) }
    val findColor = { hex: String ->
        browseColor = hex
        screen = Screen.BROWSE
    }
    val openRecap = { year: Int ->
        recapYear = year
        recapFrom = screen
        screen = Screen.RECAP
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
        // The recap paints whole pages in colour, so it lays itself out edge to edge. Every other
        // screen is a column, held to a readable width on tablets and unfolded phones.
        if (current == Screen.RECAP) {
            RecapScreen(
                year = recapYear ?: java.time.LocalDate.now().year,
                onClose = { screen = recapFrom },
            )
        } else CenteredContent {
        when (current) {
            Screen.HOME -> HomeContent(
                state = state,
                onEvent = viewModel::onEvent,
                onOpenBrowse = { screen = Screen.BROWSE },
                onOpenInsights = { screen = Screen.INSIGHTS },
                onOpenSettings = { screen = Screen.SETTINGS },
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
                    screen = Screen.HOME
                },
                onOpenCollections = {
                    newCollection = null
                    collectionsFrom = Screen.BROWSE
                    screen = Screen.COLLECTIONS
                },
                hasCollections = collections.collections.isNotEmpty(),
                onNewCollection = { startCollection(CollectionQuery(), "") },
                initialColorHex = browseColor,
            )
            Screen.COLLECTIONS -> CollectionsScreen(
                onClose = { screen = collectionsFrom },
                onFindColor = findColor,
                startWith = newCollection?.first,
                startName = newCollection?.second.orEmpty(),
                // A collection just made is the thing to look at next: home, on its tab.
                onSaved = {
                    if (newCollection != null) {
                        setTabChoice(tabChoice.saved())
                        collectionsFrom = Screen.HOME
                    }
                },
                viewModel = collectionsViewModel,
            )
            Screen.INSIGHTS -> InsightsScreen(onClose = { screen = Screen.HOME }, onOpenRecap = openRecap)
            Screen.RECAP -> Unit // drawn full-bleed below
            Screen.PHOTO_ACCESS -> PhotoAccessScreen(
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
                    screen = accessFrom
                },
            )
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
                    screen = Screen.HOME
                },
                onClose = { screen = Screen.HOME },
                onOpenDevTools = if (BuildConfig.SHOW_DEV_TOOLS) {
                    { screen = Screen.DEV_TOOLS }
                } else {
                    null
                },
            )
            Screen.DEV_TOOLS -> {
                BackHandler { screen = Screen.SETTINGS }
                DevToolsScreen(onClose = { screen = Screen.SETTINGS })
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
