// RTO Shield AI - Explainable Risk Engine (0-100)
// Complete logic parity with domain.engine.RiskEngine (Kotlin)

const IndianPincodeRegex = /^[1-9][0-9]{5}$/;
const IntlPostalRegex = /^[A-Za-z0-9\-\s]{3,12}$/;
const StreetTokens = [
  "house", "flat", "apt", "floor", "sector", "block", "plot", "street",
  "road", "rd", "lane", "nagar", "colony", "vihar", "enclave", "tower",
  "phase", "main", "cross", "near", "opp", "behind", "wing", "#"
];

export function resolveIndianPostalZone(pincode) {
  const pin = (pincode || "").trim();
  if (!IndianPincodeRegex.test(pin)) return "Unknown Zone";
  const first = pin[0];
  switch (first) {
    case '1': return "Northern Zone 1 (DL/HR/PB/HP/JK)";
    case '2': return "Northern Zone 2 (UP/UK)";
    case '3': return "Western Zone 1 (RJ/GJ)";
    case '4': return "Western Zone 2 (MH/GA/MP/CG)";
    case '5': return "Southern Zone 1 (AP/TG/KA)";
    case '6': return "Southern Zone 2 (TN/KL)";
    case '7': return "Eastern Zone (WB/OD/NE/AN)";
    case '8': return "Eastern Zone 2 (BH/JH)";
    case '9': return "Army Postal Service (APS)";
    default: return "General Domestic Zone";
  }
}

export function validateAddress(shippingAddress, city, state, pincode, country = "IN") {
  const cleanPin = (pincode || "").trim();
  const cleanAddr = (shippingAddress || "").trim();
  const cleanCity = (city || "").trim();
  const cleanState = (state || "").trim();
  const issues = [];
  let penalty = 0;

  const isIndia = country.toUpperCase() === "IN" || country.toLowerCase() === "india";
  let validPincode = true;
  let zone = "";

  if (isIndia) {
    if (!IndianPincodeRegex.test(cleanPin)) {
      validPincode = false;
      issues.push("Invalid 6-digit Indian pincode format (+24)");
      penalty += 24;
      zone = "Unverified Postal Zone";
    } else {
      zone = resolveIndianPostalZone(cleanPin);
      if (cleanPin.startsWith("79") || cleanPin.startsWith("19") || cleanPin.startsWith("744")) {
        issues.push(`Remote courier zone (${zone}) has elevated transit times (+8)`);
        penalty += 8;
      }
    }
  } else {
    if (!IntlPostalRegex.test(cleanPin)) {
      validPincode = false;
      issues.push("Invalid international postal code format (+22)");
      penalty += 22;
      zone = "Unverified International Zone";
    } else {
      zone = `International (${country})`;
    }
  }

  const hasDigitInAddress = /\d/.test(cleanAddr);
  const lowerAddr = cleanAddr.toLowerCase();
  const hasStreetToken = StreetTokens.some(t => lowerAddr.includes(t));

  if (cleanAddr.length < 12) {
    issues.push("Short or incomplete street address (<12 chars) (+18)");
    penalty += 18;
  } else if (!hasDigitInAddress && !hasStreetToken) {
    issues.push("Missing house/flat number or street landmark (+14)");
    penalty += 14;
  }

  if (cleanCity.length < 2 || cleanState.length < 2) {
    issues.push("Missing city or state detail (+10)");
    penalty += 10;
  }

  let status = "VALID";
  if (!validPincode) {
    status = "INVALID_PINCODE";
  } else if (issues.some(i => i.includes("incomplete") || i.includes("Missing"))) {
    status = "NEEDS_CORRECTION";
  }

  return {
    qualityStatus: status,
    postalZone: zone,
    issues,
    penaltyPoints: penalty
  };
}

export function evaluateOrder(draft, verificationStatus = "UNVERIFIED") {
  const addrResult = validateAddress(
    draft.shippingAddress,
    draft.city,
    draft.state,
    draft.pincode,
    draft.country || "IN"
  );

  let rawScore = 0;
  const reasons = [];

  // Factor 1: Address hygiene
  if (addrResult.penaltyPoints > 0) {
    rawScore += addrResult.penaltyPoints;
    reasons.push(...addrResult.issues);
  }

  // Factor 2: Payment method & ticket exposure
  const isCod = (draft.paymentMethod || "").toUpperCase() === "COD";
  const val = Number(draft.orderValueInr) || 0;
  if (isCod) {
    if (val >= 5000) {
      rawScore += 30;
      reasons.push("High-ticket COD order (> Rs 5,000) (+30)");
    } else if (val >= 2500) {
      rawScore += 22;
      reasons.push("Mid-ticket COD order (Rs 2,500 - 4,999) (+22)");
    } else if (val >= 1500) {
      rawScore += 14;
      reasons.push("COD exposure above Rs 1,500 (+14)");
    } else {
      rawScore += 6;
      reasons.push("Standard low-ticket COD order (+6)");
    }
  } else {
    rawScore -= 18;
    reasons.push("Prepaid payment verified (-18)");
  }

  // Factor 3: Category return points
  const categoryScores = {
    FASHION: 14,
    BEAUTY: 8,
    ELECTRONICS: 11,
    HOME: 6,
    OTHER: 5
  };
  const cat = (draft.productCategory || "OTHER").toUpperCase();
  const catPts = categoryScores[cat] || 5;
  rawScore += catPts;
  reasons.push(`${cat} return baseline (+${catPts})`);

  // Factor 4: Duplicate order velocity
  const duplicates = Number(draft.duplicateCount) || 0;
  if (duplicates >= 2) {
    rawScore += 24;
    reasons.push(`High duplicate velocity (${duplicates} duplicate attempts) (+24)`);
  } else if (duplicates === 1) {
    rawScore += 12;
    reasons.push("Single duplicate phone/address attempt detected (+12)");
  }

  // Factor 5: Delivery & RTO history
  const priorDeliveries = Number(draft.priorDeliverySuccessCount) || 0;
  const priorRtos = Number(draft.priorRtoCount) || 0;
  if (priorRtos >= 2) {
    rawScore += 35;
    reasons.push(`Customer recorded ${priorRtos} prior confirmed RTOs (+35)`);
  } else if (priorRtos === 1) {
    rawScore += 20;
    reasons.push("Customer has 1 previous confirmed RTO (+20)");
  }

  if (priorDeliveries >= 3) {
    rawScore -= 24;
    reasons.push(`Verified repeat buyer with ${priorDeliveries} successful deliveries (-24)`);
  } else if (priorDeliveries >= 1) {
    rawScore -= 12;
    reasons.push(`Repeat customer (${priorDeliveries} prior delivery) (-12)`);
  }

  // Factor 6: Customer Intent Verification
  if (verificationStatus === "VERIFIED_BY_CUSTOMER") {
    rawScore -= 28;
    reasons.push("Customer explicitly confirmed intent via verification link (-28)");
  } else if (verificationStatus === "OPTED_OUT") {
    rawScore += 30;
    reasons.push("Customer opted out or requested cancellation (+30)");
  }

  const finalScore = Math.max(0, Math.min(100, Math.round(rawScore)));

  let category = "LOW";
  if (finalScore >= 65) category = "HIGH";
  else if (finalScore >= 35) category = "MEDIUM";

  let confidence = "INSUFFICIENT_DATA";
  if (priorDeliveries >= 2 || priorRtos >= 1) {
    confidence = "HIGH";
  } else if (priorDeliveries === 1 || duplicates > 0) {
    confidence = "MODERATE";
  }

  let suggestedAction = "Safe for priority dispatch";
  if (category === "HIGH") {
    if (addrResult.qualityStatus === "INVALID_PINCODE" || addrResult.qualityStatus === "NEEDS_CORRECTION") {
      suggestedAction = "Hold dispatch - Contact buyer to correct address";
    } else if (isCod) {
      suggestedAction = "Hold dispatch - Send WhatsApp COD confirmation or offer prepaid incentive";
    } else {
      suggestedAction = "Review order velocity before carrier handover";
    }
  } else if (category === "MEDIUM") {
    if (isCod) {
      suggestedAction = "Send automated WhatsApp confirmation link";
    } else {
      suggestedAction = "Standard fulfillment queue";
    }
  }

  return {
    riskScore: finalScore,
    riskCategory: category,
    confidenceLevel: confidence,
    addressQualityStatus: addrResult.qualityStatus,
    reasons: reasons.slice(0, 10),
    suggestedAction
  };
}

export function buildScoredOrder(merchantId, draft, initialStatus = "PENDING_VERIFICATION") {
  const assessment = evaluateOrder(draft);
  const now = new Date();
  return {
    id: "ord_" + Math.random().toString(36).substr(2, 9),
    merchantId,
    orderNumber: draft.orderNumber.trim(),
    sourceChannel: draft.sourceChannel || "MANUAL",
    customerName: draft.customerName.trim().slice(0, 80),
    customerPhone: draft.customerPhone.trim().slice(0, 24),
    customerEmail: (draft.customerEmail || "").trim().slice(0, 120),
    shippingAddress: draft.shippingAddress.trim().slice(0, 300),
    city: draft.city.trim().slice(0, 80),
    state: draft.state.trim().slice(0, 80),
    pincode: draft.pincode.trim().slice(0, 16),
    country: (draft.country || "IN").trim().slice(0, 40),
    productName: draft.productName.trim().slice(0, 120),
    productCategory: draft.productCategory || "OTHER",
    orderValueInr: Math.max(0, Math.min(10000000, Number(draft.orderValueInr) || 0)),
    paymentMethod: draft.paymentMethod || "COD",
    orderStatus: initialStatus,
    verificationStatus: "UNVERIFIED",
    addressQualityStatus: assessment.addressQualityStatus,
    riskScore: assessment.riskScore,
    riskCategory: assessment.riskCategory,
    confidenceLevel: assessment.confidenceLevel,
    riskReasons: assessment.reasons,
    suggestedAction: assessment.suggestedAction,
    duplicateCount: Number(draft.duplicateCount) || 0,
    priorDeliverySuccessCount: Number(draft.priorDeliverySuccessCount) || 0,
    priorRtoCount: Number(draft.priorRtoCount) || 0,
    prepaidPaymentLinkId: null,
    aiExecutiveNote: null,
    createdAt: now.toISOString(),
    updatedAt: now.toISOString()
  };
}

export const SYNTHETIC_PILOT_ORDERS = [
  {
    orderNumber: "SYN-9041",
    sourceChannel: "SHOPIFY_SANDBOX",
    customerName: "Aarav Mehta",
    customerPhone: "+919876543210",
    customerEmail: "aarav.m@synthetic.test",
    shippingAddress: "Flat 402, Emerald Heights, Linking Rd, Bandra W",
    city: "Mumbai",
    state: "Maharashtra",
    pincode: "400050",
    productName: "Linen Relaxed Overshirt",
    productCategory: "FASHION",
    orderValueInr: 2899.0,
    paymentMethod: "COD",
    duplicateCount: 0,
    priorDeliverySuccessCount: 1,
    priorRtoCount: 0
  },
  {
    orderNumber: "SYN-9042",
    sourceChannel: "SHOPIFY_SANDBOX",
    customerName: "Ananya Iyer",
    customerPhone: "+919845112233",
    customerEmail: "ananya.i@synthetic.test",
    shippingAddress: "Flat 302, Palm Grove Enclave, Indiranagar 100ft Rd",
    city: "Bengaluru",
    state: "Karnataka",
    pincode: "560038",
    productName: "Vitamin C Barrier Serum Duo",
    productCategory: "BEAUTY",
    orderValueInr: 1650.0,
    paymentMethod: "PREPAID",
    duplicateCount: 0,
    priorDeliverySuccessCount: 3,
    priorRtoCount: 0
  },
  {
    orderNumber: "SYN-9043",
    sourceChannel: "WOOCOMMERCE_SANDBOX",
    customerName: "Vikramjit Singh",
    customerPhone: "+919811445566",
    customerEmail: "vikram.s@synthetic.test",
    shippingAddress: "Sector 14 Main Market",
    city: "Gurugram",
    state: "Haryana",
    pincode: "122001",
    productName: "ANC Wireless Earbuds Pro",
    productCategory: "ELECTRONICS",
    orderValueInr: 3299.0,
    paymentMethod: "COD",
    duplicateCount: 0,
    priorDeliverySuccessCount: 0,
    priorRtoCount: 0
  },
  {
    orderNumber: "SYN-9044",
    sourceChannel: "CSV",
    customerName: "Meera Deshmukh",
    customerPhone: "+919765334455",
    customerEmail: "meera.d@synthetic.test",
    shippingAddress: "Plot 18, Lane 4, Koregaon Park",
    city: "Pune",
    state: "Maharashtra",
    pincode: "411001",
    productName: "Handloom Cotton Kurta Set",
    productCategory: "FASHION",
    orderValueInr: 2450.0,
    paymentMethod: "COD",
    duplicateCount: 0,
    priorDeliverySuccessCount: 2,
    priorRtoCount: 0
  },
  {
    orderNumber: "SYN-9045",
    sourceChannel: "SHOPIFY_SANDBOX",
    customerName: "Kabir Sharma",
    customerPhone: "+919899776655",
    customerEmail: "kabir.s@synthetic.test",
    shippingAddress: "House 12, Shillong Bypass Rd, Nongthymmai",
    city: "Shillong",
    state: "Meghalaya",
    pincode: "793014",
    productName: "Smart Posture Desk Lamp",
    productCategory: "HOME",
    orderValueInr: 2890.0,
    paymentMethod: "COD",
    duplicateCount: 2,
    priorDeliverySuccessCount: 0,
    priorRtoCount: 1
  }
];

export async function computeHmacSha256(payload, secret) {
  const enc = new TextEncoder();
  const key = await crypto.subtle.importKey(
    "raw",
    enc.encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const signature = await crypto.subtle.sign("HMAC", key, enc.encode(payload));
  return Array.from(new Uint8Array(signature)).map(b => b.toString(16).padStart(2, '0')).join('');
}
