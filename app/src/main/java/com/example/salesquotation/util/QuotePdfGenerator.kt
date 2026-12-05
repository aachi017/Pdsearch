package com.example.salesquotation.util

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.salesquotation.model.QuoteHeader
import com.example.salesquotation.model.QuoteLineItem
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object QuotePdfGenerator {

    fun generatePdf(
        context: Context,
        header: QuoteHeader,
        items: List<QuoteLineItem>,
        currencySymbol: String = "SAR"
    ): File {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4
        var page = pdfDocument.startPage(pageInfo)
        var canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.parseColor("#1A237E")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldPaint = Paint().apply {
            color = Color.BLACK
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textPaint = Paint().apply {
            color = Color.DKGRAY
            textSize = 10.5f
        }
        val linePaint = Paint().apply {
            color = Color.LTGRAY
            strokeWidth = 1f
        }

        val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
            .format(Date(header.quoteDateMillis))

        var y = 50f
        canvas.drawText("SALES QUOTATION", 40f, y, titlePaint)
        y += 28f

        canvas.drawText("Customer: ${header.customerName.ifBlank { "Walk-in Customer" }}", 40f, y, boldPaint)
        canvas.drawText("Quote Ref: ${header.quoteRef}", 380f, y, boldPaint)
        y += 18f
        canvas.drawText("Date: $dateStr", 380f, y, textPaint)
        y += 20f

        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 18f

        // Table Header
        canvas.drawText("SKU", 40f, y, boldPaint)
        canvas.drawText("Item", 110f, y, boldPaint)
        canvas.drawText("Qty", 340f, y, boldPaint)
        canvas.drawText("Unit Price", 395f, y, boldPaint)
        canvas.drawText("Total", 485f, y, boldPaint)
        y += 10f
        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 18f

        var subtotal = 0.0
        for (line in items) {
            if (y > 760f) {
                pdfDocument.finishPage(page)
                page = pdfDocument.startPage(pageInfo)
                canvas = page.canvas
                y = 50f
            }
            val itemName = if (line.item.name.length > 34) {
                line.item.name.take(31) + "..."
            } else {
                line.item.name
            }
            canvas.drawText(line.item.sku, 40f, y, textPaint)
            canvas.drawText(itemName, 110f, y, textPaint)
            canvas.drawText("${line.quantity} ${line.item.unit}", 340f, y, textPaint)
            canvas.drawText(String.format(Locale.US, "%.2f", line.item.unitPrice), 395f, y, textPaint)
            canvas.drawText(String.format(Locale.US, "%.2f", line.lineTotal), 485f, y, textPaint)
            subtotal += line.lineTotal
            y += 20f
        }

        y += 10f
        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 20f

        val vatAmount = subtotal * (header.vatPercent / 100.0)
        val grandTotal = subtotal + vatAmount

        canvas.drawText("Subtotal:", 380f, y, textPaint)
        canvas.drawText(String.format(Locale.US, "%s %.2f", currencySymbol, subtotal), 470f, y, textPaint)
        y += 18f
        canvas.drawText("VAT (${header.vatPercent}%):", 380f, y, textPaint)
        canvas.drawText(String.format(Locale.US, "%s %.2f", currencySymbol, vatAmount), 470f, y, textPaint)
        y += 20f
        canvas.drawText("Grand Total:", 380f, y, boldPaint)
        canvas.drawText(String.format(Locale.US, "%s %.2f", currencySymbol, grandTotal), 470f, y, boldPaint)

        if (header.notes.isNotBlank()) {
            y += 32f
            canvas.drawText("Notes: ${header.notes}", 40f, y, textPaint)
        }

        pdfDocument.finishPage(page)

        val quotesDir = File(context.cacheDir, "quotes").apply { mkdirs() }
        val safeRef = header.quoteRef.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "quote" }
        val outFile = File(quotesDir, "$safeRef.pdf")
        FileOutputStream(outFile).use { fos ->
            pdfDocument.writeTo(fos)
        }
        pdfDocument.close()
        return outFile
    }
}
