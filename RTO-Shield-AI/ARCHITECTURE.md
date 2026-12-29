# Architecture — RTO Shield AI

## Pattern
- **MVVM + Clean Modular Layering**:
  - `com.example.domain.model`: Firestore `@Keep` / `@IgnoreExtraProperties` models, `@DocumentId`, `@ServerTimestamp`, safe enum helpers.
  - `com.example.domain.engine`: Pure-Kotlin `RiskEngine` (`OrderRiskPredictor` interface for future validated ML integration), `CsvOrderCodec`, `ReportExporter`, `SyntheticPilotData`.
  - `com.example.data`: `MerchantRepository` (Cloud Firestore via custom `R.string.firestore_database_id`) and `AiAnalyticsRepository` (Firebase AI Logic `gemini-3.8-flash` streaming + `Schema.obj` structured JSON).
  - `com.example.ui`: Material 3 dark enterprise theme (`#080D18` / `#111827` / `#0A5CFF` / `#17D9FF`), `AuthScreen`, `RtoShieldViewModel`, and adaptive `NavigationBar` / `NavigationRail` screens.

## Multi-Tenant Isolation
- Every merchant signs in via Google Sign-In (`GetSignInWithGoogleOption`).
- Root navigation gates feature composition behind authenticated `FirebaseUser` and wraps `RtoShieldViewModel` in `key(uid)` + `viewModel(key = uid)`.
- All tenant data is scoped under `/merchants/{merchantId}/...` where `merchantId == request.auth.uid`.
