package app.hued.ui.main

import app.hued.ui.theme.LocalHuedRaised
import androidx.compose.foundation.clickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import app.hued.ui.components.HuedDialog
import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.HuedRadius
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.hued.R
import app.hued.ui.components.PillButton
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.LocalHuedTextMuted
import app.hued.ui.theme.inkOn
import coil.compose.AsyncImage
import coil.request.ImageRequest

/** Puts [text] on the clipboard and says so. */
fun copyToClipboard(context: Context, text: String, confirmation: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("hued", text))
    Toast.makeText(context, confirmation, Toast.LENGTH_SHORT).show()
}

/**
 * One colour up close: a block of it with its name and hex code, a way to copy the code, and the
 * photos from that period it was found in.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorSheet(
    sheet: ColorSheetUi,
    onDismiss: () -> Unit,
    // When given, a "find weeks" button looks for this colour across every week.
    onFind: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val ink = inkOn(sheet.color)
    val copied = stringResource(R.string.copied_hex, sheet.hex)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LocalHuedRaised.current,
        shape = RoundedCornerShape(topStart = HuedRadius.large, topEnd = HuedRadius.large),
        dragHandle = null,
    ) {
        Column(modifier = Modifier.padding(start = HuedSpacing.screen, end = HuedSpacing.screen, top = 24.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 132.dp)
                    .clip(RoundedCornerShape(HuedRadius.medium))
                    .background(sheet.color)
                    .padding(16.dp),
            ) {
                Column(modifier = Modifier.align(Alignment.BottomStart)) {
                    Text(sheet.name, style = MaterialTheme.typography.headlineMedium, color = ink)
                    Text(sheet.hex, style = MaterialTheme.typography.labelSmall, color = ink)
                }
                Row(
                    modifier = Modifier.align(Alignment.TopEnd),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onFind != null) {
                        PillButton(text = stringResource(R.string.find_color), onClick = onFind, color = ink)
                    }
                    PillButton(
                        text = stringResource(R.string.copy_hex),
                        onClick = { copyToClipboard(context, sheet.hex, copied) },
                        color = ink,
                    )
                }
            }
            Spacer(modifier = Modifier.height(20.dp))

            val photos = sheet.photoUris
            val openLabel = stringResource(R.string.open_in_gallery)
            // Asked first: opening a photo leaves hued for another app.
            var photoToOpen by remember { mutableStateOf<String?>(null) }
            photoToOpen?.let { uri ->
                HuedDialog(
                    title = stringResource(R.string.open_in_gallery_question),
                    confirmLabel = stringResource(R.string.open),
                    onConfirm = {
                        photoToOpen = null
                        if (!openInGallery(context, uri)) {
                            Toast.makeText(context, R.string.open_in_gallery_failed, Toast.LENGTH_SHORT).show()
                        }
                    },
                    dismissLabel = stringResource(R.string.cancel),
                    onDismiss = { photoToOpen = null },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.color_sheet_where, sheet.periodLabel),
                    style = MaterialTheme.typography.labelMedium,
                    color = LocalHuedTextFaint.current,
                )
                if (!photos.isNullOrEmpty()) {
                    Text(
                        text = pluralStringResource(R.plurals.images_count, photos.size, photos.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalHuedTextFaint.current,
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            when {
                // Reserve the space while the search runs so the sheet doesn't jump.
                photos == null -> Spacer(modifier = Modifier.height(120.dp))
                photos.isEmpty() -> Text(
                    text = stringResource(R.string.color_sheet_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = LocalHuedTextMuted.current,
                    modifier = Modifier.padding(top = 12.dp, bottom = 48.dp),
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.heightIn(max = 420.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    items(photos, key = { it }) { uri ->
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(uri).size(360).crossfade(true).build(),
                            contentDescription = openLabel,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(HuedRadius.small))
                                .clickable(role = Role.Button) { photoToOpen = uri }
                                .background(sheet.color.copy(alpha = 0.25f)),
                        )
                    }
                }
            }
        }
    }
}
