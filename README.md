# RTO-Shield-Ai
# RTO Shield AI

**Reduce Returns. Protect Profits.**

RTO Shield AI is an enterprise multi-tenant e-commerce returns reduction platform with explainable risk scoring (0-100), automated COD-to-prepaid conversion, and Gemini AI operations intelligence. It is fully engineered and usable on **Android (Native Jetpack Compose)** and **iOS / Mobile Web (Progressive Web App - PWA)**.

---

## 📱 Cross-Platform Architecture (Android & iOS)

| Platform | Technology | Deployment / Access |
| :--- | :--- | :--- |
| **Android** | Kotlin 2.4, Jetpack Compose, Material 3, Firebase Android SDK, Credential Manager | Native Android APK via Android Studio / `./gradlew assembleDebug` |
| **iOS (iPhone/iPad)** | Mobile-first Responsive PWA, Safe-area insets, Web Crypto API, Offline Service Worker | Safari → Tap Share → **"Add to Home Screen"** (Standalone App Experience) |
| **Web / Desktop** | Single Page Application, Tailwind CSS, Canvas Risk Charts, Firebase Hosting | Open in any modern web browser or deploy via `firebase deploy` |

---

## 🛠️ Key Bug Fixes & Improvements

1. **Missing Gradle Executables Added:**
   - Generated standard Windows `gradlew.bat` and Unix `gradlew` wrapper scripts.
   - Installed `gradle/wrapper/gradle-wrapper.jar` for standalone builds.
2. **Missing `debug.keystore` Generated:**
   - Created valid RSA 2048-bit debug keystore with standard Android debug alias (`androiddebugkey`) and password (`android`), resolving build failure in `debugConfig`.
3. **Google Sign-In Resource Fallback:**
   - Added `default_web_client_id` string resource in `strings.xml` matching `google-services.json` to prevent unresolved resource crashes during sign-in and unit tests.
4. **UTF-8 Character Encoding (Mojibake) Rectified:**
   - Cleaned corrupted mojibake symbols (`â€”`, `â€¢`, `â€“`) into clean Unicode characters (`—`, `•`) across `ReportExporter.kt`, `DashboardScreen.kt`, `AnalyticsScreen.kt`, `IntegrationsBillingScreen.kt`, `GovernanceScreen.kt`, and `MerchantRepository.kt`.
5. **Full iOS PWA & Web Suite Built (`/web`):**
   - Created responsive mobile-first web app with 100% logic parity to the Kotlin risk engine:
     - 6-digit Indian pincode regex and postal zone resolver.
     - Address completeness and street token validator.
     - 0-100 explainable risk scoring with identical weighting.
     - Interactive HTML5 Canvas risk distribution histogram & payment split bar.
     - Synthetic pilot orders seeder, Shopify & WooCommerce sandbox webhooks.
     - Live HMAC-SHA256 signature verifier with Web Crypto API.
     - Instant customer WhatsApp verification link generator and Razorpay COD-to-prepaid converter.
     - CSV import/export engine.
     - PWA manifest (`manifest.json`) and service worker (`sw.js`) for iOS home screen installation.
6. **Firebase Hosting Integration:**
   - Updated `firebase.json` with hosting configuration for instant one-command deployment.

---

## 🚀 How to Run & Use the App

### 1. Run on iOS & Mobile Web (PWA)
1. In the project root, start a local preview server:
   ```bash
   npx serve web -p 3000
   ```
2. Open in your browser: `http://localhost:3000` (or `http://<your-local-ip>:3000` from an iPhone/iPad on the same Wi-Fi).
3. **On iOS Safari:** Tap the **Share** button (box with arrow pointing up) → Select **"Add to Home Screen"**.
4. RTO Shield AI installs as a standalone full-screen app on iOS with custom shield app icon, no browser URL bar, and offline caching!

### 2. Run on Android (Android Studio / APK)
1. Open the project folder `C:\Users\Priyanshu\antigravity\RTO-Shield-AI` in **Android Studio**.
2. Sync Gradle files (or run `.\gradlew.bat assembleDebug` from terminal).
3. Connect an Android phone via USB (or start an Android Emulator) and click **Run (Shift + F10)**.

---

## 🧪 Verification & Testing Commands

- **Risk Engine Core Validation (Node.js):**
  ```bash
  node web/risk-engine.js
  ```
- **Android Unit Tests:**
  ```bash
  .\gradlew.bat :app:testDebugUnitTest
  ```
- **Firestore Security Rules Unit Tests:**
  ```bash
  npm run test:rules
  ```
- **Deploy Web/iOS App to Firebase Hosting:**
  ```bash
  npm run deploy
  ```

---

## 🔐 Security & Multi-Tenant Isolation
- Zero-trust merchant data partitioning (`/merchants/{merchantId}/orders/{orderId}`).
- Immutable createdAt timestamps, append-only audit logs, and locked terminal outcomes (`DELIVERED`, `RTO_RETURNED`, `CANCELLED`).
- Cryptographic HMAC-SHA256 verification for webhook ingestion.

