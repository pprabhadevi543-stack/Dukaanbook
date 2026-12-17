package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.i18n.AppLanguage
import com.example.model.Bill
import com.example.model.Shop
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object PdfBillGenerator {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842

    fun generateBillPdf(context: Context, shop: Shop, bill: Bill, language: AppLanguage): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "${bill.billNumber.replace(" ", "_")}.pdf")

        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = doc.startPage(pageInfo)
        drawInvoice(page.canvas, shop, bill, language)
        doc.finishPage(page)

        FileOutputStream(file).use { out ->
            doc.writeTo(out)
        }
        doc.close()
        return file
    }

    fun shareBillPdf(context: Context, shop: Shop, bill: Bill, language: AppLanguage) {
        val pdfFile = generateBillPdf(context, shop, bill, language)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${shop.shopName} - ${bill.billNumber}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Bill PDF").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun printBillPdf(context: Context, shop: Shop, bill: Bill, language: AppLanguage) {
        val pdfFile = generateBillPdf(context, shop, bill, language)
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val jobName = "${shop.shopName}_${bill.billNumber}"

        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("${bill.billNumber}.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, null)
    }

    private fun drawInvoice(canvas: Canvas, shop: Shop, bill: Bill, language: AppLanguage) {
        val isHi = language == AppLanguage.HI
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B6E4F")
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1A1D1B")
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#333333")
            textSize = 12f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#666666")
            textSize = 11f
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CCCCCC")
            strokeWidth = 1.2f
        }
        val headerBgPaint = Paint().apply {
            color = Color.parseColor("#EEF7F3")
        }

        var y = 48f
        val left = 40f
        val right = PAGE_WIDTH - 40f

        // Optional shop logo
        val logoBitmap = ImageUtils.base64ToBitmap(shop.logoBase64)
        var textStartX = left
        if (logoBitmap != null) {
            val destRect = Rect(left.toInt(), (y - 16).toInt(), (left + 52).toInt(), (y + 36).toInt())
            canvas.drawBitmap(logoBitmap, null, destRect, null)
            textStartX = left + 64f
        }

        canvas.drawText(shop.shopName, textStartX, y, titlePaint)
        y += 18f
        if (shop.address.isNotBlank()) {
            canvas.drawText(shop.address, textStartX, y, mutedPaint)
            y += 15f
        }
        val phoneGst = buildString {
            if (shop.phone.isNotBlank()) append("Tel: ${shop.phone}")
            if (shop.gstNumber.isNotBlank()) {
                if (isNotEmpty()) append("   |   ")
                append("GSTIN: ${shop.gstNumber}")
            }
        }
        if (phoneGst.isNotBlank()) {
            canvas.drawText(phoneGst, textStartX, y, mutedPaint)
            y += 16f
        }

        y = maxOf(y + 12f, 108f)
        canvas.drawLine(left, y, right, y, linePaint)
        y += 22f

        // Bill & Customer info
        canvas.drawText(if (isHi) "बिल नं: ${bill.billNumber}" else "Bill No: ${bill.billNumber}", left, y, boldPaint)
        val dateText = Formatters.formatDateTime(bill.createdAt, bill.dateKey)
        val dateWidth = bodyPaint.measureText(dateText)
        canvas.drawText(dateText, right - dateWidth, y, bodyPaint)
        y += 18f

        canvas.drawText(if (isHi) "ग्राहक: ${bill.customerName}" else "Customer: ${bill.customerName}", left, y, bodyPaint)
        if (bill.customerWhatsapp.isNotBlank()) {
            val phoneLabel = "WhatsApp: ${bill.customerWhatsapp}"
            canvas.drawText(phoneLabel, right - bodyPaint.measureText(phoneLabel), y, bodyPaint)
        }
        y += 22f

        // Table Header
        canvas.drawRect(left, y - 14f, right, y + 10f, headerBgPaint)
        canvas.drawText(if (isHi) "सामान" else "Item", left + 6f, y, boldPaint)
        canvas.drawText(if (isHi) "मात्रा" else "Qty", left + 255f, y, boldPaint)
        canvas.drawText(if (isHi) "दर" else "Rate", left + 350f, y, boldPaint)
        val amtHead = if (isHi) "राशि" else "Amount"
        canvas.drawText(amtHead, right - 6f - boldPaint.measureText(amtHead), y, boldPaint)
        y += 22f

        // Line items
        for (item in bill.items) {
            if (y > PAGE_HEIGHT - 160f) break
            val displayName = if (item.name.length > 34) item.name.take(31) + "..." else item.name
            canvas.drawText(displayName, left + 6f, y, bodyPaint)
            canvas.drawText("${Formatters.qty(item.quantity)} ${item.unit}", left + 255f, y, bodyPaint)
            canvas.drawText(Formatters.rupee(item.sellingPrice), left + 350f, y, bodyPaint)
            val totalStr = Formatters.rupee(item.lineTotal)
            canvas.drawText(totalStr, right - 6f - bodyPaint.measureText(totalStr), y, bodyPaint)
            y += 20f
        }

        y += 8f
        canvas.drawLine(left, y, right, y, linePaint)
        y += 22f

        fun drawSummaryRow(label: String, value: String, paint: Paint = bodyPaint) {
            canvas.drawText(label, left + 280f, y, paint)
            canvas.drawText(value, right - 6f - paint.measureText(value), y, paint)
            y += 19f
        }

        if (bill.discount > 0.0) {
            drawSummaryRow(if (isHi) "उप-कुल:" else "Subtotal:", Formatters.rupee(bill.subtotal))
            drawSummaryRow(if (isHi) "छूट:" else "Discount:", "-${Formatters.rupee(bill.discount)}")
        }
        drawSummaryRow(if (isHi) "कुल राशि:" else "Grand Total:", Formatters.rupee(bill.totalAmount), boldPaint)
        drawSummaryRow(if (isHi) "जमा राशि:" else "Paid Amount:", Formatters.rupee(bill.paidAmount))
        drawSummaryRow(if (isHi) "बाकी उधार:" else "Pending Udhaar:", Formatters.rupee(bill.pendingAmount), boldPaint)

        y += 20f
        canvas.drawLine(left, y, right, y, linePaint)
        y += 22f
        val thanks = if (isHi) "खरीदारी के लिए धन्यवाद! फिर पधारें।" else "Thank you for your business! Visit again."
        canvas.drawText(thanks, (PAGE_WIDTH - mutedPaint.measureText(thanks)) / 2f, y, mutedPaint)
    }
}
