package app.hued.ui

import app.hued.data.local.entity.ProcessingCheckpointEntity
import app.hued.data.model.ProcessingState
import app.hued.processing.ProcessingProgress
import app.hued.ui.main.resolveProcessingState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ProcessingStateTest {

    private fun checkpoint(complete: Boolean, currentYearDone: Boolean, processed: Int = 3, found: Int = 10) =
        ProcessingCheckpointEntity(
            lastMediaStoreId = 0,
            lastTimestamp = 0,
            totalProcessed = processed,
            totalFound = found,
            isComplete = complete,
            currentYearDone = currentYearDone,
        )

    @Test
    fun `right after a re-read is confirmed the app shows it has started`() {
        // Everything was cleared, so there is no checkpoint; only the request is known.
        val requested = ProcessingState.InitialProcessing(0, 0)
        assertEquals(requested, resolveProcessingState(progress = null, checkpoint = null, requested = requested))
    }

    @Test
    fun `progress comes from the checkpoint once the service is writing one`() {
        assertEquals(
            ProcessingState.InitialProcessing(totalFound = 10, totalProcessed = 3),
            resolveProcessingState(null, checkpoint(complete = false, currentYearDone = false), ProcessingState.Ready),
        )
        assertEquals(
            ProcessingState.UpdatingHistory(totalFound = 10, totalProcessed = 3),
            resolveProcessingState(null, checkpoint(complete = false, currentYearDone = true), ProcessingState.Ready),
        )
    }

    @Test
    fun `a finished run ends the wait even though a re-read was requested`() {
        assertEquals(
            ProcessingState.Ready,
            resolveProcessingState(
                null,
                checkpoint(complete = true, currentYearDone = true, processed = 0, found = 0),
                requested = ProcessingState.InitialProcessing(0, 0),
            ),
        )
    }

    @Test
    fun `a run in flight is shown even when the checkpoint says finished`() {
        // New photos are read into palettes that already exist: the checkpoint stays finished.
        assertEquals(
            ProcessingState.Updating(totalFound = 10, totalProcessed = 4),
            resolveProcessingState(
                ProcessingProgress(ProcessingProgress.Phase.CATCHING_UP, done = 4, total = 10),
                checkpoint(complete = true, currentYearDone = true),
                requested = ProcessingState.Ready,
            ),
        )
    }
}
