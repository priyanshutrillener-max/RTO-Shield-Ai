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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.AuditLogRecord
import com.example.domain.model.MerchantProfile
import com.example.domain.model.StorePlatform
import com.example.domain.model.SupportTicket
import com.example.ui.components.EnterpriseCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.RiskHighRed
import com.example.ui.theme.RiskLowGreen
import com.example.ui.theme.RiskMediumAmber

@Composable
fun GovernanceScreen(
    profile: MerchantProfile?,
    auditLogs: List<AuditLogRecord>,
    tickets: List<SupportTicket>,
    isBusy: Boolean,
    onSaveSettings: (String, StorePlatform, Long, Long, String?, String?, Boolean, Boolean) -> Unit,
    onCreateTicket: (String, String, String) -> Unit,
    onResolveTicket: (String) -> Unit,
    onWipeOrders: () -> Unit,
    onSignOut: () -> Unit
) {
    var storeName by remember(profile?.storeName) { mutableStateOf(profile?.storeName ?: "My D2C Store") }
    var platform by remember(profile?.platform) { mutableStateOf(profile?.platformEnum ?: StorePlatform.SHOPIFY) }
    var incentiveText by remember(profile?.codConversionIncentivePct) {
        mutableStateOf((profile?.codConversionIncentivePct ?: 5L).toString())
    }
    var avgRtoCostText by remember(profile?.avgRtoCostInr) {
        mutableStateOf((profile?.avgRtoCostInr ?: 145L).toString())
    }
    var shopifyDomain by remember(profile?.shopifyDomain) { mutableStateOf(profile?.shopifyDomain ?: "") }
    var wooUrl by remember(profile?.wooStoreUrl) { mutableStateOf(profile?.wooStoreUrl ?: "") }
    var whatsappEnabled by remember(profile?.whatsappSandboxEnabled) {
        mutableStateOf(profile?.whatsappSandboxEnabled ?: true)
    }
    var emailEnabled by remember(profile?.emailAlertsEnabled) {
        mutableStateOf(profile?.emailAlertsEnabled ?: true)
    }

    var ticketSubject by remember { mutableStateOf("") }
    var ticketCategory by remember { mutableStateOf("GENERAL") }
    var ticketMessage by remember { mutableStateOf("") }
    var showWipeConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Security & Tenant Isolation Health
        item {
            EnterpriseCard(accentBorder = RiskLowGreen.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = RiskLowGreen, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Tenant Security & Isolation", style = MaterialTheme.typography.titleMedium)
                    }
                    StatusPill(label = "ISOLATED", color = RiskLowGreen)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Merchant UID: ${profile?.merchantId ?: "—"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanAccent
                )
                Text(
                    text = "Owner: ${profile?.ownerEmail ?: "—"} • Firestore zero-trust rules & App Check active.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showWipeConfirm = true },
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).testTag("wipe_orders_btn")
                    ) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = RiskHighRed, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Wipe Orders", color = RiskHighRed, maxLines = 1)
                    }
                    Button(
                        onClick = onSignOut,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.weight(1f).testTag("sign_out_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sign Out", maxLines = 1)
                    }
                }
            }
        }

        // Merchant Workspace Settings
        item {
            EnterpriseCard {
                Text("Merchant & Risk Policy Settings", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = storeName,
                    onValueChange = { storeName = it },
                    label = { Text("Store Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StorePlatform.entries.forEach { p ->
                        FilterChip(
                            selected = platform == p,
                            onClick = { platform = p },
                            label = { Text(p.label, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = incentiveText,
                        onValueChange = { incentiveText = it },
                        label = { Text("Prepaid Incentive (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = avgRtoCostText,
                        onValueChange = { avgRtoCostText = it },
                        label = { Text("Avg RTO Cost (Rs)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = shopifyDomain,
                    onValueChange = { shopifyDomain = it },
                    label = { Text("Shopify Domain (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = wooUrl,
                    onValueChange = { wooUrl = it },
                    label = { Text("WooCommerce URL (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("WhatsApp Verification (Sandbox)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = whatsappEnabled, onCheckedChange = { whatsappEnabled = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Email Verification Alerts", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = emailEnabled, onCheckedChange = { emailEnabled = it })
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        onSaveSettings(
                            storeName,
                            platform,
                            (incentiveText.toLongOrNull() ?: 5L).coerceIn(0L, 25L),
                            (avgRtoCostText.toLongOrNull() ?: 145L).coerceIn(10L, 50000L),
                            shopifyDomain.takeIf { it.isNotBlank() },
                            wooUrl.takeIf { it.isNotBlank() },
                            whatsappEnabled,
                            emailEnabled
                        )
                    },
                    enabled = !isBusy && storeName.trim().length >= 2,
                    modifier = Modifier.fillMaxWidth().testTag("save_settings_btn")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Workspace Settings")
                }
            }
        }

        // Support Tickets
        item {
            EnterpriseCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.SupportAgent, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Merchant Support Desk", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = ticketSubject,
                    onValueChange = { ticketSubject = it },
                    label = { Text("Ticket Subject") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("GENERAL", "INTEGRATION", "RISK_ENGINE", "BILLING").forEach { cat ->
                        FilterChip(
                            selected = ticketCategory == cat,
                            onClick = { ticketCategory = cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = ticketMessage,
                    onValueChange = { ticketMessage = it },
                    label = { Text("Describe issue or integration request") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        onCreateTicket(ticketSubject, ticketCategory, ticketMessage)
                        ticketSubject = ""
                        ticketMessage = ""
                    },
                    enabled = !isBusy && ticketSubject.trim().length >= 3 && ticketMessage.trim().length >= 5,
                    modifier = Modifier.fillMaxWidth().testTag("submit_ticket_btn")
                ) {
                    Text("Submit Ticket")
                }
            }
        }

        if (tickets.isNotEmpty()) {
            items(tickets, key = { it.id }) { ticket ->
                EnterpriseCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ticket.subject, style = MaterialTheme.typography.titleSmall)
                            Text("${ticket.category} • ${ticket.message}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        if (ticket.status == "RESOLVED") {
                            StatusPill(label = "RESOLVED", color = RiskLowGreen)
                        } else {
                            OutlinedButton(onClick = { onResolveTicket(ticket.id) }) {
                                Text("Resolve")
                            }
                        }
                    }
                }
            }
        }

        // Immutable Audit Logs
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.History, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Immutable Tenant Audit Logs (${auditLogs.size})", style = MaterialTheme.typography.titleMedium)
            }
        }

        items(auditLogs.take(20), key = { it.id }) { log ->
            EnterpriseCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(log.action, style = MaterialTheme.typography.labelSmall, color = CyanAccent)
                    StatusPill(label = "LOGGED", color = RiskMediumAmber)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(log.details, style = MaterialTheme.typography.bodySmall)
                Text("Actor: ${log.actorEmail}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Confirm Data Deletion") },
            text = {
                Text("This permanently deletes all order records in your merchant tenant workspace while preserving an audit log entry. Continue?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWipeConfirm = false
                        onWipeOrders()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskHighRed)
                ) { Text("Delete All Orders") }
            },
            dismissButton = {
                TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel") }
            }
        )
    }
}
