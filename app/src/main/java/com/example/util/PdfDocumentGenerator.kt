package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.Customer
import com.example.data.GstType
import com.example.data.Invoice
import com.example.data.Job
import com.example.data.StaffAccount
import com.example.data.Vehicle
import com.example.data.WorkshopCalculations
import com.example.data.WorkshopSettings
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

object PdfDocumentGenerator {

    private const val PAGE_WIDTH = 595 // A4 @ 72dpi
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f

    private val navyColor = Color.rgb(11, 31, 58)
    private val steelColor = Color.rgb(46, 91, 136)
    private val charcoalColor = Color.rgb(17, 24, 39)
    private val slateColor = Color.rgb(91, 103, 122)
    private val lightBgColor = Color.rgb(244, 246, 249)
    private val borderColor = Color.rgb(218, 226, 236)
    private val greenColor = Color.rgb(21, 128, 61)
    private val amberColor = Color.rgb(180, 83, 9)
    private val redColor = Color.rgb(185, 28, 28)

    fun generateJobCardPdf(
        context: Context,
        settings: WorkshopSettings,
        job: Job,
        customer: Customer?,
        vehicle: Vehicle?,
        mechanic: StaffAccount?
    ): File {
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(214, 226, 242)
            textSize = 9.5f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyColor
            textSize = 11.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = charcoalColor
            textSize = 10f
        }
        val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = charcoalColor
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = slateColor
            textSize = 9f
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = borderColor
            strokeWidth = 1f
        }

        // Top Navy Header Banner
        fillPaint.color = navyColor
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 96f, fillPaint)
        canvas.drawText(settings.workshopName.uppercase(), MARGIN, 34f, titlePaint)
        canvas.drawText(settings.workshopAddress, MARGIN, 52f, subHeaderPaint)
        val contactLine = buildString {
            append("Tel: ${settings.contactNumber}")
            if (settings.gstin.isNotBlank()) append("  |  GSTIN: ${settings.gstin}")
        }
        canvas.drawText(contactLine, MARGIN, 68f, subHeaderPaint)

        // Job Card Badge Top-Right
        val badgeTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val badgeSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(190, 212, 238)
            textSize = 9.5f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("VEHICLE JOB CARD", PAGE_WIDTH - MARGIN, 34f, badgeTitle)
        canvas.drawText(job.id, PAGE_WIDTH - MARGIN, 52f, badgeTitle)
        canvas.drawText("Date: ${WorkshopCalculations.formatDate(job.createdAt)}", PAGE_WIDTH - MARGIN, 68f, badgeSub)
        canvas.drawText("Status: ${job.status.label}", PAGE_WIDTH - MARGIN, 82f, badgeSub)

        var y = 114f

        // Two-column Info Boxes: Customer & Vehicle
        val colWidth = (PAGE_WIDTH - MARGIN * 2 - 14f) / 2f
        val boxRect1 = RectF(MARGIN, y, MARGIN + colWidth, y + 104f)
        val boxRect2 = RectF(MARGIN + colWidth + 14f, y, PAGE_WIDTH - MARGIN, y + 104f)
        fillPaint.color = lightBgColor
        canvas.drawRoundRect(boxRect1, 8f, 8f, fillPaint)
        canvas.drawRoundRect(boxRect1, 8f, 8f, strokePaint)
        canvas.drawRoundRect(boxRect2, 8f, 8f, fillPaint)
        canvas.drawRoundRect(boxRect2, 8f, 8f, strokePaint)

        canvas.drawText("CUSTOMER & ASSIGNMENT", boxRect1.left + 12f, boxRect1.top + 20f, sectionPaint)
        canvas.drawText("Name: ${customer?.name ?: "Walk-in Customer"}", boxRect1.left + 12f, boxRect1.top + 40f, boldBodyPaint)
        canvas.drawText("Phone: ${customer?.phone ?: "-"}", boxRect1.left + 12f, boxRect1.top + 56f, bodyPaint)
        canvas.drawText("Mechanic: ${mechanic?.name ?: "Unassigned"}", boxRect1.left + 12f, boxRect1.top + 74f, bodyPaint)
        canvas.drawText("Job Status: ${job.status.label}", boxRect1.left + 12f, boxRect1.top + 90f, mutedPaint)

        canvas.drawText("VEHICLE DETAILS", boxRect2.left + 12f, boxRect2.top + 20f, sectionPaint)
        canvas.drawText("Reg No: ${vehicle?.registrationNumber ?: "-"}", boxRect2.left + 12f, boxRect2.top + 40f, boldBodyPaint)
        canvas.drawText("Model: ${vehicle?.model ?: "-"} ${if (!vehicle?.brand.isNullOrBlank()) "(${vehicle?.brand})" else ""}", boxRect2.left + 12f, boxRect2.top + 56f, bodyPaint)
        canvas.drawText("Odometer: ${vehicle?.odometer?.ifBlank { "-" } ?: "-"}", boxRect2.left + 12f, boxRect2.top + 74f, bodyPaint)
        val fuelColor = listOfNotNull(vehicle?.fuelType?.ifBlank { null }, vehicle?.color?.ifBlank { null }).joinToString(" • ").ifBlank { "-" }
        canvas.drawText("Fuel / Colour: $fuelColor", boxRect2.left + 12f, boxRect2.top + 90f, mutedPaint)

        y += 124f

        // Inspection & Complaint Details
        canvas.drawText("COMPLAINT & INSPECTION NOTES", MARGIN, y, sectionPaint)
        y += 14f
        val notesBox = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 76f)
        fillPaint.color = Color.WHITE
        canvas.drawRoundRect(notesBox, 8f, 8f, fillPaint)
        canvas.drawRoundRect(notesBox, 8f, 8f, strokePaint)
        drawWrappedText(canvas, "Customer Complaint: ${job.complaintNotes.ifBlank { "Routine walk-in service" }}", MARGIN + 12f, y + 18f, PAGE_WIDTH - MARGIN * 2 - 24f, bodyPaint, 2)
        drawWrappedText(canvas, "Inspection Findings: ${job.inspectionNotes.ifBlank { "Physical checklist photographed on arrival." }}", MARGIN + 12f, y + 48f, PAGE_WIDTH - MARGIN * 2 - 24f, mutedPaint, 2)
        y += 94f

        // Estimate / Repair Summary
        canvas.drawText("REPAIR & ESTIMATE SUMMARY", MARGIN, y, sectionPaint)
        y += 12f
        val latest = job.latestEstimate
        if (latest != null) {
            val estBox = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 92f)
            fillPaint.color = lightBgColor
            canvas.drawRoundRect(estBox, 8f, 8f, fillPaint)
            canvas.drawRoundRect(estBox, 8f, 8f, strokePaint)

            canvas.drawText("Estimate v${latest.versionNumber} — Approval: ${latest.approvalStatus.label}", MARGIN + 12f, y + 20f, boldBodyPaint)
            val labourSummary = latest.labourItems.joinToString(", ") { it.description }.ifBlank { "None" }
            val partsSummary = latest.partItems.joinToString(", ") { "${it.partName} (x${it.quantity})" }.ifBlank { "None" }
            drawWrappedText(canvas, "Labour: $labourSummary", MARGIN + 12f, y + 38f, PAGE_WIDTH - MARGIN * 2 - 24f, bodyPaint, 1)
            drawWrappedText(canvas, "Spare Parts: $partsSummary", MARGIN + 12f, y + 54f, PAGE_WIDTH - MARGIN * 2 - 24f, bodyPaint, 1)
            canvas.drawText("Estimated Total: ${WorkshopCalculations.formatInr(latest.totalAmount, true)}", MARGIN + 12f, y + 76f, sectionPaint)
            if (latest.recordedByStaffName != null) {
                canvas.drawText("Recorded by ${latest.recordedByStaffName}", PAGE_WIDTH - MARGIN - 180f, y + 76f, mutedPaint)
            }
            y += 110f
        } else {
            canvas.drawText("Estimate not yet prepared.", MARGIN, y + 16f, mutedPaint)
            y += 32f
        }

        // Inspection & Repair Photographs (up to 4 thumbnails embedded cleanly)
        if (job.photos.isNotEmpty() && y < PAGE_HEIGHT - 190f) {
            canvas.drawText("INSPECTION & REPAIR PHOTOGRAPHS (${job.photos.size} attached)", MARGIN, y, sectionPaint)
            y += 12f
            val thumbs = job.photos.take(4)
            val thumbW = (PAGE_WIDTH - MARGIN * 2 - 24f) / 2f
            val thumbH = 104f
            thumbs.forEachIndexed { idx, photo ->
                val col = idx % 2
                val row = idx / 2
                val left = MARGIN + col * (thumbW + 24f)
                val top = y + row * (thumbH + 26f)
                if (top + thumbH + 20f < PAGE_HEIGHT - 56f) {
                    val imgRect = RectF(left, top, left + thumbW, top + thumbH)
                    fillPaint.color = lightBgColor
                    canvas.drawRoundRect(imgRect, 6f, 6f, fillPaint)
                    val bmp = MediaHelper.loadScaledBitmap(context, photo.uri, 320)
                    if (bmp != null) {
                        val destRect = Rect(imgRect.left.toInt(), imgRect.top.toInt(), imgRect.right.toInt(), imgRect.bottom.toInt())
                        canvas.drawBitmap(bmp, null, destRect, null)
                        bmp.recycle()
                    }
                    canvas.drawRoundRect(imgRect, 6f, 6f, strokePaint)
                    canvas.drawText("${photo.category.label} • ${WorkshopCalculations.formatShortTime(photo.uploadedAt)}", left, top + thumbH + 13f, mutedPaint)
                }
            }
        }

        // Signature Footer
        val footerY = PAGE_HEIGHT - 44f
        canvas.drawLine(MARGIN, footerY - 12f, PAGE_WIDTH - MARGIN, footerY - 12f, strokePaint)
        canvas.drawText("Customer Signature: ___________________", MARGIN, footerY + 8f, mutedPaint)
        canvas.drawText("Service Advisor: ___________________", PAGE_WIDTH - MARGIN - 190f, footerY + 8f, mutedPaint)

        document.finishPage(page)

        val outFile = getInternalPdfFile(context, "JobCard_${job.id}.pdf")
        FileOutputStream(outFile).use { document.writeTo(it) }
        document.close()
        return outFile
    }

    fun generateInvoicePdf(
        context: Context,
        settings: WorkshopSettings,
        invoice: Invoice,
        job: Job?,
        customer: Customer?,
        vehicle: Vehicle?
    ): File {
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(214, 226, 242)
            textSize = 9.5f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyColor
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = charcoalColor
            textSize = 9.5f
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = charcoalColor
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = charcoalColor
            textSize = 9.5f
            textAlign = Paint.Align.RIGHT
        }
        val rightBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyColor
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = slateColor
            textSize = 8.5f
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = borderColor
            strokeWidth = 1f
        }

        // Top Navy Header
        fillPaint.color = navyColor
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 98f, fillPaint)
        canvas.drawText(settings.workshopName.uppercase(), MARGIN, 34f, titlePaint)
        canvas.drawText(settings.workshopAddress, MARGIN, 52f, subHeaderPaint)
        canvas.drawText("Phone: ${settings.contactNumber}", MARGIN, 67f, subHeaderPaint)
        if (settings.gstin.isNotBlank()) {
            canvas.drawText("GSTIN: ${settings.gstin}", MARGIN, 82f, subHeaderPaint)
        }

        val rightWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val rightSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(198, 218, 240)
            textSize = 9.5f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(if (invoice.gstEnabled) "TAX INVOICE" else "SERVICE INVOICE", PAGE_WIDTH - MARGIN, 34f, rightWhite)
        canvas.drawText(invoice.id, PAGE_WIDTH - MARGIN, 52f, rightWhite)
        canvas.drawText("Job ID: ${invoice.jobId}", PAGE_WIDTH - MARGIN, 68f, rightSub)
        canvas.drawText("Date: ${WorkshopCalculations.formatDate(invoice.createdAt)}", PAGE_WIDTH - MARGIN, 82f, rightSub)

        var y = 114f

        // Customer & Vehicle Card
        val infoBox = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 72f)
        fillPaint.color = lightBgColor
        canvas.drawRoundRect(infoBox, 8f, 8f, fillPaint)
        canvas.drawRoundRect(infoBox, 8f, 8f, strokePaint)

        canvas.drawText("BILLED TO", MARGIN + 12f, y + 18f, sectionPaint)
        canvas.drawText(customer?.name ?: "Walk-in Customer", MARGIN + 12f, y + 36f, boldPaint)
        canvas.drawText("Phone: ${customer?.phone ?: "-"}", MARGIN + 12f, y + 52f, bodyPaint)

        val midX = PAGE_WIDTH / 2f + 10f
        canvas.drawText("VEHICLE", midX, y + 18f, sectionPaint)
        canvas.drawText("${vehicle?.registrationNumber ?: "-"} • ${vehicle?.model ?: "-"}", midX, y + 36f, boldPaint)
        canvas.drawText("Odometer: ${vehicle?.odometer?.ifBlank { "-" } ?: "-"}", midX, y + 52f, bodyPaint)

        y += 92f

        // Table Header
        fillPaint.color = steelColor
        canvas.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 24f), 4f, 4f, fillPaint)
        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val thRight = Paint(thPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("DESCRIPTION", MARGIN + 10f, y + 15f, thPaint)
        canvas.drawText("TYPE", PAGE_WIDTH - MARGIN - 200f, y + 15f, thPaint)
        canvas.drawText("QTY", PAGE_WIDTH - MARGIN - 128f, y + 15f, thRight)
        canvas.drawText("RATE", PAGE_WIDTH - MARGIN - 68f, y + 15f, thRight)
        canvas.drawText("AMOUNT", PAGE_WIDTH - MARGIN - 10f, y + 15f, thRight)
        y += 32f

        // Itemized Labour
        invoice.labourItems.forEach { item ->
            canvas.drawText(item.description.take(42), MARGIN + 10f, y + 6f, bodyPaint)
            canvas.drawText(if (item.taxApplicable) "Labour (Tax)" else "Labour", PAGE_WIDTH - MARGIN - 200f, y + 6f, mutedPaint)
            canvas.drawText(formatQty(item.quantity), PAGE_WIDTH - MARGIN - 128f, y + 6f, rightPaint)
            canvas.drawText(WorkshopCalculations.formatInr(item.unitPrice), PAGE_WIDTH - MARGIN - 68f, y + 6f, rightPaint)
            canvas.drawText(WorkshopCalculations.formatInr(item.lineTotal), PAGE_WIDTH - MARGIN - 10f, y + 6f, rightPaint)
            y += 20f
            canvas.drawLine(MARGIN, y - 6f, PAGE_WIDTH - MARGIN, y - 6f, strokePaint)
        }

        // Itemized Parts (Selling Price!)
        invoice.partItems.forEach { item ->
            canvas.drawText(item.partName.take(42), MARGIN + 10f, y + 6f, bodyPaint)
            canvas.drawText(if (item.taxApplicable) "Part (Tax)" else "Part", PAGE_WIDTH - MARGIN - 200f, y + 6f, mutedPaint)
            canvas.drawText("${item.quantity}", PAGE_WIDTH - MARGIN - 128f, y + 6f, rightPaint)
            canvas.drawText(WorkshopCalculations.formatInr(item.unitSellingPrice), PAGE_WIDTH - MARGIN - 68f, y + 6f, rightPaint)
            canvas.drawText(WorkshopCalculations.formatInr(item.lineTotal), PAGE_WIDTH - MARGIN - 10f, y + 6f, rightPaint)
            y += 20f
            canvas.drawLine(MARGIN, y - 6f, PAGE_WIDTH - MARGIN, y - 6f, strokePaint)
        }

        if (invoice.additionalCharges > 0.0) {
            canvas.drawText("Additional Workshop Charges", MARGIN + 10f, y + 6f, bodyPaint)
            canvas.drawText("Misc", PAGE_WIDTH - MARGIN - 200f, y + 6f, mutedPaint)
            canvas.drawText("1", PAGE_WIDTH - MARGIN - 128f, y + 6f, rightPaint)
            canvas.drawText(WorkshopCalculations.formatInr(invoice.additionalCharges), PAGE_WIDTH - MARGIN - 68f, y + 6f, rightPaint)
            canvas.drawText(WorkshopCalculations.formatInr(invoice.additionalCharges), PAGE_WIDTH - MARGIN - 10f, y + 6f, rightPaint)
            y += 20f
            canvas.drawLine(MARGIN, y - 6f, PAGE_WIDTH - MARGIN, y - 6f, strokePaint)
        }

        y += 14f

        // Totals Block (Right Aligned Box)
        val totalsLeft = PAGE_WIDTH - MARGIN - 240f
        val totalsStartY = y
        val subtotal = invoice.labourItems.sumOf { it.lineTotal } + invoice.partItems.sumOf { it.lineTotal } + invoice.additionalCharges

        fun drawTotalRow(label: String, value: String, bold: Boolean = false) {
            canvas.drawText(label, totalsLeft + 10f, y, if (bold) boldPaint else bodyPaint)
            canvas.drawText(value, PAGE_WIDTH - MARGIN - 10f, y, if (bold) rightBoldPaint else rightPaint)
            y += 17f
        }

        drawTotalRow("Subtotal", WorkshopCalculations.formatInr(subtotal, true))
        if (invoice.discount > 0.0) {
            drawTotalRow("Discount", "-${WorkshopCalculations.formatInr(invoice.discount, true)}")
        }
        drawTotalRow("Taxable Amount", WorkshopCalculations.formatInr(invoice.taxableAmount, true))
        if (invoice.gstEnabled) {
            if (invoice.gstType == GstType.CGST_SGST) {
                val half = invoice.gstPercent / 2.0
                drawTotalRow("CGST (${formatQty(half)}%)", WorkshopCalculations.formatInr(invoice.cgstAmount, true))
                drawTotalRow("SGST (${formatQty(half)}%)", WorkshopCalculations.formatInr(invoice.sgstAmount, true))
            } else {
                drawTotalRow("IGST (${formatQty(invoice.gstPercent)}%)", WorkshopCalculations.formatInr(invoice.igstAmount, true))
            }
        } else {
            drawTotalRow("GST", "Not Applicable (₹0.00)")
        }

        canvas.drawLine(totalsLeft, y - 8f, PAGE_WIDTH - MARGIN, y - 8f, strokePaint)
        y += 4f
        drawTotalRow("GRAND TOTAL", WorkshopCalculations.formatInr(invoice.grandTotal, true), bold = true)
        drawTotalRow("Amount Paid", WorkshopCalculations.formatInr(invoice.amountReceived, true))
        drawTotalRow("Outstanding Balance", WorkshopCalculations.formatInr(invoice.outstandingBalance, true), bold = true)

        // Payment Status Pill (Left side aligned with Totals)
        val statusColor = when (invoice.paymentStatus) {
            com.example.data.PaymentStatus.PAID -> greenColor
            com.example.data.PaymentStatus.PARTIALLY_PAID -> amberColor
            com.example.data.PaymentStatus.UNPAID -> redColor
        }
        val statusBox = RectF(MARGIN, totalsStartY - 12f, totalsLeft - 18f, totalsStartY + 58f)
        fillPaint.color = lightBgColor
        canvas.drawRoundRect(statusBox, 8f, 8f, fillPaint)
        canvas.drawRoundRect(statusBox, 8f, 8f, strokePaint)
        canvas.drawText("PAYMENT STATUS", MARGIN + 12f, totalsStartY + 6f, mutedPaint)
        val stPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = statusColor
            textSize = 14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(invoice.paymentStatus.label.uppercase(), MARGIN + 12f, totalsStartY + 28f, stPaint)
        canvas.drawText("Entries recorded: ${invoice.payments.size}", MARGIN + 12f, totalsStartY + 46f, mutedPaint)

        // Payment History Table
        if (invoice.payments.isNotEmpty() && y < PAGE_HEIGHT - 110f) {
            y += 12f
            canvas.drawText("PAYMENT HISTORY", MARGIN, y, sectionPaint)
            y += 16f
            invoice.payments.take(6).forEach { pay ->
                val tag = if (pay.isAdvance) " (Advance)" else ""
                canvas.drawText(
                    "${WorkshopCalculations.formatDate(pay.dateMillis)} • ${pay.method.label}$tag • ${pay.referenceNote.ifBlank { "Recorded by ${pay.recordedByName}" }}",
                    MARGIN,
                    y,
                    mutedPaint
                )
                canvas.drawText(WorkshopCalculations.formatInr(pay.amount, true), PAGE_WIDTH - MARGIN, y, rightPaint)
                y += 15f
            }
        }

        // Footer
        val footerY = PAGE_HEIGHT - 40f
        canvas.drawLine(MARGIN, footerY - 12f, PAGE_WIDTH - MARGIN, footerY - 12f, strokePaint)
        canvas.drawText("Thank you for servicing your vehicle at ${settings.workshopName}.", MARGIN, footerY + 6f, mutedPaint)
        val authSign = Paint(mutedPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("Authorized Signatory", PAGE_WIDTH - MARGIN, footerY + 6f, authSign)

        document.finishPage(page)

        val outFile = getInternalPdfFile(context, "Invoice_${invoice.id}.pdf")
        FileOutputStream(outFile).use { document.writeTo(it) }
        document.close()
        return outFile
    }

    fun renderPdfPreviewBitmaps(file: File): List<Bitmap> {
        val result = mutableListOf<Bitmap>()
        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer ->
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            val scale = 2
                            val bmp = Bitmap.createBitmap(
                                page.width * scale,
                                page.height * scale,
                                Bitmap.Config.ARGB_8888
                            )
                            val canvas = Canvas(bmp)
                            canvas.drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            result.add(bmp)
                        }
                    }
                }
            }
        }
        return result
    }

    fun saveToDownloads(context: Context, sourceFile: File): String {
        val fileName = sourceFile.name
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/PushpaRajAutomobiles")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { it.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Downloads/PushpaRajAutomobiles/$fileName"
            } else {
                sourceFile.absolutePath
            }
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            val dest = File(dir, fileName)
            sourceFile.copyTo(dest, overwrite = true)
            dest.absolutePath
        }
    }

    fun sharePdf(context: Context, pdfFile: File, title: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share $title").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }

    private fun getInternalPdfFile(context: Context, fileName: String): File {
        val dir = File(context.filesDir, "pdfs").apply { mkdirs() }
        return File(dir, fileName)
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxWidth: Float,
        paint: Paint,
        maxLines: Int
    ) {
        val words = text.split(" ")
        var line = ""
        var y = startY
        var lineCount = 0
        for (word in words) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(candidate) <= maxWidth) {
                line = candidate
            } else {
                canvas.drawText(line, x, y, paint)
                lineCount++
                if (lineCount >= maxLines) return
                y += 13f
                line = word
            }
        }
        if (line.isNotEmpty() && lineCount < maxLines) {
            canvas.drawText(line, x, y, paint)
        }
    }

    private fun formatQty(v: Double): String {
        return if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.ENGLISH, "%.1f", v)
    }
}
