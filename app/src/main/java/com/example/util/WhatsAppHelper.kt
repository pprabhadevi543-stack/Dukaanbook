package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.i18n.AppLanguage
import com.example.model.Bill
import com.example.model.Customer
import com.example.model.Shop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object WhatsAppHelper {
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    fun buildBillMessage(shop: Shop, bill: Bill, language: AppLanguage): String {
        val sb = StringBuilder()
        val isHi = language == AppLanguage.HI
        sb.appendLine("*${shop.shopName}*")
        if (shop.address.isNotBlank()) sb.appendLine(shop.address)
        if (shop.phone.isNotBlank()) sb.appendLine("Tel: ${shop.phone}")
        if (shop.gstNumber.isNotBlank()) sb.appendLine("GSTIN: ${shop.gstNumber}")
        sb.appendLine("------------------------------")
        sb.appendLine(if (isHi) "बिल नं: *${bill.billNumber}*" else "Bill No: *${bill.billNumber}*")
        sb.appendLine(if (isHi) "तारीख: ${Formatters.formatDateTime(bill.createdAt, bill.dateKey)}" else "Date: ${Formatters.formatDateTime(bill.createdAt, bill.dateKey)}")
        sb.appendLine(if (isHi) "ग्राहक: ${bill.customerName}" else "Customer: ${bill.customerName}")
        sb.appendLine("------------------------------")
        bill.items.forEachIndexed { idx, line ->
            sb.appendLine("${idx + 1}. ${line.name} (${Formatters.qty(line.quantity)} ${line.unit}) = ${Formatters.rupee(line.lineTotal)}")
        }
        sb.appendLine("------------------------------")
        if (bill.discount > 0.0) {
            sb.appendLine(if (isHi) "कुल: ${Formatters.rupee(bill.subtotal)}" else "Subtotal: ${Formatters.rupee(bill.subtotal)}")
            sb.appendLine(if (isHi) "छूट: -${Formatters.rupee(bill.discount)}" else "Discount: -${Formatters.rupee(bill.discount)}")
        }
        sb.appendLine(if (isHi) "*कुल देय राशि: ${Formatters.rupee(bill.totalAmount)}*" else "*Grand Total: ${Formatters.rupee(bill.totalAmount)}*")
        sb.appendLine(if (isHi) "जमा राशि: ${Formatters.rupee(bill.paidAmount)}" else "Paid: ${Formatters.rupee(bill.paidAmount)}")
        sb.appendLine(if (isHi) "बाकी उधार: ${Formatters.rupee(bill.pendingAmount)}" else "Pending Udhaar: ${Formatters.rupee(bill.pendingAmount)}")
        sb.appendLine("------------------------------")
        sb.appendLine(if (isHi) "खरीदारी के लिए धन्यवाद! फिर पधारें।" else "Thank you for shopping with us! Visit again.")
        return sb.toString().trim()
    }

    fun buildUdhaarReminderMessage(shop: Shop, customer: Customer, language: AppLanguage): String {
        val isHi = language == AppLanguage.HI
        return if (isHi) {
            "*${shop.shopName}*\nनमस्ते ${customer.name} जी,\nआपका कुल बकाया उधार *${Formatters.rupee(customer.udhaarBalance)}* शेष है। कृपया सुविधा अनुसार भुगतान करें।\nधन्यवाद!"
        } else {
            "*${shop.shopName}*\nHello ${customer.name},\nYour pending Udhaar balance is *${Formatters.rupee(customer.udhaarBalance)}*. Please pay at your convenience.\nThank you!"
        }
    }

    fun openWhatsAppWithMessage(context: Context, phone: String, message: String): Boolean {
        val normalizedPhone = Formatters.normalizeIndianPhone(phone)
        val encodedText = URLEncoder.encode(message, "UTF-8")
        val url = if (normalizedPhone.isNotBlank()) {
            "https://wa.me/$normalizedPhone?text=$encodedText"
        } else {
            "https://wa.me/?text=$encodedText"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w("WhatsAppHelper", "Unable to open WhatsApp link: ${e.message}")
            false
        }
    }

    suspend fun sendViaCloudApi(
        shop: Shop,
        recipientPhone: String,
        message: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val phoneId = shop.whatsappPhoneNumberId.trim()
            val token = shop.whatsappAccessToken.trim()
            val normalizedTo = Formatters.normalizeIndianPhone(recipientPhone)
            require(shop.whatsappAutoEnabled && phoneId.isNotEmpty() && token.isNotEmpty()) {
                "WhatsApp Cloud API is not configured"
            }
            require(normalizedTo.length >= 10) { "Invalid customer WhatsApp number" }

            val bodyJson = JSONObject().apply {
                put("messaging_product", "whatsapp")
                put("to", normalizedTo)
                put("type", "text")
                put("text", JSONObject().apply { put("body", message) })
            }

            val request = Request.Builder()
                .url("https://graph.facebook.com/v21.0/$phoneId/messages")
                .addHeader("Authorization", "Bearer $token")
                .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Result.success(Unit)
                } else {
                    val errBody = response.body?.string().orEmpty()
                    Result.failure(IllegalStateException("Cloud API ${response.code}: $errBody"))
                }
            }
        } catch (e: Exception) {
            Log.w("WhatsAppCloudAPI", "Cloud API send failed, will fallback to wa.me: ${e.message}")
            Result.failure(e)
        }
    }
}
