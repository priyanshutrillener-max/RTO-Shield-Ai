package com.example.domain.engine

import com.example.domain.model.AddressQualityStatus
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.OrderDraft
import com.example.domain.model.OrderRecord
import com.example.domain.model.OrderSourceChannel
import com.example.domain.model.OrderStatus
import com.example.domain.model.PaymentMethod
import com.example.domain.model.ProductCategory
import com.example.domain.model.RiskCategory
import com.example.domain.model.VerificationStatus
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.roundToInt

data class AddressValidationResult(
    val qualityStatus: AddressQualityStatus,
    val postalZone: String,
    val issues: List<String>,
    val penaltyPoints: Int
)

data class RiskAssessment(
    val riskScore: Long,
    val riskCategory: RiskCategory,
    val confidenceLevel: ConfidenceLevel,
    val addressQualityStatus: AddressQualityStatus,
    val reasons: List<String>,
    val suggestedAction: String
)

/**
 * Pluggable interface so a validated ML model can be integrated alongside
 * the transparent rule-based scorer without changing caller contracts.
 */
interface OrderRiskPredictor {
    fun evaluate(
        draft: OrderDraft,
        verificationStatus: VerificationStatus = VerificationStatus.UNVERIFIED
    ): RiskAssessment
}

object RiskEngine : OrderRiskPredictor {

    private val indianPincodeRegex = Regex("^[1-9][0-9]{5}$")
    private val intlPostalRegex = Regex("^[A-Za-z0-9\\-\\s]{3,12}$")
    private val streetSignalTokens = listOf(
        "house", "flat", "apt", "floor", "sector", "block", "plot", "street",
        "road", "rd", "lane", "nagar", "colony", "vihar", "enclave", "tower",
        "phase", "main", "cross", "near", "opp", "behind", "wing", "#"
    )

    fun validateAddress(
        shippingAddress: String,
        city: String,
        state: String,
        pincode: String,
        country: String = "IN"
    ): AddressValidationResult {
        val cleanPin = pincode.trim()
        val cleanAddr = shippingAddress.trim()
        val cleanCity = city.trim()
        val cleanState = state.trim()
        val issues = mutableListOf<String>()
        var penalty = 0

        val isIndia = country.equals("IN", ignoreCase = true) || country.equals("India", ignoreCase = true)
        var validPincode = true
        val zone: String

        if (isIndia) {
            if (!indianPincodeRegex.matches(cleanPin)) {
                validPincode = false
                issues.add("Invalid 6-digit Indian pincode format (+24)")
                penalty += 24
                zone = "Unverified Postal Zone"
            } else {
                zone = resolveIndianPostalZone(cleanPin)
                if (cleanPin.startsWith("79") || cleanPin.startsWith("19") || cleanPin.startsWith("744")) {
                    issues.add("Remote courier zone ($zone) has elevated transit times (+8)")
                    penalty += 8
                }
            }
        } else {
            if (!intlPostalRegex.matches(cleanPin)) {
                validPincode = false
                issues.add("Invalid international postal code format (+22)")
                penalty += 22
                zone = "Unverified International Zone"
            } else {
                zone = "International ($country)"
            }
        }

        val hasDigitInAddress = cleanAddr.any { it.isDigit() }
        val lowerAddr = cleanAddr.lowercase()
        val hasStreetToken = streetSignalTokens.any { lowerAddr.contains(it) }

        if (cleanAddr.length < 12) {
            issues.add("Short or incomplete street address (<12 chars) (+18)")
            penalty += 18
        } else if (!hasDigitInAddress && !hasStreetToken) {
            issues.add("Missing house/flat number or street landmark (+14)")
            penalty += 14
        }

        if (cleanCity.length < 2 || cleanState.length < 2) {
            issues.add("Missing city or state detail (+10)")
            penalty += 10
        }

        val status = when {
            !validPincode -> AddressQualityStatus.INVALID_PINCODE
            issues.any { it.contains("incomplete") || it.contains("Missing") } -> AddressQualityStatus.NEEDS_CORRECTION
            else -> AddressQualityStatus.VALID
        }

        return AddressValidationResult(
            qualityStatus = status,
            postalZone = zone,
            issues = issues,
            penaltyPoints = penalty
        )
    }

    fun resolveIndianPostalZone(pincode: String): String {
        if (!indianPincodeRegex.matches(pincode.trim())) return "Unknown Zone"
        return when (pincode.trim().first()) {
            '1' -> "North (Delhi NCR / PB / JK)"
            '2' -> "North-Central (UP / UK)"
            '3' -> "West (RJ / GJ)"
            '4' -> "West-Central (MH / MP / GA)"
            '5' -> "South (TS / AP / KA)"
            '6' -> "South (TN / KL)"
            '7' -> "East & Northeast (WB / OR / NE)"
            '8' -> "East (BR / JH)"
            else -> "Special Postal Circle"
        }
    }

    override fun evaluate(
        draft: OrderDraft,
        verificationStatus: VerificationStatus
    ): RiskAssessment {
        var score = 0
        val reasons = mutableListOf<String>()

        // 1. Payment method signal
        if (draft.paymentMethod == PaymentMethod.COD) {
            score += 24
            reasons.add("Cash on Delivery payment mode (+24)")
        } else {
            score += 4
            reasons.add("Prepaid order already settled (+4)")
        }

        // 2. Order value signal
        when {
            draft.paymentMethod == PaymentMethod.COD && draft.orderValueInr >= 5000.0 -> {
                score += 18
                reasons.add("High-ticket COD value >= Rs 5,000 (+18)")
            }
            draft.paymentMethod == PaymentMethod.COD && draft.orderValueInr >= 2000.0 -> {
                score += 10
                reasons.add("Mid-high COD value >= Rs 2,000 (+10)")
            }
            draft.orderValueInr >= 5000.0 -> {
                score += 4
                reasons.add("High-value shipment monitoring (+4)")
            }
        }

        // 3. Address quality & pincode validation
        val addrResult = validateAddress(
            shippingAddress = draft.shippingAddress,
            city = draft.city,
            state = draft.state,
            pincode = draft.pincode,
            country = draft.country
        )
        if (addrResult.penaltyPoints > 0) {
            score += addrResult.penaltyPoints
            reasons.addAll(addrResult.issues)
        } else {
            reasons.add("Address & pincode verified (${addrResult.postalZone}) (+0)")
        }

        // 4. Customer verified history (never invented!)
        val totalHistory = draft.priorDeliverySuccessCount + draft.priorRtoCount
        if (draft.priorRtoCount > 0) {
            val rtoPenalty = (draft.priorRtoCount * 16).coerceAtMost(32).toInt()
            score += rtoPenalty
            reasons.add("${draft.priorRtoCount} prior verified RTO return(s) (+$rtoPenalty)")
        }
        if (draft.priorDeliverySuccessCount > 0) {
            val trustCredit = (draft.priorDeliverySuccessCount * 6).coerceAtMost(18).toInt()
            score -= trustCredit
            reasons.add("${draft.priorDeliverySuccessCount} prior successful delivery(-ies) (-$trustCredit)")
        }

        // 5. Duplicate order pattern
        if (draft.duplicateCount > 0) {
            val dupPenalty = (draft.duplicateCount * 15).coerceAtMost(30).toInt()
            score += dupPenalty
            reasons.add("${draft.duplicateCount} duplicate/repeat checkout pattern (+$dupPenalty)")
        }

        // 6. Product category baseline
        if (draft.productCategory.baselineReturnPts > 0) {
            score += draft.productCategory.baselineReturnPts
            reasons.add("${draft.productCategory.label} category return baseline (+${draft.productCategory.baselineReturnPts})")
        }

        // 7. Customer intent verification status
        when (verificationStatus) {
            VerificationStatus.VERIFIED_BY_CUSTOMER -> {
                score -= 20
                reasons.add("Customer confirmed intent via verification link (-20)")
            }
            VerificationStatus.OPTED_OUT -> {
                score += 12
                reasons.add("Customer opted out of verification alerts (+12)")
            }
            VerificationStatus.EXPIRED -> {
                score += 10
                reasons.add("Confirmation window expired without reply (+10)")
            }
            VerificationStatus.LINK_SENT, VerificationStatus.UNVERIFIED -> Unit
        }

        val boundedScore = score.coerceIn(0, 100).toLong()
        val category = when {
            boundedScore >= 65L -> RiskCategory.HIGH
            boundedScore >= 35L -> RiskCategory.MEDIUM
            else -> RiskCategory.LOW
        }

        // Explicit confidence indicator — never claim predictive certainty without history
        val confidence = when {
            totalHistory >= 2L && addrResult.qualityStatus == AddressQualityStatus.VALID -> ConfidenceLevel.HIGH
            totalHistory >= 1L || draft.paymentMethod == PaymentMethod.PREPAID -> ConfidenceLevel.MODERATE
            else -> ConfidenceLevel.INSUFFICIENT_DATA
        }

        val action = when {
            addrResult.qualityStatus != AddressQualityStatus.VALID ->
                "Request address/pincode correction before manifest"
            category == RiskCategory.HIGH && draft.paymentMethod == PaymentMethod.COD ->
                "Hold dispatch: send WhatsApp confirmation + COD-to-Prepaid incentive"
            category == RiskCategory.MEDIUM && draft.paymentMethod == PaymentMethod.COD ->
                "Send order confirmation link & offer instant UPI discount"
            else ->
                "Cleared for standard courier dispatch"
        }

        return RiskAssessment(
            riskScore = boundedScore,
            riskCategory = category,
            confidenceLevel = confidence,
            addressQualityStatus = addrResult.qualityStatus,
            reasons = reasons.take(10),
            suggestedAction = action
        )
    }

    fun evaluateExisting(order: OrderRecord, newPaymentMethod: PaymentMethod = order.paymentMethodEnum): RiskAssessment {
        val draft = OrderDraft(
            orderNumber = order.orderNumber,
            sourceChannel = order.sourceChannelEnum,
            customerName = order.customerName,
            customerPhone = order.customerPhone,
            customerEmail = order.customerEmail,
            shippingAddress = order.shippingAddress,
            city = order.city,
            state = order.state,
            pincode = order.pincode,
            country = order.country,
            productName = order.productName,
            productCategory = order.categoryEnum,
            orderValueInr = order.orderValueInr,
            paymentMethod = newPaymentMethod,
            duplicateCount = order.duplicateCount,
            priorDeliverySuccessCount = order.priorDeliverySuccessCount,
            priorRtoCount = order.priorRtoCount
        )
        return evaluate(draft, order.verificationStatusEnum)
    }

    fun buildScoredOrder(merchantId: String, draft: OrderDraft): OrderRecord {
        val assessment = evaluate(draft, VerificationStatus.UNVERIFIED)
        val initialStatus = if (draft.paymentMethod == PaymentMethod.PREPAID || assessment.riskCategory == RiskCategory.LOW) {
            OrderStatus.CONFIRMED
        } else {
            OrderStatus.PENDING_VERIFICATION
        }
        return OrderRecord(
            merchantId = merchantId,
            orderNumber = draft.orderNumber.trim().take(40),
            sourceChannel = draft.sourceChannel.name,
            customerName = draft.customerName.trim().take(80),
            customerPhone = draft.customerPhone.trim().take(24),
            customerEmail = draft.customerEmail.trim().take(120),
            shippingAddress = draft.shippingAddress.trim().take(300),
            city = draft.city.trim().take(80),
            state = draft.state.trim().take(80),
            pincode = draft.pincode.trim().take(16),
            country = draft.country.trim().ifBlank { "IN" }.take(40),
            productName = draft.productName.trim().take(120),
            productCategory = draft.productCategory.name,
            orderValueInr = draft.orderValueInr.coerceIn(0.0, 10_000_000.0),
            paymentMethod = draft.paymentMethod.name,
            orderStatus = initialStatus.name,
            verificationStatus = VerificationStatus.UNVERIFIED.name,
            addressQualityStatus = assessment.addressQualityStatus.name,
            riskScore = assessment.riskScore,
            riskCategory = assessment.riskCategory.name,
            confidenceLevel = assessment.confidenceLevel.name,
            riskReasons = assessment.reasons,
            suggestedAction = assessment.suggestedAction,
            duplicateCount = draft.duplicateCount,
            priorDeliverySuccessCount = draft.priorDeliverySuccessCount,
            priorRtoCount = draft.priorRtoCount
        )
    }

    fun verifyHmacSha256Signature(
        payload: String,
        secret: String,
        providedHexSignature: String
    ): Boolean {
        if (secret.isBlank() || providedHexSignature.isBlank()) return false
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val digest = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
        val expectedHex = digest.joinToString("") { "%02x".format(it) }
        return MessageDigest.isEqual(
            expectedHex.lowercase().toByteArray(Charsets.UTF_8),
            providedHexSignature.trim().lowercase().toByteArray(Charsets.UTF_8)
        )
    }

    fun computeHmacSha256Hex(payload: String, secret: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(payload.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}

object CsvOrderCodec {
    fun parseCsv(csvText: String, source: OrderSourceChannel = OrderSourceChannel.CSV): List<OrderDraft> {
        val lines = csvText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.isEmpty()) return emptyList()

        val firstCells = parseCsvLine(lines.first()).map { it.lowercase() }
        val hasHeader = firstCells.any { it.contains("order") || it.contains("customer") || it.contains("pincode") }
        val dataLines = if (hasHeader) lines.drop(1) else lines

        return dataLines.mapIndexedNotNull { idx, line ->
            val cols = parseCsvLine(line)
            if (cols.size < 8) return@mapIndexedNotNull null
            val orderNo = cols.getOrNull(0)?.takeIf { it.isNotBlank() } ?: "CSV-${1001 + idx}"
            val name = cols.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "Customer ${idx + 1}"
            val phone = cols.getOrNull(2)?.takeIf { it.isNotBlank() } ?: "+919000000000"
            val email = cols.getOrNull(3).orEmpty()
            val addr = cols.getOrNull(4)?.takeIf { it.isNotBlank() } ?: "Address missing"
            val city = cols.getOrNull(5)?.takeIf { it.isNotBlank() } ?: "Unknown"
            val state = cols.getOrNull(6)?.takeIf { it.isNotBlank() } ?: "Unknown"
            val pin = cols.getOrNull(7)?.takeIf { it.isNotBlank() } ?: "000000"
            val product = cols.getOrNull(8)?.takeIf { it.isNotBlank() } ?: "D2C Apparel Item"
            val catRaw = cols.getOrNull(9)?.uppercase().orEmpty()
            val category = ProductCategory.entries.firstOrNull { it.name == catRaw } ?: ProductCategory.OTHER
            val value = cols.getOrNull(10)?.toDoubleOrNull() ?: 1299.0
            val payRaw = cols.getOrNull(11)?.uppercase().orEmpty()
            val payment = if (payRaw.contains("PREPAID")) PaymentMethod.PREPAID else PaymentMethod.COD

            OrderDraft(
                orderNumber = orderNo,
                sourceChannel = source,
                customerName = name,
                customerPhone = phone,
                customerEmail = email,
                shippingAddress = addr,
                city = city,
                state = state,
                pincode = pin,
                productName = product,
                productCategory = category,
                orderValueInr = value,
                paymentMethod = payment
            )
        }
    }

    fun exportCsv(orders: List<OrderRecord>): String {
        val sb = StringBuilder()
        sb.appendLine("orderNumber,sourceChannel,customerName,customerPhone,city,state,pincode,productName,category,valueInr,paymentMethod,orderStatus,verificationStatus,addressQuality,riskScore,riskCategory,confidence")
        for (o in orders) {
            val row = listOf(
                o.orderNumber,
                o.sourceChannel,
                o.customerName,
                o.customerPhone,
                o.city,
                o.state,
                o.pincode,
                o.productName,
                o.productCategory,
                o.orderValueInr.roundToInt().toString(),
                o.paymentMethod,
                o.orderStatus,
                o.verificationStatus,
                o.addressQualityStatus,
                o.riskScore.toString(),
                o.riskCategory,
                o.confidenceLevel
            ).joinToString(",") { cell ->
                "\"${cell.replace("\"", "\"\"")}\""
            }
            sb.appendLine(row)
        }
        return sb.toString()
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        result.add(current.toString().trim())
        return result
    }
}

object SyntheticPilotData {
    fun pilotOrders(): List<OrderDraft> = listOf(
        OrderDraft(
            orderNumber = "SYN-9041",
            sourceChannel = OrderSourceChannel.SHOPIFY_SANDBOX,
            customerName = "Rohan Kulkarni",
            customerPhone = "+919820112233",
            customerEmail = "rohan.k@synthetic.test",
            shippingAddress = "Near station",
            city = "Thane",
            state = "Maharashtra",
            pincode = "40060",
            productName = "Oversized Heavyweight Hoodie",
            productCategory = ProductCategory.FASHION,
            orderValueInr = 5499.0,
            paymentMethod = PaymentMethod.COD,
            duplicateCount = 1L,
            priorDeliverySuccessCount = 0L,
            priorRtoCount = 1L
        ),
        OrderDraft(
            orderNumber = "SYN-9042",
            sourceChannel = OrderSourceChannel.SHOPIFY_SANDBOX,
            customerName = "Ananya Nair",
            customerPhone = "+919945001122",
            customerEmail = "ananya.n@synthetic.test",
            shippingAddress = "Flat 302, Palm Grove Enclave, Indiranagar 100ft Rd",
            city = "Bengaluru",
            state = "Karnataka",
            pincode = "560038",
            productName = "Vitamin C Barrier Serum Duo",
            productCategory = ProductCategory.BEAUTY,
            orderValueInr = 1650.0,
            paymentMethod = PaymentMethod.PREPAID,
            duplicateCount = 0L,
            priorDeliverySuccessCount = 3L,
            priorRtoCount = 0L
        ),
        OrderDraft(
            orderNumber = "SYN-9043",
            sourceChannel = OrderSourceChannel.WOOCOMMERCE_SANDBOX,
            customerName = "Vikramjit Singh",
            customerPhone = "+919811445566",
            customerEmail = "vikram.s@synthetic.test",
            shippingAddress = "Sector 14 Main Market",
            city = "Gurugram",
            state = "Haryana",
            pincode = "122001",
            productName = "ANC Wireless Earbuds Pro",
            productCategory = ProductCategory.ELECTRONICS,
            orderValueInr = 3299.0,
            paymentMethod = PaymentMethod.COD,
            duplicateCount = 0L,
            priorDeliverySuccessCount = 0L,
            priorRtoCount = 0L
        ),
        OrderDraft(
            orderNumber = "SYN-9044",
            sourceChannel = OrderSourceChannel.CSV,
            customerName = "Meera Deshmukh",
            customerPhone = "+919765334455",
            customerEmail = "meera.d@synthetic.test",
            shippingAddress = "Plot 18, Lane 4, Koregaon Park",
            city = "Pune",
            state = "Maharashtra",
            pincode = "411001",
            productName = "Handloom Cotton Kurta Set",
            productCategory = ProductCategory.FASHION,
            orderValueInr = 2450.0,
            paymentMethod = PaymentMethod.COD,
            duplicateCount = 0L,
            priorDeliverySuccessCount = 2L,
            priorRtoCount = 0L
        ),
        OrderDraft(
            orderNumber = "SYN-9045",
            sourceChannel = OrderSourceChannel.SHOPIFY_SANDBOX,
            customerName = "Kabir Sharma",
            customerPhone = "+919899776655",
            customerEmail = "kabir.s@synthetic.test",
            shippingAddress = "House 12, Shillong Bypass Rd, Nongthymmai",
            city = "Shillong",
            state = "Meghalaya",
            pincode = "793014",
            productName = "Smart Posture Desk Lamp",
            productCategory = ProductCategory.HOME,
            orderValueInr = 2890.0,
            paymentMethod = PaymentMethod.COD,
            duplicateCount = 2L,
            priorDeliverySuccessCount = 0L,
            priorRtoCount = 1L
        )
    )

    fun shopifySandboxBatch(): List<OrderDraft> = listOf(
        OrderDraft(
            orderNumber = "SHP-${(2000..8999).random()}",
            sourceChannel = OrderSourceChannel.SHOPIFY_SANDBOX,
            customerName = "Diya Verma",
            customerPhone = "+919871223344",
            customerEmail = "diya.v@sandbox.test",
            shippingAddress = "B-44, Defence Colony, Block C",
            city = "New Delhi",
            state = "Delhi",
            pincode = "110024",
            productName = "Tailored Linen Blazer",
            productCategory = ProductCategory.FASHION,
            orderValueInr = 4199.0,
            paymentMethod = PaymentMethod.COD
        ),
        OrderDraft(
            orderNumber = "SHP-${(2000..8999).random()}",
            sourceChannel = OrderSourceChannel.SHOPIFY_SANDBOX,
            customerName = "Arjun Rao",
            customerPhone = "+919845998877",
            customerEmail = "arjun.r@sandbox.test",
            shippingAddress = "Apt 9B, Skyline Towers, Jubilee Hills",
            city = "Hyderabad",
            state = "Telangana",
            pincode = "500033",
            productName = "Mechanical Tactile Keyboard",
            productCategory = ProductCategory.ELECTRONICS,
            orderValueInr = 5899.0,
            paymentMethod = PaymentMethod.PREPAID,
            priorDeliverySuccessCount = 2L
        )
    )

    fun wooSandboxBatch(): List<OrderDraft> = listOf(
        OrderDraft(
            orderNumber = "WOO-${(1000..7999).random()}",
            sourceChannel = OrderSourceChannel.WOOCOMMERCE_SANDBOX,
            customerName = "Neha Kapoor",
            customerPhone = "+919818554433",
            customerEmail = "neha.k@sandbox.test",
            shippingAddress = "Chinar Park",
            city = "Kolkata",
            state = "West Bengal",
            pincode = "700136",
            productName = "Peptide Night Recovery Cream",
            productCategory = ProductCategory.BEAUTY,
            orderValueInr = 2190.0,
            paymentMethod = PaymentMethod.COD,
            duplicateCount = 1L
        )
    )
}
