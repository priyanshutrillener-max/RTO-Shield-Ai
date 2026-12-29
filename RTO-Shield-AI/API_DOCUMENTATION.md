# API & Integration Contracts — RTO Shield AI

## Cloud Persistence & AI
- **Firestore Enterprise Database**: Configured via `R.string.firestore_database_id`. All reads/writes use authenticated `MerchantRepository` methods returning `Flow` or `Result<T>`.
- **Firebase AI Logic (`gemini-3.8-flash`)**:
  - `streamExecutiveSummary`: Streams concise operational recommendations using `generateContentStream()` within a 60s timeout.
  - `analyzeOrderDeeply`: Enforces structured JSON output via `Schema.obj(...)` (`riskDriverSummary`, `verificationScript`, `recommendedIncentive`, `logisticsAdvisory`).

## Sandbox Integrations (Clearly Identified)
- **Shopify & WooCommerce Connectors**: Sandbox batch sync (`SHOPIFY_SANDBOX`, `WOOCOMMERCE_SANDBOX`) generating synthetic orders until live OAuth store credentials are connected.
- **Razorpay COD-to-Prepaid & Billing**: Sandbox payment link IDs and invoice generation, paired with real `HmacSHA256` webhook signature verification (`RiskEngine.verifyHmacSha256Signature`).
- **WhatsApp Business & Email Verification**: Sandbox dispatch logging with buyer consent & opt-out status tracking.
