package app.hued.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** From this font size on, words and buttons no longer share a line. */
private const val STACK_FROM = 1.5f

/**
 * A line or two about a palette, with what can be done with it at the right. With the phone's text
 * set large the actions go underneath, so that neither is squeezed.
 *
 * [actions] usually end in a [MoreMenu] ([endInMenu]), whose dots are lined up with the edge of the palette above.
 */
@Composable
fun LineWithActions(
    modifier: Modifier = Modifier,
    endInMenu: Boolean = true,
    words: @Composable ColumnScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    if (LocalDensity.current.fontScale >= STACK_FROM) {
        Column(modifier = modifier.fillMaxWidth()) {
            words()
            Gap(4.dp)
            Row(verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    } else {
        Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp), content = words)
            Row(
                modifier = Modifier.offset(x = if (endInMenu) 14.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
    }
}
