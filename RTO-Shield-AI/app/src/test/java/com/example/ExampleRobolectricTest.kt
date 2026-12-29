package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.AiInsightState
import com.example.domain.engine.RiskEngine
import com.example.domain.engine.SyntheticPilotData
import com.example.domain.model.MerchantProfile
import com.example.ui.screens.DashboardScreen
import com.example.ui.theme.RtoShieldTheme
import com.example.ui.viewmodel.DashboardMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `read app_name and firestore_database_id from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("RTO Shield AI", context.getString(R.string.app_name))
        assertTrue(context.getString(R.string.firestore_database_id).isNotBlank())
    }

    @Test
    fun `dashboard screen renders KPIs and triggers pilot order seeding`() {
        val sampleOrders = SyntheticPilotData.pilotOrders().mapIndexed { idx, draft ->
            RiskEngine.buildScoredOrder("tenant_test", draft).copy(id = "ord_$idx")
        }
        val profile = MerchantProfile(
            id = "tenant_test",
            merchantId = "tenant_test",
            storeName = "Test D2C Store",
            ownerEmail = "merchant@example.com"
        )
        var loadClicked = false

        composeTestRule.setContent {
            RtoShieldTheme {
                DashboardScreen(
                    profile = profile,
                    orders = sampleOrders,
                    metrics = DashboardMetrics(
                        totalOrders = sampleOrders.size,
                        codOrders = 4,
                        prepaidOrders = 1,
                        highRiskOrders = 2,
                        estimatedRtoExposureInr = 290L,
                        protectedSavingsInr = 435L
                    ),
                    aiState = AiInsightState.Idle,
                    isBusy = false,
                    onGenerateAiBrief = {},
                    onLoadSyntheticOrders = { loadClicked = true },
                    onImportCsvClick = {},
                    onOrderClick = {},
                    onViewAllOrders = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Test D2C Store").assertIsDisplayed()
        composeTestRule.onNode(hasScrollAction())
            .performScrollToNode(hasTestTag("load_synthetic_orders_btn"))
        composeTestRule.onNodeWithTag("load_synthetic_orders_btn").performClick()
        composeTestRule.waitForIdle()
        assertTrue(loadClicked)
    }
}
