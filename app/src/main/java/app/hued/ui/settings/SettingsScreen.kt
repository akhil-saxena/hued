package app.hued.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.hued.BuildConfig
import app.hued.R
import app.hued.data.AutoWallpaper
import app.hued.data.DevToolsSettings
import app.hued.data.DevToolsSettingsProvider
import app.hued.ui.components.HuedSegmented
import app.hued.ui.components.HuedStepper
import app.hued.ui.components.HuedSwitch
import app.hued.ui.components.PillButton
import app.hued.ui.components.ScreenHeader
import app.hued.ui.folders.FolderUiState
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.wallpaper.WallpaperUpdater
import app.hued.ui.theme.LocalHuedTextMuted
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
}

private val PALETTE_DEPTH_RANGE = 3..15

/**
 * @param onOpenDevTools when non-null (debug builds), a row at the bottom opens the developer
 * tools screen.
 */
@Composable
fun SettingsScreen(
    folders: List<FolderUiState>,
    onToggleFolder: (path: String, include: Boolean) -> Unit,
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
    var showDoneDialog by remember { mutableStateOf(false) }

    // Changes that only take effect once the gallery is read again: the palette depth and which
    // folders are read. They are remembered as they were when the screen opened, so declining the
    // re-read can put them back — otherwise the settings and the palettes would disagree.
    var originalDepth by remember { mutableStateOf<Int?>(null) }
    val originalFolders = remember { mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(Unit) { originalDepth = settingsProvider.getCurrent().paletteDepth }

    val depthChanged = originalDepth != null && settings.paletteDepth != originalDepth
    val foldersChanged = folders.any { folder ->
        originalFolders[folder.path]?.let { it != folder.isIncluded } == true
    }
    val needsReprocess = depthChanged || foldersChanged

    val finish = { if (needsReprocess) showDoneDialog = true else onClose() }
    val undoChanges = {
        originalDepth?.let { depth -> scope.launch { settingsProvider.setPaletteDepth(depth) } }
        folders.forEach { folder ->
            val original = originalFolders[folder.path]
            if (original != null && original != folder.isIncluded) onToggleFolder(folder.path, original)
        }
    }

    // System back behaves like "done" instead of leaving the app.
    BackHandler(enabled = !showDoneDialog, onBack = finish)

    // Done confirmation dialog — only if changes were made
    if (showDoneDialog) {
        AlertDialog(
            onDismissRequest = { showDoneDialog = false },
            containerColor = MaterialTheme.colorScheme.background,
            title = {
                Text(
                    stringResource(R.string.apply_changes),
                    style = MaterialTheme.typography.bodyLarge,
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
                    onClick = { showDoneDialog = false; onReprocess() },
                )
            },
            dismissButton = {
                PillButton(
                    text = stringResource(R.string.discard),
                    onClick = { showDoneDialog = false; undoChanges(); onClose() },
                    color = LocalHuedTextMuted.current,
                )
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        ScreenHeader(
            title = stringResource(R.string.settings),
            actionLabel = stringResource(R.string.done),
            onAction = finish,
        )

        Spacer(modifier = Modifier.height(24.dp))

        // ── OPTIONS ──
        SectionLabel(stringResource(R.string.options))
        Spacer(modifier = Modifier.height(8.dp))

        val depthDescription = pluralStringResource(
            R.plurals.palette_depth_value, settings.paletteDepth, settings.paletteDepth,
        )
        SettingRow(
            title = stringResource(R.string.palette_depth),
            hint = stringResource(R.string.palette_depth_hint),
        ) {
            HuedStepper(
                value = settings.paletteDepth,
                range = PALETTE_DEPTH_RANGE,
                onChange = { scope.launch { settingsProvider.setPaletteDepth(it) } },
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

        // The wallpaper follows the week. Nothing changes until this is switched on, and the first
        // palette is applied the moment it is.
        Column(modifier = Modifier.padding(vertical = 12.dp)) {
            Text(
                stringResource(R.string.auto_wallpaper),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                stringResource(R.string.auto_wallpaper_hint),
                style = MaterialTheme.typography.labelSmall,
                color = LocalHuedTextFaint.current,
            )
            Spacer(modifier = Modifier.height(10.dp))
            HuedSegmented(
                options = listOf(
                    stringResource(R.string.auto_wallpaper_off),
                    stringResource(R.string.auto_wallpaper_lock),
                    stringResource(R.string.auto_wallpaper_both),
                ),
                selectedIndex = settings.autoWallpaper.ordinal,
                onSelect = { index ->
                    scope.launch {
                        settingsProvider.setAutoWallpaper(AutoWallpaper.entries[index])
                        entryPoint.wallpaperUpdater().refresh()
                    }
                },
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        SectionDivider()
        Spacer(modifier = Modifier.height(20.dp))

        // ── PHOTO SOURCES ──
        SectionLabel(stringResource(R.string.photo_sources))
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = stringResource(R.string.photo_sources_hint),
            style = MaterialTheme.typography.labelSmall,
            color = LocalHuedTextFaint.current,
        )
        Spacer(modifier = Modifier.height(8.dp))

        folders.forEach { folder ->
            FolderRow(
                folder = folder,
                onToggle = {
                    originalFolders.putIfAbsent(folder.path, folder.isIncluded)
                    onToggleFolder(folder.path, it)
                },
            )
        }

        if (onOpenDevTools != null) {
            Spacer(modifier = Modifier.height(16.dp))
            SectionDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenDevTools)
                    .padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.developer_tools),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text("\u203A", style = MaterialTheme.typography.bodyMedium, color = LocalHuedTextFaint.current)
            }
        }

        // Footer
        Spacer(modifier = Modifier.height(40.dp))
        Text(
            text = stringResource(R.string.version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.labelSmall,
            color = LocalHuedTextFaint.current,
        )
        Spacer(modifier = Modifier.height(32.dp))
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = LocalHuedTextFaint.current)
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(thickness = 0.5.dp, color = LocalHuedTextMuted.current.copy(alpha = 0.18f))
}

/** A setting: its name and a one-line explanation on the left, its control on the right. */
@Composable
private fun SettingRow(
    title: String,
    hint: String,
    modifier: Modifier = Modifier,
    control: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
            Spacer(modifier = Modifier.height(2.dp))
            Text(hint, style = MaterialTheme.typography.labelSmall, color = LocalHuedTextFaint.current)
        }
        control()
    }
}

@Composable
private fun FolderRow(folder: FolderUiState, onToggle: (Boolean) -> Unit) {
    val included = stringResource(R.string.cd_folder_included)
    val excluded = stringResource(R.string.cd_folder_excluded)
    val ink = MaterialTheme.colorScheme.onBackground
    val faint = LocalHuedTextFaint.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = folder.isIncluded,
                role = Role.Checkbox,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onToggle(it) }
            .semantics { stateDescription = if (folder.isIncluded) included else excluded }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A ring that fills in when the folder is read. An excluded folder stays readable —
        // struck through, not faded out.
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .border(1.dp, if (folder.isIncluded) ink else faint, CircleShape)
                .clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            if (folder.isIncluded) {
                Text("\u2713", style = MaterialTheme.typography.labelSmall, color = ink)
            }
        }
        Text(
            text = folder.displayName,
            style = MaterialTheme.typography.bodyMedium,
            color = if (folder.isIncluded) ink else faint,
            textDecoration = if (folder.isIncluded) null else TextDecoration.LineThrough,
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp),
        )
        Text(
            text = pluralStringResource(R.plurals.images_count, folder.photoCount, folder.photoCount),
            style = MaterialTheme.typography.labelSmall,
            color = faint,
        )
    }
}
