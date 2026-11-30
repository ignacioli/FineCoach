// fictional-data: synthetic numeric input only.
package com.ignacioli.finecoach

import com.ignacioli.finecoach.features.normalizeDecimalInput
import com.ignacioli.finecoach.core.domain.training.DecimalValue
import org.junit.Assert.*
import org.junit.Test

class DecimalTextInputTests {
    @Test fun commaIsNormalizedOnlyAtTheInputBoundary() {
        assertEquals("36.5", DecimalValue.parse(normalizeDecimalInput("36,5")).canonicalString)
        assertEquals("36.", normalizeDecimalInput("36,"))
        assertEquals("36.5", normalizeDecimalInput(normalizeDecimalInput("36,") + "5"))
        assertEquals("36.5", normalizeDecimalInput("36.5"))
    }
    @Test fun multipleSeparatorsStayInvalidForTheUnchangedStrictParser() {
        listOf("1,2,3", "1.2,3", "1,2.3").forEach { text ->
            assertTrue(runCatching { DecimalValue.parse(normalizeDecimalInput(text)) }.isFailure)
        }
        assertTrue(runCatching { DecimalValue.parse("36,5") }.isFailure)
    }
}
