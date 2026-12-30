package app.hued.ui.main

import app.hued.ui.components.QuietFocus
import androidx.compose.ui.unit.Dp
import app.hued.ui.collections.collectionWords
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.hued.ui.collections.CollectionMath
import app.hued.ui.collections.CollectionUi
import app.hued.ui.components.HuedDialog
import app.hued.ui.theme.HuedRadius
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.hued.R
import app.hued.ui.components.LineWithActions
import app.hued.ui.components.MenuAction
import app.hued.ui.components.MoreMenu
import app.hued.ui.components.Gap
import app.hued.ui.components.PaletteStrip
import app.hued.ui.components.withText
import app.hued.ui.components.PillButton
import app.hued.ui.theme.LocalHuedTextMuted

// How collections are drawn on their home tab.

/** A collection as the hero of its tab: the same parts as a period's, with its own actions. */
@Composable
internal fun CollectionHero(
    collection: CollectionUi,
    height: Dp,
    onOpenColor: (Int) -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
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
    val summary = CollectionMath.summary(collection.query, collectionWords())
    val count = palette?.let { pluralStringResource(R.plurals.images_count, it.photoCount, it.photoCount) }
    // What it is made from, unless its name already says so.
    val madeFrom = summary.takeUnless { it.equals(collection.name, ignoreCase = true) }
    Text(
        text = when {
            count == null -> summary
            madeFrom == null -> count
            else -> stringResource(R.string.eyebrow_with_count, madeFrom, count)
        },
        style = MaterialTheme.typography.labelSmall,
        color = LocalHuedTextMuted.current,
    )
    Gap(10.dp)
    if (palette != null) {
        PaletteStrip(
            colors = palette.colors,
            height = height,
            cornerRadius = HuedRadius.medium,
            colorNames = palette.colorNames,
            colorWeights = palette.colorWeights,
            bandLabels = palette.colorNames,
            onBandClick = onOpenColor,
            onBandClickLabel = stringResource(R.string.cd_open_color),
        )
        Gap(18.dp)
    }
    Text(
        text = collection.name,
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { heading() },
    )
    Gap(4.dp)
    LineWithActions(
        words = {
            Text(
                text = palette?.poeticDescription
                    ?: if (collection.building) "" else stringResource(R.string.collection_no_photos),
                style = MaterialTheme.typography.bodySmall.copy(fontStyle = if (palette != null) FontStyle.Italic else FontStyle.Normal),
                color = LocalHuedTextMuted.current,
            )
        },
        // The same actions a period has: share, and the rest behind the dots.
        actions = {
            if (palette != null) {
                PillButton(
                    text = stringResource(R.string.share),
                    onClick = onShare,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            MoreMenu(listOf(MenuAction(stringResource(R.string.delete)) { confirmDelete = true }))
        },
    )
    Gap(24.dp)
}

/** Another collection, under the leading one. Tapping it brings it to the top. */
@Composable
internal fun CollectionRow(collection: CollectionUi, onOpen: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = QuietFocus.Row,
                onClick = onOpen,
            )
            .padding(vertical = 9.dp.withText()),
    ) {
        Text(
            text = collection.name,
            style = MaterialTheme.typography.bodySmall,
            color = LocalHuedTextMuted.current,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Gap(6.dp)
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
