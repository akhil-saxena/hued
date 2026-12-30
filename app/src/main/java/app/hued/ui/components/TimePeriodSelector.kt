package app.hued.ui.components

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.hued.ui.main.HomeTab
import app.hued.ui.main.HomeTabs
import app.hued.ui.theme.HuedTheme
import app.hued.ui.theme.LocalHuedTextMuted

/**
 * The tabs across the top of home, side by side and upright. The chosen one is in primary ink
 * with a line under it; the others are muted. When they do not fit — four tabs at a very large
 * font size — the row scrolls sideways rather than cutting a word off.
 */
@Composable
fun TimePeriodSelector(
    tabs: List<HomeTab>,
    selected: HomeTab,
    onSelect: (HomeTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = MaterialTheme.colorScheme.onBackground
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        tabs.forEach { tab ->
            val isSelected = tab == selected
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 48.dp)
                    .selectable(
                        selected = isSelected,
                        role = Role.Tab,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelect(tab) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(tab.labelRes),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) ink else LocalHuedTextMuted.current,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .padding(vertical = 6.dp)
                        .drawBehind {
                            if (isSelected) {
                                // The mark of the chosen tab: a hairline under its word.
                                val y = size.height + 4.dp.toPx()
                                drawLine(ink, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                            }
                        },
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF8F7F5)
@Composable
private fun TimePeriodSelectorPreview() {
    HuedTheme {
        TimePeriodSelector(tabs = HomeTabs.shown(1), selected = HomeTab.MONTH, onSelect = {})
    }
}
