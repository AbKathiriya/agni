package com.akash.agni.ui

import com.akash.agni.data.LengthUnit
import com.akash.agni.data.Settings
import com.akash.agni.data.WeightUnit
import com.akash.agni.domain.Targets
import com.akash.agni.ui.settings.HealthAction
import com.akash.agni.ui.settings.HealthState
import com.akash.agni.ui.settings.NumberKind
import com.akash.agni.ui.settings.applyNumber
import com.akash.agni.ui.settings.healthRow
import com.akash.agni.ui.settings.settingsUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsStateTest {
    private val s = Settings(startDay = 0)

    @Test
    fun theTargetBoxIsEmptyWhileTheTargetIsCalculated() {
        val ui = settingsUi(s, 80.0)
        assertEquals("", ui.targetText)
        assertEquals(Targets.dailyKcal(s, 80.0), ui.target)
        assertEquals(ui.target, ui.calculated)
    }

    @Test
    fun aTargetOfYourOwnStillShowsTheCalculatedOne() {
        val own = settingsUi(s.copy(targetOverride = 1800), 80.0)
        assertEquals("1800", own.targetText)
        assertEquals(1800, own.target)
        assertEquals(settingsUi(s, 80.0).target, own.calculated)
        assertTrue(own.targetNote, own.targetNote.startsWith("Calculated:"))
    }

    @Test
    fun theCalculatedTargetFollowsTheWeightGiven() {
        // Settings must show the number Today shows, which uses the latest weigh-in.
        assertTrue(settingsUi(s, 90.0).calculated > settingsUi(s, 70.0).calculated)
    }

    @Test
    fun heightAndWeightFollowTheUnits() {
        val us = settingsUi(s.copy(lengthUnit = LengthUnit.IN, weightUnit = WeightUnit.LB), 80.0)
        assertEquals("66.5", us.heightText)
        assertTrue(us.startWeightText.startsWith("176"))
        val metric = settingsUi(s.copy(lengthUnit = LengthUnit.CM, weightUnit = WeightUnit.KG), 80.0)
        assertEquals("168.9", metric.heightText)
        assertEquals(null, metric.heightNote)
    }

    @Test
    fun savedNumbersGoBackInStoredUnits() {
        assertEquals(1500, applyNumber(s, NumberKind.TARGET_KCAL, 900.0).targetOverride)
        assertEquals(1200, applyNumber(s.copy(male = false), NumberKind.TARGET_KCAL, 900.0).targetOverride)
        assertEquals(0, applyNumber(s.copy(targetOverride = 1800), NumberKind.TARGET_KCAL, 0.0).targetOverride)
        assertEquals(170.18, applyNumber(s, NumberKind.HEIGHT_IN, 67.0).heightCm, 0.001)
        assertEquals(WeightUnit.LB.toKg(180.0), applyNumber(s, NumberKind.WEIGHT_LB, 180.0).startWeightKg, 0.001)
    }

    @Test
    fun healthConnectOffersTheRightRepair() {
        assertEquals(HealthAction.INSTALL, healthRow(HealthState.UNAVAILABLE, 0, 10).action)
        assertEquals(HealthAction.UPDATE, healthRow(HealthState.NEEDS_UPDATE, 0, 10).action)
        assertEquals(HealthAction.CONNECT, healthRow(HealthState.AVAILABLE, 0, 10).action)
        assertEquals(HealthAction.REPAIR, healthRow(HealthState.AVAILABLE, 9, 10).action)
        assertEquals(HealthAction.MANAGE, healthRow(HealthState.AVAILABLE, 10, 10).action)
        assertEquals("Connected", healthRow(HealthState.AVAILABLE, 10, 10).title)
    }
}
