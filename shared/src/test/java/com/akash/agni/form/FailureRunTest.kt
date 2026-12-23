package com.akash.agni.form

import org.junit.Assert.assertEquals
import org.junit.Test

class FailureRunTest {
    @Test fun reportsOnceAfterTwentyInARowAndAReadableFrameStartsOver() {
        val run = FailureRun()
        assertEquals(0, (1..19).count { run.add(false) })
        run.add(true)
        assertEquals(0, (1..19).count { run.add(false) })
        assertEquals(true, run.add(false))
        assertEquals(0, (1..50).count { run.add(false) })
    }
}
