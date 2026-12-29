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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AddressQualityStatus
import com.example.domain.model.OrderDraft
import com.example.domain.model.OrderRecord
import com.example.domain.model.OrderSourceChannel
import com.example.domain.model.PaymentMethod
import com.example.domain.model.ProductCategory
import com.example.domain.model.VerificationStatus
import com.example.ui.components.EmptyStateBanner
import com.example.ui.components.EnterpriseCard
import com.example.ui.components.RiskBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.RiskHighRed
import com.example.ui.theme.RiskLowGreen
import com.example.ui.theme.RiskMediumAmber
import com.example.ui.viewmodel.OrderFilter
import kotlin.math.roundToInt

@Composable
fun OrdersScreen(
    orders: List<OrderRecord>,
    searchQuery: String,
    selectedFilter: OrderFilter,
    onSearchChange: (String) -> Unit,
    onFilterChange: (OrderFilter) -> Unit,
    onImportCsvClick: () -> Unit,
    onCreateOrder: (OrderDraft) -> Unit,
    onOrderClick: (String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_order_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add new order")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search order #, name, pincode...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("orders_search_input")
                )
                OutlinedButton(
                    onClick = onImportCsvClick,
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("orders_csv_import_btn")
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = "Import CSV", modifier = Modifier.size(18.dp))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(OrderFilter.entries) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { onFilterChange(filter) },
                        label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.secondary
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            if (orders.isEmpty()) {
                Spacer(modifier = Modifier.height(24.dp))
                EmptyStateBanner(
                    icon = Icons.Filled.Inventory,
                    title = "No matching orders",
                    subtitle = "Tap + to score a new order, import a CSV file, or adjust your active filters."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 84.dp, top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(orders, key = { it.id }) { order ->
                        OrderSummaryCard(
                            order = order,
                            onClick = { onOrderClick(order.id) }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateOrderDialog(
            onDismiss = { showCreateDialog = false },
            onSubmit = { draft ->
                showCreateDialog = false
                onCreateOrder(draft)
            }
        )
    }
}

@Composable
private fun OrderSummaryCard(
    order: OrderRecord,
    onClick: () -> Unit
) {
    EnterpriseCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("order_card_${order.orderNumber}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${order.orderNumber} • ${order.customerName}",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${order.productName} • Rs ${order.orderValueInr.roundToInt()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            RiskBadge(score = order.riskScore, category = order.riskCategoryEnum)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusPill(
                label = order.paymentMethodEnum.label,
                color = if (order.paymentMethodEnum == PaymentMethod.PREPAID) CyanAccent else RiskMediumAmber
            )
            StatusPill(
                label = order.orderStatusEnum.label,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (order.addressQualityEnum != AddressQualityStatus.VALID) {
                StatusPill(label = "Address Issue", color = RiskHighRed)
            } else if (order.verificationStatusEnum == VerificationStatus.VERIFIED_BY_CUSTOMER) {
                StatusPill(label = "Verified", color = RiskLowGreen)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${order.city}, ${order.state} - ${order.pincode} (${order.sourceChannelEnum.label})",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CreateOrderDialog(
    onDismiss: () -> Unit,
    onSubmit: (OrderDraft) -> Unit
) {
    var orderNumber by remember { mutableStateOf("ORD-${(1000..9999).random()}") }
    var customerName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("+91") }
    var email by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var state by remember { mutableStateOf("") }
    var pincode by remember { mutableStateOf("") }
    var product by remember { mutableStateOf("") }
    var valueText by remember { mutableStateOf("2499") }
    var category by remember { mutableStateOf(ProductCategory.FASHION) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.COD) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Create & Risk-Score Order", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = orderNumber, onValueChange = { orderNumber = it }, label = { Text("Order #") }, singleLine = true)
                OutlinedTextField(value = customerName, onValueChange = { customerName = it }, label = { Text("Customer Name *") }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone *") }, singleLine = true)
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true)
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Shipping Address *") })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City *") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = state, onValueChange = { state = it }, label = { Text("State *") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = pincode, onValueChange = { pincode = it }, label = { Text("Pincode *") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = valueText,
                        onValueChange = { valueText = it },
                        label = { Text("Value (Rs) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(value = product, onValueChange = { product = it }, label = { Text("Product Name *") }, singleLine = true)

                Text("Payment Mode", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentMethod.entries.forEach { method ->
                        FilterChip(
                            selected = paymentMethod == method,
                            onClick = { paymentMethod = method },
                            label = { Text(method.label) }
                        )
                    }
                }

                Text("Category", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ProductCategory.entries) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.name) }
                        )
                    }
                }

                validationError?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsedValue = valueText.toDoubleOrNull()
                when {
                    orderNumber.isBlank() || customerName.isBlank() || phone.trim().length < 4 ->
                        validationError = "Enter order #, customer name, and valid phone."
                    address.trim().length < 2 || city.isBlank() || state.isBlank() || pincode.trim().length < 3 ->
                        validationError = "Enter complete address, city, state, and pincode."
                    product.isBlank() || parsedValue == null || parsedValue < 0 ->
                        validationError = "Enter product name and valid order value."
                    else -> {
                        onSubmit(
                            OrderDraft(
                                orderNumber = orderNumber.trim(),
                                sourceChannel = OrderSourceChannel.MANUAL,
                                customerName = customerName.trim(),
                                customerPhone = phone.trim(),
                                customerEmail = email.trim(),
                                shippingAddress = address.trim(),
                                city = city.trim(),
                                state = state.trim(),
                                pincode = pincode.trim(),
                                productName = product.trim(),
                                productCategory = category,
                                orderValueInr = parsedValue,
                                paymentMethod = paymentMethod
                            )
                        )
                    }
                }
            }) {
                Text("Score & Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
