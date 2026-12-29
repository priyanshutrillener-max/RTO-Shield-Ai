package com.example.data

import android.util.Log
import com.example.domain.model.MerchantProfile
import com.example.domain.model.OrderRecord
import com.example.domain.model.OrderStatus
import com.example.domain.model.PaymentMethod
import com.example.domain.model.RiskCategory
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.roundToInt

sealed interface AiInsightState {
    data object Idle : AiInsightState
    data object Loading : AiInsightState
    data class Streaming(val text: String) : AiInsightState
    data class Success(val text: String) : AiInsightState
    data class Error(val message: String) : AiInsightState
}

data class OrderDeepAudit(
    val riskDriverSummary: String,
    val verificationScript: String,
    val recommendedIncentive: String,
    val logisticsAdvisory: String
)

class AiAnalyticsRepository {
    private val summaryModel by lazy {
        Firebase.ai.generativeModel("gemini-3.8-flash")
    }

    private val structuredAuditSchema = Schema.obj(
        properties = mapOf(
            "riskDriverSummary" to Schema.string(description = "Concise 2-sentence explanation of why the order carries its risk profile without inventing customer history."),
            "verificationScript" to Schema.string(description = "Short polite WhatsApp/SMS verification message template with order number and product name."),
            "recommendedIncentive" to Schema.string(description = "Specific COD-to-prepaid conversion offer or dispatch hold recommendation."),
            "logisticsAdvisory" to Schema.string(description = "Address quality or courier pincode handling note.")
        )
    )

    private val structuredModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = structuredAuditSchema
            }
        )
    }

    fun streamExecutiveSummary(
        profile: MerchantProfile?,
        orders: List<OrderRecord>
    ): Flow<AiInsightState> = flow {
        emit(AiInsightState.Loading)
        val total = orders.size
        if (total == 0) {
            emit(AiInsightState.Error("Add or import orders first so Gemini can analyze live RTO metrics."))
            return@flow
        }

        val codCount = orders.count { it.paymentMethodEnum == PaymentMethod.COD }
        val prepaidConverted = orders.count { it.orderStatusEnum == OrderStatus.PREPAID_CONVERTED }
        val highRiskCount = orders.count { it.riskCategoryEnum == RiskCategory.HIGH }
        val rtoCount = orders.count { it.orderStatusEnum == OrderStatus.RTO_RETURNED }
        val avgRisk = orders.map { it.riskScore }.average().roundToInt()
        val avgRtoCost = profile?.avgRtoCostInr ?: 145L
        val estimatedExposure = highRiskCount * avgRtoCost
        val topCategory = orders.groupBy { it.categoryEnum.label }
            .maxByOrNull { (_, list) -> list.count { it.riskCategoryEnum == RiskCategory.HIGH } }
            ?.key ?: "General"

        val prompt = """
            You are an e-commerce RTO & Operations Analyst for ${profile?.storeName ?: "this merchant"}.
            Analyze ONLY the verified order telemetry below (do not invent any numbers or customer history):
            - Total Orders: $total
            - COD Orders: $codCount
            - Prepaid Converted Orders: $prepaidConverted
            - High-Risk Orders (>=65): $highRiskCount
            - Confirmed RTO Returns: $rtoCount
            - Mean Risk Score: $avgRisk / 100
            - Highest-Risk Category: $topCategory
            - Est. High-Risk RTO Cost Exposure: Rs $estimatedExposure (at Rs $avgRtoCost/RTO)
            - Configured COD-to-Prepaid Incentive: ${profile?.codConversionIncentivePct ?: 5}%

            Provide 3 concise, executive bullet points covering:
            1) Immediate COD risk containment action,
            2) Address/pincode hygiene priority, and
            3) Prepaid conversion revenue protection impact.
            Keep total response under 110 words.
        """.trimIndent()

        val accumulated = StringBuilder()
        try {
            withTimeout(60_000L) {
                summaryModel.generateContentStream(prompt).collect { chunk ->
                    val part = chunk.text.orEmpty()
                    if (part.isNotEmpty()) {
                        accumulated.append(part)
                        emit(AiInsightState.Streaming(accumulated.toString()))
                    }
                }
            }
            if (accumulated.isNotBlank()) {
                emit(AiInsightState.Success(accumulated.toString()))
            } else {
                emit(AiInsightState.Error("Gemini returned an empty analytics brief."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini analytics stream timed out", e)
            emit(AiInsightState.Error("AI brief timed out after 60 seconds. Please retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini analytics stream failed", e)
            emit(AiInsightState.Error(e.localizedMessage ?: "Failed to generate AI analytics brief."))
        }
    }

    suspend fun analyzeOrderDeeply(
        order: OrderRecord,
        incentivePct: Long
    ): Result<OrderDeepAudit> {
        return try {
            val prompt = """
                Analyze this single e-commerce order for RTO mitigation using ONLY provided facts:
                - Order Number: ${order.orderNumber}
                - Product: ${order.productName} (${order.categoryEnum.label})
                - Value: Rs ${order.orderValueInr.roundToInt()}
                - Payment: ${order.paymentMethodEnum.label}
                - City/State/Pincode: ${order.city}, ${order.state} - ${order.pincode} (${order.country})
                - Address Quality: ${order.addressQualityEnum.label}
                - Rule Risk Score: ${order.riskScore}/100 (${order.riskCategoryEnum.label}, ${order.confidenceEnum.label})
                - Rule Reasons: ${order.riskReasons.joinToString("; ")}
                - Merchant Prepaid Incentive: $incentivePct%
            """.trimIndent()

            val response = withTimeout(60_000L) {
                structuredModel.generateContent(prompt)
            }
            val rawJson = response.text ?: throw IllegalStateException("Empty structured AI response.")
            val json = JSONObject(rawJson)
            Result.success(
                OrderDeepAudit(
                    riskDriverSummary = json.getString("riskDriverSummary"),
                    verificationScript = json.getString("verificationScript"),
                    recommendedIncentive = json.getString("recommendedIncentive"),
                    logisticsAdvisory = json.getString("logisticsAdvisory")
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Order deep audit timed out", e)
            Result.failure(Exception("AI order audit timed out after 60 seconds."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Order deep audit failed", e)
            Result.failure(e)
        }
    }

    private companion object {
        const val TAG = "AiAnalyticsRepo"
    }
}
