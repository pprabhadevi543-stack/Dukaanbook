package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.i18n.AppLanguage
import com.example.i18n.AppStrings
import com.example.i18n.StringProvider
import com.example.model.ItemUnit
import com.example.model.StockItem
import com.example.model.UserRole
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.theme.AlertRed
import com.example.ui.theme.AlertRedContainer
import com.example.ui.theme.PaidGreen
import com.example.ui.theme.PaidGreenContainer
import com.example.ui.theme.PartialAmber
import com.example.ui.theme.PartialAmberContainer
import com.example.util.Formatters

@Composable
fun StockScreen(
    strings: AppStrings,
    language: AppLanguage,
    role: UserRole,
    items: List<StockItem>,
    initialStockInItem: StockItem? = null,
    onConsumeInitialStockIn: () -> Unit = {},
    onSaveItem: (
        existingId: String?,
        name: String,
        category: String,
        barcode: String,
        purchasePrice: Double,
        sellingPrice: Double,
        quantity: Double,
        unit: String,
        lowStockAlert: Double
    ) -> Unit,
    onDeleteItem: (String) -> Unit,
    onStockIn: (StockItem, Double, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var onlyLowStock by remember { mutableStateOf(false) }
    var showScannerForSearch by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<StockItem?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var stockInTarget by remember(initialStockInItem) { mutableStateOf(initialStockInItem) }

    val filtered = remember(items, searchQuery, onlyLowStock) {
        val q = searchQuery.trim().lowercase()
        items.filter { item ->
            val matchesQuery = q.isEmpty() ||
                item.name.lowercase().contains(q) ||
                item.category.lowercase().contains(q) ||
                item.barcode.lowercase().contains(q)
            val matchesLow = !onlyLowStock || item.isLowStock
            matchesQuery && matchesLow
        }
    }

    Scaffold(
        modifier = modifier,
        floatingActionButton = {
            if (role == UserRole.OWNER) {
                FloatingActionButton(
                    onClick = {
                        editingItem = null
                        showAddDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.testTag("add_stock_item_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = strings.addItem)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(strings.searchStockHint) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stock_search_input")
                )
                Button(
                    onClick = { showScannerForSearch = true },
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("stock_scan_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = strings.scanBarcode)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !onlyLowStock,
                    onClick = { onlyLowStock = false },
                    label = { Text("${strings.filterAll} (${items.size})") },
                    modifier = Modifier.height(48.dp)
                )
                FilterChip(
                    selected = onlyLowStock,
                    onClick = { onlyLowStock = !onlyLowStock },
                    label = { Text("${strings.lowStockBadge} (${items.count { it.isLowStock }})") },
                    modifier = Modifier.height(48.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (filtered.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Inventory2,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = strings.emptyStockHint,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { item ->
                        StockItemCard(
                            strings = strings,
                            item = item,
                            isOwner = role == UserRole.OWNER,
                            onEdit = {
                                editingItem = item
                                showAddDialog = true
                            },
                            onDelete = { onDeleteItem(item.id) },
                            onStockIn = { stockInTarget = item }
                        )
                    }
                }
            }
        }
    }

    if (showScannerForSearch) {
        BarcodeScannerDialog(
            strings = strings,
            onBarcodeScanned = { code ->
                searchQuery = code
                showScannerForSearch = false
            },
            onDismiss = { showScannerForSearch = false }
        )
    }

    if (showAddDialog) {
        AddEditStockDialog(
            strings = strings,
            language = language,
            initial = editingItem,
            onSave = { name, category, barcode, purchase, selling, qty, unit, alert ->
                onSaveItem(editingItem?.id, name, category, barcode, purchase, selling, qty, unit, alert)
                showAddDialog = false
                editingItem = null
            },
            onDismiss = {
                showAddDialog = false
                editingItem = null
            }
        )
    }

    stockInTarget?.let { target ->
        StockInDialog(
            strings = strings,
            item = target,
            onConfirm = { addedQty, note ->
                onStockIn(target, addedQty, note)
                stockInTarget = null
                onConsumeInitialStockIn()
            },
            onDismiss = {
                stockInTarget = null
                onConsumeInitialStockIn()
            }
        )
    }
}

@Composable
private fun StockItemCard(
    strings: AppStrings,
    item: StockItem,
    isOwner: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onStockIn: () -> Unit
) {
    val badgeBg = when {
        item.quantity <= 0.0 -> AlertRedContainer
        item.isLowStock -> PartialAmberContainer
        else -> PaidGreenContainer
    }
    val badgeFg = when {
        item.quantity <= 0.0 -> AlertRed
        item.isLowStock -> PartialAmber
        else -> PaidGreen
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stock_item_card_${item.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append(item.category)
                            if (item.barcode.isNotBlank()) append(" • #${item.barcode}")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(color = badgeBg, shape = RoundedCornerShape(10.dp)) {
                    Text(
                        text = "${Formatters.qty(item.quantity)} ${strings.unitLabel(item.unit)}",
                        color = badgeFg,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${Formatters.rupee(item.sellingPrice)} / ${strings.unitLabel(item.unit)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    if (isOwner) {
                        Text(
                            text = "${strings.purchasePrice}: ${Formatters.rupee(item.purchasePrice)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isOwner) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = onStockIn,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("stock_in_btn_${item.id}")
                        ) {
                            Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.stockInAction)
                        }
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.testTag("edit_item_btn_${item.id}")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = strings.editItem)
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_item_btn_${item.id}")
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = strings.deleteItem,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddEditStockDialog(
    strings: AppStrings,
    language: AppLanguage,
    initial: StockItem?,
    onSave: (
        name: String,
        category: String,
        barcode: String,
        purchasePrice: Double,
        sellingPrice: Double,
        quantity: Double,
        unit: String,
        lowStockAlert: Double
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val categories = if (language == AppLanguage.HI) StringProvider.defaultCategoriesHi else StringProvider.defaultCategoriesEn
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: categories.first()) }
    var barcode by remember { mutableStateOf(initial?.barcode ?: "") }
    var purchaseText by remember { mutableStateOf(initial?.purchasePrice?.let { Formatters.qty(it) } ?: "") }
    var sellingText by remember { mutableStateOf(initial?.sellingPrice?.let { Formatters.qty(it) } ?: "") }
    var qtyText by remember { mutableStateOf(initial?.quantity?.let { Formatters.qty(it) } ?: "") }
    var unit by remember { mutableStateOf(initial?.unit ?: ItemUnit.PCS.code) }
    var alertText by remember { mutableStateOf(initial?.lowStockAlert?.let { Formatters.qty(it) } ?: "5") }
    var showBarcodeScanner by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initial == null) strings.addItem else strings.editItem)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.itemName) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("item_name_input")
                )

                Text(text = strings.category, style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text(strings.barcodeOptional) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { showBarcodeScanner = true },
                        modifier = Modifier.testTag("dialog_scan_barcode_button")
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = strings.scanBarcode)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = purchaseText,
                        onValueChange = { purchaseText = it },
                        label = { Text(strings.purchasePrice) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("item_purchase_input")
                    )
                    OutlinedTextField(
                        value = sellingText,
                        onValueChange = { sellingText = it },
                        label = { Text(strings.sellingPrice) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("item_selling_input")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text(strings.quantity) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("item_qty_input")
                    )
                    OutlinedTextField(
                        value = alertText,
                        onValueChange = { alertText = it },
                        label = { Text(strings.lowStockThreshold) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(text = strings.unit, style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ItemUnit.entries.forEach { u ->
                        FilterChip(
                            selected = unit == u.code,
                            onClick = { unit = u.code },
                            label = { Text(strings.unitLabel(u.code)) },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sell = sellingText.toDoubleOrNull() ?: 0.0
                    val purch = purchaseText.toDoubleOrNull() ?: 0.0
                    val qty = qtyText.toDoubleOrNull() ?: 0.0
                    val alert = alertText.toDoubleOrNull() ?: 5.0
                    if (name.isNotBlank() && sell >= 0.0 && qty >= 0.0) {
                        onSave(name, category, barcode, purch, sell, qty, unit, alert)
                    }
                },
                enabled = name.isNotBlank() && (sellingText.toDoubleOrNull() ?: -1.0) >= 0.0,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("save_stock_item_button")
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

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            strings = strings,
            onBarcodeScanned = { code ->
                barcode = code
                showBarcodeScanner = false
            },
            onDismiss = { showBarcodeScanner = false }
        )
    }
}

@Composable
private fun StockInDialog(
    strings: AppStrings,
    item: StockItem,
    onConfirm: (Double, String) -> Unit,
    onDismiss: () -> Unit
) {
    var qtyText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.stockInTitle}: ${item.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text("${strings.addQtyLabel} (${strings.unitLabel(item.unit)})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stock_in_qty_input")
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(strings.purchaseNoteHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = qtyText.toDoubleOrNull() ?: 0.0
                    if (qty > 0.0) onConfirm(qty, note)
                },
                enabled = (qtyText.toDoubleOrNull() ?: 0.0) > 0.0,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("confirm_stock_in_button")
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
