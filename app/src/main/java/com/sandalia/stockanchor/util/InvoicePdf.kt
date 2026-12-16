package com.sandalia.stockanchor.util

import com.sandalia.stockanchor.R
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.sandalia.stockanchor.data.local.SaleEntity
import com.sandalia.stockanchor.data.local.SalePaymentEntity
import com.sandalia.stockanchor.domain.summary
import com.sandalia.stockanchor.data.local.SaleItemEntity
import com.sandalia.stockanchor.data.local.SaleStatus
import java.io.File

/** Draws an A4 invoice with android.graphics.pdf (no third-party library). Premium feature. */
object InvoicePdf {
    private const val W = 595  // A4 @ 72dpi
    private const val H = 842
    private const val M = 40f

    private val navy = Color.parseColor("#0F2A44")
    private val teal = Color.parseColor("#0E9F8E")
    private val muted = Color.parseColor("#6B7A8C")
    private val line = Color.parseColor("#E3E8EF")

    fun create(
        context: Context, sale: SaleEntity, items: List<SaleItemEntity>, company: String, currency: String, warehouse: String?,
        payments: List<SalePaymentEntity> = emptyList(),
    ): File {
        val doc = PdfDocument()
        val rowH = 24f
        val perFirstPage = 18   // leaves room for Paid / Due under the total
        val perPage = 26
        val pages = if (items.size <= perFirstPage) 1 else 1 + ((items.size - perFirstPage + perPage - 1) / perPage)

        var index = 0
        for (pageNo in 1..pages) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            val c = Sheet(page.canvas, I18n.isRtl)
            var y: Float

            if (pageNo == 1) {
                y = header(c, sale, company, warehouse)
            } else {
                y = M + 10
                c.drawText(str(R.string.x_continued, sale.invoiceNo), M, y, paint(11f, muted)); y += 20
            }
            y = tableHeader(c, y)

            val take = if (pageNo == 1) perFirstPage else perPage
            val slice = items.drop(index).take(take)
            slice.forEachIndexed { i, item ->
                if ((index + i) % 2 == 1) c.drawRect(M, y - 16, W - M, y + 8, fill(Color.parseColor("#F6F8FB")))
                c.drawText(ellipsize(item.productName, 34), M + 8, y, paint(10.5f, navy))
                c.drawText(Fmt.qty(item.quantity), 330f, y, paint(10.5f, navy, align = Paint.Align.RIGHT))
                c.drawText(Fmt.money(currency, item.unitPrice), 440f, y, paint(10.5f, navy, align = Paint.Align.RIGHT))
                c.drawText(Fmt.money(currency, item.quantity * item.unitPrice), W - M - 8, y, paint(10.5f, navy, bold = true, align = Paint.Align.RIGHT))
                y += rowH
            }
            index += slice.size

            if (pageNo == pages) totals(c, y + 6, sale, currency, payments)
            footer(c, pageNo, pages)
            doc.finishPage(page)
        }

        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "${sale.invoiceNo}.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }

    /** Sends the file to another app. Returns false when no app can receive it. */
    fun share(context: Context, file: File, subject: String): Boolean {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeOf(file)
            putExtra(Intent.EXTRA_STREAM, uriOf(context, file))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return ShareIntents.start(context, intent)
    }

    /** Opens the file in a viewer (the viewer's own share button can send it on). Returns false when no viewer is installed. */
    fun open(context: Context, file: File): Boolean {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uriOf(context, file), mimeOf(file))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return ShareIntents.start(context, intent)
    }

    private fun uriOf(context: Context, file: File) = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    private fun mimeOf(file: File) = if (file.name.endsWith(".pdf")) "application/pdf" else "text/csv"

    private fun header(c: Sheet, sale: SaleEntity, company: String, warehouse: String?): Float {
        c.drawRect(0f, 0f, W.toFloat(), 120f, fill(navy))
        c.drawRect(0f, 120f, W.toFloat(), 124f, fill(teal))
        c.drawText(ellipsize(company, FieldLimit.COMPANY), M, 58f, paint(22f, Color.WHITE, bold = true))
        warehouse?.let { c.drawText(it, M, 80f, paint(11f, Color.parseColor("#B8C7D9"))) }
        c.drawText(str(R.string.label_invoice), W - M, 58f, paint(26f, Color.WHITE, bold = true, align = Paint.Align.RIGHT))
        c.drawText(sale.invoiceNo, W - M, 80f, paint(11f, Color.parseColor("#B8C7D9"), align = Paint.Align.RIGHT))

        var y = 160f
        c.drawText(str(R.string.billed_to), M, y, paint(9f, muted, bold = true))
        c.drawText(str(R.string.label_date), 330f, y, paint(9f, muted, bold = true))
        c.drawText(str(R.string.label_status), W - M, y, paint(9f, muted, bold = true, align = Paint.Align.RIGHT))
        y += 18
        c.drawText(sale.customerName.ifBlank { str(R.string.walk_in_customer) }, M, y, paint(13f, navy, bold = true))
        c.drawText(Fmt.dateTime(sale.date), 330f, y, paint(11f, navy))
        val cancelled = sale.status == SaleStatus.CANCELLED
        val (label, settled) = when {
            cancelled -> str(R.string.label_cancelled) to false
            sale.paymentStatus == PaymentStatus.DUE -> str(R.string.label_due) to false
            sale.paymentStatus == PaymentStatus.PARTIAL -> str(R.string.label_partly_paid) to false
            else -> str(R.string.label_paid) to true
        }
        c.drawText(label, W - M, y, paint(11f, if (settled) teal else Color.parseColor("#C62828"), bold = true, align = Paint.Align.RIGHT))
        sale.customerPhone?.let { y += 16; c.drawText(it, M, y, paint(11f, muted)) }
        return y + 34
    }

    private fun tableHeader(c: Sheet, top: Float): Float {
        c.drawRoundRect(RectF(M, top, W - M, top + 26), 4f, 4f, fill(Color.parseColor("#EAF6F4")))
        val y = top + 17
        c.drawText(str(R.string.label_item), M + 8, y, paint(9.5f, navy, bold = true))
        c.drawText(str(R.string.label_qty), 330f, y, paint(9.5f, navy, bold = true, align = Paint.Align.RIGHT))
        c.drawText(str(R.string.label_price), 440f, y, paint(9.5f, navy, bold = true, align = Paint.Align.RIGHT))
        c.drawText(str(R.string.label_amount), W - M - 8, y, paint(9.5f, navy, bold = true, align = Paint.Align.RIGHT))
        return top + 48
    }

    private fun totals(c: Sheet, top: Float, sale: SaleEntity, currency: String, payments: List<SalePaymentEntity>) {
        // Payment history on the left, beside the totals (method, transaction ID, date and amount)
        var py = top + 22
        if (payments.isNotEmpty()) {
            c.drawText(str(R.string.payments).uppercase(), M, py, paint(9f, muted, bold = true)); py += 16
            payments.take(4).forEach { p ->
                c.drawText(ellipsize(Fmt.date(p.paidAt) + " · " + p.summary(), 40), M, py, paint(9.5f, navy))
                c.drawText(Fmt.money(currency, Money.fromMinor(p.amount)), 280f, py, paint(9.5f, navy, bold = true, align = Paint.Align.RIGHT))
                py += 15
            }
            if (payments.size > 4) c.drawText(str(R.string.and_x_more, payments.size - 4), M, py, paint(9f, muted))
        }
        var y = top
        c.drawLine(300f, y, W - M, y, stroke(line)); y += 22
        fun row(label: String, value: String, big: Boolean = false) {
            c.drawText(label, 320f, y, paint(if (big) 13f else 11f, if (big) navy else muted, bold = big))
            c.drawText(value, W - M - 8, y, paint(if (big) 15f else 11f, navy, bold = true, align = Paint.Align.RIGHT))
            y += if (big) 26 else 20
        }
        row(str(R.string.subtotal), Fmt.money(currency, sale.subtotal))
        if (sale.discount > 0) row(str(R.string.discount), Fmt.signed("-", Fmt.money(currency, sale.discount)))
        c.drawRoundRect(RectF(310f, y - 4, W - M, y + 30), 6f, 6f, fill(navy))
        c.drawText(str(R.string.label_total), 322f, y + 18, paint(12f, Color.WHITE, bold = true))
        c.drawText(Fmt.money(currency, sale.total), W - M - 10, y + 19, paint(15f, Color.WHITE, bold = true, align = Paint.Align.RIGHT))
        y += 50
        row(str(R.string.paid), Fmt.money(currency, Money.fromMinor(sale.amountPaid)))
        if (sale.status != SaleStatus.CANCELLED) row(str(R.string.due), Fmt.money(currency, Money.fromMinor(sale.amountDue)), big = sale.amountDue > 0)
        y += 6
        sale.note?.let { c.drawText(str(R.string.note_x, ellipsize(it, 90)), M, y, paint(10f, muted)) }
    }

    private fun footer(c: Sheet, page: Int, pages: Int) {
        c.drawLine(M, H - 50f, W - M, H - 50f, stroke(line))
        c.drawText(str(R.string.thank_you_for_your_business), M, H - 32f, paint(10f, teal, bold = true))
        c.drawText(str(R.string.generated_by_stock_anchor_page_x, page, pages), W - M, H - 32f, paint(9f, muted, align = Paint.Align.RIGHT))
    }

    /**
     * The page is laid out left to right. For a right-to-left language (Arabic) every position is mirrored, so the item
     * column starts on the right and the amounts end on the left; the text itself keeps its own direction.
     */
    private class Sheet(private val canvas: Canvas, private val rtl: Boolean) {
        fun drawText(text: String, x: Float, y: Float, paint: Paint) {
            if (rtl) paint.textAlign = if (paint.textAlign == Paint.Align.LEFT) Paint.Align.RIGHT else Paint.Align.LEFT
            canvas.drawText(text, if (rtl) W - x else x, y, paint)
        }

        fun drawRect(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) =
            if (rtl) canvas.drawRect(W - right, top, W - left, bottom, paint) else canvas.drawRect(left, top, right, bottom, paint)

        fun drawRoundRect(rect: RectF, rx: Float, ry: Float, paint: Paint) =
            canvas.drawRoundRect(if (rtl) RectF(W - rect.right, rect.top, W - rect.left, rect.bottom) else rect, rx, ry, paint)

        fun drawLine(x1: Float, y1: Float, x2: Float, y2: Float, paint: Paint) =
            if (rtl) canvas.drawLine(W - x1, y1, W - x2, y2, paint) else canvas.drawLine(x1, y1, x2, y2, paint)
    }

    private fun paint(size: Float, color: Int, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color; textAlign = align
        typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
    private fun stroke(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = 1f }
    private fun ellipsize(s: String, max: Int) = if (s.length <= max) s else s.take(max - 1) + "…"

    /** Plain-text invoice (Basic plan share). */
    fun asText(sale: SaleEntity, items: List<SaleItemEntity>, company: String, currency: String, payments: List<SalePaymentEntity> = emptyList()): String = buildString {
        appendLine(company); appendLine(str(R.string.invoice_x, sale.invoiceNo)); appendLine(Fmt.dateTime(sale.date))
        appendLine(str(R.string.customer_x_x, sale.customerName.ifBlank { str(R.string.walk_in_customer) }, sale.customerPhone?.let { " ($it)" } ?: ""))
        appendLine("--------------------------------")
        items.forEach { appendLine("${it.productName}\n  ${Fmt.qty(it.quantity)} x ${Fmt.money(currency, it.unitPrice)} = ${Fmt.money(currency, it.quantity * it.unitPrice)}") }
        appendLine("--------------------------------")
        appendLine(str(R.string.subtotal_x, Fmt.money(currency, sale.subtotal)))
        if (sale.discount > 0) appendLine(str(R.string.discount_x, Fmt.money(currency, sale.discount)))
        appendLine(str(R.string.total_x, Fmt.money(currency, sale.total)))
        payments.forEach { appendLine("  ${Fmt.date(it.paidAt)} · ${it.summary()} · ${Fmt.money(currency, Money.fromMinor(it.amount))}") }
        appendLine(str(R.string.paid_x, Fmt.money(currency, Money.fromMinor(sale.amountPaid))))
        if (sale.status != SaleStatus.CANCELLED) appendLine(str(R.string.due_x, Fmt.money(currency, Money.fromMinor(sale.amountDue))))
        if (sale.status == SaleStatus.CANCELLED) appendLine(str(R.string.cancelled_2))
        append(str(R.string.thank_you_for_your_business))
    }
}
