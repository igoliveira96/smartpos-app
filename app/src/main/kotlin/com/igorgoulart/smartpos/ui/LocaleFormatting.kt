package com.igorgoulart.smartpos.ui

import java.math.BigDecimal
import java.text.DateFormat
import java.text.NumberFormat
import java.time.Instant
import java.util.Currency
import java.util.Date
import java.util.Locale

/** Display language never changes the currency used by the backend. */
fun formatMoney(value: BigDecimal, locale: Locale): String =
    NumberFormat.getCurrencyInstance(locale).apply {
        currency = Currency.getInstance("BRL")
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }.format(value)

fun formatQuantity(value: BigDecimal, locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply {
        isGroupingUsed = false
        maximumFractionDigits = value.scale().coerceAtLeast(0)
    }.format(value)

fun formatDate(value: String, locale: Locale): String = runCatching {
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
        .format(Date.from(Instant.parse(value)))
}.getOrDefault(value)
