package app.hued.data.model

sealed interface ProcessingState {
    data class InitialProcessing(
        val totalFound: Int,
        val totalProcessed: Int,
    ) : ProcessingState

    data object Ready : ProcessingState

    /** Palettes exist; new or changed photos are being read into them. */
    data class Updating(
        val totalFound: Int,
        val totalProcessed: Int,
    ) : ProcessingState

    data class UpdatingHistory(
        val totalFound: Int,
        val totalProcessed: Int,
    ) : ProcessingState
}
