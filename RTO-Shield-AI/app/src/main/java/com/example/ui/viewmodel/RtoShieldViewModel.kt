package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiAnalyticsRepository
import com.example.data.AiInsightState
import com.example.data.MerchantRepository
import com.example.data.OrderDeepAudit
import com.example.domain.engine.CsvOrderCodec
import com.example.domain.engine.SyntheticPilotData
import com.example.domain.model.AddressQualityStatus
import com.example.domain.model.AuditLogRecord
import com.example.domain.model.BillingCycle
import com.example.domain.model.MerchantProfile
import com.example.domain.model.OrderDraft
import com.example.domain.model.OrderRecord
import com.example.domain.model.OrderSourceChannel
import com.example.domain.model.OrderStatus
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PlanTier
import com.example.domain.model.RiskCategory
import com.example.domain.model.StorePlatform
import com.example.domain.model.SubscriptionInvoice
import com.example.domain.model.SupportTicket
import com.example.domain.model.VerificationStatus
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class OrderFilter(val label: String) {
    ALL("All"),
    HIGH_RISK("High Risk"),
    MEDIUM_RISK("Medium Risk"),
    LOW_RISK("Low Risk"),
    COD_ONLY("COD Only"),
    UNVERIFIED("Unverified"),
    ADDRESS_ISSUE("Address Fix")
}

data class DashboardMetrics(
    val totalOrders: Int = 0,
    val codOrders: Int = 0,
    val prepaidOrders: Int = 0,
    val prepaidConvertedCount: Int = 0,
    val highRiskOrders: Int = 0,
    val rtoReturnedCount: Int = 0,
    val rtoRatePct: Double = 0.0,
    val confirmationRatePct: Double = 0.0,
    val estimatedRtoExposureInr: Long = 0L,
    val protectedSavingsInr: Long = 0L,
    val totalGmvInr: Double = 0.0
)

class RtoShieldViewModel(
    private val repository: MerchantRepository,
    private val aiRepository: AiAnalyticsRepository,
    private val currentUserId: String,
    private val currentUserEmail: String,
    private val currentUserName: String?
) : ViewModel() {

    val merchantProfileState: StateFlow<UiState<MerchantProfile?>> =
        repository.observeMerchantProfile(currentUserId)
            .toUiState("merchant profile")

    val ordersState: StateFlow<UiState<List<OrderRecord>>> =
        repository.observeOrders(currentUserId)
            .toUiState("orders")

    val auditLogsState: StateFlow<UiState<List<AuditLogRecord>>> =
        repository.observeAuditLogs(currentUserId)
            .toUiState("audit logs")

    val invoicesState: StateFlow<UiState<List<SubscriptionInvoice>>> =
        repository.observeInvoices(currentUserId)
            .toUiState("invoices")

    val ticketsState: StateFlow<UiState<List<SupportTicket>>> =
        repository.observeTickets(currentUserId)
            .toUiState("support tickets")

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(OrderFilter.ALL)
    val selectedFilter: StateFlow<OrderFilter> = _selectedFilter.asStateFlow()

    val filteredOrders: StateFlow<List<OrderRecord>> = combine(
        ordersState,
        _searchQuery,
        _selectedFilter
    ) { state, query, filter ->
        val orders = (state as? UiState.Success)?.data ?: emptyList()
        val q = query.trim().lowercase()
        orders.filter { order ->
            val matchesQuery = q.isEmpty() ||
                order.orderNumber.lowercase().contains(q) ||
                order.customerName.lowercase().contains(q) ||
                order.city.lowercase().contains(q) ||
                order.pincode.lowercase().contains(q) ||
                order.productName.lowercase().contains(q)

            val matchesFilter = when (filter) {
                OrderFilter.ALL -> true
                OrderFilter.HIGH_RISK -> order.riskCategoryEnum == RiskCategory.HIGH
                OrderFilter.MEDIUM_RISK -> order.riskCategoryEnum == RiskCategory.MEDIUM
                OrderFilter.LOW_RISK -> order.riskCategoryEnum == RiskCategory.LOW
                OrderFilter.COD_ONLY -> order.paymentMethodEnum == PaymentMethod.COD
                OrderFilter.UNVERIFIED -> order.verificationStatusEnum == VerificationStatus.UNVERIFIED ||
                    order.verificationStatusEnum == VerificationStatus.LINK_SENT
                OrderFilter.ADDRESS_ISSUE -> order.addressQualityEnum != AddressQualityStatus.VALID
            }
            matchesQuery && matchesFilter
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val dashboardMetrics: StateFlow<DashboardMetrics> = combine(
        ordersState,
        merchantProfileState
    ) { oState, pState ->
        val orders = (oState as? UiState.Success)?.data ?: emptyList()
        val profile = (pState as? UiState.Success)?.data
        val avgRtoCost = profile?.avgRtoCostInr ?: 145L

        val total = orders.size
        val cod = orders.count { it.paymentMethodEnum == PaymentMethod.COD }
        val prepaid = orders.count { it.paymentMethodEnum == PaymentMethod.PREPAID }
        val converted = orders.count { it.orderStatusEnum == OrderStatus.PREPAID_CONVERTED }
        val highRisk = orders.count { it.riskCategoryEnum == RiskCategory.HIGH }
        val rtoReturned = orders.count { it.orderStatusEnum == OrderStatus.RTO_RETURNED }
        val verified = orders.count {
            it.verificationStatusEnum == VerificationStatus.VERIFIED_BY_CUSTOMER ||
                it.orderStatusEnum == OrderStatus.CONFIRMED ||
                it.orderStatusEnum == OrderStatus.PREPAID_CONVERTED ||
                it.orderStatusEnum == OrderStatus.DELIVERED
        }

        val rtoRate = if (total > 0) (rtoReturned * 100.0) / total else 0.0
        val confirmRate = if (total > 0) (verified * 100.0) / total else 0.0
        val exposure = highRisk * avgRtoCost
        val savings = (converted + orders.count { it.verificationStatusEnum == VerificationStatus.VERIFIED_BY_CUSTOMER }) * avgRtoCost
        val gmv = orders.sumOf { it.orderValueInr }

        DashboardMetrics(
            totalOrders = total,
            codOrders = cod,
            prepaidOrders = prepaid,
            prepaidConvertedCount = converted,
            highRiskOrders = highRisk,
            rtoReturnedCount = rtoReturned,
            rtoRatePct = rtoRate,
            confirmationRatePct = confirmRate,
            estimatedRtoExposureInr = exposure,
            protectedSavingsInr = savings,
            totalGmvInr = gmv
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DashboardMetrics())

    private val _aiSummaryState = MutableStateFlow<AiInsightState>(AiInsightState.Idle)
    val aiSummaryState: StateFlow<AiInsightState> = _aiSummaryState.asStateFlow()

    private val _deepAuditLoading = MutableStateFlow(false)
    val deepAuditLoading: StateFlow<Boolean> = _deepAuditLoading.asStateFlow()

    private val _lastDeepAudit = MutableStateFlow<OrderDeepAudit?>(null)
    val lastDeepAudit: StateFlow<OrderDeepAudit?> = _lastDeepAudit.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private var summaryJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureMerchantProfile(currentUserId, currentUserEmail, currentUserName)
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "Failed to initialize merchant workspace."
                }
        }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun clearLastDeepAudit() {
        _lastDeepAudit.value = null
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedFilter(filter: OrderFilter) {
        _selectedFilter.value = filter
    }

    fun generateAiExecutiveBrief() {
        val orders = (ordersState.value as? UiState.Success)?.data ?: emptyList()
        val profile = (merchantProfileState.value as? UiState.Success)?.data
        summaryJob?.cancel()
        summaryJob = viewModelScope.launch {
            aiRepository.streamExecutiveSummary(profile, orders).collect { state ->
                _aiSummaryState.value = state
            }
        }
    }

    fun runDeepOrderAudit(order: OrderRecord) {
        val profile = (merchantProfileState.value as? UiState.Success)?.data
        val incentive = profile?.codConversionIncentivePct ?: 5L
        viewModelScope.launch {
            _deepAuditLoading.value = true
            val result = aiRepository.analyzeOrderDeeply(order, incentive)
            _deepAuditLoading.value = false
            result.onSuccess { audit ->
                _lastDeepAudit.value = audit
                val formattedNote = buildString {
                    appendLine("Driver: ${audit.riskDriverSummary}")
                    appendLine("Incentive: ${audit.recommendedIncentive}")
                    append("Logistics: ${audit.logisticsAdvisory}")
                }
                repository.saveOrderAiNote(currentUserId, order, formattedNote)
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Gemini order audit failed."
            }
        }
    }

    fun loadSyntheticPilotOrders() {
        runBusyAction {
            repository.importOrdersBatch(
                currentUserId,
                SyntheticPilotData.pilotOrders(),
                "SYNTHETIC_PILOT_LOADED"
            ).onSuccess { count ->
                _actionMessage.value = "Loaded $count synthetic pilot orders with explainable risk scores."
            }
        }
    }

    fun syncShopifySandbox() {
        runBusyAction {
            repository.importOrdersBatch(
                currentUserId,
                SyntheticPilotData.shopifySandboxBatch(),
                "SHOPIFY_SANDBOX_SYNC"
            ).onSuccess { count ->
                _actionMessage.value = "Synced $count sandbox orders from Shopify connector."
            }
        }
    }

    fun syncWooSandbox() {
        runBusyAction {
            repository.importOrdersBatch(
                currentUserId,
                SyntheticPilotData.wooSandboxBatch(),
                "WOOCOMMERCE_SANDBOX_SYNC"
            ).onSuccess { count ->
                _actionMessage.value = "Synced $count sandbox orders from WooCommerce connector."
            }
        }
    }

    fun importCsvOrders(csvContent: String) {
        val drafts = CsvOrderCodec.parseCsv(csvContent, OrderSourceChannel.CSV)
        if (drafts.isEmpty()) {
            _actionMessage.value = "No valid rows found in CSV. Expected columns: orderNumber,customerName,phone,email,address,city,state,pincode,product,category,valueInr,paymentMethod."
            return
        }
        runBusyAction {
            repository.importOrdersBatch(currentUserId, drafts, "CSV_IMPORTED")
                .onSuccess { count ->
                    _actionMessage.value = "Imported & scored $count CSV orders."
                }
        }
    }

    fun createManualOrder(draft: OrderDraft) {
        runBusyAction {
            repository.createOrder(currentUserId, draft)
                .onSuccess {
                    _actionMessage.value = "Order ${draft.orderNumber} created and risk-scored."
                }
        }
    }

    fun sendCustomerVerification(order: OrderRecord, channel: String) {
        runBusyAction {
            repository.updateVerificationStatus(
                currentUserId,
                order,
                VerificationStatus.LINK_SENT,
                channel
            ).onSuccess {
                _actionMessage.value = "Verification link dispatched via $channel (Sandbox) for ${order.orderNumber}."
            }
        }
    }

    fun markVerificationStatus(order: OrderRecord, status: VerificationStatus) {
        runBusyAction {
            repository.updateVerificationStatus(currentUserId, order, status, "Merchant Console")
                .onSuccess {
                    _actionMessage.value = "Order ${order.orderNumber} marked ${status.label}."
                }
        }
    }

    fun correctOrderAddress(
        order: OrderRecord,
        address: String,
        city: String,
        state: String,
        pincode: String
    ) {
        runBusyAction {
            repository.correctOrderAddress(currentUserId, order, address, city, state, pincode)
                .onSuccess {
                    _actionMessage.value = "Address validated & risk score recalculated for ${order.orderNumber}."
                }
        }
    }

    fun convertCodToPrepaid(order: OrderRecord) {
        val incentive = (merchantProfileState.value as? UiState.Success)?.data?.codConversionIncentivePct ?: 5L
        runBusyAction {
            repository.convertCodToPrepaid(currentUserId, order, incentive)
                .onSuccess { linkId ->
                    _actionMessage.value = "Converted ${order.orderNumber} to Prepaid ($linkId)."
                }
        }
    }

    fun updateOrderStatus(order: OrderRecord, status: OrderStatus) {
        runBusyAction {
            repository.updateOrderStatus(currentUserId, order, status)
                .onSuccess {
                    _actionMessage.value = "Order ${order.orderNumber} updated to ${status.label}."
                }
        }
    }

    fun deleteOrder(order: OrderRecord) {
        runBusyAction {
            repository.deleteOrder(currentUserId, order)
                .onSuccess {
                    _actionMessage.value = "Order ${order.orderNumber} deleted."
                }
        }
    }

    fun wipeAllOrders() {
        runBusyAction {
            repository.wipeAllOrders(currentUserId)
                .onSuccess { count ->
                    _actionMessage.value = "Deleted $count order records from tenant workspace."
                }
        }
    }

    fun updateSettings(
        storeName: String,
        platform: StorePlatform,
        incentivePct: Long,
        avgRtoCostInr: Long,
        shopifyDomain: String?,
        wooStoreUrl: String?,
        whatsappEnabled: Boolean,
        emailEnabled: Boolean
    ) {
        runBusyAction {
            repository.updateMerchantSettings(
                currentUserId,
                storeName,
                platform,
                incentivePct,
                avgRtoCostInr,
                shopifyDomain,
                wooStoreUrl,
                whatsappEnabled,
                emailEnabled
            ).onSuccess {
                _actionMessage.value = "Workspace settings saved."
            }
        }
    }

    fun changeSubscriptionPlan(planTier: PlanTier, cycle: BillingCycle, cancel: Boolean = false) {
        runBusyAction {
            repository.updateSubscriptionPlan(currentUserId, planTier, cycle, cancel)
                .onSuccess {
                    _actionMessage.value = if (cancel) {
                        "Subscription cancelled. Invoice history updated."
                    } else {
                        "Subscribed to ${planTier.label} (${cycle.label}) via Razorpay Sandbox."
                    }
                }
        }
    }

    fun submitSupportTicket(subject: String, category: String, message: String) {
        runBusyAction {
            repository.createSupportTicket(currentUserId, subject, category, message)
                .onSuccess {
                    _actionMessage.value = "Support ticket submitted."
                }
        }
    }

    fun resolveTicket(ticketId: String) {
        runBusyAction {
            repository.resolveSupportTicket(currentUserId, ticketId)
                .onSuccess {
                    _actionMessage.value = "Ticket marked resolved."
                }
        }
    }

    private fun runBusyAction(block: suspend () -> Result<*>) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = block()
            _isBusy.value = false
            res.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Operation failed."
            }
        }
    }

    private fun <T> Flow<T>.toUiState(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private companion object {
        const val TAG = "RtoShieldVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
