package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.AppLanguage
import com.example.i18n.AppStrings
import com.example.model.Bill
import com.example.model.CartEntry
import com.example.model.Customer
import com.example.model.Shop
import com.example.model.StockItem
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.theme.AlertRed
import com.example.ui.theme.PaidGreen
import com.example.util.Formatters
import com.example.util.PdfBillGenerator
import com.example.util.WhatsAppHelper
import kotlinx.coroutines.launch

@Composable
fun BillingScreen(
    strings: AppStrings,
    language: AppLanguage,
    shop: Shop,
    items: List<StockItem>,
    customers: List<Customer>,
    cart: List<CartEntry>,
    isBusy: Boolean,
    onAddToCart: (StockItem) -> Unit,
    onUpdateCartQty: (String, Double) -> Unit,
    onCreateCustomer: (String, String, (Customer) -> Unit) -> Unit,
    onSaveBill: (
        customer: Customer?,
        walkInName: String,
        walkInWhatsapp: String,
        discount: Double,
        paidAmount: Double,
        onSaved: (Shop, Bill) -> Unit
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedCustomer by remember { mutableStateOf<Customer?>(null) }
    var walkInPhone by remember { mutableStateOf("") }
    var itemSearch by remember { mutableStateOf("") }
    var discountText by remember { mutableStateOf("") }
    var paidText by remember { mutableStateOf("") }
    var customPaidEdited by remember { mutableStateOf(false) }

    var showScanner by remember { mutableStateOf(false) }
    var showNewCustomerDialog by remember { mutableStateOf(false) }
    var savedReceipt by remember { mutableStateOf<Pair<Shop, Bill>?>(null) }

    val subtotal = cart.sumOf { it.lineTotal }
    val discount = (discountText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, subtotal)
    val grandTotal = (subtotal - discount).coerceAtLeast(0.0)

    LaunchedEffect(grandTotal, customPaidEdited) {
        if (!customPaidEdited) {
            paidText = if (grandTotal > 0.0) Formatters.qty(grandTotal) else ""
        }
    }

    val paidAmount = (paidText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, grandTotal)
    val pendingUdhaar = (grandTotal - paidAmount).coerceAtLeast(0.0)

    val matchingItems = remember(items, itemSearch) {
        val q = itemSearch.trim().lowercase()
        items.filter { item ->
            item.quantity > 0.0 && (
                q.isEmpty() ||
                    item.name.lowercase().contains(q) ||
                    item.barcode.lowercase().contains(q)
                )
        }.take(20)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Customer Picker Section
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.selectCustomer,
                            style = MaterialTheme.typography.titleMedium
                        )
                        OutlinedButton(
                            onClick = { showNewCustomerDialog = true },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_customer_button")
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.addNewCustomer)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedCustomer == null,
                                onClick = { selectedCustomer = null },
                                label = { Text(strings.walkInCustomer) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                        items(customers, key = { it.id }) { customer ->
                            FilterChip(
                                selected = selectedCustomer?.id == customer.id,
                                onClick = { selectedCustomer = customer },
                                label = {
                                    Text(
                                        if (customer.udhaarBalance > 0.0) {
                                            "${customer.name} (${Formatters.rupee(customer.udhaarBalance)})"
                                        } else customer.name
                                    )
                                },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }

                    if (selectedCustomer == null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = walkInPhone,
                            onValueChange = { walkInPhone = it },
                            label = { Text(strings.whatsappNumber) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("walkin_phone_input")
                        )
                    }
                }
            }
        }

        // Item Picker & Barcode Scan
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = strings.addItemsToBill,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = itemSearch,
                            onValueChange = { itemSearch = it },
                            placeholder = { Text(strings.searchStockHint) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bill_item_search_input")
                        )
                        Button(
                            onClick = { showScanner = true },
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("bill_scan_barcode_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = strings.scanBarcode)
                        }
                    }

                    if (matchingItems.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(matchingItems, key = { it.id }) { stockItem ->
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .clickable { onAddToCart(stockItem) }
                                        .testTag("quick_add_item_${stockItem.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = stockItem.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${Formatters.rupee(stockItem.sellingPrice)} • ${Formatters.qty(stockItem.quantity)} ${strings.unitLabel(stockItem.unit)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Cart Items
        if (cart.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Text(
                        text = strings.cartEmptyHint,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                    )
                }
            }
        } else {
            items(cart, key = { it.item.id }) { entry ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.item.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${Formatters.rupee(entry.item.sellingPrice)} / ${strings.unitLabel(entry.item.unit)}  →  ${Formatters.rupee(entry.lineTotal)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val step = if (entry.item.unit == "pcs") 1.0 else 0.5
                                    onUpdateCartQty(entry.item.id, entry.quantity - step)
                                },
                                modifier = Modifier.testTag("cart_minus_${entry.item.id}")
                            ) {
                                Icon(
                                    imageVector = if (entry.quantity <= 1.0 && entry.item.unit == "pcs") Icons.Default.DeleteOutline else Icons.Default.Remove,
                                    contentDescription = "Decrease"
                                )
                            }
                            Text(
                                text = Formatters.qty(entry.quantity),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            IconButton(
                                onClick = {
                                    val step = if (entry.item.unit == "pcs") 1.0 else 0.5
                                    onUpdateCartQty(entry.item.id, entry.quantity + step)
                                },
                                modifier = Modifier.testTag("cart_plus_${entry.item.id}")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase")
                            }
                        }
                    }
                }
            }
        }

        // Totals & Payment Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.subtotal, style = MaterialTheme.typography.bodyLarge)
                        Text(Formatters.rupee(subtotal), style = MaterialTheme.typography.titleMedium)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = discountText,
                            onValueChange = { discountText = it },
                            label = { Text(strings.discountLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bill_discount_input")
                        )
                        OutlinedTextField(
                            value = paidText,
                            onValueChange = {
                                customPaidEdited = true
                                paidText = it
                            },
                            label = { Text(strings.paidAmountLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bill_paid_input")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = pendingUdhaar <= 0.01 && grandTotal > 0.0,
                            onClick = {
                                customPaidEdited = true
                                paidText = Formatters.qty(grandTotal)
                            },
                            label = { Text(strings.fullPaidBtn) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("full_paid_chip")
                        )
                        FilterChip(
                            selected = paidAmount <= 0.01 && grandTotal > 0.0,
                            onClick = {
                                customPaidEdited = true
                                paidText = "0"
                            },
                            label = { Text(strings.fullUdhaarBtn) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("full_udhaar_chip")
                        )
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.grandTotal,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = Formatters.rupee(grandTotal),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.pendingUdhaarLabel, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = Formatters.rupee(pendingUdhaar),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (pendingUdhaar > 0.01) AlertRed else PaidGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = {
                            if (cart.isEmpty()) {
                                Toast.makeText(context, strings.emptyCartError, Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            onSaveBill(
                                selectedCustomer,
                                strings.walkInCustomer,
                                walkInPhone,
                                discount,
                                paidAmount
                            ) { savedShop, bill ->
                                customPaidEdited = false
                                discountText = ""
                                walkInPhone = ""
                                savedReceipt = savedShop to bill

                                val msg = WhatsAppHelper.buildBillMessage(savedShop, bill, language)
                                if (savedShop.whatsappAutoEnabled &&
                                    savedShop.whatsappPhoneNumberId.isNotBlank() &&
                                    savedShop.whatsappAccessToken.isNotBlank() &&
                                    bill.customerWhatsapp.isNotBlank()
                                ) {
                                    scope.launch {
                                        val cloudRes = WhatsAppHelper.sendViaCloudApi(
                                            savedShop,
                                            bill.customerWhatsapp,
                                            msg
                                        )
                                        if (cloudRes.isFailure) {
                                            WhatsAppHelper.openWhatsAppWithMessage(
                                                context,
                                                bill.customerWhatsapp,
                                                msg
                                            )
                                        } else {
                                            Toast.makeText(context, strings.billSavedSuccess, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                } else {
                                    WhatsAppHelper.openWhatsAppWithMessage(
                                        context,
                                        bill.customerWhatsapp,
                                        msg
                                    )
                                }
                            }
                        },
                        enabled = cart.isNotEmpty() && !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .testTag("save_and_whatsapp_bill_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.saveAndSendWhatsapp, style = MaterialTheme.typography.titleMedium)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (cart.isEmpty()) return@OutlinedButton
                            onSaveBill(
                                selectedCustomer,
                                strings.walkInCustomer,
                                walkInPhone,
                                discount,
                                paidAmount
                            ) { savedShop, bill ->
                                customPaidEdited = false
                                discountText = ""
                                walkInPhone = ""
                                savedReceipt = savedShop to bill
                                Toast.makeText(context, strings.billSavedSuccess, Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = cart.isNotEmpty() && !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_bill_only_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(strings.saveBillOnly, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }

    if (showScanner) {
        BarcodeScannerDialog(
            strings = strings,
            onBarcodeScanned = { code ->
                showScanner = false
                val found = items.firstOrNull { it.barcode.equals(code, ignoreCase = true) }
                if (found != null && found.quantity > 0.0) {
                    onAddToCart(found)
                } else {
                    itemSearch = code
                }
            },
            onDismiss = { showScanner = false }
        )
    }

    if (showNewCustomerDialog) {
        NewCustomerDialog(
            strings = strings,
            onCreate = { name, phone ->
                onCreateCustomer(name, phone) { created ->
                    selectedCustomer = created
                    showNewCustomerDialog = false
                }
            },
            onDismiss = { showNewCustomerDialog = false }
        )
    }

    savedReceipt?.let { (billShop, bill) ->
        BillReceiptDialog(
            strings = strings,
            language = language,
            shop = billShop,
            bill = bill,
            onDismiss = { savedReceipt = null }
        )
    }
}

@Composable
private fun NewCustomerDialog(
    strings: AppStrings,
    onCreate: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addNewCustomer) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.customerName) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_customer_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(strings.whatsappNumber) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_customer_phone_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onCreate(name, phone) },
                enabled = name.isNotBlank(),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("confirm_new_customer_button")
            ) {
                Text(strings.saveBtn)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text(strings.cancelBtn)
            }
        }
    )
}

@Composable
fun BillReceiptDialog(
    strings: AppStrings,
    language: AppLanguage,
    shop: Shop,
    bill: Bill,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.billDetailsTitle} • ${bill.billNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(shop.shopName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "${bill.customerName}  •  ${Formatters.formatDateTime(bill.createdAt, bill.dateKey)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                bill.items.forEach { line ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "${line.name} (${Formatters.qty(line.quantity)} ${strings.unitLabel(line.unit)})",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(Formatters.rupee(line.lineTotal), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(strings.grandTotal, fontWeight = FontWeight.Bold)
                    Text(Formatters.rupee(bill.totalAmount), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(strings.paidAmountLabel)
                    Text(Formatters.rupee(bill.paidAmount))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(strings.pendingUdhaarLabel)
                    Text(
                        Formatters.rupee(bill.pendingAmount),
                        color = if (bill.pendingAmount > 0.0) AlertRed else PaidGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { PdfBillGenerator.printBillPdf(context, shop, bill, language) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("print_pdf_button")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.printPdf)
                    }
                    OutlinedButton(
                        onClick = { PdfBillGenerator.shareBillPdf(context, shop, bill, language) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("share_pdf_button")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.sharePdf)
                    }
                }
                Button(
                    onClick = {
                        val msg = WhatsAppHelper.buildBillMessage(shop, bill, language)
                        WhatsAppHelper.openWhatsAppWithMessage(context, bill.customerWhatsapp, msg)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("receipt_whatsapp_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.sendWhatsapp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text(strings.cancelBtn)
            }
        }
    )
}
