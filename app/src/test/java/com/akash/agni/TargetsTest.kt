package com.akash.agni

import com.akash.agni.data.Settings
import com.akash.agni.domain.Targets
import org.junit.Assert.assertEquals
import org.junit.Test

class TargetsTest {

    private val s = Settings(heightCm = 170.0, age = 30, male = true, activity = 1.2, deficit = 500, startDay = 0)

    @Test
    fun restingBurnIsMifflinStJeor() {
        assertEquals(1717.5, Targets.bmr(s, 80.0), 1e-9)
        assertEquals(1551.5, Targets.bmr(s.copy(male = false), 80.0), 1e-9)
    }

    @Test
    fun targetIsMaintenanceMinusDeficitToTheNearestTen() {
        assertEquals(2061, Targets.maintenance(s, 80.0))
        assertEquals(1560, Targets.dailyKcal(s, 80.0))
    }

    @Test
    fun calculatedTargetNeverGoesBelowTheFloor() {
        assertEquals(1500, Targets.dailyKcal(s.copy(deficit = 1500), 80.0))
        assertEquals(1200, Targets.dailyKcal(s.copy(male = false, deficit = 1500), 80.0))
    }

    @Test
    fun aFixedTargetReplacesTheCalculatedOne() {
        assertEquals(1850, Targets.dailyKcal(s.copy(targetOverride = 1850), 80.0))
    }

    @Test
    fun aFixedTargetDoesNotGoBelowTheFloor() {
        assertEquals(1500, Targets.dailyKcal(s.copy(targetOverride = 180), 80.0))
        assertEquals(1200, Targets.dailyKcal(s.copy(male = false, targetOverride = 180), 80.0))
        assertEquals(1500, Targets.dailyKcal(s.copy(targetOverride = 1500), 80.0))
    }
}
