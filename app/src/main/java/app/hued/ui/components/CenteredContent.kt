package app.hued.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** The widest a screen's content grows. Past this, tablets and unfolded phones get side margins. */
val ContentMaxWidth = 600.dp

/**
 * Keeps a screen to a readable column in the middle of a wide display. Without it a palette strip
 * on a tablet is a metre-wide banner and every line of text runs edge to edge.
 */
@Composable
fun CenteredContent(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxHeight()) { content() }
    }
}
