package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.model.Bill
import com.example.model.Customer
import com.example.model.Shop
import com.example.model.StockItem
import java.io.File
import java.io.OutputStream

object ExcelExportHelper {
    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun buildSpreadsheetXml(
        shop: Shop,
        items: List<StockItem>,
        bills: List<Bill>,
        customers: List<Customer>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<?mso-application progid="Excel.Sheet"?>""")
        sb.appendLine("""<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">""")

        // Sheet 1: Stock Inventory
        sb.appendLine("""  <Worksheet ss:Name="Stock">""")
        sb.appendLine("""    <Table>""")
        appendRow(sb, listOf("Item Name", "Category", "Barcode", "Purchase Price", "Selling Price", "Quantity", "Unit", "Low Stock Alert"))
        for (item in items) {
            appendRow(
                sb,
                listOf(
                    item.name,
                    item.category,
                    item.barcode,
                    item.purchasePrice.toString(),
                    item.sellingPrice.toString(),
                    item.quantity.toString(),
                    item.unit,
                    item.lowStockAlert.toString()
                )
            )
        }
        sb.appendLine("""    </Table>""")
        sb.appendLine("""  </Worksheet>""")

        // Sheet 2: Bills
        sb.appendLine("""  <Worksheet ss:Name="Bills">""")
        sb.appendLine("""    <Table>""")
        appendRow(sb, listOf("Bill No", "Date", "Customer", "WhatsApp", "Subtotal", "Discount", "Total", "Paid", "Pending Udhaar", "Profit", "Status", "Billed By"))
        for (bill in bills) {
            appendRow(
                sb,
                listOf(
                    bill.billNumber,
                    bill.dateKey,
                    bill.customerName,
                    bill.customerWhatsapp,
                    bill.subtotal.toString(),
                    bill.discount.toString(),
                    bill.totalAmount.toString(),
                    bill.paidAmount.toString(),
                    bill.pendingAmount.toString(),
                    bill.totalProfit.toString(),
                    bill.paymentStatus,
                    bill.createdByName
                )
            )
        }
        sb.appendLine("""    </Table>""")
        sb.appendLine("""  </Worksheet>""")

        // Sheet 3: Customers & Udhaar Ledger
        sb.appendLine("""  <Worksheet ss:Name="Customers_Udhaar">""")
        sb.appendLine("""    <Table>""")
        appendRow(sb, listOf("Shop", "Customer Name", "WhatsApp", "Pending Udhaar"))
        for (cust in customers) {
            appendRow(
                sb,
                listOf(
                    shop.shopName,
                    cust.name,
                    cust.whatsappNumber,
                    cust.udhaarBalance.toString()
                )
            )
        }
        sb.appendLine("""    </Table>""")
        sb.appendLine("""  </Worksheet>""")

        sb.appendLine("""</Workbook>""")
        return sb.toString()
    }

    private fun appendRow(sb: StringBuilder, cells: List<String>) {
        sb.appendLine("      <Row>")
        for (cell in cells) {
            val isNumeric = cell.toDoubleOrNull() != null && cell.isNotBlank() && !cell.startsWith("0") || cell == "0" || cell == "0.0"
            val type = if (isNumeric && !cell.contains("+")) "Number" else "String"
            sb.appendLine("""        <Cell><Data ss:Type="$type">${escapeXml(cell)}</Data></Cell>""")
        }
        sb.appendLine("      </Row>")
    }

    fun writeToUri(
        context: Context,
        uri: Uri,
        shop: Shop,
        items: List<StockItem>,
        bills: List<Bill>,
        customers: List<Customer>
    ): Boolean {
        return try {
            val xml = buildSpreadsheetXml(shop, items, bills, customers)
            context.contentResolver.openOutputStream(uri)?.use { out: OutputStream ->
                out.write(xml.toByteArray(Charsets.UTF_8))
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareExcelBackup(
        context: Context,
        shop: Shop,
        items: List<StockItem>,
        bills: List<Bill>,
        customers: List<Customer>
    ) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeShop = shop.shopName.replace(Regex("[^a-zA-Z0-9]+"), "_").ifEmpty { "DukaanBook" }
        val file = File(dir, "${safeShop}_Backup_${Formatters.todayDateKey()}.xls")
        file.writeText(buildSpreadsheetXml(shop, items, bills, customers), Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.ms-excel"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${shop.shopName} Excel Backup")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Excel Backup").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
