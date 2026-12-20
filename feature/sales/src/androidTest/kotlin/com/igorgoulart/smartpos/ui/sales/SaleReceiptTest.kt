package com.igorgoulart.smartpos.ui.sales

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.*
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SaleReceiptTest {
    @Test fun receiptGeneratesMultiplePdfPagesAndRespectsSelectedPageRange() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val document = ReceiptPdf(context, (1..600).map { "Produto $it · quantidade 1 · total R$ 19,90" })
        val attributes = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).setResolution(PrintAttributes.Resolution("test", "Test", 300, 300)).setMinMargins(PrintAttributes.Margins.NO_MARGINS).build()
        assertTrue(document.layout(attributes) > 1)
        val output = File(context.cacheDir, "receipt-test.pdf")
        try {
            val descriptor = ParcelFileDescriptor.open(output, ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_TRUNCATE)
            val written = document.write(arrayOf(PageRange(1, 1)), descriptor, CancellationSignal())
            descriptor.close()
            assertEquals(1, written.size)
            assertEquals(1, written.single().start)
            PdfRenderer(ParcelFileDescriptor.open(output, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
                assertEquals(1, renderer.pageCount)
                renderer.openPage(0).use { assertTrue(it.width > 0); assertTrue(it.height > 0) }
            }
        } finally { output.delete() }
    }
}
