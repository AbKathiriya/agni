package com.akash.agni.ui.player

import com.akash.agni.coach.RepAim
import com.akash.agni.data.Guide
import com.akash.agni.data.Kind
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.player.Session
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.SetStart
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The rules behind the workout screens. Robolectric only for a real org.json. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PlayerRulesTest {

    private val guide = Guide.parse(
        listOf("src/main/assets/guide.json", "app/src/main/assets/guide.json").map(::File).first { it.exists() }.readText(),
    )
    private val kg20lb = WeightUnit.LB.toKg(20.0)

    private fun past(id: String, day: Long, reps: Int = 10, lb: Double = 20.0, set: Int = 1, seconds: Int = 0) =
        Past(id, day, set, reps, WeightUnit.LB.toKg(lb), seconds)

    private fun session(): Session =
        SessionEngine.start(Plan.lowerCore, "lower_core", 0) { SetStart(reps = 12, weightKg = kg20lb, warmupWeightKg = kg20lb / 2) }

    /** At the first real set of the goblet squat. */
    private fun atSquat(): Session {
        var s = SessionEngine.completeSet(session(), 300_000)
        s = SessionEngine.completeSet(s, 300_000)
        return SessionEngine.skipRest(s, 300_000)
    }

    private fun moment(s: Session, history: List<Past> = emptyList(), unit: WeightUnit = WeightUnit.LB, pain: Set<String> = emptySet()) =
        Moment(s, SessionEngine.secondsLeft(s, 300_000), 0, false, unit, history, RepAim.Coaching("Because.", 20), null, pain)

    @Test
    fun firstDayWeightIsRoundedDownToAWeightThatExists() {
        val squat = guide.exercises.getValue("goblet_squat")
        assertEquals("First day: try 15 to 25 lb.", firstDayWeight(squat, WeightUnit.LB))
        // 15 lb is 6.8 kg and 25 lb is 11.3 kg: never up to the next plate.
        assertEquals("First day: try 5 to 10 kg.", firstDayWeight(squat, WeightUnit.KG))
        assertEquals("First day: try 15 to 25 lb in each hand.", firstDayWeight(guide.exercises.getValue("db_rdl"), WeightUnit.LB))
        assertNull(firstDayWeight(guide.exercises.getValue("plank"), WeightUnit.LB))
    }

    @Test
    fun youLearnAnExerciseUntilYouDidItThreeTimes() {
        val twoDays = listOf(past("goblet_squat", 1), past("goblet_squat", 1, set = 2), past("goblet_squat", 3))
        assertTrue(needsLearn(twoDays, "goblet_squat"))
        assertTrue(!needsLearn(twoDays + past("goblet_squat", 5), "goblet_squat"))
    }

    @Test
    fun thePullThroughIsOfferedOnlyBeforeYouDidEither() {
        val rdl = guide.exercises.getValue("db_rdl")
        assertEquals("cable_pull_through", learnFirstFor(rdl, emptyList()))
        assertNull(learnFirstFor(rdl, listOf(past("cable_pull_through", 1))))
        assertNull(learnFirstFor(rdl, listOf(past("db_rdl", 1))))
    }

    @Test
    fun aRepSetShowsLastTimeAndTheStartingWeight() {
        val history = listOf(past("goblet_squat", 1, reps = 9, set = 1), past("goblet_squat", 1, reps = 11, set = 2))
        val ui = liveUi(moment(atSquat(), history), guide)
        assertEquals(LiveMode.REPS, ui.mode)
        assertEquals("Set 1 of 3. Last time you did 9.", ui.subtitle)
        assertEquals("20", ui.weight)
        assertEquals("pounds", ui.weightLabel)
        assertEquals("Because.", ui.coach)
    }

    @Test
    fun theFirstTimeShowsTheFirstDayWeight() {
        val ui = liveUi(moment(atSquat()), guide)
        // The coach's own first-time line names the weight, so it is not said twice.
        assertEquals("Because.", ui.coach)
        assertEquals("First day: try 15 to 25 lb.", liveUi(moment(atSquat()).copy(coaching = null), guide).coach)
        assertEquals(10, ui.target)
    }

    @Test
    fun theBigNumberAndTheCoachLineAgree() {
        val history = listOf(past("goblet_squat", 1, reps = 11, set = 1))
        val coaching = RepAim.Coaching("unused", 15, WeightUnit.LB.toKg(25.0), building = true)
        val ui = liveUi(moment(atSquat(), history).copy(coaching = coaching), guide)
        assertEquals(12, ui.target)
        assertEquals("You did 11. Try 12. At 15 on every set you go up to 25 lb.", ui.coach)
        // What is filled in stays last time's count, so that nothing is logged that you did not do.
        assertEquals(12, ui.reps)
    }

    @Test
    fun theWarmupSetSaysItDoesNotCount() {
        val s = SessionEngine.completeSet(session(), 300_000)
        assertEquals("Warm-up set. Light, it does not count.", liveUi(moment(s), guide).subtitle)
    }

    @Test
    fun aSetThatWasFarTooHeavyOffersOneStepDownOnce() {
        var s = SessionEngine.setReps(atSquat(), 5)
        s = SessionEngine.rateLast(SessionEngine.completeSet(s, 301_000), 0)
        val rest = restUi(moment(s), guide)
        assertEquals("Use 15 lb", rest.conclusion?.lighter)
        val lighter = SessionEngine.setWeight(s, WeightUnit.LB.toKg(15.0))
        assertNull(restUi(moment(lighter), guide).conclusion?.lighter)
    }

    @Test
    fun theRestNamesTheNextSetAndAsksForEffort() {
        val s = SessionEngine.completeSet(atSquat(), 301_000)
        val rest = restUi(moment(s), guide)
        assertTrue(rest.ask)
        assertNull(rest.conclusion)
        assertEquals("Set 2 of 3: aim for 10, 20 lb", rest.nextTitle)
        assertEquals("Start set 2", rest.startLabel)
    }

    @Test
    fun beforeANewExerciseTheRestSaysWhatToFetch() {
        var s = atSquat()
        repeat(3) { s = SessionEngine.skipRest(SessionEngine.completeSet(s, 301_000), 301_000) }
        s = SessionEngine.undoLastSet(s, 301_000)
        s = SessionEngine.completeSet(s, 302_000)
        val rest = restUi(moment(s), guide)
        assertEquals("Next: Romanian deadlift", rest.nextTitle)
        assertEquals("Take two 20 lb dumbbells.", rest.nextDetail)
    }

    @Test
    fun theIntervalCueMatchesThePart() {
        var s = SessionEngine.start(Plan.upperConditioning, "upper_cond", 0) { SetStart() }
        while (s.block.exerciseId != "bike_intervals") s = SessionEngine.skipExercise(s, 0)
        assertEquals("Push now", liveUi(moment(s).copy(hard = true), guide).cue)
        assertEquals("Easy, recover", liveUi(moment(s).copy(hard = false), guide).cue)
    }

    @Test
    fun aHurtKneeGetsASafeExerciseThatFitsTheBlock() {
        val knee = guide.pain.first { it.area == "knee" }
        val squat = Plan.lowerCore.blocks.first { it.exerciseId == "goblet_squat" }
        assertEquals("glute_bridge", safeExercise(knee, squat, knee.avoid.toSet()))
        // Nothing on the list is cardio, so a bike that hurts is skipped.
        assertNull(safeExercise(knee, Plan.lowerCore.blocks.first { it.kind == Kind.CARDIO }, knee.avoid.toSet()))
        val hurt = hurtUi(guide, "knee") { safeExercise(it, squat, emptySet()) }
        assertNotNull(hurt.chosen)
        assertTrue(hurt.emergency.contains("911"))
    }

    @Test
    fun aReportedAreaIsPointedOutOnItsExercises() {
        val ui = liveUi(moment(atSquat(), pain = setOf("knee")), guide)
        assertEquals("You reported knee pain. Skip this if it hurts.", ui.painNote)
    }

    @Test
    fun screenReadersHearOnlyTheMomentsThatMatter() {
        assertEquals("Rest", announcement(true, 48, 75, null, 0))
        assertEquals("10 seconds of rest left", announcement(true, 7, 75, null, 0))
        assertEquals("Hard", announcement(false, 300, 600, true, 0))
        assertEquals("", announcement(false, 25, 30, null, 0))
        assertEquals("Switch sides", announcement(false, 24, 50, null, 25))
    }

    @Test
    fun theImprovementLineComparesWithLastTimeOnly() {
        val before = listOf(past("goblet_squat", 1, reps = 10), past("plank", 1, reps = 0, lb = 0.0, seconds = 30))
        fun line(vararg today: Past) = improvement(today.toList(), before, WeightUnit.LB)
        assertEquals("Goblet squat: 25 lb, up from 20 lb.", line(past("goblet_squat", 8, lb = 25.0, reps = 8)))
        assertEquals("Goblet squat: 12 reps, 2 more than last time.", line(past("goblet_squat", 8, reps = 12)))
        assertEquals("Plank: 40 seconds, 10 more than last time.", line(past("plank", 8, reps = 0, lb = 0.0, seconds = 40)))
        // Lighter with more reps is not better, and a first time has nothing to beat.
        assertNull(line(past("goblet_squat", 8, reps = 15, lb = 15.0)))
        assertNull(line(past("leg_press", 8, lb = 100.0)))
    }

    @Test
    fun theWeekKeepsRestDaysAndDoesNotBlameDaysBeforeYouStarted() {
        val monday = LocalDate.of(2026, 12, 21)
        val week = weekMarks(monday, setOf(monday, monday.minusDays(3)), monday.minusDays(3), emptyMap())
        assertEquals(listOf("Tue", "Wed", "Thu", "Fri", "Sat", "Sun", "Mon"), week.map { it.label })
        assertEquals(
            listOf(Mark.QUIET, Mark.QUIET, Mark.QUIET, Mark.DONE, Mark.MISSED, Mark.DONE, Mark.DONE),
            week.map { it.mark },
        )
        assertEquals(DayOfWeek.TUESDAY, nextWorkoutDay(monday, emptyMap()))
    }

    @Test
    fun aPartOfAWorkoutIsSaidKindlyAndGetsNoXp() {
        val monday = LocalDate.of(2026, 12, 21)
        val ui = doneUi(
            "lower_core", Result(12, 3, 0, null, completed = false), emptyList(), emptyList(), WeightUnit.LB,
            monday, emptySet(), monday, emptyMap(),
        )
        assertEquals("Part\ndone.", ui.title)
        assertEquals(listOf("12" to "minutes", "3" to "sets"), ui.stats)
        assertEquals("See you tomorrow", ui.button)
    }
}
