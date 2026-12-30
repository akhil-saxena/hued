package app.hued.processing

import app.hued.processing.ProcessingQueue.Decision
import app.hued.processing.ProcessingQueue.Next
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ProcessingQueueTest {

    @Test
    fun `the first request starts the loop and is the next run`() {
        val queue = ProcessingQueue()
        assertEquals(Decision.START, queue.request(ProcessingMode.INCREMENTAL, startId = 1))
        assertEquals(Next.Run(ProcessingMode.INCREMENTAL), queue.next())
        assertEquals(Next.Idle(lastStartId = 1), queue.next())
    }

    @Test
    fun `a re-read asked for while a run is in flight cuts it short and runs next`() {
        val queue = ProcessingQueue()
        queue.request(ProcessingMode.INCREMENTAL, startId = 1)
        queue.next() // the incremental run is now in flight

        assertEquals(Decision.RESTART, queue.request(ProcessingMode.FRESH, startId = 2))
        assertEquals(Next.Run(ProcessingMode.FRESH), queue.next())
        assertEquals(Next.Idle(lastStartId = 2), queue.next())
    }

    @Test
    fun `an ordinary request mid-run is queued, not a reason to restart`() {
        val queue = ProcessingQueue()
        queue.request(ProcessingMode.FRESH, startId = 1)
        queue.next()

        assertEquals(Decision.QUEUED, queue.request(ProcessingMode.INCREMENTAL, startId = 2))
        assertEquals(Next.Run(ProcessingMode.INCREMENTAL), queue.next())
    }

    @Test
    fun `requests that pile up become one run of the strongest mode`() {
        val queue = ProcessingQueue()
        queue.request(ProcessingMode.INCREMENTAL, startId = 1)
        queue.next()
        queue.request(ProcessingMode.FRESH, startId = 2)
        queue.request(ProcessingMode.INCREMENTAL, startId = 3)

        assertEquals(Next.Run(ProcessingMode.FRESH), queue.next())
        assertEquals(Next.Idle(lastStartId = 3), queue.next())
    }

    @Test
    fun `a request after going idle starts a new loop`() {
        val queue = ProcessingQueue()
        queue.request(ProcessingMode.INCREMENTAL, startId = 1)
        queue.next()
        queue.next() // idle

        assertEquals(Decision.START, queue.request(ProcessingMode.FRESH, startId = 2))
        assertEquals(Next.Run(ProcessingMode.FRESH), queue.next())
    }

    @Test
    fun `a change of what may be read also cuts the current run short`() {
        val queue = ProcessingQueue()
        queue.request(ProcessingMode.INCREMENTAL, startId = 1)
        queue.next()

        assertEquals(Decision.RESTART, queue.request(ProcessingMode.SYNC, startId = 2))
        assertEquals(Next.Run(ProcessingMode.SYNC), queue.next())
    }
}
