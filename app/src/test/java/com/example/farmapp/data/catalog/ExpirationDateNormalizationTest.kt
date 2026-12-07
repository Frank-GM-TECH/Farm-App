package com.example.farmapp.data.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExpirationDateNormalizationTest {
    @Test fun acceptsValidIsoDates() {
        assertEquals("2027-01-15", normalizeExpirationDate("2027-01-15"))
        assertEquals("2028-02-29", normalizeExpirationDate("2028-02-29"))
    }

    @Test fun rejectsMissingOrMalformedDates() {
        listOf(null, 123L, "", "15/01/2027", "2027-1-15",
            "2027-02-29", "2027-13-01", "2027-04-31").forEach {
            assertNull(normalizeExpirationDate(it))
        }
    }
}
