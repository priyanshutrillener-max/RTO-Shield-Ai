package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Dataset
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AiInsightState
import com.example.domain.model.MerchantProfile
import com.example.domain.model.OrderRecord
import com.example.domain.model.RiskCategory
import com.example.ui.components.EmptyStateBanner
import com.example.ui.components.EnterpriseCard
import com.example.ui.components.KpiMetricTile
import com.example.ui.components.OrderRiskDistributionChart
import com.example.ui.components.PaymentSplitBar
import com.example.ui.components.RiskBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.RiskHighRed
import com.example.ui.theme.RiskLowGreen
import com.example.ui.theme.RiskMediumAmber
import com.example.ui.viewmodel.DashboardMetrics
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    profile: MerchantProfile?,
    orders: List<OrderRecord>,
    metrics: DashboardMetrics,
    aiState: AiInsightState,
    isBusy: Boolean,
    onGenerateAiBrief: () -> Unit,
    onLoadSyntheticOrders: () -> Unit,
    onImportCsvClick: () -> Unit,
    onOrderClick: (String) -> Unit,
    onViewAllOrders: () -> Unit
) {
    val highRiskQueue = orders.filter { it.riskCategoryEnum == RiskCategory.HIGH }.take(4)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Workspace Banner & Plan Quota
        item {
            EnterpriseCard(accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile?.storeName ?: "Merchant Workspace",
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Tenant ID: ${profile?.merchantId?.take(10) ?: "—"} • ${profile?.platformEnum?.label ?: "Shopify"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        label = "${profile?.planEnum?.label ?: "Trial"} Plan",
                        color = CyanAccent
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                val used = profile?.monthlyOrdersUsed ?: orders.size.toLong()
                val quota = (profile?.monthlyOrderQuota ?: 100L).coerceAtLeast(1L)
                val progress = (used.toFloat() / quota.toFloat()).coerceIn(0f, 1f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Monthly Risk Scoring Usage",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$used / $quota orders",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }

        // KPI Bento Grid (2x2)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricTile(
                        title = "Total Orders",
                        value = metrics.totalOrders.toString(),
                        subtitle = "${metrics.codOrders} COD • ${metrics.prepaidOrders} Prepaid",
                        icon = Icons.Filled.Inventory2,
                        accentColor = CyanAccent,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricTile(
                        title = "High-Risk Orders",
                        value = metrics.highRiskOrders.toString(),
                        subtitle = "Est. exposure Rs ${metrics.estimatedRtoExposureInr}",
                        icon = Icons.Filled.WarningAmber,
                        accentColor = if (metrics.highRiskOrders > 0) RiskHighRed else RiskLowGreen,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricTile(
                        title = "RTO Rate",
                        value = "${"%.1f".format(metrics.rtoRatePct)}%",
                        subtitle = "${metrics.rtoReturnedCount} returned • ${"%.0f".format(metrics.confirmationRatePct)}% verified",
                        icon = Icons.AutoMirrored.Filled.TrendingDown,
                        accentColor = RiskMediumAmber,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricTile(
                        title = "Protected Savings",
                        value = "Rs ${metrics.protectedSavingsInr}",
                        subtitle = "${metrics.prepaidConvertedCount} COD-to-Prepaid",
                        icon = Icons.Filled.CurrencyRupee,
                        accentColor = RiskLowGreen,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Quick Actions (Synthetic Pilot Seed & CSV Import)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onLoadSyntheticOrders,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("load_synthetic_orders_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.Filled.Dataset, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Load Pilot Data", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onImportCsvClick,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("dashboard_import_csv_btn")
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import CSV", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Gemini AI Executive Analytics Brief
        item {
            EnterpriseCard(accentBorder = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Gemini AI Operations Brief", style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedButton(
                        onClick = onGenerateAiBrief,
                        enabled = aiState !is AiInsightState.Loading && aiState !is AiInsightState.Streaming,
                        modifier = Modifier.testTag("generate_ai_brief_btn")
                    ) {
                        Text(
                            text = if (aiState is AiInsightState.Success) "Refresh" else "Analyze",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                when (aiState) {
                    AiInsightState.Idle -> {
                        Text(
                            text = "Tap Analyze to stream an AI-generated executive brief grounded in your merchant's live Firestore order telemetry.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AiInsightState.Loading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Gemini is evaluating tenant order patterns...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    is AiInsightState.Streaming -> {
                        Text(
                            text = aiState.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    is AiInsightState.Success -> {
                        Text(
                            text = aiState.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    is AiInsightState.Error -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = aiState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        // Risk Distribution & Payment Split Chart
        item {
            EnterpriseCard {
                Text("Order Risk & Conversion Distribution", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(12.dp))
                if (orders.isEmpty()) {
                    Text(
                        text = "No scored orders yet. Load synthetic pilot data or import a CSV file to populate live risk distribution.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    OrderRiskDistributionChart(orders = orders)
                    Spacer(modifier = Modifier.height(14.dp))
                    PaymentSplitBar(orders = orders)
                }
            }
        }

        // High-Risk Priority Watchlist
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("High-Risk Verification Queue", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "View all",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .clickable { onViewAllOrders() }
                        .padding(8.dp)
                )
            }
        }

        if (highRiskQueue.isEmpty()) {
            item {
                EmptyStateBanner(
                    icon = Icons.Filled.CheckCircle,
                    title = if (orders.isEmpty()) "No orders scored yet" else "Zero high-risk orders pending",
                    subtitle = if (orders.isEmpty()) "Tap Load Pilot Data above to score 5 realistic synthetic D2C orders."
                    else "All active orders are low/medium risk or already verified."
                )
            }
        } else {
            items(highRiskQueue, key = { it.id }) { order ->
                EnterpriseCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOrderClick(order.id) }
                        .testTag("high_risk_order_${order.orderNumber}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${order.orderNumber} • ${order.customerName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${order.city}, ${order.pincode} • Rs ${order.orderValueInr.roundToInt()} ${order.paymentMethod}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RiskBadge(score = order.riskScore, category = order.riskCategoryEnum)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = order.suggestedAction,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
    }
}
