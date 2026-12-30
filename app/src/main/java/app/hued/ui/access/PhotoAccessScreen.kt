package app.hued.ui.access

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.hued.R
import app.hued.data.model.PhotoAccess
import app.hued.data.model.ProcessingState
import app.hued.ui.components.CheckRow
import app.hued.ui.components.PillButton
import app.hued.ui.components.ProcessingStatus
import app.hued.ui.components.ScreenHeader
import app.hued.ui.components.SectionDivider
import app.hued.ui.components.SectionLabel
import app.hued.ui.components.SettingRow
import app.hued.ui.folders.FolderUiState
import app.hued.ui.main.GrantedFolderUi
import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.LocalHuedTextMuted

/**
 * What hued may read, and the way to change it. Every change is made in one of Android's own
 * screens — the folder picker or the photos permission dialog — and takes effect as soon as that
 * screen closes. Below that, the folders inside the access can each be left out.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoAccessScreen(
    access: PhotoAccess,
    grantedFolders: List<GrantedFolderUi>,
    folders: List<FolderUiState>,
    processingState: ProcessingState,
    permissionRefused: Boolean,
    actions: PhotoAccessActions,
    onRemoveFolder: (treeUri: String) -> Unit,
    onToggleFolder: (path: String, include: Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    BackHandler(onBack = onClose)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = HuedSpacing.screen)
            .verticalScroll(rememberScrollState()),
    ) {
        ScreenHeader(
            title = stringResource(R.string.photo_access),
            actionLabel = stringResource(R.string.back),
            onAction = onClose,
        )
        Spacer(modifier = Modifier.height(16.dp))

        if (processingState !is ProcessingState.Ready) {
            ProcessingStatus(processingState)
            Spacer(modifier = Modifier.height(20.dp))
        }

        Text(
            text = stringResource(
                when (access) {
                    PhotoAccess.ALL -> R.string.photo_access_all_summary
                    PhotoAccess.SELECTED -> R.string.photo_access_selected_summary
                    PhotoAccess.FOLDERS -> R.string.photo_access_folders_summary
                    PhotoAccess.NONE -> R.string.photo_access_none_summary
                },
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )

        if (access == PhotoAccess.FOLDERS) {
            Spacer(modifier = Modifier.height(8.dp))
            grantedFolders.forEach { folder ->
                SettingRow(
                    title = folder.name,
                    hint = pluralStringResource(R.plurals.images_count, folder.photoCount, folder.photoCount),
                ) {
                    PillButton(
                        text = stringResource(R.string.remove),
                        onClick = { onRemoveFolder(folder.treeUri) },
                        color = LocalHuedTextMuted.current,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        // The ways to change it. Each opens a system screen.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // With nothing given yet, the same two in the same order as the first run.
            if (access == PhotoAccess.NONE) {
                PillButton(text = stringResource(R.string.use_all_photos), onClick = actions.allowPhotos, filled = true)
            }
            PillButton(
                text = stringResource(
                    when (access) {
                        PhotoAccess.FOLDERS -> R.string.add_folder
                        PhotoAccess.NONE -> R.string.choose_folders
                        else -> R.string.choose_folders_instead
                    },
                ),
                onClick = actions.chooseFolder,
                filled = access == PhotoAccess.FOLDERS,
            )
            // Android 14+ lets the selection be changed from the same dialog.
            if (access == PhotoAccess.SELECTED) {
                PillButton(text = stringResource(R.string.change_selected_photos), onClick = actions.allowPhotos)
            }
            if (access == PhotoAccess.FOLDERS) {
                PillButton(
                    text = stringResource(R.string.use_all_photos_instead),
                    onClick = actions.allowPhotos,
                    color = LocalHuedTextMuted.current,
                )
            }
        }

        if (permissionRefused && access == PhotoAccess.NONE || access == PhotoAccess.SELECTED && Build.VERSION.SDK_INT >= 34) {
            // After a refusal Android may not show its dialog again; the app's page in system
            // settings is then the only place the photos permission can be changed.
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(
                    if (access == PhotoAccess.SELECTED) R.string.photo_access_selected_hint else R.string.permission_denied_message,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = LocalHuedTextMuted.current,
            )
            Spacer(modifier = Modifier.height(8.dp))
            PillButton(
                text = stringResource(R.string.open_app_settings),
                onClick = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
                color = LocalHuedTextMuted.current,
            )
        }

        // One folder, and it is in: leaving it out would leave nothing, so there is no choice to show.
        if (folders.size > 1 || folders.any { !it.isIncluded }) {
            Spacer(modifier = Modifier.height(HuedSpacing.section))
            SectionDivider()
            Spacer(modifier = Modifier.height(20.dp))
            SectionLabel(stringResource(R.string.photo_sources))
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.photo_sources_hint),
                style = MaterialTheme.typography.labelSmall,
                color = LocalHuedTextFaint.current,
            )
            Spacer(modifier = Modifier.height(8.dp))
            val included = stringResource(R.string.cd_folder_included)
            val excluded = stringResource(R.string.cd_folder_excluded)
            folders.forEach { folder ->
                CheckRow(
                    label = folder.displayName,
                    detail = pluralStringResource(R.plurals.images_count, folder.photoCount, folder.photoCount),
                    checked = folder.isIncluded,
                    onToggle = { onToggleFolder(folder.path, it) },
                    checkedDescription = included,
                    uncheckedDescription = excluded,
                )
            }
        }

        Spacer(modifier = Modifier.height(HuedSpacing.section))
        Text(
            text = stringResource(R.string.photo_access_privacy),
            style = MaterialTheme.typography.labelSmall,
            color = LocalHuedTextFaint.current,
        )
        Spacer(modifier = Modifier.height(32.dp))
    }
}
