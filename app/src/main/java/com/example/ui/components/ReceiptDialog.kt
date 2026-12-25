package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.i18n.salonStrings
import com.example.model.BookingReceiptData
import com.example.ui.theme.StatusBookedText
import com.example.ui.theme.StatusFreeText
import com.example.ui.theme.StatusPendingText
import com.example.util.ReceiptGenerator
import com.example.util.SalonTimeAndValidation

@Composable
fun ReceiptDialog(
  receipt: BookingReceiptData,
  onNotify: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val t = salonStrings()
  val qrBitmap = remember(receipt.verificationPayload) {
    ReceiptGenerator.generateQrBitmap(receipt.verificationPayload, 260)
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth(0.94f)
        .testTag("receipt_dialog"),
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 4.dp,
    ) {
      Column(
        modifier = Modifier
          .padding(18.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              Icons.Rounded.ReceiptLong,
              contentDescription = t["receipt_official_header"],
              tint = MaterialTheme.colorScheme.primary,
            )
            Column {
              Text(
                receipt.salonName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                t["receipt_official_header"],
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
          StatusPill(text = t.bookingStatus(receipt.bookingStatus), tone = receipt.bookingStatus)
        }

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ReceiptRow(t["receipt_no_label"], receipt.receiptNumber, boldValue = true)
            ReceiptRow(t["booking_ref_label"], "#${receipt.bookingReference}")
            ReceiptRow(t["salon_phone_label"], receipt.salonContact)
            Text(
              receipt.salonAddress,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            t["receipt_customer_details"],
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
          ReceiptRow(t["full_name"], receipt.customerName)
          ReceiptRow(t["mobile_number"], receipt.customerMobile)
          ReceiptRow(t["email_label"], receipt.customerEmail)
        }

        HorizontalDivider()

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            t["receipt_appointment_details"],
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
          ReceiptRow(t["selected_service"], receipt.serviceName, boldValue = true)
          if (!receipt.selectedHairstyle.isNullOrBlank()) {
            ReceiptRow(t["selected_hairstyle_label"], receipt.selectedHairstyle, boldValue = true)
          }
          ReceiptRow(t["select_date"], SalonTimeAndValidation.friendlyDate(receipt.bookingDate))
          ReceiptRow(
            t["time_duration_label"],
            "${SalonTimeAndValidation.formatTime12(receipt.startTime)} (${receipt.durationMinutes}m)",
          )
        }

        HorizontalDivider()

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            t["receipt_payment_summary"],
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
          ReceiptRow(t["service_price_label"], SalonTimeAndValidation.formatInr(receipt.basePriceInr))
          if (receipt.discountInr > 0) {
            ReceiptRow(t["discount_label"], "-${SalonTimeAndValidation.formatInr(receipt.discountInr)}")
          }
          ReceiptRow(t["final_amount_label"], SalonTimeAndValidation.formatInr(receipt.finalAmountInr), boldValue = true)
          ReceiptRow(t["payment_method"], receipt.paymentMethod.uppercase())
          ReceiptRow(
            t["payment_status_label"],
            t.paymentStatus(receipt.paymentStatus),
            boldValue = true,
            valueColor = when (receipt.paymentStatus) {
              "paid" -> StatusFreeText
              "verification_pending" -> StatusPendingText
              "refunded" -> MaterialTheme.colorScheme.primary
              else -> StatusBookedText
            },
          )
          ReceiptRow(
            t["amount_paid_label"],
            SalonTimeAndValidation.formatInr(receipt.amountPaidInr),
            boldValue = true,
            valueColor = if (receipt.amountPaidInr > 0) StatusFreeText else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          ReceiptRow(
            t["balance_due_label"],
            SalonTimeAndValidation.formatInr(receipt.balanceDueInr),
            boldValue = true,
            valueColor = if (receipt.balanceDueInr > 0) StatusBookedText else StatusFreeText,
          )
          if (!receipt.utrReference.isNullOrBlank()) {
            ReceiptRow("UTR", receipt.utrReference)
          }
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .padding(12.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Image(
            bitmap = qrBitmap.asImageBitmap(),
            contentDescription = t["receipt_verification_qr"],
            modifier = Modifier
              .size(86.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(androidx.compose.ui.graphics.Color.White)
              .padding(4.dp),
          )
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              t["receipt_verification_qr"],
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              t["receipt_payment_disclaimer"],
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = {
              runCatching {
                val file = ReceiptGenerator.createReceiptPdfFile(context, receipt, t)
                val dest = ReceiptGenerator.savePdfToDownloads(context, file, file.name)
                onNotify(t["receipt_downloaded_msg", dest])
              }.onFailure { err ->
                onNotify(err.message ?: "Unable to save receipt PDF.")
              }
            },
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("receipt_download_pdf_btn"),
          ) {
            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(t["download_pdf_btn"], maxLines = 1)
          }

          OutlinedButton(
            onClick = {
              runCatching {
                val file = ReceiptGenerator.createReceiptPdfFile(context, receipt, t)
                ReceiptGenerator.sharePdfFile(context, file, "${receipt.salonName} · ${receipt.receiptNumber}")
              }.onFailure { err ->
                onNotify(err.message ?: "Unable to share receipt PDF.")
              }
            },
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("receipt_share_btn"),
          ) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(t["share_btn"], maxLines = 1)
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = {
              runCatching {
                val file = ReceiptGenerator.createReceiptPdfFile(context, receipt, t)
                ReceiptGenerator.printReceiptPdf(context, file, "${receipt.salonName}_${receipt.receiptNumber}")
              }.onFailure { err ->
                onNotify(err.message ?: "Unable to print receipt.")
              }
            },
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("receipt_print_btn"),
          ) {
            Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(t["print_btn"])
          }

          TextButton(
            onClick = onDismiss,
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("receipt_close_btn"),
          ) {
            Text(t["close"])
          }
        }
      }
    }
  }
}

@Composable
private fun ReceiptRow(
  label: String,
  value: String,
  boldValue: Boolean = false,
  valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(0.45f),
    )
    Text(
      value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = if (boldValue) FontWeight.Bold else FontWeight.Medium,
      color = valueColor,
      modifier = Modifier.weight(0.55f),
    )
  }
}
