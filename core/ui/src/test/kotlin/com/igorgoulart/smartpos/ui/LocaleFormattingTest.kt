package com.igorgoulart.smartpos.ui

import com.igorgoulart.smartpos.ui.commerce.decimalInput
import java.math.BigDecimal
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class LocaleFormattingTest {
    @Test fun `money follows display separators while retaining Brazilian reais`() {
        val amount = BigDecimal("1234.56")
        val english = formatMoney(amount, Locale.US)
        val spanish = formatMoney(amount, Locale.forLanguageTag("es-ES"))
        val portuguese = formatMoney(amount, Locale.forLanguageTag("pt-BR"))
        assertTrue(english, english.contains("1,234.56") && english.contains("R$"))
        assertTrue(spanish, spanish.replace(".", "").contains("1234,56") && (spanish.contains("BRL") || spanish.contains("R$")))
        assertTrue(portuguese, portuguese.contains("1.234,56") && portuguese.contains("R$"))
    }

    @Test fun `quantities preserve precision without grouping or trailing zeros`() {
        assertEquals("1234.125", formatQuantity(BigDecimal("1234.1250"), Locale.US))
        assertEquals("1234,125", formatQuantity(BigDecimal("1234.1250"), Locale.forLanguageTag("es")))
        assertEquals("1", formatQuantity(BigDecimal("1.000"), Locale.forLanguageTag("pt-BR")))
    }

    @Test fun `locale does not change accepted input or exact API decimal value`() {
        assertEquals(BigDecimal("1234.56"), decimalInput("1234,56", 12, 2))
        assertEquals(BigDecimal("1234.56"), decimalInput("1234.56", 12, 2))
    }

    @Test fun `dates use language conventions and tolerate invalid server data`() {
        val timestamp = "2026-12-16T12:00:00Z"
        assertNotEquals(formatDate(timestamp, Locale.US), formatDate(timestamp, Locale.forLanguageTag("pt-BR")))
        assertEquals("invalid", formatDate("invalid", Locale.US))
    }
}
