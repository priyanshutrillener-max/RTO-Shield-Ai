package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.OrderRecord
import com.example.domain.model.OrderStatus
import com.example.domain.model.PaymentMethod
import com.example.domain.model.RiskCategory
import com.example.ui.components.EmptyStateBanner
import com.example.ui.components.EnterpriseCard
import com.example.ui.components.OrderRiskDistributionChart
import com.example.ui.components.PaymentSplitBar
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.RiskHighRed
import com.example.ui.theme.RiskLowGreen
import com.example.ui.theme.RiskMediumAmber
import com.example.ui.viewmodel.DashboardMetrics
import kotlin.math.roundToInt

@Composable
fun AnalyticsScreen(
    orders: List<OrderRecord>,
    metrics: DashboardMetrics,
    onExportCsvReport: () -> Unit,
    onExportPdfReport: () -> Unit
) {
    val categoryStats = orders.groupBy { it.categoryEnum.label }
        .map { (cat, list) ->
            val avgScore = list.map { it.riskScore }.average().roundToInt()
            val high = list.count { it.riskCategoryEnum == RiskCategory.HIGH }
            Triple(cat, list.size, avgScore to high)
        }
        .sortedByDescending { it.third.first }

    val stateStats = orders.groupBy { it.state.ifBlank { "Unknown" } }
        .map { (state, list) ->
            val rtoOrHigh = list.count { it.riskCategoryEnum == RiskCategory.HIGH || it.orderStatusEnum == OrderStatus.RTO_RETURNED }
            Triple(state, list.size, rtoOrHigh)
        }
        .sortedByDescending { it.second }
        .take(6)

    val codOrders = orders.filter { it.paymentMethodEnum == PaymentMethod.COD }
    val prepaidOrders = orders.filter { it.paymentMethodEnum == PaymentMethod.PREPAID }
    val codAvgRisk = if (codOrders.isNotEmpty()) codOrders.map { it.riskScore }.average().roundToInt() else 0
    val prepaidAvgRisk = if (prepaidOrders.isNotEmpty()) prepaidOrders.map { it.riskScore }.average().roundToInt() else 0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Export Buttons (CSV & PDF)
        item {
            EnterpriseCard {
                Text("Monthly Reports & Exports", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Export tenant-scoped risk, RTO, and conversion reports as CSV or PDF.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onExportCsvReport,
                        enabled = orders.isNotEmpty(),
                        modifier = Modifier.weight(1f).testTag("export_csv_btn")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export CSV", maxLines = 1)
                    }
                    Button(
                        onClick = onExportPdfReport,
                        enabled = orders.isNotEmpty(),
                        modifier = Modifier.weight(1f).testTag("export_pdf_btn")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export PDF", maxLines = 1)
                    }
                }
            }
        }

        if (orders.isEmpty()) {
            item {
                EmptyStateBanner(
                    icon = Icons.Filled.Analytics,
                    title = "Analytics awaiting orders",
                    subtitle = "Score or import orders from Overview or Orders tab to unlock category, state, and COD vs Prepaid analytics."
                )
            }
        } else {
            item {
                EnterpriseCard {
                    Text("Risk & Conversion Overview", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(10.dp))
                    OrderRiskDistributionChart(orders = orders)
                    Spacer(modifier = Modifier.height(14.dp))
                    PaymentSplitBar(orders = orders)
                }
            }

            // COD vs Prepaid Comparison
            item {
                EnterpriseCard {
                    Text("COD vs Prepaid Risk Comparison", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("COD Orders (${codOrders.size})", style = MaterialTheme.typography.labelMedium, color = RiskMediumAmber)
                            Text("Mean Risk: $codAvgRisk/100", style = MaterialTheme.typography.titleMedium)
                            Text("GMV: Rs ${codOrders.sumOf { it.orderValueInr }.roundToInt()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Prepaid Orders (${prepaidOrders.size})", style = MaterialTheme.typography.labelMedium, color = CyanAccent)
                            Text("Mean Risk: $prepaidAvgRisk/100", style = MaterialTheme.typography.titleMedium)
                            Text("Converted: ${metrics.prepaidConvertedCount}", style = MaterialTheme.typography.bodySmall, color = RiskLowGreen)
                        }
                    }
                }
            }

            // Product Category Breakdown
            item {
                EnterpriseCard {
                    Text("Product-Wise Risk Breakdown", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(10.dp))
                    categoryStats.forEach { (cat, count, scorePair) ->
                        val (avgScore, highCount) = scorePair
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("$cat ($count)", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "Avg $avgScore/100 • $highCount high",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (avgScore >= 65) RiskHighRed else CyanAccent
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (avgScore / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = if (avgScore >= 65) RiskHighRed else if (avgScore >= 35) RiskMediumAmber else RiskLowGreen,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
            }

            // Location-Wise Performance
            item {
                EnterpriseCard {
                    Text("Location-Wise Performance (Top States)", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(10.dp))
                    stateStats.forEach { (state, total, flagged) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(state, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "$total orders • $flagged flagged/RTO",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (flagged > 0) RiskMediumAmber else RiskLowGreen
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }
        }
    }
}
