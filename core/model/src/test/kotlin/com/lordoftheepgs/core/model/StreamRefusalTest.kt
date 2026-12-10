package com.lordoftheepgs.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StreamRefusalTest {
    @Test fun connectionLimitStatuses() {
        for (s in listOf(405, 458, 509, 429)) {
            assertTrue(StreamRefusal.isConnectionLimit(s))
            assertEquals(StreamRefusal.CONNECTION_LIMIT, StreamRefusal.message(s))
        }
        assertFalse(StreamRefusal.isConnectionLimit(null))
        assertFalse(StreamRefusal.isConnectionLimit(500))
    }

    @Test fun otherStatuses() {
        assertNull(StreamRefusal.message(null))
        assertNull(StreamRefusal.message(302))
        assertTrue(StreamRefusal.message(403)!!.contains("refused"))
        assertTrue(StreamRefusal.message(503)!!.contains("server"))
    }
}
