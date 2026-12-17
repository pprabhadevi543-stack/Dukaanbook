package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.i18n.AppLanguage
import com.example.i18n.AppStrings
import com.example.model.Bill
import com.example.model.Customer
import com.example.model.Shop
import com.example.model.StaffMember
import com.example.model.StockItem
import com.example.model.UserRole
import com.example.util.ExcelExportHelper
import com.example.util.Formatters
import com.example.util.ImageUtils

@Composable
fun SettingsScreen(
    strings: AppStrings,
    language: AppLanguage,
    role: UserRole,
    userEmail: String,
    shop: Shop,
    staffList: List<StaffMember>,
    items: List<StockItem>,
    bills: List<Bill>,
    customers: List<Customer>,
    isBusy: Boolean,
    onToggleLanguage: () -> Unit,
    onSaveShopSettings: (
        shopName: String,
        address: String,
        phone: String,
        gstNumber: String,
        logoBase64: String,
        whatsappAutoEnabled: Boolean,
        whatsappPhoneNumberId: String,
        whatsappAccessToken: String
    ) -> Unit,
    onAddStaff: (name: String, email: String, phone: String, onDone: () -> Unit) -> Unit,
    onRemoveStaff: (StaffMember) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var shopName by remember(shop.id, shop.shopName) { mutableStateOf(shop.shopName) }
    var address by remember(shop.id, shop.address) { mutableStateOf(shop.address) }
    var phone by remember(shop.id, shop.phone) { mutableStateOf(shop.phone) }
    var gst by remember(shop.id, shop.gstNumber) { mutableStateOf(shop.gstNumber) }
    var logoBase64 by remember(shop.id, shop.logoBase64) { mutableStateOf(shop.logoBase64) }
    var whatsappAuto by remember(shop.id, shop.whatsappAutoEnabled) { mutableStateOf(shop.whatsappAutoEnabled) }
    var whatsappPhoneId by remember(shop.id, shop.whatsappPhoneNumberId) { mutableStateOf(shop.whatsappPhoneNumberId) }
    var whatsappToken by remember(shop.id, shop.whatsappAccessToken) { mutableStateOf(shop.whatsappAccessToken) }

    var showAddStaffDialog by remember { mutableStateOf(false) }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val encoded = ImageUtils.uriToCompressedBase64(context, uri)
            if (encoded != null) logoBase64 = encoded
        }
    }

    val excelSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.ms-excel")
    ) { uri ->
        if (uri != null) {
            val ok = ExcelExportHelper.writeToUri(context, uri, shop, items, bills, customers)
            Toast.makeText(
                context,
                if (ok) "Excel backup saved!" else "Export failed",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Account & Language Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                color = if (role == UserRole.OWNER) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (role == UserRole.OWNER) strings.ownerBadge else strings.staffBadge,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        LanguageToggleChip(language = language, onToggle = onToggleLanguage)
                    }

                    if (role == UserRole.STAFF) {
                        Text(
                            text = strings.staffRestrictedNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.signOut)
                    }
                }
            }
        }

        // Shop Settings Card (Owner editable; Staff read-only)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.shopSettingsTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )

                    val logoBitmap = remember(logoBase64) { ImageUtils.base64ToImageBitmap(logoBase64) }
                    if (logoBitmap != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                bitmap = logoBitmap,
                                contentDescription = "Shop Logo",
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop
                            )
                            if (role == UserRole.OWNER) {
                                TextButton(
                                    onClick = { logoBase64 = "" },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(strings.removeLogoBtn)
                                }
                            }
                        }
                    }

                    if (role == UserRole.OWNER) {
                        OutlinedButton(
                            onClick = {
                                logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("pick_shop_logo_button")
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.pickLogoBtn)
                        }
                    }

                    OutlinedTextField(
                        value = shopName,
                        onValueChange = { shopName = it },
                        label = { Text(strings.shopNameLabel) },
                        enabled = role == UserRole.OWNER,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text(strings.shopAddressLabel) },
                        enabled = role == UserRole.OWNER,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text(strings.shopPhoneLabel) },
                        enabled = role == UserRole.OWNER,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = gst,
                        onValueChange = { gst = it },
                        label = { Text(strings.shopGstLabel) },
                        enabled = role == UserRole.OWNER,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (role == UserRole.OWNER) {
                        Spacer(modifier = Modifier.height(4.dp))
                        // Optional WhatsApp Cloud API toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.whatsappCloudTitle, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    strings.whatsappCloudDesc,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = whatsappAuto,
                                onCheckedChange = { whatsappAuto = it },
                                modifier = Modifier.testTag("whatsapp_cloud_toggle")
                            )
                        }

                        if (whatsappAuto) {
                            OutlinedTextField(
                                value = whatsappPhoneId,
                                onValueChange = { whatsappPhoneId = it },
                                label = { Text(strings.whatsappPhoneIdLabel) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = whatsappToken,
                                onValueChange = { whatsappToken = it },
                                label = { Text(strings.whatsappTokenLabel) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Button(
                            onClick = {
                                onSaveShopSettings(
                                    shopName,
                                    address,
                                    phone,
                                    gst,
                                    logoBase64,
                                    whatsappAuto,
                                    whatsappPhoneId,
                                    whatsappToken
                                )
                            },
                            enabled = shopName.isNotBlank() && !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("save_shop_settings_button")
                        ) {
                            Text(strings.saveSettingsBtn)
                        }
                    }
                }
            }
        }

        // Owner-Only Staff Management Card (Up to 6 staff)
        if (role == UserRole.OWNER) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.staffSectionTitle} (${staffList.size}/6)",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Button(
                                onClick = {
                                    if (staffList.size >= 6) {
                                        Toast.makeText(context, strings.staffLimitReached, Toast.LENGTH_SHORT).show()
                                    } else {
                                        showAddStaffDialog = true
                                    }
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("open_add_staff_button")
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.addStaffBtn)
                            }
                        }

                        Text(
                            text = strings.staffLimitHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        staffList.forEach { member ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(member.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            member.email,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveStaff(member) },
                                        modifier = Modifier.testTag("remove_staff_${member.id}")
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

            // Owner-Only Excel Backup & Export Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = strings.backupExportTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    val safeName = shop.shopName.replace(Regex("[^a-zA-Z0-9]+"), "_").ifEmpty { "DukaanBook" }
                                    excelSaveLauncher.launch("${safeName}_Backup_${Formatters.todayDateKey()}.xls")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("export_excel_save_button")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.exportExcelBtn)
                            }
                            OutlinedButton(
                                onClick = {
                                    ExcelExportHelper.shareExcelBackup(context, shop, items, bills, customers)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("export_excel_share_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.shareExcelBtn)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddStaffDialog) {
        AddStaffDialog(
            strings = strings,
            onConfirm = { name, email, staffPhone ->
                onAddStaff(name, email, staffPhone) {
                    showAddStaffDialog = false
                }
            },
            onDismiss = { showAddStaffDialog = false }
        )
    }
}

@Composable
private fun AddStaffDialog(
    strings: AppStrings,
    onConfirm: (String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addStaffBtn) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.staffNameLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("staff_name_input")
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(strings.staffEmailLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("staff_email_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(strings.shopPhoneLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && email.contains("@")) {
                        onConfirm(name, email, phone)
                    }
                },
                enabled = name.isNotBlank() && email.contains("@"),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("confirm_add_staff_button")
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
