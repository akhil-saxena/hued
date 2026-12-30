package app.hued.ui.components

import app.hued.ui.theme.LocalHuedRaised
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.layout.widthIn
import app.hued.ui.components.HuedSwitch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.hued.ui.theme.HuedRadius
import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.LocalHuedTextMuted

/** The quiet label that opens a group of rows or a block of content. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = LocalHuedTextFaint.current) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        // A screen reader can jump from one section to the next.
        modifier = modifier.semantics { heading() },
    )
}

/** A section label followed by the standard gap, for a block of content rather than rows. */
@Composable
fun SectionHeading(text: String, color: Color = LocalHuedTextFaint.current) {
    SectionLabel(text, color = color)
    Gap(HuedSpacing.labelGap)
}

/** The hairline between groups. */
@Composable
fun SectionDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.5.dp,
        color = LocalHuedTextMuted.current.copy(alpha = 0.18f),
    )
}

/**
 * A setting: its name and an optional one-line explanation on the left, its control on the right.
 * Every row in the app that sets something is this one, so they share a height and a rhythm.
 */
@Composable
fun SettingRow(
    title: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    control: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = HuedSpacing.rowMinHeight)
            .padding(vertical = HuedSpacing.rowPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
            if (hint != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(hint, style = MaterialTheme.typography.labelSmall, color = LocalHuedTextFaint.current)
            }
        }
        control()
    }
}

/** A setting that is simply on or off: the whole row is the switch. */
@Composable
fun SwitchRow(title: String, checked: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
    SettingRow(
        title = title,
        hint = hint,
        modifier = Modifier.toggleable(
            value = checked,
            role = Role.Switch,
            interactionSource = remember { MutableInteractionSource() },
            indication = QuietFocus.Row,
            onValueChange = onChange,
        ),
    ) {
        HuedSwitch(checked = checked)
    }
}

/** A setting whose current value is shown on the right; tapping the row changes it. */
@Composable
fun ValueRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
) {
    SettingRow(
        title = title,
        hint = hint,
        modifier = modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = QuietFocus.Row,
            role = Role.Button,
            onClick = onClick,
        ),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = LocalHuedTextMuted.current,
            textAlign = TextAlign.End,
            // A long value, or a large font, wraps here instead of squeezing the row's name out.
            modifier = Modifier.widthIn(max = 208.dp),
        )
        Text(
            text = "\u203A",
            style = MaterialTheme.typography.bodyMedium,
            color = LocalHuedTextFaint.current,
            modifier = Modifier
                .padding(start = 8.dp)
                .clearAndSetSemantics { },
        )
    }
}

/**
 * A setting with a few named choices. The row shows the current one; tapping it opens a short menu
 * in place, so a small choice never costs a screen or a dialog.
 */
@Composable
fun ChoiceRow(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        ValueRow(
            title = title,
            value = options.getOrElse(selectedIndex) { "" },
            hint = hint,
            onClick = { open = true },
        )
        // Anchored to the value, at the end of the row.
        Box(modifier = Modifier.align(Alignment.CenterEnd)) {
            DropdownMenu(
                expanded = open,
                onDismissRequest = { open = false },
                shape = RoundedCornerShape(HuedRadius.medium),
                containerColor = LocalHuedRaised.current,
                border = BorderStroke(0.75.dp, LocalHuedTextMuted.current.copy(alpha = 0.3f)),
                shadowElevation = 2.dp,
            ) {
                options.forEachIndexed { index, option ->
                    val selected = index == selectedIndex
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = option,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (selected) MaterialTheme.colorScheme.onBackground else LocalHuedTextMuted.current,
                            )
                        },
                        trailingIcon = {
                            if (selected) {
                                Text(
                                    "\u2713",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        },
                        onClick = {
                            open = false
                            onSelect(index)
                        },
                        modifier = Modifier.semantics { this.selected = selected },
                    )
                }
            }
        }
    }
}

/**
 * One item in a list where each can be in or out: a ring that fills in, the name, and a count.
 * Something that is out stays readable — struck through, not faded away.
 */
@Composable
fun CheckRow(
    label: String,
    detail: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    checkedDescription: String,
    uncheckedDescription: String,
    modifier: Modifier = Modifier,
) {
    val ink = MaterialTheme.colorScheme.onBackground
    val faint = LocalHuedTextFaint.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                interactionSource = remember { MutableInteractionSource() },
                indication = QuietFocus.Row,
            ) { onToggle(it) }
            .semantics { stateDescription = if (checked) checkedDescription else uncheckedDescription }
            .heightIn(min = HuedSpacing.rowMinHeight)
            .padding(vertical = HuedSpacing.rowPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(1.dp, if (checked) ink else faint, CircleShape)
                .clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Text("\u2713", style = MaterialTheme.typography.labelSmall.merge(CenteredLabel), color = ink)
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (checked) ink else faint,
            textDecoration = if (checked) null else TextDecoration.LineThrough,
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp, end = 12.dp),
        )
        Text(text = detail, style = MaterialTheme.typography.labelSmall, color = faint)
    }
}
