package app.hued.ui.settings

import app.hued.notification.NotePreferences
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import app.hued.data.model.TimePeriod
import app.hued.data.repository.PaletteRepository
import app.hued.ui.components.WallpaperPreview
import app.hued.util.toComposeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import app.hued.wallpaper.WallpaperStyle
import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.hued.BuildConfig
import app.hued.R
import app.hued.data.AppSettings
import app.hued.data.SettingsStore
import app.hued.data.model.PhotoAccess
import app.hued.notification.NotificationPermissionHelper
import app.hued.ui.components.ChoiceRow
import app.hued.ui.components.HuedStepper
import app.hued.ui.components.HuedSwitch
import app.hued.ui.components.HuedDialog
import app.hued.ui.components.ScreenHeader
import app.hued.ui.components.SettingRow
import app.hued.ui.components.ValueRow
import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.wallpaper.WallpaperTarget
import app.hued.wallpaper.WallpaperUpdater
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SettingsEntryPoint {
    fun settingsStore(): SettingsStore
    fun wallpaperUpdater(): WallpaperUpdater
    fun notificationPermissionHelper(): NotificationPermissionHelper
    fun paletteRepository(): PaletteRepository
}

private val PALETTE_DEPTH_RANGE = 3..15

// Stands in for a palette in the wallpaper preview until there is one: the colours of the icon.
private val SamplePalette = listOf(
    Color(0xFFCB6D51), Color(0xFF3B6B8A), Color(0xFF4A7C59), Color(0xFF7B6897), Color(0xFFC49540),
)

/** The parts of settings that open from the top level. */
private enum class Section(val titleRes: Int) {
    PALETTES(R.string.settings_palettes),
    WALLPAPER(R.string.settings_wallpaper),
    NOTIFICATIONS(R.string.settings_notifications),
}

/**
 * Settings is a short list — one row per subject, each showing where it stands — and a small
 * screen behind each row. The top level never needs scrolling; anything with more than one
 * control lives one tap down.
 *
 * @param onReprocess the palette depth was changed and the re-read confirmed; the new depth has
 * already been saved.
 * @param onOpenDevTools when non-null (debug builds only), a row opens the developer tools.
 */
@Composable
fun SettingsScreen(
    photoAccess: PhotoAccess,
    grantedFolderCount: Int,
    onOpenPhotoAccess: () -> Unit,
    onReprocess: () -> Unit,
    onClose: () -> Unit,
    onOpenDevTools: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val entryPoint = remember {
        EntryPointAccessors.fromApplication(context, SettingsEntryPoint::class.java)
    }
    val settingsProvider = remember { entryPoint.settingsStore() }
    val settings by settingsProvider.settingsFlow.collectAsState(initial = AppSettings())
    var section by rememberSaveable { mutableStateOf<Section?>(null) }
    val notes by settingsProvider.notePreferencesFlow.collectAsState(initial = NotePreferences())
    val notificationsAllowed = notificationsAllowed(entryPoint.notificationPermissionHelper())

    // The palette depth only takes effect once the photos are read again, so a change is held
    // here and saved only when that re-read is confirmed. Nothing has to be put back if it is
    // declined, and the setting can never disagree with the palettes on screen.
    var depthDraft by rememberSaveable { mutableStateOf<Int?>(null) }
    val depth = depthDraft ?: settings.paletteDepth
    val needsReprocess = depthDraft != null && depthDraft != settings.paletteDepth
    var showDoneDialog by remember { mutableStateOf(false) }

    // "back" from a section returns to the list; "done" on the list leaves settings. Either way
    // a changed depth is settled first.
    val leave = {
        when {
            needsReprocess -> showDoneDialog = true
            section != null -> section = null
            else -> onClose()
        }
    }
    BackHandler(enabled = !showDoneDialog, onBack = leave)

    if (showDoneDialog) {
        HuedDialog(
            title = stringResource(R.string.apply_changes),
            body = stringResource(R.string.reprocess_message),
            confirmLabel = stringResource(R.string.reprocess_all),
            onConfirm = {
                showDoneDialog = false
                scope.launch {
                    // Saved first: the re-read picks the depth up from the settings.
                    depthDraft?.let { settingsProvider.setPaletteDepth(it) }
                    onReprocess()
                }
            },
            dismissLabel = stringResource(R.string.discard),
            onDismiss = {
                showDoneDialog = false
                depthDraft = null
            },
            onDismissRequest = { showDoneDialog = false },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = HuedSpacing.screen)
            .verticalScroll(rememberScrollState()),
    ) {
        val current = section
        ScreenHeader(
            title = stringResource(current?.titleRes ?: R.string.settings),
            actionLabel = stringResource(if (current == null) R.string.done else R.string.back),
            onAction = leave,
        )
        Spacer(modifier = Modifier.height(16.dp))

        when (current) {
            null -> {
                ValueRow(
                    title = stringResource(R.string.settings_palettes),
                    value = pluralStringResource(R.plurals.palette_depth_value, depth, depth),
                    onClick = { section = Section.PALETTES },
                )
                ValueRow(
                    title = stringResource(R.string.settings_wallpaper),
                    value = stringResource(
                        if (settings.wallpaperFollowsWeek) settings.wallpaperTarget.labelRes() else R.string.off,
                    ),
                    onClick = { section = Section.WALLPAPER },
                )
                ValueRow(
                    title = stringResource(R.string.photo_access),
                    value = when (photoAccess) {
                        PhotoAccess.ALL -> stringResource(R.string.photo_access_value_all)
                        PhotoAccess.SELECTED -> stringResource(R.string.photo_access_value_selected)
                        PhotoAccess.FOLDERS -> pluralStringResource(
                            R.plurals.photo_access_value_folders, grantedFolderCount, grantedFolderCount,
                        )
                        PhotoAccess.NONE -> stringResource(R.string.photo_access_value_none)
                    },
                    onClick = onOpenPhotoAccess,
                )
                ValueRow(
                    title = stringResource(R.string.settings_notifications),
                    value = notificationsValue(notes, notificationsAllowed),
                    onClick = { section = Section.NOTIFICATIONS },
                )
                if (onOpenDevTools != null) {
                    ValueRow(title = stringResource(R.string.developer_tools), value = "", onClick = onOpenDevTools)
                }
                Spacer(modifier = Modifier.height(HuedSpacing.section))
                Text(
                    text = stringResource(R.string.version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalHuedTextFaint.current,
                )
            }

            Section.PALETTES -> {
                val depthDescription = pluralStringResource(R.plurals.palette_depth_value, depth, depth)
                SettingRow(title = stringResource(R.string.palette_depth)) {
                    HuedStepper(
                        value = depth,
                        range = PALETTE_DEPTH_RANGE,
                        onChange = { depthDraft = it },
                        decreaseLabel = stringResource(R.string.cd_fewer_colors),
                        increaseLabel = stringResource(R.string.cd_more_colors),
                        modifier = Modifier.semantics { stateDescription = depthDescription },
                    )
                }
                SwitchRow(stringResource(R.string.weighted_bands), settings.weightedBands) {
                    scope.launch { settingsProvider.setWeightedBands(it) }
                }
            }

            Section.WALLPAPER -> {
                // Nothing changes until this is switched on, and the first palette is applied the
                // moment it is. Every change below re-applies it.
                val apply = { change: suspend () -> Unit ->
                    scope.launch {
                        change()
                        entryPoint.wallpaperUpdater().refresh()
                    }
                    Unit
                }
                // What will be applied: the newest week, in the chosen style. Before there is a
                // week to show, the app's own five colours stand in.
                val week by produceState<Pair<List<Color>, List<Float>>?>(initialValue = null) {
                    value = withContext(Dispatchers.IO) {
                        entryPoint.paletteRepository().getLatestPalette(TimePeriod.WEEK).first()?.let { palette ->
                            val json = Json { ignoreUnknownKeys = true }
                            val colors = runCatching { json.decodeFromString<List<String>>(palette.colors) }
                                .getOrDefault(emptyList()).map { it.toComposeColor() }
                            val weights = palette.colorWeights
                                ?.let { runCatching { json.decodeFromString<List<Float>>(it) }.getOrNull() }.orEmpty()
                            colors to weights
                        }
                    }
                }
                val previewColors = week?.first?.takeIf { it.isNotEmpty() } ?: SamplePalette
                WallpaperPreview(
                    colors = previewColors,
                    weights = if (settings.weightedBands) week?.second.orEmpty() else emptyList(),
                    style = settings.wallpaperStyle,
                    description = stringResource(R.string.cd_wallpaper_preview),
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Spacer(modifier = Modifier.height(12.dp))
                SwitchRow(stringResource(R.string.auto_wallpaper), settings.wallpaperFollowsWeek) { follows ->
                    apply { settingsProvider.setWallpaperFollowsWeek(follows) }
                }
                // Where a wallpaper goes — the weekly one, and "use as wallpaper" on a share card.
                val targets = WallpaperTarget.entries
                ChoiceRow(
                    title = stringResource(R.string.wallpaper_target),
                    // Said only when it matters: this phone could not set one screen on its own.
                    hint = if (settings.singleScreenWallpaperUnsupported) {
                        stringResource(R.string.wallpaper_target_unsupported)
                    } else {
                        null
                    },
                    options = targets.map { stringResource(it.labelRes()) },
                    selectedIndex = targets.indexOf(settings.wallpaperTarget),
                    onSelect = { index -> apply { settingsProvider.setWallpaperTarget(targets[index]) } },
                )
                val styles = WallpaperStyle.entries
                ChoiceRow(
                    title = stringResource(R.string.wallpaper_style),
                    options = styles.map { stringResource(it.labelRes()) },
                    selectedIndex = styles.indexOf(settings.wallpaperStyle),
                    onSelect = { index -> apply { settingsProvider.setWallpaperStyle(styles[index]) } },
                )
            }

            Section.NOTIFICATIONS -> NotesSection(notes, notificationsAllowed) { changed ->
                scope.launch { settingsProvider.setNotePreferences(changed) }
            }
        }
        Spacer(modifier = Modifier.height(32.dp))
    }
}

/** A setting that is simply on or off: the whole row is the switch. */
@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    SettingRow(
        title = title,
        modifier = Modifier.toggleable(
            value = checked,
            role = Role.Switch,
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onValueChange = onChange,
        ),
    ) {
        HuedSwitch(checked = checked)
    }
}

internal fun WallpaperTarget.labelRes(): Int = when (this) {
    WallpaperTarget.HOME -> R.string.wallpaper_target_home
    WallpaperTarget.LOCK -> R.string.wallpaper_target_lock
    WallpaperTarget.BOTH -> R.string.wallpaper_target_both
}

internal fun WallpaperStyle.labelRes(): Int = when (this) {
    WallpaperStyle.STRIPES -> R.string.wallpaper_style_stripes
    WallpaperStyle.BANDS -> R.string.wallpaper_style_bands
    WallpaperStyle.BLOCKS -> R.string.wallpaper_style_blocks
    WallpaperStyle.TILES -> R.string.wallpaper_style_tiles
    WallpaperStyle.FRAMES -> R.string.wallpaper_style_frames
}

/** Whether notifications are allowed, re-read whenever the screen comes back from a system one. */
@Composable
private fun notificationsAllowed(permission: NotificationPermissionHelper): Boolean {
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumes++
        onPauseOrDispose { }
    }
    return remember(resumes) { permission.hasNotificationPermission() }
}

/** What the notifications row shows on the top level: the notes that are on, or "off". */
@Composable
private fun notificationsValue(preferences: NotePreferences, allowed: Boolean): String {
    val on = listOfNotNull(
        stringResource(R.string.note_weekly).takeIf { preferences.weekly },
        stringResource(R.string.note_monthly).takeIf { preferences.monthly },
        stringResource(R.string.note_yearly).takeIf { preferences.yearly },
    )
    return if (!allowed || on.isEmpty()) stringResource(R.string.off) else on.joinToString(", ")
}

/**
 * Which notes to get: when a week, a month or a year is ready. Switching one on asks Android for
 * permission if it has not been given; if it was refused, the app's notification settings open.
 */
@Composable
private fun NotesSection(
    preferences: NotePreferences,
    allowed: Boolean,
    onChange: (NotePreferences) -> Unit,
) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Android stops showing its dialog after a refusal; the settings page still works.
        if (!granted) openNotificationSettings(context)
    }
    val set = { changed: NotePreferences, turnedOn: Boolean ->
        onChange(changed)
        if (turnedOn && !allowed) {
            if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotificationSettings(context)
        }
    }
    SwitchRow(stringResource(R.string.note_weekly), preferences.weekly && allowed) { set(preferences.copy(weekly = it), it) }
    SwitchRow(stringResource(R.string.note_monthly), preferences.monthly && allowed) { set(preferences.copy(monthly = it), it) }
    SwitchRow(stringResource(R.string.note_yearly), preferences.yearly && allowed) { set(preferences.copy(yearly = it), it) }
}

private fun openNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    }
    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
