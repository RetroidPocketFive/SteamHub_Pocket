package com.streamhub.pocket.downloads.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectHttpProtocolTest {
    @Test
    fun acceptsContentRangeStartingAtRequestedOffset() {
        assertTrue(DirectHttpProtocol.contentRangeStartsAt("bytes 1024-2047/4096", 1024))
    }

    @Test
    fun rejectsContentRangeStartingAtDifferentOffset() {
        assertFalse(DirectHttpProtocol.contentRangeStartsAt("bytes 0-1023/4096", 1024))
    }

    @Test
    fun rejectsMalformedOrUnknownContentRange() {
        assertFalse(DirectHttpProtocol.contentRangeStartsAt(null, 0))
        assertFalse(DirectHttpProtocol.contentRangeStartsAt("bytes */4096", 1024))
        assertFalse(DirectHttpProtocol.contentRangeStartsAt("bytes 1024-x/4096", 1024))
    }

    @Test
    fun acceptsUnknownTotalWhenRangeBoundsAreValid() {
        assertTrue(DirectHttpProtocol.contentRangeStartsAt("bytes 10-19/*", 10))
    }
}
