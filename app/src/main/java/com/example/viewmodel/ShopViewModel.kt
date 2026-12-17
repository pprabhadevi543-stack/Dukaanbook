package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ShopRepository
import com.example.model.Bill
import com.example.model.CartEntry
import com.example.model.Customer
import com.example.model.Shop
import com.example.model.StaffMember
import com.example.model.StockItem
import com.example.model.StockLog
import com.example.model.UiState
import com.example.model.UserRole
import com.example.util.Formatters
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

data class DailySalesSummary(
    val todaySales: Double = 0.0,
    val todayProfit: Double = 0.0,
    val todayPaid: Double = 0.0,
    val todayUdhaar: Double = 0.0,
    val todayBillCount: Int = 0,
    val last7Days: List<Pair<String, Double>> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class ShopViewModel(
    private val repository: ShopRepository,
    val currentUserId: String,
    val currentUserEmail: String,
    val currentUserName: String
) : ViewModel() {

    private fun <T> Flow<T>.toSafeUiState(tagLabel: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $tagLabel", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $tagLabel"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private val _refreshTrigger = MutableStateFlow(0)
    private val _selectedShopId = MutableStateFlow<String?>(null)

    val shopsState: StateFlow<UiState<List<Shop>>> = _refreshTrigger
        .flatMapLatest { repository.observeMyShops() }
        .toSafeUiState("shops")

    val selectedShop: StateFlow<Shop?> = combine(shopsState, _selectedShopId) { state, explicitId ->
        val list = (state as? UiState.Success)?.data.orEmpty()
        list.firstOrNull { it.id == explicitId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val userRole: StateFlow<UserRole> = selectedShop.map { shop ->
        if (shop != null && shop.ownerId == currentUserId) UserRole.OWNER else UserRole.STAFF
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserRole.STAFF)

    val itemsState: StateFlow<UiState<List<StockItem>>> = selectedShop
        .flatMapLatest { shop ->
            if (shop == null) flowOf(emptyList()) else repository.observeItems(shop.id)
        }
        .toSafeUiState("items")

    val customersState: StateFlow<UiState<List<Customer>>> = selectedShop
        .flatMapLatest { shop ->
            if (shop == null) flowOf(emptyList()) else repository.observeCustomers(shop.id)
        }
        .toSafeUiState("customers")

    val billsState: StateFlow<UiState<List<Bill>>> = selectedShop
        .flatMapLatest { shop ->
            if (shop == null) flowOf(emptyList()) else repository.observeBills(shop.id)
        }
        .toSafeUiState("bills")

    val staffState: StateFlow<UiState<List<StaffMember>>> = selectedShop
        .flatMapLatest { shop ->
            if (shop == null) flowOf(emptyList()) else repository.observeStaff(shop.id)
        }
        .toSafeUiState("staff")

    val stockLogsState: StateFlow<UiState<List<StockLog>>> = selectedShop
        .flatMapLatest { shop ->
            if (shop == null) flowOf(emptyList()) else repository.observeStockLogs(shop.id)
        }
        .toSafeUiState("stockLogs")

    val dailySummary: StateFlow<DailySalesSummary> = billsState.map { state ->
        val bills = (state as? UiState.Success)?.data.orEmpty()
        val today = Formatters.todayDateKey()
        val todayBills = bills.filter { it.dateKey == today }

        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val shortDayFmt = SimpleDateFormat("dd/MM", Locale.US)
        val cal = Calendar.getInstance()
        val dayBuckets = (6 downTo 0).map { offset ->
            val dayCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
            val key = dateFmt.format(dayCal.time)
            val label = shortDayFmt.format(dayCal.time)
            val daySum = bills.filter { it.dateKey == key }.sumOf { it.totalAmount }
            label to daySum
        }

        DailySalesSummary(
            todaySales = todayBills.sumOf { it.totalAmount },
            todayProfit = todayBills.sumOf { it.totalProfit },
            todayPaid = todayBills.sumOf { it.paidAmount },
            todayUdhaar = todayBills.sumOf { it.pendingAmount },
            todayBillCount = todayBills.size,
            last7Days = dayBuckets
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DailySalesSummary())

    // Cart state for Create Bill
    private val _cart = MutableStateFlow<List<CartEntry>>(emptyList())
    val cart: StateFlow<List<CartEntry>> = _cart.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    fun refreshShops() {
        _refreshTrigger.value += 1
    }

    fun selectShop(shopId: String) {
        _selectedShopId.value = shopId
        _cart.value = emptyList()
    }

    fun addToCart(item: StockItem, deltaQty: Double = 1.0) {
        val current = _cart.value.toMutableList()
        val idx = current.indexOfFirst { it.item.id == item.id }
        if (idx >= 0) {
            val existing = current[idx]
            val nextQty = (existing.quantity + deltaQty).coerceAtMost(item.quantity.coerceAtLeast(existing.quantity))
            if (nextQty > 0.0) current[idx] = existing.copy(item = item, quantity = nextQty)
        } else {
            val startQty = if (item.quantity >= deltaQty) deltaQty else item.quantity.coerceAtLeast(0.0)
            if (startQty > 0.0) current.add(CartEntry(item, startQty))
        }
        _cart.value = current
    }

    fun updateCartQty(itemId: String, newQty: Double) {
        if (newQty <= 0.0) {
            _cart.value = _cart.value.filterNot { it.item.id == itemId }
        } else {
            _cart.value = _cart.value.map { entry ->
                if (entry.item.id == itemId) {
                    val capped = newQty.coerceAtMost(entry.item.quantity.coerceAtLeast(newQty))
                    entry.copy(quantity = capped)
                } else entry
            }
        }
    }

    fun clearCart() {
        _cart.value = emptyList()
    }

    fun createShop(shopName: String, address: String, phone: String, gstNumber: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.createShop(shopName, address, phone, gstNumber)
            _isBusy.value = false
            res.onSuccess { newId ->
                _selectedShopId.value = newId
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Failed to create shop")
            }
        }
    }

    fun updateShopSettings(
        shopName: String,
        address: String,
        phone: String,
        gstNumber: String,
        logoBase64: String,
        whatsappAutoEnabled: Boolean,
        whatsappPhoneNumberId: String,
        whatsappAccessToken: String,
        successMsg: String
    ) {
        val shop = selectedShop.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateShopSettings(
                shopId = shop.id,
                shopName = shopName,
                address = address,
                phone = phone,
                gstNumber = gstNumber,
                logoBase64 = logoBase64,
                whatsappAutoEnabled = whatsappAutoEnabled,
                whatsappPhoneNumberId = whatsappPhoneNumberId,
                whatsappAccessToken = whatsappAccessToken
            )
            _isBusy.value = false
            res.onSuccess { _messages.tryEmit(successMsg) }
                .onFailure { err -> _messages.tryEmit(err.localizedMessage ?: "Failed to save settings") }
        }
    }

    fun addStaffMember(name: String, email: String, phone: String, onDone: () -> Unit) {
        val shop = selectedShop.value ?: return
        val currentStaff = (staffState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.addStaffMember(shop, currentStaff, name, email, phone)
            _isBusy.value = false
            res.onSuccess { onDone() }
                .onFailure { err -> _messages.tryEmit(err.localizedMessage ?: "Failed to add staff") }
        }
    }

    fun removeStaffMember(member: StaffMember) {
        val shop = selectedShop.value ?: return
        val currentStaff = (staffState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.removeStaffMember(shop, currentStaff, member)
            _isBusy.value = false
            res.onFailure { err -> _messages.tryEmit(err.localizedMessage ?: "Failed to remove staff") }
        }
    }

    fun saveStockItem(
        existingId: String?,
        name: String,
        category: String,
        barcode: String,
        purchasePrice: Double,
        sellingPrice: Double,
        quantity: Double,
        unit: String,
        lowStockAlert: Double,
        onDone: () -> Unit
    ) {
        val shop = selectedShop.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.upsertStockItem(
                shop = shop,
                existingId = existingId,
                name = name,
                category = category,
                barcode = barcode,
                purchasePrice = purchasePrice,
                sellingPrice = sellingPrice,
                quantity = quantity,
                unit = unit,
                lowStockAlert = lowStockAlert
            )
            _isBusy.value = false
            res.onSuccess { onDone() }
                .onFailure { err -> _messages.tryEmit(err.localizedMessage ?: "Failed to save item") }
        }
    }

    fun deleteStockItem(itemId: String) {
        val shop = selectedShop.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteStockItem(shop, itemId)
            _isBusy.value = false
            res.onFailure { err -> _messages.tryEmit(err.localizedMessage ?: "Failed to delete item") }
        }
    }

    fun recordStockIn(item: StockItem, addedQty: Double, note: String, onDone: () -> Unit) {
        val shop = selectedShop.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.recordStockIn(shop, item, addedQty, note)
            _isBusy.value = false
            res.onSuccess { onDone() }
                .onFailure { err -> _messages.tryEmit(err.localizedMessage ?: "Failed to add stock") }
        }
    }

    fun createCustomer(name: String, whatsappNumber: String, onCreated: (Customer) -> Unit) {
        val shop = selectedShop.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.createCustomer(shop, name, whatsappNumber)
            _isBusy.value = false
            res.onSuccess { onCreated(it) }
                .onFailure { err -> _messages.tryEmit(err.localizedMessage ?: "Failed to add customer") }
        }
    }

    fun recordUdhaarPayment(customer: Customer, amountPaid: Double, onDone: () -> Unit) {
        val shop = selectedShop.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.recordUdhaarPayment(shop, customer, amountPaid)
            _isBusy.value = false
            res.onSuccess { onDone() }
                .onFailure { err -> _messages.tryEmit(err.localizedMessage ?: "Failed to update udhaar") }
        }
    }

    fun saveBill(
        customer: Customer?,
        walkInName: String,
        walkInWhatsapp: String,
        discount: Double,
        paidAmount: Double,
        onSaved: (Shop, Bill) -> Unit
    ) {
        val shop = selectedShop.value ?: return
        val currentCart = _cart.value
        if (currentCart.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveBillAtomically(
                shop = shop,
                customer = customer,
                walkInName = walkInName,
                walkInWhatsapp = walkInWhatsapp,
                cart = currentCart,
                discount = discount,
                paidAmount = paidAmount,
                staffDisplayName = currentUserName.ifBlank { currentUserEmail }
            )
            _isBusy.value = false
            res.onSuccess { savedBill ->
                _cart.value = emptyList()
                onSaved(shop, savedBill)
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Failed to save bill")
            }
        }
    }

    private companion object {
        const val TAG = "ShopViewModel"
    }
}
