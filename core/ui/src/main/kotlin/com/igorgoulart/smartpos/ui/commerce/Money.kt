package com.igorgoulart.smartpos.ui.commerce

import java.math.BigDecimal
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import com.igorgoulart.smartpos.ui.formatMoney

const val MAX_CENTS = 999_999_999_999L

@Composable
fun money(cents: Long): String = formatMoney(BigDecimal.valueOf(cents, 2), LocalConfiguration.current.locales[0])

fun decimalInput(value: String, integerDigits: Int, fractionDigits: Int): BigDecimal? {
    val normalized = value.trim().replace(',', '.')
    if (!normalized.matches(Regex("[0-9]{1,$integerDigits}(\\.[0-9]{1,$fractionDigits})?"))) return null
    return normalized.toBigDecimalOrNull()
}

data class DraftLine(val product: com.igorgoulart.smartpos.data.products.SaleProduct, val quantity: Int) {
    val totalCents: Long get() = Math.multiplyExact(product.priceCents, quantity.toLong())
}

data class SaleDraft(val lines: List<DraftLine> = emptyList()) {
    val totalCents: Long get() = boundedTotal(lines)
    val itemCount: Int get() = lines.sumOf { it.quantity }
    val hasContent: Boolean get() = lines.isNotEmpty()
    val canCheckout: Boolean get() = lines.size in 1..100 && lines.all { it.quantity > 0 } && totalCents <= MAX_CENTS
}

fun boundedTotal(lines: List<DraftLine>): Long = lines.fold(0L) { total, line ->
    if (total > MAX_CENTS || line.totalCents > MAX_CENTS - total) MAX_CENTS + 1 else total + line.totalCents
}
