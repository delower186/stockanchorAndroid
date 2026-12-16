package com.sandalia.stockanchor

import com.sandalia.stockanchor.util.Fmt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DateDirectionTest {
    @Test
    fun datesAreIsolatedOnlyInRightToLeftLanguages() {
        assertEquals("\u206816 Dec 2026\u2069", Fmt.isolate("16 Dec 2026", rtl = true))
        assertEquals("16 Dec 2026", Fmt.isolate("16 Dec 2026", rtl = false))
    }

    @Test
    fun fileDatesHaveNoDirectionMarks() {
        assertFalse(Fmt.dateTimePlain(0).any { it in '\u2066'..'\u2069' })
    }
}
