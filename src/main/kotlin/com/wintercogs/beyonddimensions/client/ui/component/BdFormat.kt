package com.wintercogs.beyonddimensions.client.ui.component

import java.util.*
import kotlin.math.abs
import kotlin.math.roundToLong

private val UNITS = listOf("K" to 1e3, "M" to 1e6, "G" to 1e9, "T" to 1e12, "P" to 1e15, "E" to 1e18)

/** Large standalone value with three significant digits, such as 1.26M, 12.6M, 126M */
fun formatReadout(amount: Long): String {
    if (amount < 1_000) return amount.toString()
    val (unit, scale) = UNITS.last { amount >= it.second }
    val value = amount / scale
    val digits =
        when {
            value < 10 -> 2
            value < 100 -> 1
            else -> 0
        }
    return String.format(Locale.ROOT, "%.${digits}f%s", value, unit)
}

/** Full value with thousands separators */
fun formatExact(amount: Long): String = String.format(Locale.ROOT, "%,d", amount)

/** Rate magnitude: one decimal place below 100 */
fun formatRate(rate: Double): String {
    val magnitude = abs(rate)
    return if (magnitude < 100) String.format(Locale.ROOT, "%.1f", magnitude).removeSuffix(".0")
    else formatReadout(magnitude.roundToLong())
}
