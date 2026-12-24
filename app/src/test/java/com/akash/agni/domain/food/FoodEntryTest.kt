package com.akash.agni.domain.food

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class FoodEntryTest {

    private val rotli = FoodRef(1, "Rotli (plain)", "roti chapati", "Gujarati", "piece", 70.0, useCount = 1)
    private val dal = FoodRef(2, "Gujarati dal", "toor dal", "Gujarati", "katori", 140.0, useCount = 9)
    private val fry = FoodRef(3, "Dal fry", "tadka dal", "Gujarati", "katori", 180.0)
    private val foods = listOf(rotli, dal, fry)

    private fun lines(text: String, fixes: Map<String, Fix> = emptyMap()) =
        Draft.lines(FoodText.parse(text, foods, LocalTime.NOON), foods, fixes)

    @Test
    fun aSecondTapWithinOneAndAHalfSecondsIsIgnored() {
        var now = 10_000L
        val guard = TapGuard { now }
        assertTrue(guard.first("a"))
        now += 1_499
        assertFalse(guard.first("a"))
        assertTrue("another button still works", guard.first("b"))
        now += 1
        assertTrue(guard.first("a"))
        guard.reset()
        assertTrue("wanted again after an undo", guard.first("a"))
    }

    @Test
    fun theMealFollowsTheTime() {
        assertEquals(MealName.BREAKFAST, mealAt(LocalTime.of(10, 59)))
        assertEquals(MealName.LUNCH, mealAt(LocalTime.of(11, 0)))
        assertEquals(MealName.SNACKS, mealAt(LocalTime.of(16, 0)))
        assertEquals(MealName.DINNER, mealAt(LocalTime.of(19, 0)))
    }

    @Test
    fun amountsAreInHomeUnits() {
        assertEquals("3 pieces", amountText(3.0, "piece"))
        assertEquals("1 katori", amountText(1.0, "katori"))
        assertEquals("1.5 katoris", amountText(1.5, "katori"))
        assertEquals("150 g", amountText(1.5, "100 g"))
        assertEquals("9 pieces", amountText(1.5, "6 pieces"))
        assertEquals("0.5 medium", amountText(0.5, "medium"))
    }

    @Test
    fun theStepperMovesByHalvesAndStopsAtHalf() {
        assertEquals(1.5, stepServings(1.0, up = true), 1e-9)
        assertEquals(0.5, stepServings(0.5, up = false), 1e-9)
        assertEquals(0.5, stepServings(0.2, up = true), 1e-9)
        assertEquals("minus never raises a small amount", 0.2, stepServings(0.2, up = false), 1e-9)
    }

    @Test
    fun searchPutsWhatHeEatsMostFirst() {
        assertEquals(listOf(dal, fry), searchFoods("dal", foods))
        assertEquals(listOf(rotli), searchFoods("chapati", foods))
    }

    @Test
    fun overTargetSaysWhatTheBankDoes() {
        assertEquals("240 over. The bank covers it.", overLine(240, 240, isToday = true))
        assertEquals("240 over. It comes out of this week's bank.", overLine(240, 239, isToday = true))
        assertEquals("240 over on this day.", overLine(240, 900, isToday = false))
    }

    @Test
    fun changesStayOnTheirLineWhileHeKeepsTyping() {
        val first = lines("2 rotli, dal")
        val fixes = mapOf(first[0].key to Fix(servings = 4.0), first[1].key to Fix(removed = true))
        val after = lines("2 rotli, dal, dal fry", fixes)
        assertEquals(listOf(rotli, fry), after.map { it.food })
        assertEquals(4.0, after[0].servings, 1e-9)
    }

    @Test
    fun aPickedFoodIsSureAndAnUnknownWordIsNot() {
        val unknown = lines("2 gathiya").single()
        assertNull(unknown.food)
        val picked = lines("2 gathiya", mapOf(unknown.key to Fix(foodId = dal.id))).single()
        assertEquals(dal, picked.food)
        assertTrue(picked.sure)
        assertEquals(2.0, picked.servings, 1e-9)
    }

    @Test
    fun oneWordIsASearchAndAListIsAList() {
        assertEquals("gath", Draft.searchTerm("gath"))
        assertEquals("gathiya", Draft.searchTerm("2 katori gathiya"))
        assertNull(Draft.searchTerm("rotli, dal"))
        assertFalse(Draft.shows("gath", FoodText.parse("gath", foods, LocalTime.NOON)))
        assertTrue(Draft.shows("2 gathiya", FoodText.parse("2 gathiya", foods, LocalTime.NOON)))
    }

    @Test
    fun aLinkedWordIsUnderstoodNextTimeAndOldNamesStillAre() {
        val linked = dal.copy(aliases = Draft.withAlias(dal.aliases, "varan"))
        val list = listOf(rotli, linked, fry)
        for (said in listOf("varan", "toor dal")) {
            assertEquals(said, linked, FoodText.parse("1 $said", list, LocalTime.NOON).items.single().food)
        }
        assertEquals("a second time adds nothing", linked.aliases, Draft.withAlias(linked.aliases, "varan"))
    }

    @Test
    fun typedAmounts() {
        assertEquals(1000.0, amountValue("1,000")!!, 0.0)
        assertEquals(12500.5, amountValue("12,500.5")!!, 0.0)
        assertEquals(1.5, amountValue("1,5")!!, 0.0)
        assertEquals(0.125, amountValue("0,125")!!, 0.0)
        assertEquals(2.5, amountValue("2.5")!!, 0.0)
        assertNull(amountValue("-1"))
        assertNull(amountValue("1,00,"))
    }
}
