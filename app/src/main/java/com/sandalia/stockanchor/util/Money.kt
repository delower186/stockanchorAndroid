package com.sandalia.stockanchor.util

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Payment amounts are kept in minor units (cents / poisha) as Long, so paid and due never drift by floating-point
 * error. Older columns (sale totals) are still Double; they are converted here with decimal rounding (2 places).
 */
object Money {
    fun toMinor(amount: Double): Long = BigDecimal(amount.toString()).setScale(2, RoundingMode.HALF_UP).movePointRight(2).toLong()

    fun fromMinor(minor: Long): Double = BigDecimal.valueOf(minor, 2).toDouble()

    /** "12.5" / "12,50" → 1250; null when it isn't a non-negative amount with at most 2 decimals. */
    fun parse(text: String): Long? {
        val clean = text.trim().replace(',', '.')
        if (clean.isEmpty()) return null
        val value = clean.toBigDecimalOrNull() ?: return null
        if (value.signum() < 0 || value.scale() > 2) return null
        return runCatching { value.setScale(2).movePointRight(2).longValueExact() }.getOrNull()
    }

    /** 1250 → "12.50" (for the API and for text fields; no symbol, no grouping). */
    fun plain(minor: Long): String = BigDecimal.valueOf(minor, 2).toPlainString()
}

/** Matches the server's sales.payment_status. */
object PaymentStatus {
    const val PAID = "paid"
    const val PARTIAL = "partial"
    const val DUE = "due"

    /** paid ≥ total → paid; nothing paid → due; otherwise partial. */
    fun of(totalMinor: Long, paidMinor: Long): String = when {
        paidMinor >= totalMinor -> PAID
        paidMinor <= 0 -> DUE
        else -> PARTIAL
    }

    fun due(totalMinor: Long, paidMinor: Long): Long = (totalMinor - paidMinor).coerceAtLeast(0)
}
