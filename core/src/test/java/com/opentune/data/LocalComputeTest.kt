package com.opentune.data

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalComputeTest {
    @Test fun localScansRunOneAtATime() = runBlocking {
        val active = AtomicInteger(0)
        val mostAtOnce = AtomicInteger(0)
        (0 until 12).map {
            async(LocalCompute.lane) {
                val now = active.incrementAndGet()
                mostAtOnce.accumulateAndGet(now) { a, b -> maxOf(a, b) }
                // A busy scan, like DailyMixes.build: it does not suspend, so no second task can
                // start on the lane until this one is done.
                Thread.sleep(5)
                active.decrementAndGet()
            }
        }.awaitAll()
        assertEquals("daylist, mixes and smart downloads must never fan out over every core", 1, mostAtOnce.get())
    }
}
