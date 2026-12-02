package org.transdroid.ui.torrents

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LatestOnlyTest {

    @Test
    fun aSlowOlderRefreshIsDroppedAfterANewerOneLands() {
        val order = LatestOnly()
        val poll = order.start()
        val afterAction = order.start()
        assertTrue(order.tryApply(afterAction))
        assertFalse(order.tryApply(poll))
    }

    @Test
    fun refreshesThatFinishInOrderAreAllApplied() {
        val order = LatestOnly()
        val first = order.start()
        val second = order.start()
        assertTrue(order.tryApply(first))
        assertTrue(order.tryApply(second))
    }

    @Test
    fun aRefreshIsAppliedOnlyOnce() {
        val order = LatestOnly()
        val only = order.start()
        assertTrue(order.tryApply(only))
        assertFalse(order.tryApply(only))
    }
}
