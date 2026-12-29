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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationSearching
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.engine.RiskEngine
import com.example.domain.model.BillingCycle
import com.example.domain.model.MerchantProfile
import com.example.domain.model.PlanTier
import com.example.domain.model.SubscriptionInvoice
import com.example.domain.model.SubscriptionStatus
import com.example.ui.components.EnterpriseCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.RiskHighRed
import com.example.ui.theme.RiskLowGreen
import com.example.ui.theme.RiskMediumAmber

@Composable
fun IntegrationsBillingScreen(
    profile: MerchantProfile?,
    invoices: List<SubscriptionInvoice>,
    isBusy: Boolean,
    onSyncShopifySandbox: () -> Unit,
    onSyncWooSandbox: () -> Unit,
    onSelectPlan: (PlanTier, BillingCycle, Boolean) -> Unit
) {
    var pincodeInput by remember { mutableStateOf("400050") }
    var addressInput by remember { mutableStateOf("Flat 402, Linking Road, Bandra West") }
    var pincodeCheckOutput by remember { mutableStateOf<String?>(null) }

    var webhookSecret by remember { mutableStateOf("rzp_webhook_sandbox_secret") }
    var webhookPayload by remember { mutableStateOf("{\"event\":\"payment_link.paid\",\"order\":\"ORD-1042\"}") }
    var webhookSig by remember {
        mutableStateOf(
            RiskEngine.computeHmacSha256Hex(
                "{\"event\":\"payment_link.paid\",\"order\":\"ORD-1042\"}",
                "rzp_webhook_sandbox_secret"
            )
        )
    }
    var webhookVerifyResult by remember { mutableStateOf<Boolean?>(null) }

    var selectedCycle by remember(profile?.billingCycle) {
        mutableStateOf(profile?.billingCycleEnum ?: BillingCycle.MONTHLY)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Store Sync Sandbox Connectors
        item {
            EnterpriseCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("E-Commerce Store Connectors", style = MaterialTheme.typography.titleMedium)
                    StatusPill(label = "SANDBOX MODE", color = RiskMediumAmber)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Credentials are not linked yet. Use sandbox connectors to test order ingestion and explainable risk scoring.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onSyncShopifySandbox,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).testTag("sync_shopify_sandbox_btn")
                    ) {
                        Icon(Icons.Filled.ShoppingBag, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sync Shopify", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onSyncWooSandbox,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).testTag("sync_woo_sandbox_btn")
                    ) {
                        Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sync Woo", maxLines = 1)
                    }
                }
            }
        }

        // Pincode & Address Validation Utility
        item {
            EnterpriseCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.LocationSearching, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Postal Pincode & Address Validator", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = pincodeInput,
                    onValueChange = { pincodeInput = it },
                    label = { Text("6-Digit Indian Pincode") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = addressInput,
                    onValueChange = { addressInput = it },
                    label = { Text("Sample Delivery Address") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        val res = RiskEngine.validateAddress(addressInput, "City", "State", pincodeInput, "IN")
                        pincodeCheckOutput = "${res.qualityStatus.label} • ${res.postalZone} • Penalty +${res.penaltyPoints}" +
                            if (res.issues.isNotEmpty()) "\n${res.issues.joinToString("; ")}" else ""
                    },
                    modifier = Modifier.fillMaxWidth().testTag("validate_pincode_btn")
                ) {
                    Text("Validate Address & Zone")
                }
                pincodeCheckOutput?.let { out ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(out, style = MaterialTheme.typography.bodySmall, color = CyanAccent)
                }
            }
        }

        // Webhook HMAC-SHA256 Verifier
        item {
            EnterpriseCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Webhook HMAC-SHA256 Verifier", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = webhookSecret,
                    onValueChange = { webhookSecret = it },
                    label = { Text("Signing Secret") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = webhookPayload,
                    onValueChange = { webhookPayload = it },
                    label = { Text("Webhook JSON Payload") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = webhookSig,
                    onValueChange = { webhookSig = it },
                    label = { Text("Provided X-Webhook-Signature (Hex)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            webhookSig = RiskEngine.computeHmacSha256Hex(webhookPayload, webhookSecret)
                            webhookVerifyResult = true
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Sign Payload", maxLines = 1) }
                    Button(
                        onClick = {
                            webhookVerifyResult = RiskEngine.verifyHmacSha256Signature(webhookPayload, webhookSecret, webhookSig)
                        },
                        modifier = Modifier.weight(1f).testTag("verify_webhook_btn")
                    ) { Text("Verify HMAC", maxLines = 1) }
                }
                webhookVerifyResult?.let { valid ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (valid) "Signature Verified (HMAC-SHA256 Match)" else "Signature Mismatch — Rejected",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (valid) RiskLowGreen else RiskHighRed
                    )
                }
            }
        }

        // Subscription Management
        item {
            EnterpriseCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("SaaS Subscription Plans", style = MaterialTheme.typography.titleMedium)
                    StatusPill(
                        label = "${profile?.planEnum?.label ?: "Trial"} • ${profile?.subscriptionStatusEnum?.label ?: "Trialing"}",
                        color = if (profile?.subscriptionStatusEnum == SubscriptionStatus.CANCELLED) RiskHighRed else RiskLowGreen
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BillingCycle.entries.forEach { cycle ->
                        FilterChip(
                            selected = selectedCycle == cycle,
                            onClick = { selectedCycle = cycle },
                            label = { Text(if (cycle == BillingCycle.YEARLY) "Yearly (Save 20%)" else "Monthly") }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(PlanTier.STARTER, PlanTier.GROWTH, PlanTier.ENTERPRISE).forEach { tier ->
                        val isCurrent = profile?.planEnum == tier && profile.subscriptionStatusEnum == SubscriptionStatus.ACTIVE
                        val price = if (selectedCycle == BillingCycle.YEARLY) tier.yearlyPriceInr else tier.monthlyPriceInr
                        val suffix = if (selectedCycle == BillingCycle.YEARLY) "/yr" else "/mo"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${tier.label} — Rs $price$suffix", style = MaterialTheme.typography.titleSmall)
                                Text("${tier.monthlyQuota} orders/month", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (isCurrent) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = "Current plan", tint = RiskLowGreen)
                            } else {
                                OutlinedButton(
                                    onClick = { onSelectPlan(tier, selectedCycle, false) },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("select_plan_${tier.name.lowercase()}")
                                ) {
                                    Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Switch")
                                }
                            }
                        }
                    }
                }
                if (profile?.subscriptionStatusEnum == SubscriptionStatus.ACTIVE) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { onSelectPlan(PlanTier.TRIAL, selectedCycle, true) },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Cancel Subscription", color = RiskHighRed)
                    }
                }
            }
        }

        // Invoice History
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Invoice History (${invoices.size})", style = MaterialTheme.typography.titleMedium)
            }
        }
        if (invoices.isEmpty()) {
            item {
                EnterpriseCard {
                    Text(
                        "No billing invoices generated yet. Switch to a paid sandbox plan above to record an invoice.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(invoices, key = { it.id }) { inv ->
                EnterpriseCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${inv.planTier} (${inv.billingCycle})", style = MaterialTheme.typography.titleSmall)
                            Text("Ref: ${inv.paymentRef}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Rs ${inv.amountInr}", style = MaterialTheme.typography.titleSmall, color = CyanAccent)
                            StatusPill(
                                label = inv.status,
                                color = if (inv.status == "CANCELLED") RiskHighRed else RiskLowGreen
                            )
                        }
                    }
                }
            }
        }
    }
}
