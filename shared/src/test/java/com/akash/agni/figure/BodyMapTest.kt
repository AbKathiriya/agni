package com.akash.agni.figure

import com.akash.agni.data.BodyPart
import com.akash.agni.data.Exercises
import com.akash.agni.data.Feels
import com.akash.agni.data.Load
import com.akash.agni.data.Muscle
import com.akash.agni.data.PainSpot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where you feel each exercise, in words and in the picture. */
class BodyMapTest {
    @Test
    fun everyExerciseSaysWhereYouFeelIt() {
        assertEquals(Exercises.all.map { it.id }.toSet(), Feels.byId.keys)
        Feels.byId.forEach { (id, f) ->
            assertTrue("$id: one line", f.feel.length in 5..26 && f.noPain.length in 5..30)
            assertTrue("$id: a place to watch", f.spots.isNotEmpty())
            assertTrue("$id: target or helper", f.main.none { it in f.helpers })
            assertTrue("$id: something to show", (f.main + f.helpers).isNotEmpty())
        }
    }

    /** The target muscles agree with what the coach counts as worked. */
    @Test
    fun targetsMatchTheMusclesOfTheCoach() {
        val parts = mapOf(
            Muscle.QUADS to setOf(BodyPart.QUADS), Muscle.HAMSTRINGS to setOf(BodyPart.HAMSTRINGS),
            Muscle.GLUTES to setOf(BodyPart.GLUTES), Muscle.BACK to setOf(BodyPart.LATS, BodyPart.UPPER_BACK),
            Muscle.CHEST to setOf(BodyPart.CHEST), Muscle.SHOULDERS to setOf(BodyPart.SHOULDERS),
            Muscle.CORE to setOf(BodyPart.ABS, BodyPart.OBLIQUES),
        )
        Exercises.all.filter { it.load != Load.CARDIO }.forEach { e ->
            val f = Feels.byId.getValue(e.id)
            e.works.forEach { m -> assertTrue("${e.id}: $m", (f.main + f.helpers).any { it in parts.getValue(m) }) }
        }
    }

    @Test
    fun thePictureStaysInItsFrameAndShowsEveryMuscleAndMark() {
        Feels.byId.forEach { (id, f) ->
            val p = BodyMap.draw(f, 1.5f)
            p.parts.forEach { part ->
                part.path.forEachPoint { x, y -> assertTrue("$id: $x, $y", x in 0f..p.width && y in 0f..p.height) }
            }
            assertEquals(id, f.main.isNotEmpty(), p.parts.any { it.ink == BodyMap.Ink.MAIN })
            assertTrue(id, p.parts.any { it.ink == BodyMap.Ink.SPOT })
        }
        // Each muscle and mark can be drawn.
        val all = Feels.byId.getValue("plank").copy(main = BodyPart.entries.toSet(), helpers = emptySet(), spots = PainSpot.entries.toSet())
        assertEquals(2, BodyMap.draw(all).parts.count { it.ink == BodyMap.Ink.MAIN })
    }
}
