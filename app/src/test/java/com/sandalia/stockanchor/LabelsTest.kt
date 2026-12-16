package com.sandalia.stockanchor

import com.sandalia.stockanchor.util.Labels
import org.junit.Assert.assertEquals
import org.junit.Test

class LabelsTest {
    private val arabic = mapOf("Rent" to "إيجار", "Other" to "أخرى")
    private fun key(label: String) = Labels.expenseCategoryKey(label) { arabic[it] ?: it }

    @Test
    fun translatedSuggestionIsStoredInEnglish() {
        assertEquals("Rent", key("إيجار"))
        assertEquals("Other", key(" أخرى "))
        assertEquals("Taxes & fees", key("taxes & FEES"))
    }

    @Test
    fun ownCategoryIsStoredAsTyped() {
        assertEquals("قهوة الضيوف", key("قهوة الضيوف"))
    }
}
