package com.example.data

import android.content.Context
import com.example.R
import com.example.model.Bill
import com.example.model.BillLineItem
import com.example.model.CartEntry
import com.example.model.Customer
import com.example.model.PaymentStatus
import com.example.model.Shop
import com.example.model.StaffMember
import com.example.model.StockItem
import com.example.model.StockLog
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

class ShopRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(createConfiguredFirestore(context.applicationContext))

    private fun requireUserUid(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun requireUserEmailLower(): String =
        auth.currentUser?.email?.trim()?.lowercase()
            ?: throw IllegalStateException("Signed-in user must have a verified email.")

    private fun <T> wrapQueryFlow(
        path: String,
        uid: String,
        flowSource: Flow<T>
    ): Flow<T> = flowSource.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
        throw error
    }

    fun observeMyShops(): Flow<List<Shop>> = flow {
        val uid = requireUserUid()
        val emailLower = requireUserEmailLower()
        val path = "shops"
        emitAll(
            wrapQueryFlow(
                path = path,
                uid = uid,
                flowSource = db.collection("shops")
                    .whereArrayContains("allowedEmails", emailLower)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(Shop::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                    }
            )
        )
    }

    fun observeItems(shopId: String): Flow<List<StockItem>> = flow {
        val uid = requireUserUid()
        val emailLower = requireUserEmailLower()
        val path = "shops/$shopId/items"
        emitAll(
            wrapQueryFlow(
                path = path,
                uid = uid,
                flowSource = db.collection("shops").document(shopId).collection("items")
                    .whereArrayContains("allowedEmails", emailLower)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(StockItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedBy { it.name.lowercase() }
                    }
            )
        )
    }

    fun observeCustomers(shopId: String): Flow<List<Customer>> = flow {
        val uid = requireUserUid()
        val emailLower = requireUserEmailLower()
        val path = "shops/$shopId/customers"
        emitAll(
            wrapQueryFlow(
                path = path,
                uid = uid,
                flowSource = db.collection("shops").document(shopId).collection("customers")
                    .whereArrayContains("allowedEmails", emailLower)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(Customer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.udhaarBalance }
                    }
            )
        )
    }

    fun observeBills(shopId: String): Flow<List<Bill>> = flow {
        val uid = requireUserUid()
        val emailLower = requireUserEmailLower()
        val path = "shops/$shopId/bills"
        emitAll(
            wrapQueryFlow(
                path = path,
                uid = uid,
                flowSource = db.collection("shops").document(shopId).collection("bills")
                    .whereArrayContains("allowedEmails", emailLower)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(Bill::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.billSequence }
                    }
            )
        )
    }

    fun observeStaff(shopId: String): Flow<List<StaffMember>> = flow {
        val uid = requireUserUid()
        val emailLower = requireUserEmailLower()
        val path = "shops/$shopId/staff"
        emitAll(
            wrapQueryFlow(
                path = path,
                uid = uid,
                flowSource = db.collection("shops").document(shopId).collection("staff")
                    .whereArrayContains("allowedEmails", emailLower)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(StaffMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedBy { it.name.lowercase() }
                    }
            )
        )
    }

    fun observeStockLogs(shopId: String): Flow<List<StockLog>> = flow {
        val uid = requireUserUid()
        val emailLower = requireUserEmailLower()
        val path = "shops/$shopId/stockLogs"
        emitAll(
            wrapQueryFlow(
                path = path,
                uid = uid,
                flowSource = db.collection("shops").document(shopId).collection("stockLogs")
                    .whereArrayContains("allowedEmails", emailLower)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(StockLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.createdAt?.seconds ?: 0L }
                    }
            )
        )
    }

    suspend fun createShop(
        shopName: String,
        address: String,
        phone: String,
        gstNumber: String
    ): Result<String> {
        var path = "shops"
        return try {
            val uid = requireUserUid()
            val emailLower = requireUserEmailLower()
            val cleanName = shopName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Shop name cannot be empty" }

            val docRef = db.collection("shops").document()
            path = docRef.path
            val payload = mapOf(
                "ownerId" to uid,
                "ownerEmail" to emailLower,
                "shopName" to cleanName,
                "address" to address.trim().take(200),
                "phone" to phone.trim().take(20),
                "gstNumber" to gstNumber.trim().take(30),
                "logoBase64" to "",
                "nextBillNumber" to 1L,
                "whatsappAutoEnabled" to false,
                "whatsappPhoneNumberId" to "",
                "whatsappAccessToken" to "",
                "allowedEmails" to listOf(emailLower),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateShopSettings(
        shopId: String,
        shopName: String,
        address: String,
        phone: String,
        gstNumber: String,
        logoBase64: String,
        whatsappAutoEnabled: Boolean,
        whatsappPhoneNumberId: String,
        whatsappAccessToken: String
    ): Result<Unit> {
        val path = "shops/$shopId"
        return try {
            requireUserUid()
            val cleanName = shopName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Shop name cannot be empty" }
            db.collection("shops").document(shopId).update(
                mapOf(
                    "shopName" to cleanName,
                    "address" to address.trim().take(200),
                    "phone" to phone.trim().take(20),
                    "gstNumber" to gstNumber.trim().take(30),
                    "logoBase64" to logoBase64.take(100000),
                    "whatsappAutoEnabled" to whatsappAutoEnabled,
                    "whatsappPhoneNumberId" to whatsappPhoneNumberId.trim().take(64),
                    "whatsappAccessToken" to whatsappAccessToken.trim().take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addStaffMember(
        shop: Shop,
        currentStaff: List<StaffMember>,
        name: String,
        email: String,
        phone: String
    ): Result<Unit> {
        var path = "shops/${shop.id}/staff"
        return try {
            val uid = requireUserUid()
            require(shop.ownerId == uid) { "Only owner can manage staff" }
            val cleanName = name.trim().take(60)
            val cleanEmail = email.trim().lowercase().take(120)
            require(cleanName.isNotEmpty()) { "Staff name required" }
            require(cleanEmail.contains("@") && cleanEmail.length >= 3) { "Valid Google email required" }
            require(currentStaff.size < 6) { "Maximum 6 staff users allowed" }
            require(cleanEmail != shop.ownerEmail.lowercase()) { "Owner email is already in shop" }

            val newAllowed = (listOf(shop.ownerEmail.lowercase()) +
                currentStaff.map { it.email.lowercase() } +
                listOf(cleanEmail)).distinct().take(10)

            val staffRef = db.collection("shops").document(shop.id).collection("staff").document()
            path = staffRef.path
            val batch = db.batch()
            batch.set(
                staffRef,
                mapOf(
                    "shopId" to shop.id,
                    "ownerId" to shop.ownerId,
                    "allowedEmails" to newAllowed,
                    "name" to cleanName,
                    "email" to cleanEmail,
                    "phone" to phone.trim().take(20),
                    "role" to "STAFF",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            syncAllowedEmailsInBatch(batch, shop.id, newAllowed)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeStaffMember(
        shop: Shop,
        currentStaff: List<StaffMember>,
        staffMember: StaffMember
    ): Result<Unit> {
        val path = "shops/${shop.id}/staff/${staffMember.id}"
        return try {
            val uid = requireUserUid()
            require(shop.ownerId == uid) { "Only owner can remove staff" }
            val remainingEmails = (listOf(shop.ownerEmail.lowercase()) +
                currentStaff.filter { it.id != staffMember.id }.map { it.email.lowercase() })
                .distinct().take(10)

            val batch = db.batch()
            batch.delete(db.collection("shops").document(shop.id).collection("staff").document(staffMember.id))
            syncAllowedEmailsInBatch(batch, shop.id, remainingEmails)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private suspend fun syncAllowedEmailsInBatch(
        batch: com.google.firebase.firestore.WriteBatch,
        shopId: String,
        newAllowed: List<String>
    ) {
        val emailLower = requireUserEmailLower()
        val shopRef = db.collection("shops").document(shopId)
        batch.update(
            shopRef,
            mapOf("allowedEmails" to newAllowed, "updatedAt" to FieldValue.serverTimestamp())
        )
        val subcollections = listOf("items", "customers", "bills", "stockLogs", "staff")
        for (sub in subcollections) {
            val docs = shopRef.collection(sub)
                .whereArrayContains("allowedEmails", emailLower)
                .get()
                .await()
            for (doc in docs.documents) {
                if (sub == "stockLogs") {
                    batch.update(doc.reference, mapOf("allowedEmails" to newAllowed))
                } else {
                    batch.update(
                        doc.reference,
                        mapOf("allowedEmails" to newAllowed, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
            }
        }
    }

    suspend fun upsertStockItem(
        shop: Shop,
        existingId: String?,
        name: String,
        category: String,
        barcode: String,
        purchasePrice: Double,
        sellingPrice: Double,
        quantity: Double,
        unit: String,
        lowStockAlert: Double
    ): Result<Unit> {
        var path = "shops/${shop.id}/items"
        return try {
            val uid = requireUserUid()
            require(shop.ownerId == uid) { "Only owner can edit stock items" }
            val cleanName = name.trim().take(100)
            val cleanCategory = category.trim().ifEmpty { "Kirana" }.take(50)
            require(cleanName.isNotEmpty()) { "Item name required" }
            require(purchasePrice >= 0.0 && sellingPrice >= 0.0 && quantity >= 0.0 && lowStockAlert >= 0.0)

            val itemsColl = db.collection("shops").document(shop.id).collection("items")
            if (existingId.isNullOrBlank()) {
                val docRef = itemsColl.document()
                path = docRef.path
                docRef.set(
                    mapOf(
                        "shopId" to shop.id,
                        "ownerId" to shop.ownerId,
                        "allowedEmails" to shop.allowedEmails,
                        "name" to cleanName,
                        "category" to cleanCategory,
                        "barcode" to barcode.trim().take(64),
                        "purchasePrice" to purchasePrice,
                        "sellingPrice" to sellingPrice,
                        "quantity" to quantity,
                        "unit" to unit,
                        "lowStockAlert" to lowStockAlert,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val docRef = itemsColl.document(existingId)
                path = docRef.path
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "category" to cleanCategory,
                        "barcode" to barcode.trim().take(64),
                        "purchasePrice" to purchasePrice,
                        "sellingPrice" to sellingPrice,
                        "quantity" to quantity,
                        "unit" to unit,
                        "lowStockAlert" to lowStockAlert,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStockItem(shop: Shop, itemId: String): Result<Unit> {
        val path = "shops/${shop.id}/items/$itemId"
        return try {
            val uid = requireUserUid()
            require(shop.ownerId == uid) { "Only owner can delete items" }
            db.collection("shops").document(shop.id).collection("items").document(itemId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun recordStockIn(
        shop: Shop,
        item: StockItem,
        addedQuantity: Double,
        note: String
    ): Result<Unit> {
        val path = "shops/${shop.id}/items/${item.id}"
        return try {
            val uid = requireUserUid()
            require(shop.ownerId == uid) { "Only owner can record stock-in" }
            require(addedQuantity > 0.0) { "Stock-in quantity must be positive" }

            val batch = db.batch()
            val itemRef = db.collection("shops").document(shop.id).collection("items").document(item.id)
            val logRef = db.collection("shops").document(shop.id).collection("stockLogs").document()

            batch.update(
                itemRef,
                mapOf(
                    "quantity" to (item.quantity + addedQuantity),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                logRef,
                mapOf(
                    "shopId" to shop.id,
                    "ownerId" to shop.ownerId,
                    "allowedEmails" to shop.allowedEmails,
                    "itemId" to item.id,
                    "itemName" to item.name,
                    "changeType" to "STOCK_IN",
                    "quantityDelta" to addedQuantity,
                    "unit" to item.unit,
                    "note" to note.trim().take(150),
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createCustomer(
        shop: Shop,
        name: String,
        whatsappNumber: String
    ): Result<Customer> {
        var path = "shops/${shop.id}/customers"
        return try {
            requireUserUid()
            val cleanName = name.trim().take(80)
            val cleanPhone = whatsappNumber.trim().take(20)
            require(cleanName.isNotEmpty()) { "Customer name required" }

            val docRef = db.collection("shops").document(shop.id).collection("customers").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "shopId" to shop.id,
                    "ownerId" to shop.ownerId,
                    "allowedEmails" to shop.allowedEmails,
                    "name" to cleanName,
                    "whatsappNumber" to cleanPhone,
                    "udhaarBalance" to 0.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(
                Customer(
                    id = docRef.id,
                    shopId = shop.id,
                    ownerId = shop.ownerId,
                    allowedEmails = shop.allowedEmails,
                    name = cleanName,
                    whatsappNumber = cleanPhone,
                    udhaarBalance = 0.0
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordUdhaarPayment(
        shop: Shop,
        customer: Customer,
        amountPaid: Double
    ): Result<Unit> {
        val path = "shops/${shop.id}/customers/${customer.id}"
        return try {
            requireUserUid()
            require(amountPaid > 0.0) { "Payment amount must be greater than zero" }
            val newBalance = (customer.udhaarBalance - amountPaid).coerceAtLeast(0.0)
            db.collection("shops").document(shop.id)
                .collection("customers").document(customer.id)
                .update(
                    mapOf(
                        "udhaarBalance" to newBalance,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveBillAtomically(
        shop: Shop,
        customer: Customer?,
        walkInName: String,
        walkInWhatsapp: String,
        cart: List<CartEntry>,
        discount: Double,
        paidAmount: Double,
        staffDisplayName: String
    ): Result<Bill> {
        var path = "shops/${shop.id}/bills"
        return try {
            val uid = requireUserUid()
            require(cart.isNotEmpty() && cart.size <= 50) { "Cart must have 1 to 50 items" }

            val subtotal = cart.sumOf { it.lineTotal }
            val cleanDiscount = discount.coerceIn(0.0, subtotal)
            val totalAmount = (subtotal - cleanDiscount).coerceAtLeast(0.0)
            val cleanPaid = paidAmount.coerceIn(0.0, totalAmount)
            val pendingAmount = (totalAmount - cleanPaid).coerceAtLeast(0.0)
            val totalProfit = cart.sumOf { it.lineProfit } - cleanDiscount

            val status = when {
                pendingAmount <= 0.01 -> PaymentStatus.PAID.code
                cleanPaid <= 0.01 -> PaymentStatus.UDHAAR.code
                else -> PaymentStatus.PARTIAL.code
            }

            val seq = shop.nextBillNumber.coerceAtLeast(1L)
            val billNumber = "INV-${seq.toString().padStart(4, '0')}"
            val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val resolvedCustomerName = (customer?.name ?: walkInName).trim().ifEmpty { "Walk-in Customer" }.take(80)
            val resolvedCustomerPhone = (customer?.whatsappNumber ?: walkInWhatsapp).trim().take(20)
            val resolvedCustomerId = customer?.id ?: ""

            val shopRef = db.collection("shops").document(shop.id)
            val billRef = shopRef.collection("bills").document()
            path = billRef.path

            val lineItems = cart.map { entry ->
                BillLineItem(
                    itemId = entry.item.id,
                    name = entry.item.name,
                    unit = entry.item.unit,
                    quantity = entry.quantity,
                    sellingPrice = entry.item.sellingPrice,
                    purchasePrice = entry.item.purchasePrice,
                    lineTotal = entry.lineTotal
                )
            }

            val batch = db.batch()
            batch.set(
                billRef,
                mapOf(
                    "shopId" to shop.id,
                    "ownerId" to shop.ownerId,
                    "allowedEmails" to shop.allowedEmails,
                    "billNumber" to billNumber,
                    "billSequence" to seq,
                    "customerId" to resolvedCustomerId,
                    "customerName" to resolvedCustomerName,
                    "customerWhatsapp" to resolvedCustomerPhone,
                    "createdByUid" to uid,
                    "createdByName" to staffDisplayName.trim().ifEmpty { "Shopkeeper" }.take(80),
                    "items" to lineItems.map { it.toMap() },
                    "subtotal" to subtotal,
                    "discount" to cleanDiscount,
                    "totalAmount" to totalAmount,
                    "paidAmount" to cleanPaid,
                    "pendingAmount" to pendingAmount,
                    "totalProfit" to totalProfit,
                    "paymentStatus" to status,
                    "dateKey" to dateKey,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Increment nextBillNumber on Shop
            batch.update(
                shopRef,
                mapOf(
                    "nextBillNumber" to (seq + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Decrement stock automatically & record sale stockLog
            for (entry in cart) {
                val itemRef = shopRef.collection("items").document(entry.item.id)
                val newQty = (entry.item.quantity - entry.quantity).coerceAtLeast(0.0)
                batch.update(
                    itemRef,
                    mapOf(
                        "quantity" to newQty,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val logRef = shopRef.collection("stockLogs").document()
                batch.set(
                    logRef,
                    mapOf(
                        "shopId" to shop.id,
                        "ownerId" to shop.ownerId,
                        "allowedEmails" to shop.allowedEmails,
                        "itemId" to entry.item.id,
                        "itemName" to entry.item.name,
                        "changeType" to "SALE",
                        "quantityDelta" to -entry.quantity,
                        "unit" to entry.item.unit,
                        "note" to billNumber,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // Update customer Udhaar balance if pending > 0 and customer is selected
            if (customer != null && pendingAmount > 0.01) {
                val custRef = shopRef.collection("customers").document(customer.id)
                batch.update(
                    custRef,
                    mapOf(
                        "udhaarBalance" to (customer.udhaarBalance + pendingAmount),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()

            Result.success(
                Bill(
                    id = billRef.id,
                    shopId = shop.id,
                    ownerId = shop.ownerId,
                    allowedEmails = shop.allowedEmails,
                    billNumber = billNumber,
                    billSequence = seq,
                    customerId = resolvedCustomerId,
                    customerName = resolvedCustomerName,
                    customerWhatsapp = resolvedCustomerPhone,
                    createdByUid = uid,
                    createdByName = staffDisplayName,
                    items = lineItems,
                    subtotal = subtotal,
                    discount = cleanDiscount,
                    totalAmount = totalAmount,
                    paidAmount = cleanPaid,
                    pendingAmount = pendingAmount,
                    totalProfit = totalProfit,
                    paymentStatus = status,
                    dateKey = dateKey
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    companion object {
        @Volatile
        private var configuredDb: FirebaseFirestore? = null

        fun createConfiguredFirestore(appContext: Context): FirebaseFirestore {
            return configuredDb ?: synchronized(this) {
                configuredDb ?: run {
                    val databaseId = appContext.getString(R.string.firestore_database_id)
                    val instance = FirebaseFirestore.getInstance(databaseId)
                    try {
                        val settings = FirebaseFirestoreSettings.Builder()
                            .setLocalCacheSettings(
                                PersistentCacheSettings.newBuilder()
                                    .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                                    .build()
                            )
                            .build()
                        instance.firestoreSettings = settings
                    } catch (_: IllegalStateException) {
                        // Settings already initialized on this instance
                    }
                    configuredDb = instance
                    instance
                }
            }
        }
    }
}
