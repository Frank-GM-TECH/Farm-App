package com.example.farmapp.data.background

import com.example.farmapp.data.background.InventoryAlertEvaluator.Stock
import com.example.farmapp.data.background.InventoryAlertEvaluator.Expiration
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class InventoryAlertEvaluatorTest {
    @Test fun stockBoundaries() {
        assertEquals(Stock.OUT_OF_STOCK, InventoryAlertEvaluator.stock(0))
        assertEquals(Stock.LOW, InventoryAlertEvaluator.stock(1))
        assertEquals(Stock.LOW, InventoryAlertEvaluator.stock(5))
        assertEquals(Stock.NORMAL, InventoryAlertEvaluator.stock(6))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNegativeStock() {
        InventoryAlertEvaluator.stock(-1)
    }

    @Test fun expirationBoundaries() {
        val today = LocalDate.of(2026, 12, 7)
        assertEquals(Expiration.UNKNOWN, InventoryAlertEvaluator.expiration(null, today))
        assertEquals(Expiration.EXPIRED, InventoryAlertEvaluator.expiration(today.minusDays(1), today))
        assertEquals(Expiration.UPCOMING, InventoryAlertEvaluator.expiration(today, today))
        assertEquals(Expiration.UPCOMING, InventoryAlertEvaluator.expiration(today.plusDays(30), today))
        assertEquals(Expiration.NORMAL, InventoryAlertEvaluator.expiration(today.plusDays(31), today))
    }
}
