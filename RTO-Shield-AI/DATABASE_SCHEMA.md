# Database Schema — RTO Shield AI

Authoritative intermediate representation is defined in `/firebase-blueprint.json` and enforced by `/firestore.rules`.

## Collections
1. `/merchants/{merchantId}` — Workspace profile, platform (`SHOPIFY`, `WOOCOMMERCE`, `CUSTOM`), subscription tier (`TRIAL`, `STARTER`, `GROWTH`, `ENTERPRISE`), billing cycle, quota counters, and incentive settings.
2. `/merchants/{merchantId}/orders/{orderId}` — Order details, address validation status, explainable risk score (`0..100`), risk reasons (`<=10`), confidence level (`HIGH`, `MODERATE`, `INSUFFICIENT_DATA`), verification status, and terminal state lock (`DELIVERED`, `RTO_RETURNED`, `CANCELLED`).
3. `/merchants/{merchantId}/audit_logs/{logId}` — Append-only immutable operational and security logs (`allow update, delete: if false`).
4. `/merchants/{merchantId}/invoices/{invoiceId}` — Append-only subscription billing invoice records (`PAID_SANDBOX`, `TRIAL`, `CANCELLED`).
5. `/merchants/{merchantId}/tickets/{ticketId}` — Merchant support desk tickets (`OPEN`, `IN_REVIEW`, `RESOLVED`).
