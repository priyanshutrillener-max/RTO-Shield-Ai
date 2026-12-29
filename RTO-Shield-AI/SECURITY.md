# Security & Privacy — RTO Shield AI

- **Zero-Trust Firestore Rules**: Default-deny catch-all, strict `isValidId()` regex guards, field allowlists (`hasOnly`, `affectedKeys().hasOnly`), bounded lists (`<= 10`), server-timestamp upper-bound checks (`<= request.time`), and terminal order state locking.
- **Tenant Isolation**: Verified via `firestore.test.js` against the local Firestore emulator (cross-tenant reads, lists, creates, updates, and deletes by another authenticated merchant are rejected).
- **App Check & Auth**: `configureAppCheck(this, intent)` runs in `MainActivity.onCreate()` before Compose UI or ViewModels; authentication uses Jetpack `CredentialManager` with `GetSignInWithGoogleOption` only (no anonymous or hardcoded credentials).
- **Zero-Permission File Access**: CSV import and CSV/PDF report exports use Android Storage Access Framework (`OpenDocument` / `CreateDocument`) without requesting broad storage permissions.
- **Data Deletion**: Merchants can delete individual orders or wipe tenant order data (`wipeAllOrders`) with audit log traceability.
