package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.i18n.AppLanguage
import com.example.i18n.AppStrings
import com.example.model.Bill
import com.example.model.Customer
import com.example.model.Shop
import com.example.ui.theme.AlertRed
import com.example.ui.theme.AlertRedContainer
import com.example.ui.theme.PaidGreen
import com.example.ui.theme.PaidGreenContainer
import com.example.ui.theme.PartialAmber
import com.example.ui.theme.PartialAmberContainer
import com.example.util.Formatters
import com.example.util.WhatsAppHelper

@Composable
fun BillsAndLedgerScreen(
    strings: AppStrings,
    language: AppLanguage,
    shop: Shop,
    bills: List<Bill>,
    customers: List<Customer>,
    initialTab: Int = 0,
    onCollectUdhaar: (Customer, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var searchQuery by remember { mutableStateOf("") }
    var billFilter by remember { mutableIntStateOf(0) } // 0=All, 1=Today, 2=Udhaar
    var onlyPendingCustomers by remember { mutableStateOf(true) }
    var selectedBill by remember { mutableStateOf<Bill?>(null) }
    var paymentCustomer by remember { mutableStateOf<Customer?>(null) }

    val today = remember { Formatters.todayDateKey() }

    val filteredBills = remember(bills, searchQuery, billFilter, today) {
        val q = searchQuery.trim().lowercase()
        bills.filter { bill ->
            val matchesQuery = q.isEmpty() ||
                bill.customerName.lowercase().contains(q) ||
                bill.billNumber.lowercase().contains(q) ||
                bill.dateKey.contains(q)
            val matchesFilter = when (billFilter) {
                1 -> bill.dateKey == today
                2 -> bill.pendingAmount > 0.01
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    val filteredCustomers = remember(customers, searchQuery, onlyPendingCustomers) {
        val q = searchQuery.trim().lowercase()
        customers.filter { cust ->
            val matchesQuery = q.isEmpty() ||
                cust.name.lowercase().contains(q) ||
                cust.whatsappNumber.contains(q)
            val matchesPending = !onlyPendingCustomers || cust.udhaarBalance > 0.01
            matchesQuery && matchesPending
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                modifier = Modifier.testTag("tab_bill_history")
            ) {
                Text(strings.billsTab)
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                modifier = Modifier.testTag("tab_udhaar_ledger")
            ) {
                Text(strings.ledgerTab)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(strings.searchBillsHint) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("history_search_input")
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (selectedTab == 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = billFilter == 0,
                    onClick = { billFilter = 0 },
                    label = { Text(strings.filterAll) },
                    modifier = Modifier.height(48.dp)
                )
                FilterChip(
                    selected = billFilter == 1,
                    onClick = { billFilter = 1 },
                    label = { Text(strings.filterToday) },
                    modifier = Modifier.height(48.dp)
                )
                FilterChip(
                    selected = billFilter == 2,
                    onClick = { billFilter = 2 },
                    label = { Text(strings.filterUdhaar) },
                    modifier = Modifier.height(48.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (filteredBills.isEmpty()) {
                EmptyHistoryBox(icon = Icons.Default.ReceiptLong, text = strings.noBillsHint)
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredBills, key = { it.id }) { bill ->
                        BillHistoryCard(
                            strings = strings,
                            bill = bill,
                            onClick = { selectedBill = bill }
                        )
                    }
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = onlyPendingCustomers,
                    onClick = { onlyPendingCustomers = true },
                    label = { Text(strings.onlyPendingUdhaar) },
                    modifier = Modifier.height(48.dp)
                )
                FilterChip(
                    selected = !onlyPendingCustomers,
                    onClick = { onlyPendingCustomers = false },
                    label = { Text("${strings.filterAll} (${customers.size})") },
                    modifier = Modifier.height(48.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (filteredCustomers.isEmpty()) {
                EmptyHistoryBox(icon = Icons.Default.AccountBalanceWallet, text = strings.noCustomersHint)
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredCustomers, key = { it.id }) { cust ->
                        CustomerLedgerCard(
                            strings = strings,
                            customer = cust,
                            onCollect = { paymentCustomer = cust },
                            onSendReminder = {
                                val msg = WhatsAppHelper.buildUdhaarReminderMessage(shop, cust, language)
                                WhatsAppHelper.openWhatsAppWithMessage(context, cust.whatsappNumber, msg)
                            }
                        )
                    }
                }
            }
        }
    }

    selectedBill?.let { bill ->
        BillReceiptDialog(
            strings = strings,
            language = language,
            shop = shop,
            bill = bill,
            onDismiss = { selectedBill = null }
        )
    }

    paymentCustomer?.let { cust ->
        CollectUdhaarDialog(
            strings = strings,
            customer = cust,
            onConfirm = { amount ->
                onCollectUdhaar(cust, amount)
                paymentCustomer = null
            },
            onDismiss = { paymentCustomer = null }
        )
    }
}

@Composable
private fun BillHistoryCard(
    strings: AppStrings,
    bill: Bill,
    onClick: () -> Unit
) {
    val (bg, fg) = when (bill.paymentStatus) {
        "UDHAAR" -> AlertRedContainer to AlertRed
        "PARTIAL" -> PartialAmberContainer to PartialAmber
        else -> PaidGreenContainer to PaidGreen
    }
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bill_card_${bill.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${bill.billNumber} • ${bill.customerName}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = Formatters.formatDateTime(bill.createdAt, bill.dateKey),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.rupee(bill.totalAmount),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = strings.statusLabel(bill.paymentStatus),
                        color = fg,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomerLedgerCard(
    strings: AppStrings,
    customer: Customer,
    onCollect: () -> Unit,
    onSendReminder: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("customer_card_${customer.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = customer.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (customer.whatsappNumber.isNotBlank()) {
                        Text(
                            text = customer.whatsappNumber,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = Formatters.rupee(customer.udhaarBalance),
                    style = MaterialTheme.typography.titleLarge,
                    color = if (customer.udhaarBalance > 0.01) AlertRed else PaidGreen,
                    fontWeight = FontWeight.Bold
                )
            }
            if (customer.udhaarBalance > 0.01) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onCollect,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("collect_udhaar_btn_${customer.id}")
                    ) {
                        Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.receivePayment)
                    }
                    OutlinedButton(
                        onClick = onSendReminder,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("remind_udhaar_btn_${customer.id}")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.sendWhatsappReminder)
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectUdhaarDialog(
    strings: AppStrings,
    customer: Customer,
    onConfirm: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    var amountText by remember { mutableStateOf(Formatters.qty(customer.udhaarBalance)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.receivePayment}: ${customer.name}") },
        text = {
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text(strings.paymentReceivedLabel) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("udhaar_payment_input")
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt > 0.0) onConfirm(amt)
                },
                enabled = (amountText.toDoubleOrNull() ?: 0.0) > 0.0,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("confirm_udhaar_payment_button")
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
private fun EmptyHistoryBox(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(52.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
