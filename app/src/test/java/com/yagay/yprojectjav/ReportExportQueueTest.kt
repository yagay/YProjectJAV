package com.yagay.yprojectjav

import org.junit.Assert.*
import org.junit.Test

class ReportExportQueueTest {
    @Test fun rejectsEmptyAndConcurrentRequests() {
        val queue=ReportExportQueue()
        assertFalse(queue.begin(" "))
        assertTrue(queue.begin("first"))
        assertFalse(queue.begin("second"))
        assertEquals("first",queue.takeForWrite())
        assertNull(queue.takeForWrite())
        assertFalse(queue.begin("third"))
        queue.finish()
        assertTrue(queue.begin("new"))
    }

    @Test fun cancellationDiscardsPendingContent() {
        val queue=ReportExportQueue()
        assertTrue(queue.begin("old"))
        queue.cancel()
        assertNull(queue.takeForWrite())
        assertTrue(queue.begin("fresh"))
        assertEquals("fresh",queue.takeForWrite())
    }
    @Test fun busyTracksPickerAndWriteLifecycle() {
        val queue=ReportExportQueue()
        assertFalse(queue.busy)
        assertTrue(queue.begin("report"))
        assertTrue(queue.busy)
        assertEquals("report",queue.takeForWrite())
        assertTrue(queue.busy)
        queue.finish()
        assertFalse(queue.busy)
        assertTrue(queue.begin("another"))
        queue.cancel()
        assertFalse(queue.busy)
    }
}
