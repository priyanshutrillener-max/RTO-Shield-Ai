package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.engine.RiskEngine
import com.example.domain.model.AuditLogRecord
import com.example.domain.model.BillingCycle
import com.example.domain.model.MerchantProfile
import com.example.domain.model.OrderDraft
import com.example.domain.model.OrderRecord
import com.example.domain.model.OrderStatus
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PlanTier
import com.example.domain.model.StorePlatform
import com.example.domain.model.SubscriptionInvoice
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.SupportTicket
import com.example.domain.model.VerificationStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MerchantRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Merchant must be signed in with Google before accessing Firestore.")
    }

    private fun merchantDoc(uid: String) = db.collection("merchants").document(uid)
    private fun ordersCol(uid: String) = merchantDoc(uid).collection("orders")
    private fun auditCol(uid: String) = merchantDoc(uid).collection("audit_logs")
    private fun invoicesCol(uid: String) = merchantDoc(uid).collection("invoices")
    private fun ticketsCol(uid: String) = merchantDoc(uid).collection("tickets")

    fun observeMerchantProfile(merchantId: String): Flow<MerchantProfile?> = flow {
        val path = "merchants/$merchantId"
        emitAll(
            merchantDoc(merchantId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            MerchantProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    logAndRethrowIfStillSignedIn(error, OperationType.GET, path, merchantId)
                }
        )
    }

    fun observeOrders(merchantId: String): Flow<List<OrderRecord>> = flow {
        val path = "merchants/$merchantId/orders"
        emitAll(
            ordersCol(merchantId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        OrderRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logAndRethrowIfStillSignedIn(error, OperationType.LIST, path, merchantId)
                }
        )
    }

    fun observeAuditLogs(merchantId: String): Flow<List<AuditLogRecord>> = flow {
        val path = "merchants/$merchantId/audit_logs"
        emitAll(
            auditCol(merchantId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AuditLogRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logAndRethrowIfStillSignedIn(error, OperationType.LIST, path, merchantId)
                }
        )
    }

    fun observeInvoices(merchantId: String): Flow<List<SubscriptionInvoice>> = flow {
        val path = "merchants/$merchantId/invoices"
        emitAll(
            invoicesCol(merchantId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(25)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SubscriptionInvoice::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logAndRethrowIfStillSignedIn(error, OperationType.LIST, path, merchantId)
                }
        )
    }

    fun observeTickets(merchantId: String): Flow<List<SupportTicket>> = flow {
        val path = "merchants/$merchantId/tickets"
        emitAll(
            ticketsCol(merchantId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SupportTicket::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logAndRethrowIfStillSignedIn(error, OperationType.LIST, path, merchantId)
                }
        )
    }

    private fun logAndRethrowIfStillSignedIn(
        error: Throwable,
        opType: OperationType,
        path: String,
        merchantId: String
    ): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == merchantId) {
            handleFirestoreError(exceptionToLog, opType, path)
        }
        throw error
    }

    suspend fun ensureMerchantProfile(
        merchantId: String,
        email: String,
        displayName: String?
    ): Result<Unit> {
        val path = "merchants/$merchantId"
        return try {
            val uid = requireUserId()
            check(uid == merchantId) { "Refusing cross-tenant merchant initialization." }
            val existing = merchantDoc(uid).get().await()
            if (!existing.exists()) {
                val safeStore = (displayName?.takeIf { it.isNotBlank() } ?: "My D2C Store")
                    .take(80)
                    .let { if (it.length < 2) "D2C Store" else it }
                val safeEmail = email.ifBlank { "merchant@rtoshield.app" }.take(120)
                val profile = MerchantProfile(
                    merchantId = uid,
                    storeName = safeStore,
                    ownerEmail = safeEmail,
                    platform = StorePlatform.SHOPIFY.name,
                    planTier = PlanTier.TRIAL.name,
                    billingCycle = BillingCycle.MONTHLY.name,
                    subscriptionStatus = SubscriptionStatus.TRIALING.name,
                    codConversionIncentivePct = 5L,
                    monthlyOrderQuota = PlanTier.TRIAL.monthlyQuota,
                    monthlyOrdersUsed = 0L,
                    avgRtoCostInr = 145L,
                    whatsappSandboxEnabled = true,
                    emailAlertsEnabled = true
                )
                merchantDoc(uid).set(profile.toCreateMap()).await()
                appendAuditLog(uid, "MERCHANT_ONBOARDED", uid, "Initialized isolated tenant workspace for $safeStore")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMerchantSettings(
        merchantId: String,
        storeName: String,
        platform: StorePlatform,
        incentivePct: Long,
        avgRtoCostInr: Long,
        shopifyDomain: String?,
        wooStoreUrl: String?,
        whatsappEnabled: Boolean,
        emailEnabled: Boolean
    ): Result<Unit> {
        val path = "merchants/$merchantId"
        return try {
            val uid = requireUserId()
            check(uid == merchantId) { "Cross-tenant update forbidden." }
            require(storeName.trim().length in 2..80) { "Store name must be 2 to 80 characters." }
            val boundedIncentive = incentivePct.coerceIn(0L, 25L)
            val boundedRtoCost = avgRtoCostInr.coerceIn(10L, 50_000L)

            val updates = mutableMapOf<String, Any>(
                "storeName" to storeName.trim().take(80),
                "platform" to platform.name,
                "codConversionIncentivePct" to boundedIncentive,
                "avgRtoCostInr" to boundedRtoCost,
                "whatsappSandboxEnabled" to whatsappEnabled,
                "emailAlertsEnabled" to emailEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!shopifyDomain.isNullOrBlank()) {
                updates["shopifyDomain"] = shopifyDomain.trim().take(120)
            }
            if (!wooStoreUrl.isNullOrBlank()) {
                updates["wooStoreUrl"] = wooStoreUrl.trim().take(160)
            }

            merchantDoc(uid).update(updates).await()
            appendAuditLog(uid, "SETTINGS_UPDATED", uid, "Updated store settings ($platform, incentive=$boundedIncentive%)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSubscriptionPlan(
        merchantId: String,
        planTier: PlanTier,
        billingCycle: BillingCycle,
        cancelSubscription: Boolean = false
    ): Result<Unit> {
        val path = "merchants/$merchantId"
        return try {
            val uid = requireUserId()
            check(uid == merchantId)
            val newStatus = when {
                cancelSubscription -> SubscriptionStatus.CANCELLED
                planTier == PlanTier.TRIAL -> SubscriptionStatus.TRIALING
                else -> SubscriptionStatus.ACTIVE
            }
            merchantDoc(uid).update(
                mapOf(
                    "planTier" to planTier.name,
                    "billingCycle" to billingCycle.name,
                    "subscriptionStatus" to newStatus.name,
                    "monthlyOrderQuota" to planTier.monthlyQuota,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val amount = if (cancelSubscription) 0L else {
                if (billingCycle == BillingCycle.YEARLY) planTier.yearlyPriceInr.toLong()
                else planTier.monthlyPriceInr.toLong()
            }
            val invoiceStatus = when {
                cancelSubscription -> "CANCELLED"
                planTier == PlanTier.TRIAL -> "TRIAL"
                else -> "PAID_SANDBOX"
            }
            val invRef = invoicesCol(uid).document()
            invRef.set(
                mapOf(
                    "merchantId" to uid,
                    "planTier" to planTier.name,
                    "billingCycle" to billingCycle.name,
                    "amountInr" to amount,
                    "status" to invoiceStatus,
                    "paymentRef" to "rzp_sandbox_${invRef.id.take(8)}",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            appendAuditLog(
                uid,
                if (cancelSubscription) "SUBSCRIPTION_CANCELLED" else "PLAN_UPDATED",
                invRef.id,
                "Plan=${planTier.name}, Cycle=${billingCycle.name}, Status=${newStatus.name}, Amount=Rs$amount"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createOrder(merchantId: String, draft: OrderDraft): Result<String> {
        val path = "merchants/$merchantId/orders"
        return try {
            val uid = requireUserId()
            check(uid == merchantId)
            require(draft.orderNumber.isNotBlank()) { "Order number is required." }
            require(draft.customerName.isNotBlank()) { "Customer name is required." }
            require(draft.customerPhone.trim().length >= 4) { "Valid phone number is required." }
            require(draft.shippingAddress.trim().length >= 2) { "Shipping address is required." }
            require(draft.pincode.trim().length >= 3) { "Pincode is required." }

            val scored = RiskEngine.buildScoredOrder(uid, draft)
            val docRef = ordersCol(uid).document()
            docRef.set(scored.toCreateMap()).await()
            incrementUsageCounter(uid, 1L)
            appendAuditLog(
                uid,
                "ORDER_SCORED",
                docRef.id,
                "Order ${scored.orderNumber} scored ${scored.riskScore}/100 (${scored.riskCategory})"
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun importOrdersBatch(
        merchantId: String,
        drafts: List<OrderDraft>,
        actionLabel: String
    ): Result<Int> {
        val path = "merchants/$merchantId/orders"
        return try {
            val uid = requireUserId()
            check(uid == merchantId)
            if (drafts.isEmpty()) return Result.success(0)

            val batch = db.batch()
            var count = 0
            for (draft in drafts.take(40)) {
                val scored = RiskEngine.buildScoredOrder(uid, draft)
                val docRef = ordersCol(uid).document()
                batch.set(docRef, scored.toCreateMap())
                count++
            }
            batch.commit().await()
            incrementUsageCounter(uid, count.toLong())
            appendAuditLog(uid, actionLabel, uid, "Imported and scored $count orders")
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateVerificationStatus(
        merchantId: String,
        order: OrderRecord,
        newVerificationStatus: VerificationStatus,
        channelDescription: String
    ): Result<Unit> {
        val path = "merchants/$merchantId/orders/${order.id}"
        return try {
            val uid = requireUserId()
            check(uid == merchantId)
            require(!order.orderStatusEnum.isTerminal) { "Cannot modify terminal order ${order.orderNumber}." }

            val nextOrderStatus = when {
                newVerificationStatus == VerificationStatus.VERIFIED_BY_CUSTOMER &&
                    order.orderStatusEnum == OrderStatus.PENDING_VERIFICATION -> OrderStatus.CONFIRMED.name
                else -> order.orderStatus
            }

            ordersCol(uid).document(order.id).update(
                mapOf(
                    "verificationStatus" to newVerificationStatus.name,
                    "orderStatus" to nextOrderStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            appendAuditLog(
                uid,
                "VERIFICATION_UPDATED",
                order.id,
                "${order.orderNumber}: ${newVerificationStatus.label} via $channelDescription"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun correctOrderAddress(
        merchantId: String,
        order: OrderRecord,
        newAddress: String,
        newCity: String,
        newState: String,
        newPincode: String
    ): Result<Unit> {
        val path = "merchants/$merchantId/orders/${order.id}"
        return try {
            val uid = requireUserId()
            check(uid == merchantId)
            require(!order.orderStatusEnum.isTerminal) { "Cannot edit address on terminal order." }
            require(newAddress.trim().length >= 2) { "Address is too short." }
            require(newCity.trim().isNotEmpty() && newState.trim().isNotEmpty()) { "City and State required." }
            require(newPincode.trim().length >= 3) { "Valid pincode required." }

            val updatedDraft = OrderDraft(
                orderNumber = order.orderNumber,
                sourceChannel = order.sourceChannelEnum,
                customerName = order.customerName,
                customerPhone = order.customerPhone,
                customerEmail = order.customerEmail,
                shippingAddress = newAddress.trim().take(300),
                city = newCity.trim().take(80),
                state = newState.trim().take(80),
                pincode = newPincode.trim().take(16),
                country = order.country,
                productName = order.productName,
                productCategory = order.categoryEnum,
                orderValueInr = order.orderValueInr,
                paymentMethod = order.paymentMethodEnum,
                duplicateCount = order.duplicateCount,
                priorDeliverySuccessCount = order.priorDeliverySuccessCount,
                priorRtoCount = order.priorRtoCount
            )
            val reScored = RiskEngine.evaluate(updatedDraft, order.verificationStatusEnum)

            ordersCol(uid).document(order.id).update(
                mapOf(
                    "shippingAddress" to updatedDraft.shippingAddress,
                    "city" to updatedDraft.city,
                    "state" to updatedDraft.state,
                    "pincode" to updatedDraft.pincode,
                    "addressQualityStatus" to reScored.addressQualityStatus.name,
                    "riskScore" to reScored.riskScore,
                    "riskCategory" to reScored.riskCategory.name,
                    "confidenceLevel" to reScored.confidenceLevel.name,
                    "riskReasons" to reScored.reasons,
                    "suggestedAction" to reScored.suggestedAction,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            appendAuditLog(
                uid,
                "ADDRESS_CORRECTED",
                order.id,
                "${order.orderNumber} address updated; risk re-scored to ${reScored.riskScore}/100"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun convertCodToPrepaid(
        merchantId: String,
        order: OrderRecord,
        incentivePct: Long
    ): Result<String> {
        val path = "merchants/$merchantId/orders/${order.id}"
        return try {
            val uid = requireUserId()
            check(uid == merchantId)
            require(!order.orderStatusEnum.isTerminal) { "Cannot convert terminal order." }

            val linkId = "rzp_plink_sbx_${order.id.take(6)}_${System.currentTimeMillis().toString().takeLast(4)}"
            val reScored = RiskEngine.evaluateExisting(order, PaymentMethod.PREPAID)
            val updatedReasons = (listOf("Converted COD to Prepaid via Razorpay Sandbox ($incentivePct% incentive)") + reScored.reasons)
                .distinct()
                .take(10)

            ordersCol(uid).document(order.id).update(
                mapOf(
                    "paymentMethod" to PaymentMethod.PREPAID.name,
                    "orderStatus" to OrderStatus.PREPAID_CONVERTED.name,
                    "prepaidPaymentLinkId" to linkId,
                    "riskScore" to reScored.riskScore,
                    "riskCategory" to reScored.riskCategory.name,
                    "confidenceLevel" to reScored.confidenceLevel.name,
                    "riskReasons" to updatedReasons,
                    "suggestedAction" to "Prepaid settled — ready for priority dispatch",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            appendAuditLog(
                uid,
                "COD_CONVERTED_PREPAID",
                order.id,
                "${order.orderNumber} converted to Prepaid ($linkId); risk dropped to ${reScored.riskScore}"
            )
            Result.success(linkId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOrderStatus(
        merchantId: String,
        order: OrderRecord,
        newStatus: OrderStatus
    ): Result<Unit> {
        val path = "merchants/$merchantId/orders/${order.id}"
        return try {
            val uid = requireUserId()
            check(uid == merchantId)
            require(!order.orderStatusEnum.isTerminal) { "Order ${order.orderNumber} is already in terminal state ${order.orderStatusEnum.label}." }

            ordersCol(uid).document(order.id).update(
                mapOf(
                    "orderStatus" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            appendAuditLog(uid, "ORDER_STATUS_CHANGED", order.id, "${order.orderNumber} -> ${newStatus.name}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveOrderAiNote(
        merchantId: String,
        order: OrderRecord,
        note: String
    ): Result<Unit> {
        val path = "merchants/$merchantId/orders/${order.id}"
        return try {
            val uid = requireUserId()
            check(uid == merchantId)
            require(!order.orderStatusEnum.isTerminal) { "Terminal orders cannot be modified." }

            ordersCol(uid).document(order.id).update(
                mapOf(
                    "aiExecutiveNote" to note.take(2000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appendAuditLog(uid, "AI_AUDIT_SAVED", order.id, "Saved Gemini risk note for ${order.orderNumber}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteOrder(merchantId: String, order: OrderRecord): Result<Unit> {
        val path = "merchants/$merchantId/orders/${order.id}"
        return try {
            val uid = requireUserId()
            check(uid == merchantId)
            ordersCol(uid).document(order.id).delete().await()
            appendAuditLog(uid, "ORDER_DELETED", order.id, "Deleted order ${order.orderNumber}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun wipeAllOrders(merchantId: String): Result<Int> {
        val path = "merchants/$merchantId/orders"
        return try {
            val uid = requireUserId()
            check(uid == merchantId)
            val snap = ordersCol(uid).get().await()
            val batch = db.batch()
            for (doc in snap.documents) {
                batch.delete(doc.reference)
            }
            batch.commit().await()
            appendAuditLog(uid, "DATA_WIPED", uid, "Purged ${snap.size()} order records per merchant data deletion request")
            Result.success(snap.size())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createSupportTicket(
        merchantId: String,
        subject: String,
        category: String,
        message: String
    ): Result<Unit> {
        val path = "merchants/$merchantId/tickets"
        return try {
            val uid = requireUserId()
            check(uid == merchantId)
            require(subject.trim().length in 3..120) { "Subject must be 3 to 120 characters." }
            require(message.trim().length in 5..1000) { "Message must be 5 to 1000 characters." }

            val docRef = ticketsCol(uid).document()
            docRef.set(
                mapOf(
                    "merchantId" to uid,
                    "subject" to subject.trim().take(120),
                    "category" to category,
                    "message" to message.trim().take(1000),
                    "status" to "OPEN",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appendAuditLog(uid, "TICKET_CREATED", docRef.id, "Opened support ticket: ${subject.trim().take(60)}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun resolveSupportTicket(merchantId: String, ticketId: String): Result<Unit> {
        val path = "merchants/$merchantId/tickets/$ticketId"
        return try {
            val uid = requireUserId()
            check(uid == merchantId)
            ticketsCol(uid).document(ticketId).update(
                mapOf(
                    "status" to "RESOLVED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appendAuditLog(uid, "TICKET_RESOLVED", ticketId, "Marked support ticket resolved")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun incrementUsageCounter(uid: String, delta: Long) {
        try {
            merchantDoc(uid).update(
                mapOf(
                    "monthlyOrdersUsed" to FieldValue.increment(delta),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "merchants/$uid")
        }
    }

    private suspend fun appendAuditLog(
        uid: String,
        action: String,
        targetId: String,
        details: String
    ) {
        try {
            val email = auth.currentUser?.email ?: "merchant@rtoshield.app"
            val docRef = auditCol(uid).document()
            docRef.set(
                mapOf(
                    "merchantId" to uid,
                    "actorUid" to uid,
                    "actorEmail" to email.take(120),
                    "action" to action.take(60),
                    "targetId" to targetId.take(128),
                    "details" to details.take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "merchants/$uid/audit_logs")
        }
    }
}
