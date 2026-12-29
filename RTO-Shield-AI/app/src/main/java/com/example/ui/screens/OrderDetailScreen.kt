package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.data.OrderDeepAudit
import com.example.domain.engine.RiskEngine
import com.example.domain.model.AddressQualityStatus
import com.example.domain.model.OrderRecord
import com.example.domain.model.OrderStatus
import com.example.domain.model.PaymentMethod
import com.example.domain.model.VerificationStatus
import com.example.ui.components.EnterpriseCard
import com.example.ui.components.RiskGaugeArc
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.RiskHighRed
import com.example.ui.theme.RiskLowGreen
import com.example.ui.theme.RiskMediumAmber
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderDetailScreen(
    order: OrderRecord?,
    incentivePct: Long,
    deepAuditLoading: Boolean,
    lastDeepAudit: OrderDeepAudit?,
    onBack: () -> Unit,
    onRunDeepAudit: (OrderRecord) -> Unit,
    onSendVerification: (OrderRecord, String) -> Unit,
    onMarkVerification: (OrderRecord, VerificationStatus) -> Unit,
    onCorrectAddress: (OrderRecord, String, String, String, String) -> Unit,
    onConvertCodToPrepaid: (OrderRecord) -> Unit,
    onUpdateStatus: (OrderRecord, OrderStatus) -> Unit,
    onDeleteOrder: (OrderRecord) -> Unit
) {
    BackHandler(onBack = onBack)

    val clipboard = LocalClipboardManager.current
    var showAddressDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                title = { Text(order?.orderNumber ?: "Order Details", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("order_detail_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to orders")
                    }
                },
                actions = {
                    if (order != null) {
                        IconButton(
                            onClick = {
                                onDeleteOrder(order)
                                onBack()
                            },
                            modifier = Modifier.testTag("delete_order_btn")
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete order", tint = RiskHighRed)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (order == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Order not found or removed.", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(onClick = onBack) { Text("Return to Orders") }
            }
            return@Scaffold
        }

        val isTerminal = order.orderStatusEnum.isTerminal
        val postalZone = remember(order.pincode, order.country) {
            if (order.country.equals("IN", true)) RiskEngine.resolveIndianPostalZone(order.pincode)
            else "International (${order.country})"
        }
        val verificationLink = "https://rtoshield.app/verify/${order.id.take(10)}?ord=${order.orderNumber}"

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Explainable Risk Score Card
            item {
                EnterpriseCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RiskGaugeArc(score = order.riskScore, category = order.riskCategoryEnum)
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "${order.riskCategoryEnum.label} Risk Profile",
                                style = MaterialTheme.typography.titleLarge
                            )
                            StatusPill(
                                label = order.confidenceEnum.label,
                                color = CyanAccent
                            )
                            Text(
                                text = order.suggestedAction,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Explainable Score Drivers (Transparent Rules)", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    order.riskReasons.forEach { reason ->
                        Text(
                            text = "• $reason",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                }
            }

            // Gemini AI Deep Order Audit
            item {
                EnterpriseCard(accentBorder = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Gemini AI Deep Order Audit", style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedButton(
                            onClick = { onRunDeepAudit(order) },
                            enabled = !deepAuditLoading && !isTerminal,
                            modifier = Modifier.testTag("run_deep_audit_btn")
                        ) {
                            if (deepAuditLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Run Audit")
                            }
                        }
                    }
                    if (lastDeepAudit != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Driver: ${lastDeepAudit.riskDriverSummary}", style = MaterialTheme.typography.bodySmall)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("WhatsApp Script: ${lastDeepAudit.verificationScript}", style = MaterialTheme.typography.bodySmall, color = CyanAccent)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Incentive: ${lastDeepAudit.recommendedIncentive}", style = MaterialTheme.typography.bodySmall)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Logistics: ${lastDeepAudit.logisticsAdvisory}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (!order.aiExecutiveNote.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(order.aiExecutiveNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Generate a structured AI verification script & logistics advisory for this order.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Address Validation & Correction Workflow
            item {
                EnterpriseCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Address & Pincode Validation", style = MaterialTheme.typography.titleMedium)
                        StatusPill(
                            label = order.addressQualityEnum.label,
                            color = if (order.addressQualityEnum == AddressQualityStatus.VALID) RiskLowGreen else RiskHighRed
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("${order.customerName} • ${order.customerPhone}", style = MaterialTheme.typography.titleSmall)
                    Text(order.shippingAddress, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${order.city}, ${order.state} - ${order.pincode} ($postalZone)", style = MaterialTheme.typography.labelSmall, color = CyanAccent)
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { showAddressDialog = true },
                        enabled = !isTerminal,
                        modifier = Modifier.fillMaxWidth().testTag("edit_address_btn")
                    ) {
                        Icon(Icons.Filled.EditLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Correct Address & Re-Score")
                    }
                }
            }

            // Customer Intent Verification & Consent
            item {
                EnterpriseCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Customer Verification", style = MaterialTheme.typography.titleMedium)
                        StatusPill(
                            label = order.verificationStatusEnum.label,
                            color = when (order.verificationStatusEnum) {
                                VerificationStatus.VERIFIED_BY_CUSTOMER -> RiskLowGreen
                                VerificationStatus.OPTED_OUT -> RiskHighRed
                                else -> RiskMediumAmber
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = verificationLink,
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanAccent,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { clipboard.setText(AnnotatedString(verificationLink)) }) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy confirmation link", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onSendVerification(order, "WhatsApp Business") },
                            enabled = !isTerminal,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.MarkChatRead, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("WhatsApp", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onSendVerification(order, "Email") },
                            enabled = !isTerminal,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Email", maxLines = 1)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onMarkVerification(order, VerificationStatus.VERIFIED_BY_CUSTOMER) },
                            enabled = !isTerminal,
                            modifier = Modifier.weight(1f).testTag("mark_verified_btn")
                        ) {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Mark Verified", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onMarkVerification(order, VerificationStatus.OPTED_OUT) },
                            enabled = !isTerminal,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Opt Out", maxLines = 1)
                        }
                    }
                }
            }

            // COD-to-Prepaid Conversion
            if (order.paymentMethodEnum == PaymentMethod.COD && !isTerminal) {
                val discountedAmount = (order.orderValueInr * (1.0 - incentivePct / 100.0)).roundToInt()
                item {
                    EnterpriseCard(accentBorder = RiskLowGreen.copy(alpha = 0.5f)) {
                        Text("COD-to-Prepaid Conversion (Razorpay Sandbox)", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Offer $incentivePct% instant UPI/Card incentive: Pay Rs $discountedAmount instead of Rs ${order.orderValueInr.roundToInt()} COD.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { onConvertCodToPrepaid(order) },
                            colors = ButtonDefaults.buttonColors(containerColor = RiskLowGreen),
                            modifier = Modifier.fillMaxWidth().testTag("convert_prepaid_btn")
                        ) {
                            Icon(Icons.Filled.CurrencyRupee, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Convert COD to Prepaid (Sandbox)")
                        }
                    }
                }
            }

            // Order Lifecycle Status Controls
            item {
                EnterpriseCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Order Status", style = MaterialTheme.typography.titleMedium)
                        StatusPill(
                            label = if (isTerminal) "${order.orderStatusEnum.label} (Locked)" else order.orderStatusEnum.label,
                            color = if (order.orderStatusEnum == OrderStatus.RTO_RETURNED) RiskHighRed else CyanAccent
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    if (isTerminal) {
                        Text(
                            text = "Terminal state reached. Per security rules, terminal outcomes (Delivered / RTO Returned / Cancelled) are locked against further edits.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onUpdateStatus(order, OrderStatus.CONFIRMED) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Confirm", maxLines = 1) }
                            OutlinedButton(
                                onClick = { onUpdateStatus(order, OrderStatus.SHIPPED) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Ship", maxLines = 1) }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onUpdateStatus(order, OrderStatus.DELIVERED) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Delivered", maxLines = 1) }
                            OutlinedButton(
                                onClick = { onUpdateStatus(order, OrderStatus.RTO_RETURNED) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Mark RTO", maxLines = 1, color = RiskHighRed) }
                        }
                    }
                }
            }
        }
    }

    if (showAddressDialog && order != null) {
        CorrectAddressDialog(
            order = order,
            onDismiss = { showAddressDialog = false },
            onSave = { addr, city, state, pin ->
                showAddressDialog = false
                onCorrectAddress(order, addr, city, state, pin)
            }
        )
    }
}

@Composable
private fun CorrectAddressDialog(
    order: OrderRecord,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var address by remember { mutableStateOf(order.shippingAddress) }
    var city by remember { mutableStateOf(order.city) }
    var state by remember { mutableStateOf(order.state) }
    var pincode by remember { mutableStateOf(order.pincode) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Correct Delivery Address", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Street / House / Landmark") })
                OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City") }, singleLine = true)
                OutlinedTextField(value = state, onValueChange = { state = it }, label = { Text("State") }, singleLine = true)
                OutlinedTextField(value = pincode, onValueChange = { pincode = it }, label = { Text("6-digit Pincode") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(address, city, state, pincode) },
                enabled = address.trim().length >= 2 && city.isNotBlank() && state.isNotBlank() && pincode.trim().length >= 3
            ) {
                Text("Validate & Re-Score")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
