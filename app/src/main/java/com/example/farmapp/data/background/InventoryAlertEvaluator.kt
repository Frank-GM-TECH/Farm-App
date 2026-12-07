package com.example.farmapp.data.background

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Pure HU06 business rules; no Android, database or network dependency. */
internal object InventoryAlertEvaluator {
    enum class Stock { OUT_OF_STOCK, LOW, NORMAL }
    enum class Expiration { UNKNOWN, EXPIRED, UPCOMING, NORMAL }

    fun stock(units: Int): Stock {
        require(units >= 0)
        return when (units) {
            0 -> Stock.OUT_OF_STOCK
            in 1..5 -> Stock.LOW
            else -> Stock.NORMAL
        }
    }

    fun expiration(date: LocalDate?, today: LocalDate): Expiration {
        if (date == null) return Expiration.UNKNOWN
        val days = ChronoUnit.DAYS.between(today, date)
        return when {
            days < 0 -> Expiration.EXPIRED
            days <= 30 -> Expiration.UPCOMING
            else -> Expiration.NORMAL
        }
    }
}
