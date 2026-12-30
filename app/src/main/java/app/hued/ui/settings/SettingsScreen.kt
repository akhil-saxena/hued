package app.hued.ui.settings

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
import androidx.compose.material3.AlertDialog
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
import app.hued.data.DevToolsSettings
import app.hued.data.DevToolsSettingsProvider
import app.hued.data.model.PhotoAccess
import app.hued.notification.NotificationPermissionHelper
import app.hued.ui.components.ChoiceRow
import app.hued.ui.components.HuedStepper
import app.hued.ui.components.HuedSwitch
import app.hued.ui.components.PillButton
import app.hued.ui.components.ScreenHeader
import app.hued.ui.components.SectionDivider
import app.hued.ui.components.SectionLabel
import app.hued.ui.components.SettingRow
import app.hued.ui.components.ValueRow
import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.LocalHuedTextMuted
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
    fun devToolsSettingsProvider(): DevToolsSettingsProvider
    fun wallpaperUpdater(): WallpaperUpdater
    fun notificationPermissionHelper(): NotificationPermissionHelper
}

private val PALETTE_DEPTH_RANGE = 3..15

/**
 * Everything that can be set, on one screen, in four groups. Each setting is one row: a switch, a
 * stepper, or its current value with a short menu or a screen behind it.
 *
 * @param onReprocess the palette depth was changed and the re-read confirmed; the new depth has
 * already been saved.
 * @param onOpenDevTools when non-null (debug builds), a row at the bottom opens the developer
 * tools screen.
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
    val settingsProvider = remember { entryPoint.devToolsSettingsProvider() }
    val settings by settingsProvider.settingsFlow.collectAsState(initial = DevToolsSettings())

    // The palette depth only takes effect once the photos are read again, so a change is held
    // here and saved only when that re-read is confirmed. Nothing has to be put back if it is
    // declined, and the setting can never disagree with the palettes on screen.
    var depthDraft by rememberSaveable { mutableStateOf<Int?>(null) }
    val depth = depthDraft ?: settings.paletteDepth
    val needsReprocess = depthDraft != null && depthDraft != settings.paletteDepth
    var showDoneDialog by remember { mutableStateOf(false) }

    val finish = { if (needsReprocess) showDoneDialog = true else onClose() }

    // System back behaves like "done" instead of leaving the app.
    BackHandler(enabled = !showDoneDialog, onBack = finish)

    if (showDoneDialog) {
        AlertDialog(
            onDismissRequest = { showDoneDialog = false },
            containerColor = MaterialTheme.colorScheme.background,
            title = {
                Text(
                    stringResource(R.string.apply_changes),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            },
            text = {
                Text(
                    stringResource(R.string.reprocess_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalHuedTextMuted.current,
                )
            },
            confirmButton = {
                PillButton(
                    text = stringResource(R.string.reprocess_all),
                    onClick = {
                        showDoneDialog = false
                        scope.launch {
                            // Saved first: the re-read picks the depth up from the settings.
                            depthDraft?.let { settingsProvider.setPaletteDepth(it) }
                            onReprocess()
                        }
                    },
                    filled = true,
                )
            },
            dismissButton = {
                PillButton(
                    text = stringResource(R.string.discard),
                    onClick = { showDoneDialog = false; onClose() },
                    color = LocalHuedTextMuted.current,
                )
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = HuedSpacing.screen)
            .verticalScroll(rememberScrollState()),
    ) {
        ScreenHeader(
            title = stringResource(R.string.settings),
            actionLabel = stringResource(R.string.done),
            onAction = finish,
        )
        Spacer(modifier = Modifier.height(24.dp))

        // ── PALETTES ──
        Group(stringResource(R.string.settings_palettes)) {
            val depthDescription = pluralStringResource(R.plurals.palette_depth_value, depth, depth)
            SettingRow(
                title = stringResource(R.string.palette_depth),
                hint = stringResource(R.string.palette_depth_hint),
            ) {
                HuedStepper(
                    value = depth,
                    range = PALETTE_DEPTH_RANGE,
                    onChange = { depthDraft = it },
                    decreaseLabel = stringResource(R.string.cd_fewer_colors),
                    increaseLabel = stringResource(R.string.cd_more_colors),
                    modifier = Modifier.semantics { stateDescription = depthDescription },
                )
            }
            SettingRow(
                title = stringResource(R.string.weighted_bands),
                hint = stringResource(R.string.weighted_bands_hint),
                modifier = Modifier.toggleable(
                    value = settings.weightedBands,
                    role = Role.Switch,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { scope.launch { settingsProvider.setWeightedBands(it) } },
            ) {
                HuedSwitch(checked = settings.weightedBands)
            }
        }

        // ── WALLPAPER ──
        // Nothing changes until this is switched on, and the first palette is applied the moment
        // it is.
        Group(stringResource(R.string.settings_wallpaper)) {
            SettingRow(
                title = stringResource(R.string.auto_wallpaper),
                hint = stringResource(R.string.auto_wallpaper_hint),
                modifier = Modifier.toggleable(
                    value = settings.wallpaperFollowsWeek,
                    role = Role.Switch,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { follows ->
                    scope.launch {
                        settingsProvider.setWallpaperFollowsWeek(follows)
                        entryPoint.wallpaperUpdater().refresh()
                    }
                },
            ) {
                HuedSwitch(checked = settings.wallpaperFollowsWeek)
            }
            // Where a wallpaper goes — the weekly one, and "use as wallpaper" on a share card.
            val targets = WallpaperTarget.entries
            ChoiceRow(
                title = stringResource(R.string.wallpaper_target),
                hint = stringResource(
                    if (settings.singleScreenWallpaperUnsupported) R.string.wallpaper_target_unsupported
                    else R.string.wallpaper_target_hint,
                ),
                options = targets.map { stringResource(it.labelRes()) },
                selectedIndex = targets.indexOf(settings.wallpaperTarget),
                onSelect = { index ->
                    scope.launch {
                        settingsProvider.setWallpaperTarget(targets[index])
                        entryPoint.wallpaperUpdater().refresh()
                    }
                },
            )
        }

        // ── PHOTOS ──
        Group(stringResource(R.string.photos)) {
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
        }

        // ── NOTIFICATIONS ──
        Group(stringResource(R.string.settings_notifications)) {
            MondayNoteRow(entryPoint.notificationPermissionHelper())
        }

        if (onOpenDevTools != null) {
            ValueRow(title = stringResource(R.string.developer_tools), value = "", onClick = onOpenDevTools)
        }

        Spacer(modifier = Modifier.height(HuedSpacing.section))
        Text(
            text = stringResource(R.string.version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.labelSmall,
            color = LocalHuedTextFaint.current,
        )
        Spacer(modifier = Modifier.height(32.dp))
    }
}

private fun WallpaperTarget.labelRes(): Int = when (this) {
    WallpaperTarget.HOME -> R.string.wallpaper_target_home
    WallpaperTarget.LOCK -> R.string.wallpaper_target_lock
    WallpaperTarget.BOTH -> R.string.wallpaper_target_both
}

/** A labelled group of rows, closed by a hairline. */
@Composable
private fun Group(label: String, rows: @Composable () -> Unit) {
    SectionLabel(label)
    Spacer(modifier = Modifier.height(4.dp))
    rows()
    Spacer(modifier = Modifier.height(8.dp))
    SectionDivider()
    Spacer(modifier = Modifier.height(20.dp))
}

/**
 * The Monday notification is otherwise only offered once, by a card on the home screen. This row
 * is the way back to it: it shows whether notifications are allowed, asks for them if they have
 * never been refused, and otherwise opens the app's notification settings.
 */
@Composable
private fun MondayNoteRow(permission: NotificationPermissionHelper) {
    val context = LocalContext.current
    // Re-read whenever the screen comes back, since the answer is given in system screens.
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumes++
        onPauseOrDispose { }
    }
    val allowed = remember(resumes) { permission.hasNotificationPermission() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        resumes++
        // Android stops showing its dialog after a refusal; the settings page still works.
        if (!granted) openNotificationSettings(context)
    }
    ValueRow(
        title = stringResource(R.string.monday_note),
        hint = stringResource(R.string.monday_note_hint),
        value = stringResource(if (allowed) R.string.on else R.string.off),
        onClick = {
            if (!allowed && Build.VERSION.SDK_INT >= 33) {
                ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openNotificationSettings(context)
            }
        },
    )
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
