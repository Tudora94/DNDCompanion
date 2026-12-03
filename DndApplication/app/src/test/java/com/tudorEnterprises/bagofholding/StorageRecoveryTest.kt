package com.tudorEnterprises.bagofholding

import com.tudorEnterprises.bagofholding.objects.openWithRecovery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test

class StorageRecoveryTest {

    @Test
    fun opensWithoutResettingWhenNothingIsWrong() {
        var resets = 0
        val result = openWithRecovery(open = { "prefs" }, resetSteps = listOf({ resets++ }))
        assertEquals("prefs", result)
        assertEquals(0, resets)
    }

    @Test
    fun resetsAndRetriesAfterAFailure() {
        var broken = true
        val steps = mutableListOf<String>()
        val result = openWithRecovery(
            open = { if (broken) throw IllegalStateException("AEADBadTagException") else "fresh prefs" },
            resetSteps = listOf({ steps += "delete file"; broken = false }, { steps += "delete key" }),
        )
        assertEquals("fresh prefs", result)
        assertEquals(listOf("delete file"), steps) // stops at the first step that works
    }

    @Test
    fun usesTheNextStepWhenTheFirstDoesNotHelp() {
        var fixed = false
        val steps = mutableListOf<String>()
        val result = openWithRecovery(
            open = { if (!fixed) throw IllegalStateException("still broken") else "fresh prefs" },
            resetSteps = listOf({ steps += "delete file" }, { steps += "delete key"; fixed = true }),
        )
        assertEquals("fresh prefs", result)
        assertEquals(listOf("delete file", "delete key"), steps)
    }

    @Test
    fun throwsTheLastErrorWhenEveryStepFails() {
        var attempt = 0
        val reported = mutableListOf<Int>()
        try {
            openWithRecovery<String>(
                open = { attempt++; throw IllegalStateException("failure $attempt") },
                resetSteps = listOf({}, {}),
                onReset = { n, _ -> reported += n },
            )
            fail("expected an exception")
        } catch (e: IllegalStateException) {
            assertEquals("failure 3", e.message) // first try plus one retry per step
        }
        assertEquals(listOf(1, 2), reported)
    }

    @Test
    fun reportsTheErrorThatCausedEachReset() {
        val original = IllegalStateException("bad tag")
        var seen: Exception? = null
        openWithRecovery(
            open = { if (seen == null) throw original else 1 },
            resetSteps = listOf({}),
            onReset = { _, e -> seen = e },
        )
        assertSame(original, seen)
    }
}
