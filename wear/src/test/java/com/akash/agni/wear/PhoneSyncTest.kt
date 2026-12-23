package com.akash.agni.wear

import com.akash.agni.sync.WatchPlan
import com.akash.agni.sync.WearCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** PhoneSync keeps the newest plan for the whole process, so each plan here is sent later than the last. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PhoneSyncTest {

    private val today = LocalDate.now().toEpochDay()

    private fun offer(planValue: String, sentAt: Long = next()) =
        PhoneSync.offer(WearCodec.encode(WatchPlan(today, planValue, "LB", false, emptyMap(), sentAt)))

    private fun sameDay() = assumeTrue(LocalDate.now().toEpochDay() == today)

    @Test
    fun followsThePlanFromThePhone() {
        offer("activity:Badminton")
        sameDay()
        assertEquals("Badminton", PhoneSync.todayWorkout()?.title)
    }

    @Test
    fun anOlderPlanDoesNotReplaceANewerOne() {
        val newer = next()
        offer("full_body", newer)
        offer("upper_cond", newer - 1)
        sameDay()
        assertEquals("full_body", PhoneSync.todayWorkout()?.id)
    }

    @Ignore("Plan item 2.9")
    @Test
    fun aDayChangedToRestShowsRest() {
        offer("rest")
        sameDay()
        // On a day that is normally a rest day this would pass anyway; the other six days prove the rule.
        assertNull(PhoneSync.todayWorkout())
    }

    private companion object {
        private var clock = 0L
        fun next(): Long = ++clock * 10
    }
}
