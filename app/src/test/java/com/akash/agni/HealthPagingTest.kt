package com.akash.agni

import com.akash.agni.health.allPages
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class HealthPagingTest {

    @Test
    fun everyPageIsRead() = runBlocking {
        val pages = mapOf(null to (listOf(1, 2) to "b"), "b" to (listOf(3) to "c"), "c" to (listOf(4) to null))
        assertEquals(listOf(1, 2, 3, 4), allPages { pages.getValue(it) })
    }
}
