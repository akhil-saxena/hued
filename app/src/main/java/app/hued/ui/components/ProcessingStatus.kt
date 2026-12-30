package app.hued.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.hued.R
import app.hued.data.model.ProcessingState
import app.hued.ui.theme.LocalHuedTextMuted

/**
 * One quiet line, and a thin bar, saying that photos are being read and how far along it is.
 * Draws nothing when nothing is happening, so it can sit at the top of any screen.
 */
@Composable
fun ProcessingStatus(state: ProcessingState, modifier: Modifier = Modifier) {
    val (label, done, total) = when (state) {
        is ProcessingState.Ready -> return
        is ProcessingState.Updating ->
            Triple(stringResource(R.string.refreshing_palette), state.totalProcessed, state.totalFound)
        is ProcessingState.UpdatingHistory ->
            Triple(stringResource(R.string.processing_earlier), state.totalProcessed, state.totalFound)
        is ProcessingState.InitialProcessing ->
            Triple(stringResource(R.string.processing_notification), state.totalProcessed, state.totalFound)
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = if (total > 0) {
                stringResource(R.string.status_with_count, label, stringResource(R.string.count_of_total, done, total))
            } else {
                label
            },
            style = MaterialTheme.typography.labelSmall,
            color = LocalHuedTextMuted.current,
        )
        Spacer(modifier = Modifier.height(6.dp))
        val track = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.1f)
        val bar = MaterialTheme.colorScheme.onBackground
        if (total > 0) {
            LinearProgressIndicator(
                progress = { (done.toFloat() / total).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = bar,
                trackColor = track,
                drawStopIndicator = {},
            )
        } else {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = bar,
                trackColor = track,
            )
        }
    }
}
