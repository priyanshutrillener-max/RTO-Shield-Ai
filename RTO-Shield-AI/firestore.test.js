const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
import { test, before, after, beforeEach } from "node:test";
import fs from "node:fs";

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_merchant_01";
const BOB_UID = "bob_merchant_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validMerchantPayload(uid) {
  const now = new Date(Date.now() - 2000);
  return {
    merchantId: uid,
    storeName: "Vastra D2C Studio",
    ownerEmail: `${uid}@example.com`,
    platform: "SHOPIFY",
    planTier: "GROWTH",
    billingCycle: "MONTHLY",
    subscriptionStatus: "ACTIVE",
    codConversionIncentivePct: 5,
    monthlyOrderQuota: 2500,
    monthlyOrdersUsed: 12,
    avgRtoCostInr: 145,
    whatsappSandboxEnabled: true,
    emailAlertsEnabled: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validOrderPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    merchantId: uid,
    orderNumber: "SHP-10492",
    sourceChannel: "SHOPIFY_SANDBOX",
    customerName: "Aarav Mehta",
    customerPhone: "+919876543210",
    customerEmail: "aarav.mehta@example.com",
    shippingAddress: "Flat 402, Emerald Heights, Linking Road, Bandra West",
    city: "Mumbai",
    state: "Maharashtra",
    pincode: "400050",
    country: "IN",
    productName: "Linen Overshirt - Navy",
    productCategory: "FASHION",
    orderValueInr: 2499.0,
    paymentMethod: "COD",
    orderStatus: "PENDING_VERIFICATION",
    verificationStatus: "UNVERIFIED",
    addressQualityStatus: "VALID",
    riskScore: 42,
    riskCategory: "MEDIUM",
    confidenceLevel: "MODERATE",
    riskReasons: ["COD order above Rs 2,000 (+25)", "Fashion category return baseline (+12)"],
    suggestedAction: "Send WhatsApp intent verification link",
    duplicateCount: 0,
    priorDeliverySuccessCount: 1,
    priorRtoCount: 0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated requests are denied across all tenant collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("merchants").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("merchants").get());
  await assertFails(
    unauthDb.collection("merchants").doc(ALICE_UID).collection("orders").get()
  );
  await assertFails(
    unauthDb
      .collection("merchants")
      .doc(ALICE_UID)
      .collection("orders")
      .doc("ord_1")
      .set(validOrderPayload(ALICE_UID))
  );
});

test("Merchant owner can create and partially update profile; cross-tenant access is denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("merchants").doc(ALICE_UID).set(validMerchantPayload(ALICE_UID))
  );

  // Owner partial settings update succeeds
  await assertSucceeds(
    aliceDb.collection("merchants").doc(ALICE_UID).update({
      storeName: "Vastra Couture",
      codConversionIncentivePct: 10,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable createdAt tamper fails
  await assertFails(
    aliceDb.collection("merchants").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot read or modify Alice's merchant profile
  await assertFails(bobDb.collection("merchants").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("merchants").doc(ALICE_UID).update({
      storeName: "Hijacked Store",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("merchants").doc(ALICE_UID).delete());
});

test("Multi-tenant order isolation: Alice cannot list, get, create, or update Bob's orders", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("merchants").doc(BOB_UID).set(validMerchantPayload(BOB_UID));
    await db
      .collection("merchants")
      .doc(BOB_UID)
      .collection("orders")
      .doc("bob_ord_1")
      .set(validOrderPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("merchants").doc(BOB_UID).collection("orders").get()
  );
  await assertFails(
    aliceDb
      .collection("merchants")
      .doc(BOB_UID)
      .collection("orders")
      .doc("bob_ord_1")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("merchants")
      .doc(BOB_UID)
      .collection("orders")
      .doc("alice_injected")
      .set(validOrderPayload(BOB_UID))
  );
  await assertFails(
    aliceDb
      .collection("merchants")
      .doc(BOB_UID)
      .collection("orders")
      .doc("bob_ord_1")
      .update({
        orderStatus: "CANCELLED",
        updatedAt: new Date(Date.now() - 500),
      })
  );
});

test("Order validation bounds, Kotlin payload parity, and terminal state lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ordersCol = aliceDb.collection("merchants").doc(ALICE_UID).collection("orders");

  // Valid create succeeds
  await assertSucceeds(ordersCol.doc("ord_1").set(validOrderPayload(ALICE_UID)));

  // Reject extra @DocumentId `id` key inside document body
  await assertFails(
    ordersCol.doc("ord_bad_id").set({
      id: "ord_bad_id",
      ...validOrderPayload(ALICE_UID),
    })
  );

  // Reject riskScore > 100
  await assertFails(
    ordersCol.doc("ord_bad_score").set(validOrderPayload(ALICE_UID, { riskScore: 140 }))
  );

  // Reject tampered future timestamp (> request.time)
  await assertFails(
    ordersCol
      .doc("ord_future")
      .set(validOrderPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Reject shadow/ghost field on update
  await assertFails(
    ordersCol.doc("ord_1").update({
      verificationStatus: "VERIFIED_BY_CUSTOMER",
      orderStatus: "CONFIRMED",
      ghostAdminOverride: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Valid verification update succeeds
  await assertSucceeds(
    ordersCol.doc("ord_1").update({
      verificationStatus: "VERIFIED_BY_CUSTOMER",
      orderStatus: "CONFIRMED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Valid COD-to-Prepaid conversion succeeds
  await assertSucceeds(
    ordersCol.doc("ord_1").update({
      paymentMethod: "PREPAID",
      orderStatus: "PREPAID_CONVERTED",
      prepaidPaymentLinkId: "plink_sandbox_9912",
      riskScore: 12,
      riskCategory: "LOW",
      confidenceLevel: "HIGH",
      riskReasons: ["Converted to Prepaid via Razorpay Sandbox"],
      suggestedAction: "Ready for priority dispatch",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Transition to terminal state DELIVERED
  await assertSucceeds(
    ordersCol.doc("ord_1").update({
      orderStatus: "DELIVERED",
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Terminal state lock: subsequent merchant mutation must fail
  await assertFails(
    ordersCol.doc("ord_1").update({
      orderStatus: "RTO_RETURNED",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // List query matching Kotlin repository succeeds
  await assertSucceeds(ordersCol.orderBy("createdAt", "desc").get());
});

test("Audit logs & invoices are append-only; support tickets lock after RESOLVED", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1500);

  const logRef = aliceDb
    .collection("merchants")
    .doc(ALICE_UID)
    .collection("audit_logs")
    .doc("log_1");

  await assertSucceeds(
    logRef.set({
      merchantId: ALICE_UID,
      actorUid: ALICE_UID,
      actorEmail: "alice@example.com",
      action: "ORDER_SCORED",
      targetId: "ord_1",
      details: "Risk score 42 calculated",
      createdAt: now,
    })
  );
  await assertFails(logRef.update({ details: "Tampered" }));
  await assertFails(logRef.delete());

  const invRef = aliceDb
    .collection("merchants")
    .doc(ALICE_UID)
    .collection("invoices")
    .doc("inv_1");
  await assertSucceeds(
    invRef.set({
      merchantId: ALICE_UID,
      planTier: "GROWTH",
      billingCycle: "MONTHLY",
      amountInr: 2499,
      status: "PAID_SANDBOX",
      paymentRef: "rzp_test_8821",
      createdAt: now,
    })
  );
  await assertFails(invRef.update({ amountInr: 0 }));

  const ticketRef = aliceDb
    .collection("merchants")
    .doc(ALICE_UID)
    .collection("tickets")
    .doc("tkt_1");
  await assertSucceeds(
    ticketRef.set({
      merchantId: ALICE_UID,
      subject: "Shopify webhook setup question",
      category: "INTEGRATION",
      message: "Need help verifying HMAC headers in sandbox.",
      status: "OPEN",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    ticketRef.update({
      status: "RESOLVED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    ticketRef.update({
      status: "OPEN",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

