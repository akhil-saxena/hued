package app.hued.ui.main

import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.HuedRadius
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.hued.R
import app.hued.data.model.ProcessingState
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.LocalHuedTextMuted

// The screen shown while photos are read for the first time, or read again.

private val processingPalette = listOf(
    Color(0xFFCB6D51),
    Color(0xFF3B6B8A),
    Color(0xFF4A7C59),
    Color(0xFF7B6897),
    Color(0xFFC49540),
)

/**
 * The first read of the gallery. Progress is a palette strip that fills in left to right, so the
 * wait already looks like what the app is about to show.
 */
@Composable
internal fun FirstRunProcessing(processing: ProcessingState.InitialProcessing) {
    val target = if (processing.totalFound > 0) {
        (processing.totalProcessed.toFloat() / processing.totalFound).coerceIn(0f, 1f)
    } else {
        0f
    }
    val fraction by animateFloatAsState(target, tween(400), label = "progress")
    val canvas = MaterialTheme.colorScheme.background

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = HuedSpacing.screen),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(HuedRadius.medium))
                .drawWithContent {
                    // The whole strip, with the part not read yet veiled by the canvas colour.
                    drawContent()
                    drawRect(
                        color = canvas,
                        topLeft = Offset(size.width * fraction, 0f),
                        size = Size(size.width * (1f - fraction), size.height),
                        alpha = 0.82f,
                    )
                },
        ) {
            processingPalette.forEach { color ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(color),
                )
            }
        }
        Spacer(modifier = Modifier.height(28.dp))
        Text(
            text = stringResource(R.string.building_color_history),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (processing.totalFound > 0) {
                pluralStringResource(R.plurals.processing_progress, processing.totalFound, processing.totalProcessed, processing.totalFound)
            } else {
                stringResource(R.string.scanning_gallery)
            },
            style = MaterialTheme.typography.bodyLarge,
            color = LocalHuedTextMuted.current,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.processing_stays_on_device),
            style = MaterialTheme.typography.labelSmall,
            color = LocalHuedTextFaint.current,
        )
    }
}
