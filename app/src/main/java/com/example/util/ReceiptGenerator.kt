package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.i18n.SalonTranslator
import com.example.model.Booking
import com.example.model.BookingReceiptData
import com.example.model.SalonOffer
import com.example.model.SalonService
import com.example.model.ShopSettings
import com.example.model.UserProfile
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object ReceiptGenerator {

  fun computeAmountPaid(booking: Booking): Int =
    if (booking.paymentStatus.equals("paid", ignoreCase = true)) booking.finalPriceInr.coerceAtLeast(0) else 0

  fun computeBalanceDue(booking: Booking): Int {
    val pay = booking.paymentStatus.lowercase()
    val st = booking.status.lowercase()
    return when {
      pay == "paid" || pay == "refunded" -> 0
      st == "cancelled" || st == "rejected" -> 0
      else -> booking.finalPriceInr.coerceAtLeast(0)
    }
  }

  fun buildReceiptData(
    booking: Booking,
    profile: UserProfile?,
    settings: ShopSettings,
    customerNameOverride: String? = null,
    customerMobileOverride: String? = null,
    customerEmailOverride: String? = null,
  ): BookingReceiptData {
    val ref = booking.bookingCode.ifBlank { booking.id.take(8).uppercase() }
    val receiptNumber = "RCP-$ref"
    val customerName = customerNameOverride?.takeIf { it.isNotBlank() }
      ?: booking.walkInName?.takeIf { it.isNotBlank() }
      ?: profile?.fullName?.takeIf { it.isNotBlank() }
      ?: "Customer"
    val customerMobile = customerMobileOverride?.takeIf { it.isNotBlank() }
      ?: booking.walkInMobile?.takeIf { it.isNotBlank() }
      ?: profile?.mobile?.takeIf { it.isNotBlank() }
      ?: "-"
    val customerEmail = customerEmailOverride?.takeIf { it.isNotBlank() }
      ?: profile?.email?.takeIf { it.isNotBlank() }
      ?: "-"
    val paid = computeAmountPaid(booking)
    val due = computeBalanceDue(booking)
    val payload = buildString {
      append("ATULSALON|RCP:").append(receiptNumber)
      append("|REF:").append(ref)
      append("|DATE:").append(booking.bookingDate)
      append("|TIME:").append(booking.startTime)
      append("|AMT:").append(booking.finalPriceInr)
      append("|STATUS:").append(booking.status.lowercase())
      append("|PAY:").append(booking.paymentStatus.lowercase())
    }
    return BookingReceiptData(
      receiptNumber = receiptNumber,
      bookingReference = ref,
      salonName = settings.shopName.ifBlank { "Atul Salon" },
      salonAddress = settings.address.ifBlank { "Hutatma Chowk, Daund, Pune - 413801" },
      salonContact = settings.ownerMobile.ifBlank { settings.whatsappNumber },
      customerName = customerName,
      customerMobile = customerMobile,
      customerEmail = customerEmail,
      serviceName = booking.serviceName,
      selectedHairstyle = booking.selectedHairstyle?.takeIf { it.isNotBlank() },
      bookingDate = booking.bookingDate,
      startTime = booking.startTime,
      endTime = booking.endTime,
      durationMinutes = booking.durationMinutes,
      bookingStatus = booking.status.lowercase(),
      basePriceInr = booking.priceInr,
      discountInr = booking.discountInr,
      finalAmountInr = booking.finalPriceInr,
      paymentMethod = booking.paymentMethod.lowercase(),
      paymentStatus = booking.paymentStatus.lowercase(),
      amountPaidInr = paid,
      balanceDueInr = due,
      utrReference = booking.utrReference?.takeIf { it.isNotBlank() },
      verificationPayload = payload,
      generatedAt = SalonTimeAndValidation.todayIsoDate(),
    )
  }

  fun generateQrBitmap(payload: String, sizePx: Int = 320): Bitmap {
    val safeSize = sizePx.coerceIn(120, 640)
    return runCatching {
      val hints = mapOf(EncodeHintType.MARGIN to 1)
      val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, safeSize, safeSize, hints)
      val pixels = IntArray(safeSize * safeSize)
      for (y in 0 until safeSize) {
        val offset = y * safeSize
        for (x in 0 until safeSize) {
          pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
        }
      }
      Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, safeSize, 0, 0, safeSize, safeSize)
      }
    }.getOrElse {
      Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888).apply {
        eraseColor(Color.WHITE)
      }
    }
  }

  fun createReceiptPdfFile(
    context: Context,
    receipt: BookingReceiptData,
    t: SalonTranslator,
  ): File {
    val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
    val outFile = File(dir, "AtulSalon_Receipt_${receipt.bookingReference}.pdf")
    val doc = PdfDocument()
    val page = try {
      doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
    } catch (_: Throwable) {
      runCatching { doc.close() }
      val fallbackLines = buildList {
        add("${receipt.salonName} - ${t["receipt_official_header"]}")
        add("${t["receipt_no_label"]}: ${receipt.receiptNumber} | #${receipt.bookingReference}")
        add("${t["full_name"]}: ${receipt.customerName} | ${t["mobile_number"]}: ${receipt.customerMobile}")
        add("${t["selected_service"]}: ${receipt.serviceName}")
        if (!receipt.selectedHairstyle.isNullOrBlank()) {
          add("${t["selected_hairstyle_label"]}: ${receipt.selectedHairstyle}")
        }
        add("${t["select_date"]}: ${receipt.bookingDate} ${receipt.startTime} (${receipt.durationMinutes}m)")
        add("${t["booking_status_label"]}: ${t.bookingStatus(receipt.bookingStatus)}")
        add("${t["final_amount_label"]}: ${SalonTimeAndValidation.formatInr(receipt.finalAmountInr)}")
        add("${t["payment_status_label"]}: ${t.paymentStatus(receipt.paymentStatus)}")
        add("${t["amount_paid_label"]}: ${SalonTimeAndValidation.formatInr(receipt.amountPaidInr)} | ${t["balance_due_label"]}: ${SalonTimeAndValidation.formatInr(receipt.balanceDueInr)}")
        add("QR: ${receipt.verificationPayload}")
      }
      writeMinimalTextPdf(outFile, fallbackLines)
      return outFile
    }
    val c: Canvas = page.canvas

    val darkHeaderPaint = Paint().apply { color = Color.parseColor("#181615") }
    val accentPaint = Paint().apply { color = Color.parseColor("#B87D24") }
    val borderPaint = Paint().apply {
      color = Color.parseColor("#E5DED4")
      style = Paint.Style.STROKE
      strokeWidth = 1.5f
    }
    val cardBgPaint = Paint().apply { color = Color.parseColor("#FAF8F5") }
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textSize = 22f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val subWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#D49A3A")
      textSize = 11f
    }
    val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#5E5852")
      textSize = 10.5f
    }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#5E5852")
      textSize = 11f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#181615")
      textSize = 11.5f
    }
    val valueBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#181615")
      textSize = 12.5f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    // Header Banner
    c.drawRect(0f, 0f, 595f, 118f, darkHeaderPaint)
    c.drawRect(0f, 115f, 595f, 120f, accentPaint)
    c.drawText(receipt.salonName, 36f, 44f, titlePaint)
    c.drawText(t["receipt_official_header"], 36f, 64f, subWhitePaint)
    val addrLines = wrapLines(receipt.salonAddress, 55)
    addrLines.take(2).forEachIndexed { i, line ->
      c.drawText(line, 36f, 82f + i * 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D6CCC0")
        textSize = 10f
      })
    }
    c.drawText("${t["receipt_no_label"]}: ${receipt.receiptNumber}", 370f, 46f, subWhitePaint)
    c.drawText("${t["booking_ref_label"]}: #${receipt.bookingReference}", 370f, 64f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textSize = 12f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    })
    c.drawText("${t["salon_phone_label"]}: ${receipt.salonContact}", 370f, 84f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#D6CCC0")
      textSize = 10f
    })

    var y = 148f
    // Customer & Appointment Details Box
    val infoRect = RectF(36f, y, 559f, y + 178f)
    c.drawRoundRect(infoRect, 10f, 10f, cardBgPaint)
    c.drawRoundRect(infoRect, 10f, 10f, borderPaint)

    y += 24f
    c.drawText(t["receipt_customer_details"], 52f, y, labelPaint)
    c.drawText(t["receipt_appointment_details"], 312f, y, labelPaint)

    y += 22f
    drawPair(c, 52f, y, t["full_name"], receipt.customerName, mutedPaint, valueBoldPaint)
    drawPair(c, 312f, y, t["selected_service"], receipt.serviceName.take(32), mutedPaint, valueBoldPaint)

    y += 22f
    drawPair(c, 52f, y, t["mobile_number"], receipt.customerMobile, mutedPaint, valuePaint)
    drawPair(c, 312f, y, t["select_date"], SalonTimeAndValidation.friendlyDate(receipt.bookingDate), mutedPaint, valuePaint)

    y += 22f
    drawPair(c, 52f, y, t["email_label"], receipt.customerEmail.take(30), mutedPaint, valuePaint)
    drawPair(
      c,
      312f,
      y,
      t["time_duration_label"],
      "${SalonTimeAndValidation.formatTime12(receipt.startTime)} (${receipt.durationMinutes}m)",
      mutedPaint,
      valuePaint,
    )

    y += 22f
    drawPair(c, 52f, y, t["booking_status_label"], t.bookingStatus(receipt.bookingStatus), mutedPaint, valueBoldPaint)
    if (!receipt.selectedHairstyle.isNullOrBlank()) {
      drawPair(c, 312f, y, t["selected_hairstyle_label"], receipt.selectedHairstyle.take(28), mutedPaint, valueBoldPaint)
    }

    y = 350f
    // Payment Summary Box
    val payRect = RectF(36f, y, 559f, y + 204f)
    c.drawRoundRect(payRect, 10f, 10f, cardBgPaint)
    c.drawRoundRect(payRect, 10f, 10f, borderPaint)

    y += 24f
    c.drawText(t["receipt_payment_summary"], 52f, y, labelPaint)
    y += 22f
    drawRightRow(c, 52f, 543f, y, t["service_price_label"], SalonTimeAndValidation.formatInr(receipt.basePriceInr), valuePaint)
    y += 20f
    if (receipt.discountInr > 0) {
      drawRightRow(c, 52f, 543f, y, t["discount_label"], "-${SalonTimeAndValidation.formatInr(receipt.discountInr)}", valuePaint)
      y += 20f
    }
    drawRightRow(c, 52f, 543f, y, t["final_amount_label"], SalonTimeAndValidation.formatInr(receipt.finalAmountInr), valueBoldPaint)
    y += 22f
    drawRightRow(c, 52f, 543f, y, t["payment_method"], receipt.paymentMethod.uppercase(), valuePaint)
    y += 20f
    drawRightRow(c, 52f, 543f, y, t["payment_status_label"], t.paymentStatus(receipt.paymentStatus), valueBoldPaint)
    y += 20f
    drawRightRow(c, 52f, 543f, y, t["amount_paid_label"], SalonTimeAndValidation.formatInr(receipt.amountPaidInr), valueBoldPaint)
    y += 20f
    drawRightRow(c, 52f, 543f, y, t["balance_due_label"], SalonTimeAndValidation.formatInr(receipt.balanceDueInr), valueBoldPaint)
    if (!receipt.utrReference.isNullOrBlank()) {
      y += 20f
      drawRightRow(c, 52f, 543f, y, "UTR", receipt.utrReference, valuePaint)
    }

    // Verification QR + Footer
    val qrY = 584f
    val qrBmp = generateQrBitmap(receipt.verificationPayload, 140)
    c.drawBitmap(qrBmp, 405f, qrY, null)
    c.drawText(t["receipt_verification_qr"], 405f, qrY + 155f, mutedPaint)

    c.drawText(t["receipt_verified_footer"], 36f, qrY + 34f, valueBoldPaint)
    wrapLines(t["receipt_payment_disclaimer"], 56).forEachIndexed { idx, line ->
      c.drawText(line, 36f, qrY + 56f + idx * 15f, mutedPaint)
    }
    c.drawText("${t["generated_on_label"]}: ${receipt.generatedAt}", 36f, qrY + 148f, mutedPaint)

    doc.finishPage(page)
    FileOutputStream(outFile).use { doc.writeTo(it) }
    doc.close()
    return outFile
  }

  fun createTranslatedCatalogPdf(
    context: Context,
    services: List<SalonService>,
    offers: List<SalonOffer>,
    settings: ShopSettings,
    t: SalonTranslator,
  ): File {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val outFile = File(dir, "AtulSalon_Catalog_${t.language.code.uppercase()}.pdf")
    val doc = PdfDocument()
    val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
    var page = try {
      doc.startPage(pageInfo)
    } catch (_: Throwable) {
      runCatching { doc.close() }
      val fallbackLines = buildList {
        add("${settings.shopName} - ${t["download_catalog_title"]} (${t.language.nativeLabel})")
        services.filter { it.isActive }.forEach { svc ->
          add("${t.serviceName(svc)} (${t.category(svc.category)}) - ${SalonTimeAndValidation.formatInr(svc.priceInr)}")
        }
        offers.filter { it.isActive }.forEach { off ->
          add("${t.offerTitle(off)} (${off.code}) - ${off.discountPercent}% OFF")
        }
      }
      writeMinimalTextPdf(outFile, fallbackLines)
      return outFile
    }
    var c = page.canvas

    val headerPaint = Paint().apply { color = Color.parseColor("#181615") }
    val whiteTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textSize = 20f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val goldSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#D49A3A")
      textSize = 11f
    }
    val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#181615")
      textSize = 12f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#5E5852")
      textSize = 10.5f
    }

    c.drawRect(0f, 0f, 595f, 88f, headerPaint)
    c.drawText("${settings.shopName} · ${t["download_catalog_title"]}", 36f, 40f, whiteTitle)
    c.drawText("${t["language_section"]}: ${t.language.nativeLabel} · ${settings.address}", 36f, 64f, goldSub)

    var y = 118f
    c.drawText(t["full_menu_count", services.size], 36f, y, boldPaint)
    y += 20f
    services.filter { it.isActive }.forEach { svc ->
      if (y > 760f) {
        doc.finishPage(page)
        page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, doc.pages.size + 1).create())
        c = page.canvas
        y = 48f
      }
      val title = t.serviceName(svc)
      val right = "${t["mins_short", svc.durationMinutes]} · ${SalonTimeAndValidation.formatInr(svc.priceInr)}"
      drawRightRow(c, 36f, 559f, y, "$title (${t.category(svc.category)})", right, boldPaint)
      y += 15f
      c.drawText(t.serviceDescription(svc).take(86), 36f, y, bodyPaint)
      y += 20f
    }
    if (offers.any { it.isActive }) {
      y += 10f
      c.drawText(t["offers_title"], 36f, y, boldPaint)
      y += 18f
      offers.filter { it.isActive }.forEach { off ->
        if (y > 780f) {
          doc.finishPage(page)
          page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, doc.pages.size + 1).create())
          c = page.canvas
          y = 48f
        }
        drawRightRow(c, 36f, 559f, y, "${t.offerTitle(off)} (${off.code})", "-${off.discountPercent}%", bodyPaint)
        y += 18f
      }
    }

    doc.finishPage(page)
    FileOutputStream(outFile).use { doc.writeTo(it) }
    doc.close()
    return outFile
  }

  fun createTranslatedAppointmentsSummaryPdf(
    context: Context,
    bookings: List<Booking>,
    settings: ShopSettings,
    profile: UserProfile?,
    t: SalonTranslator,
  ): File {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val outFile = File(dir, "AtulSalon_Appointments_${t.language.code.uppercase()}.pdf")
    val doc = PdfDocument()
    var page = try {
      doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
    } catch (_: Throwable) {
      runCatching { doc.close() }
      val fallbackLines = buildList {
        add("${settings.shopName} - ${t["download_appointments_title"]} (${t.language.nativeLabel})")
        bookings.forEach { b ->
          add("#${b.bookingCode} ${b.serviceName} ${b.bookingDate} ${b.startTime} [${t.bookingStatus(b.status)}] ${SalonTimeAndValidation.formatInr(b.finalPriceInr)}")
        }
      }
      writeMinimalTextPdf(outFile, fallbackLines)
      return outFile
    }
    var c = page.canvas

    val headerPaint = Paint().apply { color = Color.parseColor("#181615") }
    val whiteTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textSize = 19f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val goldSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#D49A3A")
      textSize = 11f
    }
    val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#181615")
      textSize = 11.5f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#5E5852")
      textSize = 10f
    }

    c.drawRect(0f, 0f, 595f, 88f, headerPaint)
    c.drawText("${settings.shopName} · ${t["download_appointments_title"]}", 36f, 40f, whiteTitle)
    c.drawText("${profile?.fullName ?: t["guest"]} · ${t.language.nativeLabel}", 36f, 64f, goldSub)

    var y = 118f
    if (bookings.isEmpty()) {
      c.drawText(t["no_bookings_yet"], 36f, y, bodyPaint)
    } else {
      bookings.forEach { b ->
        if (y > 760f) {
          doc.finishPage(page)
          page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, doc.pages.size + 1).create())
          c = page.canvas
          y = 48f
        }
        drawRightRow(
          c,
          36f,
          559f,
          y,
          "#${b.bookingCode} · ${b.serviceName}",
          SalonTimeAndValidation.formatInr(b.finalPriceInr),
          boldPaint,
        )
        y += 15f
        val stylePart = b.selectedHairstyle?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
        c.drawText(
          "${SalonTimeAndValidation.friendlyDate(b.bookingDate)} ${SalonTimeAndValidation.formatTime12(b.startTime)} · ${t.bookingStatus(b.status)} · ${t.paymentStatus(b.paymentStatus)}$stylePart",
          36f,
          y,
          bodyPaint,
        )
        y += 22f
      }
    }

    doc.finishPage(page)
    FileOutputStream(outFile).use { doc.writeTo(it) }
    doc.close()
    return outFile
  }

  fun savePdfToDownloads(context: Context, sourceFile: File, displayFileName: String): String {
    if (!sourceFile.exists() || sourceFile.length() <= 0L) {
      throw IllegalStateException("Generated file is empty or missing.")
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, displayFileName)
        put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Atul Salon Exports")
        put(MediaStore.Downloads.IS_PENDING, 1)
      }
      val resolver = context.contentResolver
      val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
      if (uri != null) {
        resolver.openOutputStream(uri)?.use { out ->
          FileInputStream(sourceFile).use { inp -> inp.copyTo(out) }
        }
        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return "Downloads/Atul Salon Exports/$displayFileName"
      }
    }
    val fallbackDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.cacheDir, "Atul Salon Exports").apply { mkdirs() }
    val dest = File(fallbackDir, displayFileName)
    sourceFile.copyTo(dest, overwrite = true)
    if (!dest.exists() || dest.length() <= 0L) {
      throw IllegalStateException("Failed to write file to downloads.")
    }
    return "Atul Salon Exports/${dest.name}"
  }

  fun saveCsvToDownloads(context: Context, displayFileName: String, csvContent: String): String {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val tempFile = File(dir, displayFileName).apply { writeText(csvContent, Charsets.UTF_8) }
    if (!tempFile.exists() || tempFile.length() <= 0L) {
      throw IllegalStateException("Failed to generate CSV export file.")
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, displayFileName)
        put(MediaStore.Downloads.MIME_TYPE, "text/csv")
        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Atul Salon Exports")
        put(MediaStore.Downloads.IS_PENDING, 1)
      }
      val resolver = context.contentResolver
      val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
      if (uri != null) {
        resolver.openOutputStream(uri)?.use { out ->
          out.write(csvContent.toByteArray(Charsets.UTF_8))
        }
        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return "Downloads/Atul Salon Exports/$displayFileName"
      }
    }
    val fallbackDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.cacheDir, "Atul Salon Exports").apply { mkdirs() }
    val dest = File(fallbackDir, displayFileName)
    tempFile.copyTo(dest, overwrite = true)
    return "Atul Salon Exports/${dest.name}"
  }

  fun shareText(context: Context, subject: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_SUBJECT, subject)
      putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, subject))
  }

  fun sharePdfFile(context: Context, pdfFile: File, subject: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = "application/pdf"
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_SUBJECT, subject)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, subject))
  }

  fun printReceiptPdf(context: Context, pdfFile: File, jobName: String) {
    val manager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
    val adapter = object : PrintDocumentAdapter() {
      override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
      ) {
        if (cancellationSignal?.isCanceled == true) {
          callback.onLayoutCancelled()
          return
        }
        val info = PrintDocumentInfo.Builder(pdfFile.name)
          .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
          .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
          .build()
        callback.onLayoutFinished(info, true)
      }

      override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
      ) {
        runCatching {
          FileInputStream(pdfFile).use { input ->
            FileOutputStream(destination.fileDescriptor).use { output ->
              input.copyTo(output)
            }
          }
          callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        }.onFailure { err ->
          callback.onWriteFailed(err.message)
        }
      }
    }
    manager.print(jobName, adapter, PrintAttributes.Builder().build())
  }

  private fun drawPair(
    c: Canvas,
    x: Float,
    y: Float,
    label: String,
    value: String,
    labelPaint: Paint,
    valuePaint: Paint,
  ) {
    val prefix = "$label: "
    c.drawText(prefix, x, y, labelPaint)
    val offset = labelPaint.measureText(prefix)
    c.drawText(value, x + offset + 2f, y, valuePaint)
  }

  private fun drawRightRow(
    c: Canvas,
    leftX: Float,
    rightX: Float,
    y: Float,
    label: String,
    value: String,
    paint: Paint,
  ) {
    c.drawText(label, leftX, y, paint)
    val w = paint.measureText(value)
    c.drawText(value, rightX - w, y, paint)
  }

  private fun wrapLines(text: String, maxChars: Int): List<String> {
    if (text.length <= maxChars) return listOf(text)
    val words = text.split(" ")
    val out = mutableListOf<String>()
    val cur = StringBuilder()
    words.forEach { w ->
      if (cur.length + w.length + 1 > maxChars && cur.isNotEmpty()) {
        out.add(cur.toString())
        cur.clear()
      }
      if (cur.isNotEmpty()) cur.append(' ')
      cur.append(w)
    }
    if (cur.isNotEmpty()) out.add(cur.toString())
    return out
  }

  private fun writeMinimalTextPdf(outFile: File, lines: List<String>) {
    val sanitized = lines.map { line ->
      line.map { ch -> if (ch.code in 32..126) ch else ' ' }
        .joinToString("")
        .replace("\\", "\\\\")
        .replace("(", "\\(")
        .replace(")", "\\)")
    }
    val stream = buildString {
      append("BT\n/F1 11 Tf\n40 790 Td\n16 TL\n")
      sanitized.forEach { line ->
        append("(").append(line).append(") Tj T*\n")
      }
      append("ET\n")
    }
    val objects = listOf(
      "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n",
      "2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n",
      "3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj\n",
      "4 0 obj << /Length ${stream.toByteArray(Charsets.US_ASCII).size} >> stream\n${stream}endstream endobj\n",
      "5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n",
    )
    val sb = StringBuilder("%PDF-1.4\n")
    val offsets = mutableListOf<Int>()
    objects.forEach { obj ->
      offsets.add(sb.length)
      sb.append(obj)
    }
    val xrefStart = sb.length
    sb.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
    offsets.forEach { off ->
      sb.append(String.format("%010d 00000 n \n", off))
    }
    sb.append("trailer << /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefStart\n%%EOF\n")
    outFile.writeBytes(sb.toString().toByteArray(Charsets.US_ASCII))
  }
}
