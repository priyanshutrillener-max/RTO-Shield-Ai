# Deployment Checklist — RTO Shield AI

## Pre-Release Verification
1. Verify `app/google-services.json` contains registered SHA-1 and SHA-256 signing fingerprints.
2. Run Firestore rules unit tests: `FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js`.
3. Run JVM & Robolectric tests: `gradle :app:testDebugUnitTest`.
4. Deploy verified security rules via `DeployRules`.
5. Configure release reCAPTCHA Enterprise key in `app/src/main/res/values/firebase_applet_config.xml` (`recaptcha_site_key`).
6. Verify ProGuard/R8 rules preserve `@Keep` Firestore models and generate signed `.aab` via release signing config.
