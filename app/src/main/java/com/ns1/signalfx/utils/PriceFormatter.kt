package com.ns1.signalfx.utils

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object PriceFormatter {
    fun format(price: String?, asset: String?): String {
        if (price.isNullOrBlank()) return ""

        val priceDouble = price.toDoubleOrNull() ?: return price

        return try {
            val symbols = DecimalFormatSymbols(Locale.US).apply {
                groupingSeparator = ' '
                decimalSeparator = '.'
            }
            DecimalFormat("#,##0.00", symbols).format(priceDouble)
        } catch (e: Exception) {
            price
        }
    }
}
