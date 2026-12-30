package app.hued.ui.main

import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.hued.ui.collections.CollectionMath
import app.hued.ui.collections.CollectionUi
import app.hued.ui.components.HuedDialog
import app.hued.ui.theme.HuedRadius
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.hued.R
import app.hued.ui.components.PaletteStrip
import app.hued.ui.components.PillButton
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.LocalHuedTextMuted

// How collections are drawn on their home tab.

/** A collection as the hero of its tab: the same parts as a period's, with its own actions. */
@Composable
internal fun CollectionHero(
    collection: CollectionUi,
    onOpenColor: (Int) -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onNew: () -> Unit,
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
    val palette = collection.palette
    val summary = CollectionMath.summary(collection.query, stringResource(R.string.collection_any_dates))
    Text(
        text = if (palette != null) {
            stringResource(
                R.string.eyebrow_with_count,
                summary,
                pluralStringResource(R.plurals.images_count, palette.photoCount, palette.photoCount),
            )
        } else {
            summary
        },
        style = MaterialTheme.typography.labelSmall,
        color = LocalHuedTextMuted.current,
    )
    Spacer(modifier = Modifier.height(10.dp))
    if (palette != null) {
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
        Spacer(modifier = Modifier.height(18.dp))
    }
    Text(
        text = collection.name,
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(modifier = Modifier.height(4.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = palette?.poeticDescription ?: stringResource(R.string.collection_no_photos),
            style = MaterialTheme.typography.bodySmall.copy(fontStyle = if (palette != null) FontStyle.Italic else FontStyle.Normal),
            color = LocalHuedTextMuted.current,
            modifier = Modifier.weight(1f),
        )
        if (palette != null) {
            PillButton(
                text = stringResource(R.string.share),
                onClick = onShare,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        QuietAction(stringResource(R.string.delete)) { confirmDelete = true }
        QuietAction(stringResource(R.string.collection_new), onNew)
    }
    Spacer(modifier = Modifier.height(16.dp))
}

/** Another collection, under the leading one. Tapping it brings it to the top. */
@Composable
internal fun CollectionRow(collection: CollectionUi, onOpen: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onOpen,
            )
            .padding(vertical = 9.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = collection.name,
                style = MaterialTheme.typography.bodySmall,
                color = LocalHuedTextMuted.current,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            Text(
                text = CollectionMath.summary(collection.query, stringResource(R.string.collection_any_dates)),
                style = MaterialTheme.typography.labelSmall,
                color = LocalHuedTextFaint.current,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        collection.palette?.let { palette ->
            PaletteStrip(
                colors = palette.colors,
                height = 32.dp,
                colorNames = palette.colorNames,
                colorWeights = palette.colorWeights,
                cornerRadius = HuedRadius.small,
            )
        }
    }
}
