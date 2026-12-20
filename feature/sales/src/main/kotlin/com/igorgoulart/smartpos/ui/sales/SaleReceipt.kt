package com.igorgoulart.smartpos.ui.sales

import com.igorgoulart.smartpos.core.ui.R
import android.content.Context
import android.content.res.Resources
import com.igorgoulart.smartpos.ui.formatMoney
import com.igorgoulart.smartpos.ui.formatQuantity
import com.igorgoulart.smartpos.ui.formatDate
import android.graphics.Paint
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.*
import android.print.pdf.PrintedPdfDocument
import com.igorgoulart.smartpos.data.sales.PaymentMethodDto
import com.igorgoulart.smartpos.data.sales.SaleDto
import java.io.FileOutputStream
import kotlinx.coroutines.*

fun receiptLines(resources: Resources, sale: SaleDto, unit: String, methods: List<PaymentMethodDto>): List<String> = buildList {
    val locale = resources.configuration.locales[0]
    fun amount(value: java.math.BigDecimal) = formatMoney(value, locale)
    add(resources.getString(R.string.receipt_title))
    add(unit)
    add(resources.getString(R.string.receipt_sale, sale.sale.id))
    add(resources.getString(R.string.receipt_date, formatDate(sale.sale.createdAt, locale)))
    add(resources.getString(R.string.receipt_status, saleStatus(sale.sale.status).resolve(resources)))
    add("")
    sale.items.forEach {
        add("${it.productName} (${it.productSku})")
        add("${formatQuantity(it.quantity, locale)} × ${amount(it.unitPrice)} = ${amount(it.total)}")
        if (it.discount.signum() > 0) add(resources.getString(R.string.receipt_item_discount, amount(it.discount)))
    }
    add("")
    add(resources.getString(R.string.receipt_subtotal, amount(sale.sale.subtotal)))
    add(resources.getString(R.string.receipt_discounts, amount(sale.sale.discount)))
    add(resources.getString(R.string.receipt_total, amount(sale.sale.total)))
    sale.payments.forEach {
        add("${methods.firstOrNull { method -> method.id == it.paymentMethodId }?.name ?: it.paymentMethodId}: ${amount(it.amount)}")
        it.receivedAmount?.let { add(resources.getString(R.string.receipt_received, amount(it))) }
        it.change?.let { add(resources.getString(R.string.receipt_change, amount(it))) }
    }
    add("")
    add(resources.getString(R.string.receipt_payment_note))
}

fun printSale(context: Context, sale: SaleDto, unit: String, methods: List<PaymentMethodDto>) {
    val manager = context.getSystemService(PrintManager::class.java)
    manager.print("SmartPOS-${sale.sale.id.take(8)}", SalePrintAdapter(context, receiptLines(context.resources, sale, unit, methods)), null)
}

private class SalePrintAdapter(context: Context, source: List<String>) : PrintDocumentAdapter() {
    private val resources = context.resources
    private val document = ReceiptPdf(context, source)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onLayout(oldAttributes: PrintAttributes?, newAttributes: PrintAttributes, signal: CancellationSignal, callback: LayoutResultCallback, extras: Bundle?) {
        if (signal.isCanceled) { callback.onLayoutCancelled(); return }
        try {
            val count = document.layout(newAttributes)
            callback.onLayoutFinished(PrintDocumentInfo.Builder("comprovante.pdf").setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(count).build(), oldAttributes != newAttributes)
        } catch (e: Exception) { callback.onLayoutFailed(resources.getString(R.string.receipt_prepare_failed)) }
    }

    override fun onWrite(ranges: Array<out PageRange>, destination: ParcelFileDescriptor, signal: CancellationSignal, callback: WriteResultCallback) {
        scope.launch {
            try {
                val written = withContext(Dispatchers.IO) { document.write(ranges, destination, signal) }
                if (signal.isCanceled) callback.onWriteCancelled() else callback.onWriteFinished(written)
            } catch (e: CancellationException) { callback.onWriteCancelled() }
            catch (e: Exception) { callback.onWriteFailed(resources.getString(R.string.receipt_generate_failed)) }
        }
    }

    override fun onFinish() { scope.cancel() }
}

internal class ReceiptPdf(private val context: Context, private val source: List<String>) {
    private var attributes: PrintAttributes? = null
    private var pages: List<List<String>> = emptyList()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f }

    fun layout(config: PrintAttributes): Int {
        attributes = config
        withPdf(config) { doc ->
            val width = doc.pageContentRect.width().toFloat()
            val wrapped = source.flatMap { line ->
                buildList {
                    var remaining = line.replace('\n', ' ').replace('\r', ' ')
                    if (remaining.isEmpty()) add("")
                    while (remaining.isNotEmpty()) {
                        val count = paint.breakText(remaining, true, width, null).coerceAtLeast(1)
                        add(remaining.take(count))
                        remaining = remaining.drop(count)
                    }
                }
            }
            pages = wrapped.chunked((doc.pageContentRect.height() / 17).coerceAtLeast(1))
        }
        return pages.size
    }

    fun write(ranges: Array<out PageRange>, destination: ParcelFileDescriptor, signal: CancellationSignal): Array<PageRange> {
        val config = requireNotNull(attributes)
        val snapshot = pages
        val written = mutableListOf<PageRange>()
        withPdf(config) { doc ->
            for ((index, lines) in snapshot.withIndex()) {
                if (signal.isCanceled) throw CancellationException()
                if (ranges.none { index in it.start..it.end }) continue
                val page = doc.startPage(index)
                lines.forEachIndexed { row, text -> page.canvas.drawText(text, doc.pageContentRect.left.toFloat(), doc.pageContentRect.top + 13f + row * 17, paint) }
                doc.finishPage(page)
                written += PageRange(index, index)
            }
            if (signal.isCanceled) throw CancellationException()
            FileOutputStream(destination.fileDescriptor).use { doc.writeTo(it) }
        }
        return written.toTypedArray()
    }

    private inline fun <T> withPdf(config: PrintAttributes, block: (PrintedPdfDocument) -> T): T {
        val document = PrintedPdfDocument(context, config)
        try { return block(document) } finally { document.close() }
    }
}
