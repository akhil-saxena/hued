package app.hued.processing

/** How much of the gallery a processing run has to deal with. Ordered: a later one covers more. */
enum class ProcessingMode {
    /** Read only the photos that are new since the last run. */
    INCREMENTAL,

    /**
     * What may be read has changed (a folder added, removed or left out, another access level):
     * also drop the photos that are no longer in it. Still only reads what has not been read.
     */
    SYNC,

    /** Throw away everything that was read and start over, so changed settings take effect. */
    FRESH,
}

/**
 * Decides what the processing service does with each request to start. Only one run happens at a
 * time; requests that arrive meanwhile are merged into one follow-up run of the strongest mode
 * asked for. A request stronger than "read what is new" also cuts the current run short, because
 * its results are about to be replaced anyway.
 *
 * Kept free of Android classes so the rules can be unit tested.
 */
class ProcessingQueue {

    enum class Decision {
        /** Nothing was running: the caller starts the run loop. */
        START,

        /** A run is in flight and will be followed by another. */
        QUEUED,

        /** A run is in flight and should be cancelled now; the loop then picks up the new mode. */
        RESTART,
    }

    sealed interface Next {
        data class Run(val mode: ProcessingMode) : Next

        /** Nothing left to do. [lastStartId] is the newest start request seen, for stopSelf(). */
        data class Idle(val lastStartId: Int) : Next
    }

    private var pending: ProcessingMode? = null
    private var active = false
    private var lastStartId = 0

    @Synchronized
    fun request(mode: ProcessingMode, startId: Int): Decision {
        lastStartId = startId
        pending = maxOf(pending ?: mode, mode)
        return when {
            !active -> {
                active = true
                Decision.START
            }
            mode > ProcessingMode.INCREMENTAL -> Decision.RESTART
            else -> Decision.QUEUED
        }
    }

    /** Called by the run loop before each run. Going idle and reading the start id are one step. */
    @Synchronized
    fun next(): Next {
        val mode = pending
        pending = null
        return if (mode == null) {
            active = false
            Next.Idle(lastStartId)
        } else {
            Next.Run(mode)
        }
    }
}
