package com.example.util

import com.google.firebase.Timestamp
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {
    private val currencyFormat = DecimalFormat("#,##,##0.##")
    private val qtyFormat = DecimalFormat("0.##")

    fun rupee(amount: Double): String {
        val clean = if (abs(amount) < 0.005) 0.0 else amount
        return "₹${currencyFormat.format(clean)}"
    }

    fun qty(value: Double): String = qtyFormat.format(value)

    fun formatDateTime(timestamp: Timestamp?, fallbackDateKey: String = ""): String {
        val date: Date? = timestamp?.toDate()
        if (date != null) {
            return SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(date)
        }
        return fallbackDateKey.ifEmpty {
            SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
        }
    }

    fun todayDateKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun normalizeIndianPhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length == 10 -> "91$digits"
            digits.startsWith("0") && digits.length == 11 -> "91${digits.drop(1)}"
            else -> digits
        }
    }
}
