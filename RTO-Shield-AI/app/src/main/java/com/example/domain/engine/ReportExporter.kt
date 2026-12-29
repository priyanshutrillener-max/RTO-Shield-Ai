package com.example.domain.engine

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.domain.model.MerchantProfile
import com.example.domain.model.OrderRecord
import com.example.ui.viewmodel.DashboardMetrics
import kotlin.math.roundToInt

object ReportExporter {
    fun writeCsvToUri(context: Context, uri: Uri, orders: List<OrderRecord>): Result<Unit> {
        return runCatching {
            val csv = CsvOrderCodec.exportCsv(orders)
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(csv.toByteArray(Charsets.UTF_8))
            } ?: error("Unable to open output stream for CSV export.")
        }
    }

    fun writePdfToUri(
        context: Context,
        uri: Uri,
        profile: MerchantProfile?,
        metrics: DashboardMetrics,
        orders: List<OrderRecord>
    ): Result<Unit> {
        return runCatching {
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas

            val titlePaint = Paint().apply {
                color = Color.rgb(10, 92, 255)
                textSize = 20f
                isFakeBoldText = true
            }
            val headingPaint = Paint().apply {
                color = Color.rgb(17, 24, 39)
                textSize = 14f
                isFakeBoldText = true
            }
            val bodyPaint = Paint().apply {
                color = Color.rgb(31, 41, 55)
                textSize = 11f
            }

            var y = 48f
            canvas.drawText("RTO SHIELD AI — EXECUTIVE REPORT", 40f, y, titlePaint)
            y += 22f
            canvas.drawText(
                "Merchant: ${profile?.storeName ?: "Workspace"} | Plan: ${profile?.planEnum?.label ?: "Trial"}",
                40f,
                y,
                bodyPaint
            )
            y += 28f

            canvas.drawText("Operational Summary", 40f, y, headingPaint)
            y += 18f
            canvas.drawText("Total Orders Scored: ${metrics.totalOrders} (${metrics.codOrders} COD / ${metrics.prepaidOrders} Prepaid)", 40f, y, bodyPaint)
            y += 16f
            canvas.drawText("High-Risk Orders: ${metrics.highRiskOrders} | Est. Exposure: Rs ${metrics.estimatedRtoExposureInr}", 40f, y, bodyPaint)
            y += 16f
            canvas.drawText("RTO Rate: ${"%.1f".format(metrics.rtoRatePct)}% | Confirmation Rate: ${"%.1f".format(metrics.confirmationRatePct)}%", 40f, y, bodyPaint)
            y += 16f
            canvas.drawText("Protected Savings: Rs ${metrics.protectedSavingsInr} | Total GMV: Rs ${metrics.totalGmvInr.roundToInt()}", 40f, y, bodyPaint)
            y += 28f

            canvas.drawText("Recent Scored Orders (Top 20)", 40f, y, headingPaint)
            y += 18f
            for (order in orders.take(20)) {
                if (y > 800f) break
                val line = "${order.orderNumber} | ${order.customerName} | ${order.paymentMethod} | Rs ${order.orderValueInr.roundToInt()} | Score ${order.riskScore} (${order.riskCategory})"
                canvas.drawText(line.take(92), 40f, y, bodyPaint)
                y += 15f
            }

            doc.finishPage(page)
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                doc.writeTo(stream)
            } ?: error("Unable to open output stream for PDF export.")
            doc.close()
        }
    }
}
