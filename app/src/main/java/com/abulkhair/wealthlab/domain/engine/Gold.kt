package com.abulkhair.wealthlab.domain.engine

import com.abulkhair.wealthlab.domain.model.*

/**
 * Gold valuation (Section 7). Prices are entered by the user per karat; nothing is fetched.
 * value = grams × current gram price. Cost basis = grams × purchase price + workmanship (R1).
 */
object Gold {

    data class Holding(
        val asset: Asset,
        val gramsMilli: Long,
        val karat: Int,
        val costBasisMinor: Long,
        val currentValueMinor: Long,
        val profitMinor: Long,
        val profitPct: Int
    ) {
        fun gramsText(): String {
            val whole = gramsMilli / 1000
            val frac = gramsMilli % 1000
            return if (frac == 0L) whole.toString() else "$whole.${frac.toString().padStart(3, '0').trimEnd('0')}"
        }
    }

    data class Totals(val costMinor: Long, val valueMinor: Long, val profitMinor: Long) {
        val profitPct: Int get() = if (costMinor == 0L) 0 else ((profitMinor.toDouble() / costMinor) * 100).toInt()
    }

    fun holdings(assets: List<Asset>, prices: Map<Int, Long>): List<Holding> =
        assets.filter { it.isGold && !it.closed }.map { a ->
            val cost = a.costBasisMinor()
            val value = a.currentValueAtPrices(prices)
            Holding(a, a.gramsMilli, a.karat ?: 0, cost, value, value - cost, if (cost == 0L) 0 else (((value - cost).toDouble() / cost) * 100).toInt())
        }

    fun totals(assets: List<Asset>, prices: Map<Int, Long>): Totals {
        val h = holdings(assets, prices)
        return Totals(h.sumOf { it.costBasisMinor }, h.sumOf { it.currentValueMinor }, h.sumOf { it.profitMinor })
    }

    /** Default manual prices seeded for a fresh profile (honest placeholders the user edits). */
    fun defaultPrices(): Map<Int, Long> = mapOf(24 to 420000L, 21 to 368000L, 18 to 315000L)

    fun priceKey(karat: Int): String = "gold_price_$karat"

    fun pricesOf(settings: Map<String, String>): Map<Int, Long> =
        (18..24).associateWith { k -> settings[priceKey(k)]?.toLongOrNull() ?: defaultPrices()[k]!! }
}
