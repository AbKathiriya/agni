package com.akash.agni.data

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Checks the text he follows at the gym. Robolectric only supplies the real org.json. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class GuideTest {
    private val guide = Guide.load { name ->
        listOf(File("src/main/assets/$name"), File("app/src/main/assets/$name")).first { it.exists() }.inputStream()
    }
    private val ids = Exercises.all.map { it.id }.toSet()

    @Test fun everyExerciseHasAnEntry() {
        assertEquals(emptySet<String>(), ids - guide.exercises.keys)
        assertEquals(emptySet<String>(), guide.exercises.keys - ids)
    }

    @Test fun referencedIdsExist() {
        guide.exercises.values.forEach { e ->
            // An easier or harder version is either an id (one word with no spaces) or a sentence.
            listOf(e.easier, e.harder).filter { ' ' !in it }.forEach { assertTrue("${e.id}: $it", it in ids) }
            e.learnFirst?.let { assertTrue("${e.id}: $it", it in ids && it != e.id) }
        }
        guide.pain.forEach { p -> (p.avoid + p.instead).forEach { assertTrue("${p.area}: $it", it in ids) } }
        assertEquals("cable_pull_through", guide.exercises.getValue("db_rdl").learnFirst)
    }

    @Test fun painAdviceNeverOffersWhatItSaysToAvoid() {
        assertEquals(listOf("knee", "lower_back", "shoulder", "wrist", "hip", "neck"), guide.pain.map { it.area })
        guide.pain.forEach { p ->
            assertEquals(p.area, emptyList<String>(), p.instead.filter { it in p.avoid })
            assertTrue(p.area, p.now.isNotEmpty() && p.instead.isNotEmpty() && p.help.isNotEmpty())
            assertTrue(p.area, p.source.startsWith("https://"))
        }
        assertTrue("911" in guide.emergency)
    }

    @Test fun textsAreShortEnoughToReadBetweenSets() {
        guide.exercises.values.forEach { e ->
            assertTrue(e.id, e.setup.size in 2..4 && e.steps.size in 2..4 && e.mistakes.size in 1..3)
            (e.setup + e.steps).forEach { assertTrue("${e.id}: $it", it.length <= 90) }
            assertTrue(e.id, e.voice.size in 2..3)
            e.voice.forEach { assertTrue("${e.id}: $it", it.split(' ').size <= 5) }
        }
        assertTrue(guide.safety.size in 4..5)
    }

    @Test fun strengthMovesHaveThreeStepsAndTwoMistakes() {
        Exercises.all.filter { it.load != Load.CARDIO }.forEach {
            val e = guide.exercises.getValue(it.id)
            assertTrue(e.id, e.steps.size in 3..4 && e.mistakes.size in 2..3)
        }
    }

    @Test fun startWeightsFitTheDumbbellRack() {
        Exercises.all.forEach { x ->
            val w = guide.exercises.getValue(x.id).startLb
            if (x.load == Load.BODY && x.id != "glute_bridge" || x.load == Load.CARDIO || x.load == Load.BAND) assertNull(x.id, w)
            if (w == null) return@forEach
            assertTrue(x.id, w.minLb % 5 == 0 && w.maxLb % 5 == 0 && w.minLb in 0..w.maxLb)
            if (x.load == Load.DUMBBELL) assertTrue(x.id, w.maxLb <= 50)
        }
    }
}
