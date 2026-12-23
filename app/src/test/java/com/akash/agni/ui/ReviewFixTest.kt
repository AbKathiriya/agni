package com.akash.agni.ui

import com.akash.agni.data.StartWeight
import com.akash.agni.data.WeightUnit
import com.akash.agni.domain.startHint
import com.akash.agni.figure.ExercisePoses
import com.akash.agni.ui.guide.bodyPoint
import com.akash.agni.ui.you.sleepToSave
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Small rules that came out of the review of the screens. */
class ReviewFixTest {
    @Test
    fun theFirstTimeHintRoundsDownInBothUnits() {
        val start = StartWeight(15, 25, false)
        assertEquals("First time. Try 15 to 25 lb. Go heavier if it is easy.", startHint(start, WeightUnit.LB))
        assertEquals("First time. Try 5 to 10 kg. Go heavier if it is easy.", startHint(start, WeightUnit.KG))
    }

    @Test
    fun aSleepValueThatIsNoTimeKeepsTheSavedOne() {
        assertEquals(7.5, sleepToSave("75", 7.5))
        assertEquals(6.0, sleepToSave("6", 7.5))
        assertNull(sleepToSave("", 7.5))
        assertNull(sleepToSave("30", null))
    }

    @Test
    fun aCuePointsAtTheFirstBodyPartItNames() {
        val pose = ExercisePoses.motion("goblet_squat")!!.pose(1f)
        assertEquals(pose.kn, bodyPoint("Knees go the same way as your toes", pose))
        assertEquals(pose.ha, bodyPoint("Hold the dumbbell at your chest", pose))
        assertEquals(pose.an, bodyPoint("Heels stay flat", pose))
        assertNull(bodyPoint("Breathe out", pose))
    }
}
