package app.hued.ui.main

import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.hued.ui.theme.HuedRadius
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.hued.R
import app.hued.data.model.PhotoAccess
import app.hued.data.model.TimePeriod
import app.hued.ui.components.PaletteStrip
import app.hued.ui.components.PillButton
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.LocalHuedTextMuted

// How a week, a month or a year is drawn on home: the hero, "a year ago", and earlier rows.

@Composable
internal fun Hero(
    palette: PeriodPaletteUi,
    state: MainUiState,
    onOpenColor: (index: Int) -> Unit,
    onShare: () -> Unit,
    onName: () -> Unit,
    onCollect: (() -> Unit)?,
) {
    // Only claim "this week/month/year" when the hero palette actually covers the live period.
    // Otherwise the newest data is older, so say "most recent" instead.
    val periodWord = if (palette.isCurrentPeriod) {
        when (state.activePeriod) {
            TimePeriod.WEEK -> stringResource(R.string.this_week)
            TimePeriod.MONTH -> stringResource(R.string.this_month)
            TimePeriod.YEAR -> stringResource(R.string.this_year)
        }
    } else {
        stringResource(R.string.most_recent)
    }
    val eyebrow = if (palette.photoCount > 0) {
        stringResource(
            R.string.eyebrow_with_count,
            periodWord,
            pluralStringResource(R.plurals.images_count, palette.photoCount, palette.photoCount),
        )
    } else {
        periodWord
    }

    // At large font sizes the streak drops to its own line instead of running into the count.
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = eyebrow,
            style = MaterialTheme.typography.labelSmall,
            color = LocalHuedTextMuted.current,
            modifier = Modifier.padding(end = 12.dp),
        )
        if (state.streakWeeks >= 1 && state.activePeriod == TimePeriod.WEEK) {
            Text(
                text = if (state.streakWeeks == 1) {
                    stringResource(R.string.streak_one_week)
                } else {
                    pluralStringResource(R.plurals.streak_weeks, state.streakWeeks, state.streakWeeks)
                },
                style = MaterialTheme.typography.labelSmall,
                color = LocalHuedTextFaint.current,
            )
        }
    }
    Spacer(modifier = Modifier.height(10.dp))

    // The palette is the screen: a tall strip whose bands name themselves. Tap a band for that
    // colour and its photos; press and hold to copy the whole palette.
    val context = LocalContext.current
    val copied = stringResource(R.string.copied_palette)
    PaletteStrip(
        colors = palette.colors,
        height = 248.dp,
        cornerRadius = HuedRadius.medium,
        colorNames = palette.colorNames,
        colorWeights = palette.colorWeights,
        useWeightedBands = state.useWeightedBands,
        bandLabels = palette.colorNames,
        onBandClick = onOpenColor,
        onBandClickLabel = stringResource(R.string.cd_open_color),
        onLongClick = {
            copyToClipboard(
                context,
                PaletteMath.asText(palette.periodLabel, palette.colorNames, palette.hexCodes),
                copied,
            )
        },
        onLongClickLabel = stringResource(R.string.cd_copy_palette),
    )
    Spacer(modifier = Modifier.height(18.dp))

    // The title is the name when the period has one, with its dates in small under it.
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = palette.title,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        QuietAction(stringResource(if (palette.name == null) R.string.name else R.string.rename), onName)
    }
    if (palette.name != null) {
        Text(
            text = palette.periodLabel,
            style = MaterialTheme.typography.labelSmall,
            color = LocalHuedTextMuted.current,
        )
    }
    Spacer(modifier = Modifier.height(4.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = palette.poeticDescription,
                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                color = LocalHuedTextMuted.current,
            )
            // One quiet line at most: the delight observation, or a caveat about the data.
            val note = when {
                state.delightMessage != null -> state.delightMessage
                palette.photoCount in 1..4 -> stringResource(R.string.few_photos_note)
                state.photoAccess == PhotoAccess.SELECTED -> stringResource(R.string.partial_access_note)
                else -> null
            }
            if (note != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = note,
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalHuedTextFaint.current,
                )
            }
        }
        PillButton(
            text = stringResource(R.string.share),
            onClick = onShare,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 16.dp),
        )
    }
    if (onCollect != null) {
        // These dates, kept under a name of their own: a trip week becomes a collection.
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            QuietAction(stringResource(R.string.save_as_collection), onCollect)
        }
        Spacer(modifier = Modifier.height(16.dp))
    } else {
        Spacer(modifier = Modifier.height(36.dp))
    }
}

/**
 * The same week or month a year back. Closed it is a slim strip with one line on how the mood has
 * moved; a tap opens it into a labelled strip like the hero.
 */
@Composable
internal fun YearAgo(
    then: PeriodPaletteUi,
    now: PeriodPaletteUi?,
    period: TimePeriod,
    isOpen: Boolean,
    onToggle: () -> Unit,
    onOpenColor: (index: Int) -> Unit,
) {
    val stripHeight by animateDpAsState(if (isOpen) 168.dp else 32.dp, tween(280), label = "yearAgo")
    val periodWord = stringResource(
        when (period) {
            TimePeriod.WEEK -> R.string.period_week
            TimePeriod.MONTH -> R.string.period_month
            TimePeriod.YEAR -> R.string.period_year
        },
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggle,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.year_ago, periodWord),
                style = MaterialTheme.typography.labelMedium,
                color = LocalHuedTextFaint.current,
            )
            Text(
                text = then.periodLabel,
                style = MaterialTheme.typography.labelSmall,
                color = LocalHuedTextFaint.current,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        PaletteStrip(
            colors = then.colors,
            height = stripHeight,
            labelHeight = 168.dp,
            colorNames = then.colorNames,
            cornerRadius = HuedRadius.small,
            bandLabels = if (isOpen) then.colorNames else emptyList(),
            onBandClick = if (isOpen) onOpenColor else null,
            onBandClickLabel = stringResource(R.string.cd_open_color),
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (now != null) {
            val comparison = when (PaletteMath.compare(now.colors, then.colors)) {
                Comparison.WARMER -> R.string.compare_warmer
                Comparison.COOLER -> R.string.compare_cooler
                Comparison.BRIGHTER -> R.string.compare_brighter
                Comparison.SOFTER -> R.string.compare_softer
                Comparison.SIMILAR -> R.string.compare_similar
            }
            Text(
                text = stringResource(comparison, periodWord),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        if (then.poeticDescription.isNotBlank()) {
            Text(
                text = then.poeticDescription,
                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                color = LocalHuedTextMuted.current,
            )
        }
        Spacer(modifier = Modifier.height(28.dp))
    }
}

@Composable
internal fun HistoryRow(
    palette: PeriodPaletteUi,
    isExpanded: Boolean,
    useWeightedBands: Boolean,
    onToggle: () -> Unit,
    onOpenColor: (index: Int) -> Unit,
    onShare: () -> Unit,
    onName: () -> Unit,
    onCollect: (() -> Unit)?,
) {
    val stripHeight by animateDpAsState(if (isExpanded) 168.dp else 32.dp, tween(280), label = "strip")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggle,
            )
            .padding(vertical = 9.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = palette.name?.let { stringResource(R.string.eyebrow_with_count, it, palette.periodLabel) }
                    ?: palette.periodLabel,
                style = MaterialTheme.typography.bodySmall,
                color = if (isExpanded) MaterialTheme.colorScheme.onBackground else LocalHuedTextMuted.current,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            if (palette.photoCount > 0) {
                Text(
                    text = pluralStringResource(R.plurals.images_count, palette.photoCount, palette.photoCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalHuedTextFaint.current,
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        PaletteStrip(
            colors = palette.colors,
            height = stripHeight,
            labelHeight = 168.dp,
            colorNames = palette.colorNames,
            colorWeights = palette.colorWeights,
            useWeightedBands = useWeightedBands && isExpanded,
            cornerRadius = HuedRadius.small,
            // Opening a row turns it into a small version of the hero.
            bandLabels = if (isExpanded) palette.colorNames else emptyList(),
            // Closed, a tap anywhere opens the row; open, each band is its own button.
            onBandClick = if (isExpanded) onOpenColor else null,
            onBandClickLabel = stringResource(R.string.cd_open_color),
        )

        // Closed, the row still says something: the palette's line, in one quiet line.
        if (!isExpanded && palette.poeticDescription.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = palette.poeticDescription,
                style = MaterialTheme.typography.labelSmall,
                color = LocalHuedTextFaint.current,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(tween(280)) + fadeIn(tween(280, delayMillis = 80)),
            exit = shrinkVertically(tween(220)) + fadeOut(tween(160)),
        ) {
            // The line, then the row's actions on a line of their own so none is squeezed.
            Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp)) {
                Text(
                    text = palette.poeticDescription,
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = LocalHuedTextMuted.current,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onCollect != null) QuietAction(stringResource(R.string.save_as_collection), onCollect)
                    QuietAction(stringResource(if (palette.name == null) R.string.name else R.string.rename), onName)
                    PillButton(
                        text = stringResource(R.string.share),
                        onClick = onShare,
                        color = LocalHuedTextMuted.current,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        }
    }
}
