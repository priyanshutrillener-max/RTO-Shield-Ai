package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: default

enum class StorePlatform(val label: String) {
    SHOPIFY("Shopify"),
    WOOCOMMERCE("WooCommerce"),
    CUSTOM("Custom D2C")
}

enum class PlanTier(
    val label: String,
    val monthlyPriceInr: Int,
    val yearlyPriceInr: Int,
    val monthlyQuota: Long
) {
    TRIAL("Free Trial", 0, 0, 100L),
    STARTER("Starter", 999, 9590, 500L),
    GROWTH("Growth", 2499, 23990, 2500L),
    ENTERPRISE("Enterprise", 4999, 47990, 10000L)
}

enum class BillingCycle(val label: String) {
    MONTHLY("Monthly"),
    YEARLY("Yearly")
}

enum class SubscriptionStatus(val label: String) {
    TRIALING("Trialing"),
    ACTIVE("Active"),
    CANCELLED("Cancelled")
}

enum class OrderSourceChannel(val label: String) {
    CSV("CSV Import"),
    SHOPIFY_SANDBOX("Shopify Sandbox"),
    WOOCOMMERCE_SANDBOX("WooCommerce Sandbox"),
    MANUAL("Manual Entry")
}

enum class ProductCategory(val label: String, val baselineReturnPts: Int) {
    FASHION("Fashion & Apparel", 14),
    BEAUTY("Beauty & Skincare", 8),
    ELECTRONICS("Electronics", 11),
    HOME("Home & Living", 6),
    OTHER("General Retail", 5)
}

enum class PaymentMethod(val label: String) {
    COD("COD"),
    PREPAID("Prepaid")
}

enum class OrderStatus(val label: String, val isTerminal: Boolean) {
    PENDING_VERIFICATION("Pending Verification", false),
    CONFIRMED("Confirmed", false),
    PREPAID_CONVERTED("Prepaid Converted", false),
    SHIPPED("Shipped", false),
    DELIVERED("Delivered", true),
    RTO_RETURNED("RTO Returned", true),
    CANCELLED("Cancelled", true)
}

enum class VerificationStatus(val label: String) {
    UNVERIFIED("Unverified"),
    LINK_SENT("Link Sent"),
    VERIFIED_BY_CUSTOMER("Verified"),
    OPTED_OUT("Opted Out"),
    EXPIRED("Expired")
}

enum class AddressQualityStatus(val label: String) {
    VALID("Validated"),
    NEEDS_CORRECTION("Needs Correction"),
    INVALID_PINCODE("Invalid Pincode")
}

enum class RiskCategory(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High")
}

enum class ConfidenceLevel(val label: String) {
    HIGH("High Confidence"),
    MODERATE("Moderate Confidence"),
    INSUFFICIENT_DATA("Insufficient History")
}

@Keep
@IgnoreExtraProperties
data class MerchantProfile(
    @DocumentId val id: String = "",
    val merchantId: String = "",
    val storeName: String = "",
    val ownerEmail: String = "",
    val platform: String = StorePlatform.SHOPIFY.name,
    val planTier: String = PlanTier.TRIAL.name,
    val billingCycle: String = BillingCycle.MONTHLY.name,
    val subscriptionStatus: String = SubscriptionStatus.TRIALING.name,
    val codConversionIncentivePct: Long = 5L,
    val monthlyOrderQuota: Long = PlanTier.TRIAL.monthlyQuota,
    val monthlyOrdersUsed: Long = 0L,
    val avgRtoCostInr: Long = 145L,
    val shopifyDomain: String? = null,
    val wooStoreUrl: String? = null,
    val whatsappSandboxEnabled: Boolean = true,
    val emailAlertsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val planEnum: PlanTier get() = safeEnum(planTier, PlanTier.TRIAL)
    val billingCycleEnum: BillingCycle get() = safeEnum(billingCycle, BillingCycle.MONTHLY)
    val subscriptionStatusEnum: SubscriptionStatus get() = safeEnum(subscriptionStatus, SubscriptionStatus.TRIALING)
    val platformEnum: StorePlatform get() = safeEnum(platform, StorePlatform.SHOPIFY)

    fun toCreateMap(): Map<String, Any> =
        mapOf(
            "merchantId" to merchantId,
            "storeName" to storeName,
            "ownerEmail" to ownerEmail,
            "platform" to platform,
            "planTier" to planTier,
            "billingCycle" to billingCycle,
            "subscriptionStatus" to subscriptionStatus,
            "codConversionIncentivePct" to codConversionIncentivePct,
            "monthlyOrderQuota" to monthlyOrderQuota,
            "monthlyOrdersUsed" to monthlyOrdersUsed,
            "avgRtoCostInr" to avgRtoCostInr,
            "shopifyDomain" to shopifyDomain,
            "wooStoreUrl" to wooStoreUrl,
            "whatsappSandboxEnabled" to whatsappSandboxEnabled,
            "emailAlertsEnabled" to emailAlertsEnabled,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class OrderRecord(
    @DocumentId val id: String = "",
    val merchantId: String = "",
    val orderNumber: String = "",
    val sourceChannel: String = OrderSourceChannel.MANUAL.name,
    val customerName: String = "",
    val customerPhone: String = "",
    val customerEmail: String = "",
    val shippingAddress: String = "",
    val city: String = "",
    val state: String = "",
    val pincode: String = "",
    val country: String = "IN",
    val productName: String = "",
    val productCategory: String = ProductCategory.FASHION.name,
    val orderValueInr: Double = 0.0,
    val paymentMethod: String = PaymentMethod.COD.name,
    val orderStatus: String = OrderStatus.PENDING_VERIFICATION.name,
    val verificationStatus: String = VerificationStatus.UNVERIFIED.name,
    val addressQualityStatus: String = AddressQualityStatus.VALID.name,
    val riskScore: Long = 0L,
    val riskCategory: String = RiskCategory.LOW.name,
    val confidenceLevel: String = ConfidenceLevel.INSUFFICIENT_DATA.name,
    val riskReasons: List<String> = emptyList(),
    val suggestedAction: String = "",
    val aiExecutiveNote: String? = null,
    val duplicateCount: Long = 0L,
    val priorDeliverySuccessCount: Long = 0L,
    val priorRtoCount: Long = 0L,
    val prepaidPaymentLinkId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val paymentMethodEnum: PaymentMethod get() = safeEnum(paymentMethod, PaymentMethod.COD)
    val orderStatusEnum: OrderStatus get() = safeEnum(orderStatus, OrderStatus.PENDING_VERIFICATION)
    val verificationStatusEnum: VerificationStatus get() = safeEnum(verificationStatus, VerificationStatus.UNVERIFIED)
    val addressQualityEnum: AddressQualityStatus get() = safeEnum(addressQualityStatus, AddressQualityStatus.VALID)
    val riskCategoryEnum: RiskCategory get() = safeEnum(riskCategory, RiskCategory.LOW)
    val confidenceEnum: ConfidenceLevel get() = safeEnum(confidenceLevel, ConfidenceLevel.INSUFFICIENT_DATA)
    val categoryEnum: ProductCategory get() = safeEnum(productCategory, ProductCategory.OTHER)
    val sourceChannelEnum: OrderSourceChannel get() = safeEnum(sourceChannel, OrderSourceChannel.MANUAL)

    fun toCreateMap(): Map<String, Any> =
        mapOf(
            "merchantId" to merchantId,
            "orderNumber" to orderNumber,
            "sourceChannel" to sourceChannel,
            "customerName" to customerName,
            "customerPhone" to customerPhone,
            "customerEmail" to customerEmail,
            "shippingAddress" to shippingAddress,
            "city" to city,
            "state" to state,
            "pincode" to pincode,
            "country" to country,
            "productName" to productName,
            "productCategory" to productCategory,
            "orderValueInr" to orderValueInr,
            "paymentMethod" to paymentMethod,
            "orderStatus" to orderStatus,
            "verificationStatus" to verificationStatus,
            "addressQualityStatus" to addressQualityStatus,
            "riskScore" to riskScore,
            "riskCategory" to riskCategory,
            "confidenceLevel" to confidenceLevel,
            "riskReasons" to riskReasons.take(10),
            "suggestedAction" to suggestedAction.take(240),
            "aiExecutiveNote" to aiExecutiveNote?.take(2000),
            "duplicateCount" to duplicateCount,
            "priorDeliverySuccessCount" to priorDeliverySuccessCount,
            "priorRtoCount" to priorRtoCount,
            "prepaidPaymentLinkId" to prepaidPaymentLinkId?.take(100),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class AuditLogRecord(
    @DocumentId val id: String = "",
    val merchantId: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val action: String = "",
    val targetId: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubscriptionInvoice(
    @DocumentId val id: String = "",
    val merchantId: String = "",
    val planTier: String = PlanTier.TRIAL.name,
    val billingCycle: String = BillingCycle.MONTHLY.name,
    val amountInr: Long = 0L,
    val status: String = "TRIAL",
    val paymentRef: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportTicket(
    @DocumentId val id: String = "",
    val merchantId: String = "",
    val subject: String = "",
    val category: String = "GENERAL",
    val message: String = "",
    val status: String = "OPEN",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class OrderDraft(
    val orderNumber: String,
    val sourceChannel: OrderSourceChannel,
    val customerName: String,
    val customerPhone: String,
    val customerEmail: String,
    val shippingAddress: String,
    val city: String,
    val state: String,
    val pincode: String,
    val country: String = "IN",
    val productName: String,
    val productCategory: ProductCategory,
    val orderValueInr: Double,
    val paymentMethod: PaymentMethod,
    val duplicateCount: Long = 0L,
    val priorDeliverySuccessCount: Long = 0L,
    val priorRtoCount: Long = 0L
)
