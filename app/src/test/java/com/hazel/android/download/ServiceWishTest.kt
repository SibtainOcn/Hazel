package com.hazel.android.download

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceWishTest {

    @Test
    fun runningServiceIsStoppedDirectlyAndPendingStartStopsItself() {
        val wish = ServiceWish()
        wish.start { true }
        wish.created()
        assertTrue(wish.arrived())
        assertTrue(wish.stop())
        assertTrue(wish.destroyed())

        wish.start { true }
        assertFalse(wish.stop())
        wish.created()
        assertFalse(wish.arrived())

        wish.start { true }
        wish.start { true }
        assertTrue(wish.arrived())
        assertFalse(wish.stop())
        assertFalse(wish.arrived())
        assertTrue(wish.stop())
    }
}
