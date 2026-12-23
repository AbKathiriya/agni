package com.akash.agni

import com.akash.agni.domain.Levels
import org.junit.Assert.assertEquals
import org.junit.Test

class LevelsTest {

    @Test
    fun levelsStartAtTheirThresholds() {
        assertEquals(listOf(0, 100, 300, 600, 1000, 1500), (1..6).map { Levels.start(it) })
        assertEquals(1, Levels.of(0).level)
        assertEquals(1, Levels.of(99).level)
        assertEquals(2, Levels.of(100).level)
        assertEquals(4, Levels.of(999).level)
        assertEquals(5, Levels.of(1000).level)
    }

    @Test
    fun progressIsMeasuredInsideTheLevel() {
        val l = Levels.of(200)
        assertEquals("Kindling", l.name)
        assertEquals(0.5f, l.progress, 1e-6f)
        assertEquals(100, l.toNext)
    }

    @Test
    fun namesStopAtTheLastOne() {
        assertEquals("Ascended", Levels.of(Levels.start(20)).name)
        assertEquals(20, Levels.of(Levels.start(20)).level)
    }
}
