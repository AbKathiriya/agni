package com.akash.agni.domain.food

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RecipeTest {

    private fun raw(name: String) = RawFoods.all.first { it.name == name }

    @Test
    fun oneKatoriIsThePotDividedByTheKatoris() {
        // 500 g bhindi: 165 kcal. 2 tbsp oil: 28 g, 247.52 kcal. Together 412.52, a quarter is 103.
        val pot = listOf(raw("Bhindi").ingredient(500.0, "g"), raw("Oil").ingredient(2.0, "tbsp"))
        val per = Recipes.perKatori(pot, 4.0)!!
        assertEquals(103.0, per.kcal, 1e-9)
        assertEquals(2.4, per.protein, 1e-9) // 9.5 g / 4
        assertEquals(9.4, per.carbs, 1e-9) // 37.5 g / 4
        assertEquals(7.3, per.fat, 1e-9) // (1 + 28) g / 4
    }

    @Test
    fun piecesUseTheirWeight() {
        assertEquals(44.0, raw("Onion").ingredient(1.0, "piece").total.kcal, 1e-9)
        assertEquals(115.2, raw("Ghee").ingredient(1.0, "tbsp").total.kcal, 1e-9)
    }

    @Test
    fun changingAnAmountScalesTheIngredient() {
        val oil = raw("Oil").ingredient(2.0, "tbsp")
        val more = oil.withAmount(3.0)
        assertEquals(oil.total.kcal * 1.5, more.total.kcal, 1e-9)
        assertEquals("tbsp", more.unit)
    }

    @Test
    fun nothingToDivideGivesNoResult() {
        assertNull(Recipes.perKatori(emptyList(), 4.0))
        val pot = listOf(raw("Besan").ingredient(100.0, "g"))
        assertNull(Recipes.perKatori(pot, 0.0))
        assertNull(Recipes.perKatori(pot, Double.NaN))
    }

    @Test
    fun theTableOffersOnlyUnitsItHasAWeightFor() {
        assertEquals(listOf("g"), raw("Besan").units)
        assertEquals(listOf("tbsp", "g"), raw("Oil").units)
        assertEquals(listOf("piece", "g"), raw("Onion").units)
    }

    /** Catches a mistyped number: energy and macros of every row must agree roughly. */
    @Test
    fun everyRowsCaloriesMatchItsMacros() {
        for (food in RawFoods.all) {
            val n = food.per100
            val fromMacros = n.protein * 4 + n.carbs * 4 + n.fat * 9
            assertTrue("${food.name}: ${n.kcal} vs $fromMacros", abs(n.kcal - fromMacros) <= maxOf(12.0, n.kcal * .15))
        }
        assertEquals(RawFoods.all.size, RawFoods.all.map { it.name }.distinct().size)
    }
}
