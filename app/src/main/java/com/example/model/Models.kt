package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

enum class UserRole {
    OWNER,
    STAFF
}

enum class ItemUnit(val code: String) {
    PCS("pcs"),
    KG("kg"),
    LITRE("litre");

    companion object {
        fun fromCode(raw: String): ItemUnit =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: PCS
    }
}

enum class PaymentStatus(val code: String) {
    PAID("PAID"),
    PARTIAL("PARTIAL"),
    UDHAAR("UDHAAR");

    companion object {
        fun fromCode(raw: String): PaymentStatus =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: PAID
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class Shop(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val ownerEmail: String = "",
    val shopName: String = "",
    val address: String = "",
    val phone: String = "",
    val gstNumber: String = "",
    val logoBase64: String = "",
    val nextBillNumber: Long = 1L,
    val whatsappAutoEnabled: Boolean = false,
    val whatsappPhoneNumberId: String = "",
    val whatsappAccessToken: String = "",
    val allowedEmails: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StaffMember(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerId: String = "",
    val allowedEmails: List<String> = emptyList(),
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val role: String = "STAFF",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StockItem(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerId: String = "",
    val allowedEmails: List<String> = emptyList(),
    val name: String = "",
    val category: String = "",
    val barcode: String = "",
    val purchasePrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val quantity: Double = 0.0,
    val unit: String = "pcs",
    val lowStockAlert: Double = 5.0,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val isLowStock: Boolean
        get() = quantity <= lowStockAlert
}

@Keep
@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerId: String = "",
    val allowedEmails: List<String> = emptyList(),
    val name: String = "",
    val whatsappNumber: String = "",
    val udhaarBalance: Double = 0.0,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BillLineItem(
    val itemId: String = "",
    val name: String = "",
    val unit: String = "pcs",
    val quantity: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val purchasePrice: Double = 0.0,
    val lineTotal: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "itemId" to itemId,
        "name" to name,
        "unit" to unit,
        "quantity" to quantity,
        "sellingPrice" to sellingPrice,
        "purchasePrice" to purchasePrice,
        "lineTotal" to lineTotal
    )
}

@Keep
@IgnoreExtraProperties
data class Bill(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerId: String = "",
    val allowedEmails: List<String> = emptyList(),
    val billNumber: String = "",
    val billSequence: Long = 1L,
    val customerId: String = "",
    val customerName: String = "",
    val customerWhatsapp: String = "",
    val createdByUid: String = "",
    val createdByName: String = "",
    val items: List<BillLineItem> = emptyList(),
    val subtotal: Double = 0.0,
    val discount: Double = 0.0,
    val totalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val pendingAmount: Double = 0.0,
    val totalProfit: Double = 0.0,
    val paymentStatus: String = "PAID",
    val dateKey: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StockLog(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerId: String = "",
    val allowedEmails: List<String> = emptyList(),
    val itemId: String = "",
    val itemName: String = "",
    val changeType: String = "STOCK_IN",
    val quantityDelta: Double = 0.0,
    val unit: String = "pcs",
    val note: String = "",
    val createdByUid: String = "",
    val createdAt: Timestamp? = null
)

data class CartEntry(
    val item: StockItem,
    val quantity: Double
) {
    val lineTotal: Double get() = item.sellingPrice * quantity
    val lineProfit: Double get() = (item.sellingPrice - item.purchasePrice) * quantity
}
