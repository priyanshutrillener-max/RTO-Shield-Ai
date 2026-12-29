package com.example

import com.example.domain.engine.CsvOrderCodec
import com.example.domain.engine.RiskEngine
import com.example.domain.engine.SyntheticPilotData
import com.example.domain.model.AddressQualityStatus
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.OrderDraft
import com.example.domain.model.OrderSourceChannel
import com.example.domain.model.PaymentMethod
import com.example.domain.model.ProductCategory
import com.example.domain.model.RiskCategory
import com.example.domain.model.VerificationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RiskEngineAndCsvTest {

    @Test
    fun `high-ticket COD with incomplete address and prior RTO scores HIGH risk`() {
        val draft = OrderDraft(
            orderNumber = "TST-1001",
            sourceChannel = OrderSourceChannel.MANUAL,
            customerName = "Test Buyer",
            customerPhone = "+919820001122",
            customerEmail = "buyer@example.com",
            shippingAddress = "Near temple",
            city = "Thane",
            state = "Maharashtra",
            pincode = "40060", // invalid 5-digit Indian pincode
            productName = "Winter Jacket",
            productCategory = ProductCategory.FASHION,
            orderValueInr = 5600.0,
            paymentMethod = PaymentMethod.COD,
            duplicateCount = 1L,
            priorDeliverySuccessCount = 0L,
            priorRtoCount = 1L
        )

        val assessment = RiskEngine.evaluate(draft, VerificationStatus.UNVERIFIED)
        assertEquals(RiskCategory.HIGH, assessment.riskCategory)
        assertTrue(assessment.riskScore in 65..100)
        assertEquals(AddressQualityStatus.INVALID_PINCODE, assessment.addressQualityStatus)
        assertTrue(assessment.reasons.any { it.contains("pincode", ignoreCase = true) })
        assertTrue(assessment.reasons.any { it.contains("RTO", ignoreCase = true) })
    }

    @Test
    fun `prepaid order with valid address and prior delivery history scores LOW risk with HIGH confidence`() {
        val draft = OrderDraft(
            orderNumber = "TST-1002",
            sourceChannel = OrderSourceChannel.SHOPIFY_SANDBOX,
            customerName = "Verified Buyer",
            customerPhone = "+919945001122",
            customerEmail = "verified@example.com",
            shippingAddress = "Flat 302, Palm Grove Enclave, Indiranagar 100ft Rd",
            city = "Bengaluru",
            state = "Karnataka",
            pincode = "560038",
            productName = "Serum",
            productCategory = ProductCategory.BEAUTY,
            orderValueInr = 1499.0,
            paymentMethod = PaymentMethod.PREPAID,
            duplicateCount = 0L,
            priorDeliverySuccessCount = 3L,
            priorRtoCount = 0L
        )

        val assessment = RiskEngine.evaluate(draft, VerificationStatus.VERIFIED_BY_CUSTOMER)
        assertEquals(RiskCategory.LOW, assessment.riskCategory)
        assertTrue(assessment.riskScore < 35)
        assertEquals(ConfidenceLevel.HIGH, assessment.confidenceLevel)
        assertEquals(AddressQualityStatus.VALID, assessment.addressQualityStatus)
    }

    @Test
    fun `no customer history reports INSUFFICIENT_DATA confidence without inventing history`() {
        val draft = OrderDraft(
            orderNumber = "TST-1003",
            sourceChannel = OrderSourceChannel.CSV,
            customerName = "First Time Buyer",
            customerPhone = "+919811002233",
            customerEmail = "",
            shippingAddress = "House 14, Sector 22, Noida",
            city = "Noida",
            state = "Uttar Pradesh",
            pincode = "201301",
            productName = "Desk Organizer",
            productCategory = ProductCategory.HOME,
            orderValueInr = 1200.0,
            paymentMethod = PaymentMethod.COD
        )

        val assessment = RiskEngine.evaluate(draft, VerificationStatus.UNVERIFIED)
        assertEquals(ConfidenceLevel.INSUFFICIENT_DATA, assessment.confidenceLevel)
    }

    @Test
    fun `csv import and export roundtrip preserves order fields`() {
        val csv = """
            orderNumber,customerName,phone,email,address,city,state,pincode,product,category,valueInr,paymentMethod
            CSV-501,Priya Sen,+919800112233,priya@example.com,"Flat 9B, Salt Lake Sector 5",Kolkata,West Bengal,700091,Silk Scarf,FASHION,1899,COD
            CSV-502,Karan Gill,+919811223344,karan@example.com,"House 22, Model Town",Ludhiana,Punjab,141002,Smart Watch,ELECTRONICS,4499,PREPAID
        """.trimIndent()

        val parsed = CsvOrderCodec.parseCsv(csv)
        assertEquals(2, parsed.size)
        assertEquals("CSV-501", parsed[0].orderNumber)
        assertEquals(PaymentMethod.COD, parsed[0].paymentMethod)
        assertEquals(ProductCategory.ELECTRONICS, parsed[1].productCategory)

        val records = parsed.map { RiskEngine.buildScoredOrder("tenant_abc", it) }
        val exported = CsvOrderCodec.exportCsv(records)
        assertTrue(exported.contains("CSV-501"))
        assertTrue(exported.contains("700091"))
    }

    @Test
    fun `hmac sha256 webhook verification detects valid and tampered payloads`() {
        val secret = "rzp_test_secret_key"
        val payload = """{"event":"payment_link.paid","order":"ORD-99"}"""
        val sig = RiskEngine.computeHmacSha256Hex(payload, secret)

        assertTrue(RiskEngine.verifyHmacSha256Signature(payload, secret, sig))
        assertFalse(RiskEngine.verifyHmacSha256Signature(payload + " ", secret, sig))
        assertFalse(RiskEngine.verifyHmacSha256Signature(payload, "wrong_secret", sig))
    }

    @Test
    fun `synthetic pilot orders score across risk spectrum`() {
        val scored = SyntheticPilotData.pilotOrders().map {
            RiskEngine.buildScoredOrder("merchant_1", it)
        }
        assertEquals(5, scored.size)
        assertTrue(scored.any { it.riskCategoryEnum == RiskCategory.HIGH })
        assertTrue(scored.any { it.riskCategoryEnum == RiskCategory.LOW })
    }
}
