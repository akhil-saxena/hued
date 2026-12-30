package app.hued.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.hued.R
import app.hued.ui.theme.HuedRadius
import app.hued.ui.theme.LocalHuedRaised
import app.hued.ui.theme.LocalHuedTextMuted

/** One thing in a [MoreMenu]. */
data class MenuAction(val label: String, val onClick: () -> Unit)

/** Three dots that open what is wanted now and then, so that it is not on the page all the time. */
@Composable
fun MoreMenu(actions: List<MenuAction>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val label = stringResource(R.string.more)
    val ink = LocalHuedTextMuted.current
    Box(modifier = modifier) {
        IconButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = label }) {
            Canvas(modifier = Modifier.size(20.dp)) {
                listOf(-6.dp, 0.dp, 6.dp).forEach { x ->
                    drawCircle(ink, radius = 1.6.dp.toPx(), center = Offset(center.x + x.toPx(), center.y))
                }
            }
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(HuedRadius.medium),
            containerColor = LocalHuedRaised.current,
            border = BorderStroke(0.75.dp, ink.copy(alpha = 0.3f)),
            shadowElevation = 2.dp,
        ) {
            actions.forEach { action ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = action.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    },
                    onClick = {
                        open = false
                        action.onClick()
                    },
                )
            }
        }
    }
}
