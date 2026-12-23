package com.akash.agni.ui

import com.akash.agni.data.DayKind
import com.akash.agni.ui.poster.PosterColors
import com.akash.agni.ui.poster.colorPairs
import com.akash.agni.ui.poster.contrastRatio
import com.akash.agni.ui.poster.field
import com.akash.agni.ui.poster.posterScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PosterContrastTest {

    @Test
    fun `contrast follows the WCAG formula`() {
        assertEquals(21f, contrastRatio(PosterColors.White, androidx.compose.ui.graphics.Color.Black), .01f)
        assertEquals(1f, contrastRatio(PosterColors.Ink, PosterColors.Ink), .01f)
    }

    @Test
    fun `every offered pair is easy to read`() {
        val pairs = DayKind.entries.flatMap { posterScheme(it, false).colorPairs() + posterScheme(it, true).colorPairs() }
        val weak = pairs.filter { contrastRatio(it.fg, it.bg) < it.min }
            .map { "${it.name}: ${contrastRatio(it.fg, it.bg)} < ${it.min}" }
        assertTrue(weak.joinToString("\n"), weak.isEmpty())
        assertTrue(pairs.size > 200)
    }

    @Test
    fun `small text goes in a pill where the floor is too strong`() {
        assertEquals(false, DayKind.FULL.field().floorTextSafe)
        assertEquals(true, DayKind.LEGS.field().floorTextSafe)
    }
}
