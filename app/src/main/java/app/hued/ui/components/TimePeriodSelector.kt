package app.hued.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.annotation.StringRes
import app.hued.R
import app.hued.data.model.TimePeriod
import app.hued.ui.theme.HuedTheme
import app.hued.ui.theme.LocalHuedTextMuted

@StringRes
private fun TimePeriod.labelRes(): Int = when (this) {
    TimePeriod.WEEK -> R.string.period_week
    TimePeriod.MONTH -> R.string.period_month
    TimePeriod.SEASON -> R.string.period_season
    TimePeriod.YEAR -> R.string.period_year
}

@Composable
fun TimePeriodSelector(
    selected: TimePeriod,
    onSelect: (TimePeriod) -> Unit,
    modifier: Modifier = Modifier,
) {
    val periods = TimePeriod.entries
    // Enum names are identifiers, not copy: period.name.lowercase() rendered "week"/"month"/"year"
    // untranslated (and via the default locale) even though the strings already exist.
    val selectedLabel = stringResource(selected.labelRes())
    val selectorDescription = stringResource(R.string.cd_time_period_selected, selectedLabel)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = selectorDescription },
    ) {
        // Tab labels row — at least 56dp so the line never shifts, taller when the system font
        // size is large enough that an upright label needs the room.
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            periods.forEach { period ->
                val isSelected = period == selected

                if (isSelected) {
                    // Selected: horizontal label + underline, takes remaining space
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .pointerInput(period) { detectTapGestures { onSelect(period) } },
                    ) {
                        Text(
                            text = stringResource(period.labelRes()),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(MaterialTheme.colorScheme.onBackground),
                        )
                    }
                } else {
                    // Non-selected: vertical label, intrinsic width
                    // The rotated word is only ~16dp wide; pad it out to a 48dp column so it is
                    // as easy to hit as any other control.
                    Box(
                        modifier = Modifier
                            .width(48.dp)
                            .heightIn(min = 56.dp)
                            .pointerInput(period) { detectTapGestures { onSelect(period) } }
                            .padding(bottom = 4.dp),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Text(
                            text = stringResource(period.labelRes()),
                            style = MaterialTheme.typography.labelMedium,
                            color = LocalHuedTextMuted.current,
                            maxLines = 1,
                            softWrap = false,
                            // Quieter than the chosen tab by colour alone. Fading it as well took
                            // it down to 2.4:1 on the canvas.
                            modifier = Modifier
                                .layout { measurable, constraints ->
                                    // Measured free of the 48dp column: upright, the word's
                                    // length runs along the height, so a longer or larger
                                    // label makes the row taller instead of being cut off.
                                    val placeable = measurable.measure(
                                        constraints.copy(
                                            minWidth = 0,
                                            maxWidth = Constraints.Infinity,
                                            minHeight = 0,
                                        ),
                                    )
                                    layout(placeable.height, placeable.width) {
                                        placeable.place(
                                            x = -(placeable.width - placeable.height) / 2,
                                            y = -(placeable.height - placeable.width) / 2,
                                        )
                                    }
                                }
                                .rotate(-90f),
                        )
                    }
                }
            }
        }

    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF8F7F5)
@Composable
private fun TimePeriodSelectorPreviewWeek() {
    HuedTheme {
        TimePeriodSelector(selected = TimePeriod.WEEK, onSelect = {})
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF8F7F5)
@Composable
private fun TimePeriodSelectorPreviewMonth() {
    HuedTheme {
        TimePeriodSelector(selected = TimePeriod.MONTH, onSelect = {})
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF8F7F5)
@Composable
private fun TimePeriodSelectorPreviewYear() {
    HuedTheme {
        TimePeriodSelector(selected = TimePeriod.YEAR, onSelect = {})
    }
}
