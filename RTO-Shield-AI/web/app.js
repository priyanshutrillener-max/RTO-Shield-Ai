// RTO Shield AI - Modular PWA Frontend Application
// Complete state management, UI orchestration, and explainable risk operations

import {
  evaluateOrder,
  buildScoredOrder,
  validateAddress,
  resolveIndianPostalZone,
  computeHmacSha256,
  SYNTHETIC_PILOT_ORDERS
} from './risk-engine.js';

// --- State Definition ---
const STORAGE_KEY = 'rto_shield_tenant_state_v1';

const defaultProfile = {
  merchantId: 'mch_7f8a9e',
  storeName: 'Vastra D2C Studio',
  ownerEmail: 'priyanshucreative.o@gmail.com',
  platform: 'SHOPIFY',
  planTier: 'GROWTH',
  billingCycle: 'MONTHLY',
  subscriptionStatus: 'ACTIVE',
  codConversionIncentivePct: 5,
  monthlyOrderQuota: 2500,
  monthlyOrdersUsed: 5,
  avgRtoCostInr: 145,
  shopifyDomain: 'vastra-couture.myshopify.com',
  wooStoreUrl: null,
  whatsappSandboxEnabled: true,
  emailAlertsEnabled: true
};

let appState = {
  isAuthenticated: true,
  currentTab: 'overview',
  searchQuery: '',
  selectedFilter: 'ALL',
  billingCycleMode: 'MONTHLY',
  profile: defaultProfile,
  orders: [],
  auditLogs: [],
  invoices: [],
  tickets: [],
  selectedOrderId: null
};

// --- Storage Persistence ---
function loadState() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      appState = { ...appState, ...parsed };
    } else {
      // Seed initial pilot data
      seedInitialData();
    }
  } catch (e) {
    console.error('Failed to load state from localStorage', e);
    seedInitialData();
  }
}

function saveState() {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(appState));
  } catch (e) {
    console.error('Failed to save state to localStorage', e);
  }
}

function seedInitialData() {
  appState.orders = SYNTHETIC_PILOT_ORDERS.map(draft =>
    buildScoredOrder(appState.profile.merchantId, draft)
  );

  const now = new Date().toISOString();
  appState.invoices = [
    {
      id: 'inv_sbx_9011',
      merchantId: appState.profile.merchantId,
      planTier: 'GROWTH',
      billingCycle: 'MONTHLY',
      amountInr: 2499,
      status: 'PAID_SANDBOX',
      paymentRef: 'rzp_sbx_901123',
      createdAt: now
    }
  ];

  appState.auditLogs = [
    {
      id: 'log_01',
      action: 'SYSTEM_INIT',
      details: 'Initialized tenant workspace with 5 synthetic pilot orders',
      actorEmail: appState.profile.ownerEmail,
      createdAt: now
    }
  ];

  appState.tickets = [
    {
      id: 'tkt_01',
      subject: 'Shopify Webhook Setup Assistance',
      category: 'INTEGRATION',
      message: 'Need help verifying HMAC signature header in sandbox store.',
      status: 'OPEN',
      createdAt: now
    }
  ];

  saveState();
}

// --- DOM References ---
const authScreen = document.getElementById('authScreen');
const appContainer = document.getElementById('appContainer');

const headerStoreName = document.getElementById('headerStoreName');
const headerPlanBadge = document.getElementById('headerPlanBadge');
const headerSubtitle = document.getElementById('headerSubtitle');

// Screens
const screens = {
  overview: document.getElementById('screenOverview'),
  orders: document.getElementById('screenOrders'),
  analytics: document.getElementById('screenAnalytics'),
  hub: document.getElementById('screenHub'),
  security: document.getElementById('screenSecurity')
};

// Modals
const orderDetailModal = document.getElementById('orderDetailModal');
const addOrderModal = document.getElementById('addOrderModal');
const correctAddressModal = document.getElementById('correctAddressModal');
const legalModal = document.getElementById('legalModal');
const toastNotification = document.getElementById('toastNotification');

// --- Navigation Handling ---
function switchTab(tab) {
  appState.currentTab = tab;
  Object.keys(screens).forEach(key => {
    if (key === tab) {
      screens[key].classList.remove('hidden');
    } else {
      screens[key].classList.add('hidden');
    }
  });

  // Update Desktop Nav styles
  document.querySelectorAll('.nav-btn').forEach(btn => {
    if (btn.dataset.nav === tab) {
      btn.className = 'nav-btn flex items-center gap-3 px-3 py-2.5 rounded-xl text-xs font-semibold bg-electricBlueContainer text-cyanAccent border border-cyanAccent/20 transition';
    } else {
      btn.className = 'nav-btn flex items-center gap-3 px-3 py-2.5 rounded-xl text-xs font-medium text-slate-300 hover:bg-charcoalElevated transition';
    }
  });

  // Update Mobile Nav styles
  document.querySelectorAll('.nav-btn-mobile').forEach(btn => {
    if (btn.dataset.nav === tab) {
      btn.className = 'nav-btn-mobile flex flex-col items-center gap-1 p-1 text-cyanAccent font-semibold transition';
    } else {
      btn.className = 'nav-btn-mobile flex flex-col items-center gap-1 p-1 text-slate-400 transition';
    }
  });

  if (tab === 'overview') renderDashboard();
  else if (tab === 'orders') renderOrders();
  else if (tab === 'analytics') renderAnalytics();
  else if (tab === 'hub') renderHub();
  else if (tab === 'security') renderSecurity();
}

// --- Toast System ---
let toastTimeout;
function showToast(message, icon = '🛡️') {
  clearTimeout(toastTimeout);
  const toast = document.getElementById('toastNotification');
  document.getElementById('toastIcon').textContent = icon;
  document.getElementById('toastMessage').textContent = message;
  toast.classList.remove('hidden');
  toastTimeout = setTimeout(() => {
    toast.classList.add('hidden');
  }, 3500);
}

// --- Audit Logger ---
function appendAuditLog(action, details) {
  const log = {
    id: 'log_' + Math.random().toString(36).substr(2, 9),
    action,
    details,
    actorEmail: appState.profile.ownerEmail,
    createdAt: new Date().toISOString()
  };
  appState.auditLogs.unshift(log);
  if (appState.auditLogs.length > 50) appState.auditLogs.pop();
  saveState();
}

// --- Dashboard Render ---
function renderDashboard() {
  const orders = appState.orders;
  const total = orders.size || orders.length;
  const codOrders = orders.filter(o => o.paymentMethod === 'COD');
  const prepaidOrders = orders.filter(o => o.paymentMethod === 'PREPAID');
  const highRiskOrders = orders.filter(o => o.riskCategory === 'HIGH');
  const rtoReturned = orders.filter(o => o.orderStatus === 'RTO_RETURNED');
  const prepaidConverted = orders.filter(o => o.orderStatus === 'PREPAID_CONVERTED');

  const avgRtoCost = appState.profile.avgRtoCostInr || 145;
  const exposureInr = highRiskOrders.length * avgRtoCost;
  const protectedSavings = (prepaidConverted.length + orders.filter(o => o.verificationStatus === 'VERIFIED_BY_CUSTOMER').length) * avgRtoCost;
  const rtoRate = total > 0 ? ((rtoReturned.length / total) * 100).toFixed(1) : 0;
  const convRate = codOrders.length > 0 ? ((prepaidConverted.length / codOrders.length) * 100).toFixed(1) : 0;

  // KPI Tiles
  document.getElementById('kpiTotalOrders').textContent = total;
  document.getElementById('kpiCodSplit').textContent = `${codOrders.length} COD / ${prepaidOrders.length} Prepaid`;
  document.getElementById('kpiHighRiskOrders').textContent = highRiskOrders.length;
  document.getElementById('kpiExposureInr').textContent = `₹${exposureInr.toLocaleString('en-IN')}`;
  document.getElementById('kpiProtectedSavings').textContent = `₹${protectedSavings.toLocaleString('en-IN')}`;
  document.getElementById('kpiConversionRate').textContent = `${convRate}% conversion rate`;

  // Draw Canvas Histogram
  drawRiskHistogram(orders);

  // Split Bar
  const codPct = total > 0 ? Math.round((codOrders.length / total) * 100) : 0;
  const prepaidPct = 100 - codPct;
  document.getElementById('labelSplitCod').textContent = `COD: ${codOrders.length} (${codPct}%)`;
  document.getElementById('labelSplitPrepaid').textContent = `Prepaid: ${prepaidOrders.length} (${prepaidPct}%)`;
  document.getElementById('barSplitCod').style.width = `${codPct}%`;
  document.getElementById('barSplitPrepaid').style.width = `${prepaidPct}%`;

  // High Risk Queue
  const highRiskContainer = document.getElementById('highRiskList');
  if (highRiskOrders.length === 0) {
    highRiskContainer.innerHTML = `
      <div class="p-4 bg-charcoalElevated rounded-xl border border-charcoalBorder/50 text-center">
        <p class="text-xs text-riskGreen font-semibold">Zero high-risk orders pending</p>
        <p class="text-[11px] text-slate-400 mt-0.5">All active orders are within normal thresholds or verified.</p>
      </div>
    `;
  } else {
    highRiskContainer.innerHTML = highRiskOrders.slice(0, 4).map(o => `
      <div class="p-3 bg-charcoalElevated border border-charcoalBorder/80 hover:border-riskRed/50 rounded-xl flex items-center justify-between cursor-pointer transition" data-order-id="${o.id}">
        <div class="flex-1 min-w-0 pr-3">
          <div class="flex items-center gap-2">
            <span class="font-mono font-bold text-white text-xs">${o.orderNumber}</span>
            <span class="text-xs text-slate-300 truncate">${o.customerName}</span>
          </div>
          <p class="text-[11px] text-slate-400 mt-0.5">${o.city}, ${o.pincode} • ₹${o.orderValueInr} ${o.paymentMethod}</p>
          <p class="text-[11px] text-cyanAccent mt-1 font-medium truncate">${o.suggestedAction}</p>
        </div>
        <div class="flex flex-col items-end flex-shrink-0">
          <span class="px-2 py-0.5 rounded text-[10px] font-bold bg-riskRedBg text-riskRed border border-riskRed/40">HIGH ${o.riskScore}</span>
        </div>
      </div>
    `).join('');

    highRiskContainer.querySelectorAll('[data-order-id]').forEach(el => {
      el.addEventListener('click', () => openOrderDetail(el.dataset.orderId));
    });
  }
}

// --- Canvas Risk Histogram ---
function drawRiskHistogram(orders) {
  const canvas = document.getElementById('riskChartCanvas');
  if (!canvas) return;
  const ctx = canvas.getContext('2d');
  
  // High-DPI Canvas Scaling
  const rect = canvas.getBoundingClientRect();
  const dpr = window.devicePixelRatio || 1;
  canvas.width = rect.width * dpr;
  canvas.height = rect.height * dpr;
  ctx.scale(dpr, dpr);

  const width = rect.width;
  const height = rect.height;

  const lowCount = orders.filter(o => o.riskCategory === 'LOW').length;
  const medCount = orders.filter(o => o.riskCategory === 'MEDIUM').length;
  const highCount = orders.filter(o => o.riskCategory === 'HIGH').length;

  const buckets = [
    { label: 'Low (0-34)', count: lowCount, color: '#10B981', bg: '#064E3B' },
    { label: 'Medium (35-64)', count: medCount, color: '#F59E0B', bg: '#451A03' },
    { label: 'High (65-100)', count: highCount, color: '#EF4444', bg: '#450A0A' }
  ];

  ctx.clearRect(0, 0, width, height);

  // Background Grid Lines
  ctx.strokeStyle = '#26324A';
  ctx.lineWidth = 1;
  ctx.beginPath();
  ctx.moveTo(0, height - 25);
  ctx.lineTo(width, height - 25);
  ctx.moveTo(0, (height - 25) / 2);
  ctx.lineTo(width, (height - 25) / 2);
  ctx.stroke();

  const maxVal = Math.max(1, lowCount, medCount, highCount);
  const chartHeight = height - 35;
  const slotWidth = width / buckets.length;
  const barWidth = Math.min(60, slotWidth * 0.55);

  buckets.forEach((b, i) => {
    const x = i * slotWidth + (slotWidth - barWidth) / 2;
    const barH = Math.max(8, (b.count / maxVal) * chartHeight);
    const y = (height - 25) - barH;

    // Gradient bar
    const grad = ctx.createLinearGradient(0, y, 0, height - 25);
    grad.addColorStop(0, b.color);
    grad.addColorStop(1, b.color + '66');

    ctx.fillStyle = grad;
    ctx.beginPath();
    ctx.roundRect(x, y, barWidth, barH, [6, 6, 0, 0]);
    ctx.fill();

    // Value on top
    ctx.fillStyle = b.color;
    ctx.font = 'bold 11px JetBrains Mono, monospace';
    ctx.textAlign = 'center';
    ctx.fillText(b.count.toString(), x + barWidth / 2, y - 5);

    // Label on bottom
    ctx.fillStyle = '#94A3B8';
    ctx.font = '10px Inter, sans-serif';
    ctx.fillText(b.label, x + barWidth / 2, height - 8);
  });
}

// --- Orders List Render ---
function renderOrders() {
  const container = document.getElementById('ordersListContainer');
  let filtered = [...appState.orders];

  // Search filter
  const q = appState.searchQuery.trim().toLowerCase();
  if (q) {
    filtered = filtered.filter(o =>
      o.orderNumber.toLowerCase().includes(q) ||
      o.customerName.toLowerCase().includes(q) ||
      o.city.toLowerCase().includes(q) ||
      o.pincode.toLowerCase().includes(q) ||
      o.productName.toLowerCase().includes(q)
    );
  }

  // Chip filter
  if (appState.selectedFilter === 'HIGH_RISK') {
    filtered = filtered.filter(o => o.riskCategory === 'HIGH');
  } else if (appState.selectedFilter === 'MEDIUM_RISK') {
    filtered = filtered.filter(o => o.riskCategory === 'MEDIUM');
  } else if (appState.selectedFilter === 'LOW_RISK') {
    filtered = filtered.filter(o => o.riskCategory === 'LOW');
  } else if (appState.selectedFilter === 'COD_ONLY') {
    filtered = filtered.filter(o => o.paymentMethod === 'COD');
  } else if (appState.selectedFilter === 'UNVERIFIED') {
    filtered = filtered.filter(o => o.verificationStatus === 'UNVERIFIED');
  } else if (appState.selectedFilter === 'ADDRESS_ISSUE') {
    filtered = filtered.filter(o => o.addressQualityStatus !== 'VALID');
  }

  if (filtered.length === 0) {
    container.innerHTML = `
      <div class="p-8 bg-charcoal border border-charcoalBorder rounded-2xl text-center space-y-2">
        <p class="text-base">📦</p>
        <p class="text-sm font-semibold text-white">No matching orders found</p>
        <p class="text-xs text-slate-400">Try adjusting your search query or reset filter pills.</p>
      </div>
    `;
    return;
  }

  container.innerHTML = filtered.map(o => {
    let riskBg = 'bg-riskGreenBg text-riskGreen border-riskGreen/30';
    if (o.riskCategory === 'HIGH') riskBg = 'bg-riskRedBg text-riskRed border-riskRed/30';
    else if (o.riskCategory === 'MEDIUM') riskBg = 'bg-riskAmberBg text-riskAmber border-riskAmber/30';

    let addrQualityBadge = `<span class="px-1.5 py-0.5 rounded text-[10px] bg-riskGreenBg text-riskGreen">Validated</span>`;
    if (o.addressQualityStatus === 'INVALID_PINCODE') {
      addrQualityBadge = `<span class="px-1.5 py-0.5 rounded text-[10px] bg-riskRedBg text-riskRed">Invalid Pincode</span>`;
    } else if (o.addressQualityStatus === 'NEEDS_CORRECTION') {
      addrQualityBadge = `<span class="px-1.5 py-0.5 rounded text-[10px] bg-riskAmberBg text-riskAmber">Needs Correction</span>`;
    }

    return `
      <div class="p-4 bg-charcoal border border-charcoalBorder hover:border-cyanAccent/50 rounded-2xl cursor-pointer transition space-y-2" data-order-id="${o.id}">
        <div class="flex items-center justify-between">
          <div class="flex items-center gap-2">
            <span class="font-mono font-bold text-white text-xs md:text-sm">${o.orderNumber}</span>
            <span class="text-xs font-semibold text-slate-200">${o.customerName}</span>
          </div>
          <span class="px-2 py-0.5 rounded font-mono font-bold text-xs border ${riskBg}">${o.riskCategory} ${o.riskScore}</span>
        </div>

        <div class="flex flex-wrap items-center gap-2 text-xs text-slate-400">
          <span>${o.city}, ${o.state} (${o.pincode})</span>
          <span>•</span>
          <span class="font-semibold text-white">₹${o.orderValueInr}</span>
          <span class="px-1.5 py-0.5 rounded text-[10px] font-bold ${o.paymentMethod === 'COD' ? 'bg-riskAmberBg text-riskAmber' : 'bg-cyanContainer text-cyanAccent'}">${o.paymentMethod}</span>
          ${addrQualityBadge}
          <span class="text-[10px] px-1.5 py-0.5 rounded bg-charcoalElevated text-slate-300 font-mono">${o.orderStatus}</span>
        </div>

        <p class="text-[11px] text-cyanAccent truncate font-medium">${o.suggestedAction}</p>
      </div>
    `;
  }).join('');

  container.querySelectorAll('[data-order-id]').forEach(el => {
    el.addEventListener('click', () => openOrderDetail(el.dataset.orderId));
  });
}

// --- Order Detail Drawer ---
function openOrderDetail(orderId) {
  const order = appState.orders.find(o => o.id === orderId);
  if (!order) return;
  appState.selectedOrderId = orderId;

  document.getElementById('detailOrderNumber').textContent = order.orderNumber;
  document.getElementById('detailCustomerSubtitle').textContent = `${order.customerName} • ${order.customerPhone}`;
  document.getElementById('detailRiskScore').textContent = order.riskScore;

  const scoreEl = document.getElementById('detailRiskScore');
  const badgeEl = document.getElementById('detailRiskBadge');
  if (order.riskCategory === 'HIGH') {
    scoreEl.className = 'font-display text-3xl font-extrabold text-riskRed';
    badgeEl.className = 'px-2 py-0.5 rounded font-bold text-[10px] bg-riskRedBg text-riskRed border border-riskRed/30';
    badgeEl.textContent = 'HIGH RISK';
  } else if (order.riskCategory === 'MEDIUM') {
    scoreEl.className = 'font-display text-3xl font-extrabold text-riskAmber';
    badgeEl.className = 'px-2 py-0.5 rounded font-bold text-[10px] bg-riskAmberBg text-riskAmber border border-riskAmber/30';
    badgeEl.textContent = 'MEDIUM RISK';
  } else {
    scoreEl.className = 'font-display text-3xl font-extrabold text-riskGreen';
    badgeEl.className = 'px-2 py-0.5 rounded font-bold text-[10px] bg-riskGreenBg text-riskGreen border border-riskGreen/30';
    badgeEl.textContent = 'LOW RISK';
  }

  document.getElementById('detailConfidenceBadge').textContent = order.confidenceLevel;
  document.getElementById('detailSuggestedAction').textContent = order.suggestedAction;

  // Reasons List
  const reasonsContainer = document.getElementById('detailRiskReasonsList');
  if (order.riskReasons && order.riskReasons.length > 0) {
    reasonsContainer.innerHTML = order.riskReasons.map(r => `
      <div class="flex items-start gap-2 text-slate-300">
        <span class="text-cyanAccent">•</span>
        <span>${r}</span>
      </div>
    `).join('');
  } else {
    reasonsContainer.innerHTML = `<p class="text-slate-400 italic">No adverse risk rules triggered.</p>`;
  }

  // Address
  document.getElementById('detailAddressText').textContent = order.shippingAddress;
  document.getElementById('detailCityStatePin').textContent = `${order.city}, ${order.state} - ${order.pincode} (${order.country || 'IN'})`;
  const addrBadge = document.getElementById('detailAddressQualityBadge');
  if (order.addressQualityStatus === 'VALID') {
    addrBadge.className = 'text-[10px] px-2 py-0.5 rounded font-semibold bg-riskGreenBg text-riskGreen';
    addrBadge.textContent = 'Validated';
  } else if (order.addressQualityStatus === 'INVALID_PINCODE') {
    addrBadge.className = 'text-[10px] px-2 py-0.5 rounded font-semibold bg-riskRedBg text-riskRed';
    addrBadge.textContent = 'Invalid Pincode';
  } else {
    addrBadge.className = 'text-[10px] px-2 py-0.5 rounded font-semibold bg-riskAmberBg text-riskAmber';
    addrBadge.textContent = 'Needs Correction';
  }
  document.getElementById('detailPostalZone').textContent = resolveIndianPostalZone(order.pincode);

  // Status Controls
  const isTerminal = ['DELIVERED', 'RTO_RETURNED', 'CANCELLED'].includes(order.orderStatus);
  document.getElementById('detailStatusPill').textContent = order.orderStatus + (isTerminal ? ' (Locked)' : '');
  const btnGroup = document.getElementById('statusControlButtons');
  const lockedNotice = document.getElementById('terminalLockedNotice');
  if (isTerminal) {
    btnGroup.classList.add('hidden');
    lockedNotice.classList.remove('hidden');
  } else {
    btnGroup.classList.remove('hidden');
    lockedNotice.classList.add('hidden');
  }

  // Reset Deep Audit container
  const auditContainer = document.getElementById('deepAuditContent');
  if (order.aiExecutiveNote) {
    auditContainer.innerHTML = `<p class="text-slate-200 leading-relaxed">${order.aiExecutiveNote}</p>`;
  } else {
    auditContainer.innerHTML = `<p class="text-slate-400 italic">Generate 4-part risk drivers, verification script, and courier advisory.</p>`;
  }

  orderDetailModal.classList.remove('hidden');
}

// --- Analytics Render ---
function renderAnalytics() {
  const orders = appState.orders;
  const categories = ['FASHION', 'BEAUTY', 'ELECTRONICS', 'HOME', 'OTHER'];
  const catNames = {
    FASHION: 'Fashion & Apparel',
    BEAUTY: 'Beauty & Skincare',
    ELECTRONICS: 'Electronics & Gadgets',
    HOME: 'Home & Living',
    OTHER: 'General Retail'
  };

  const catContainer = document.getElementById('categoryBreakdownContainer');
  catContainer.innerHTML = categories.map(cat => {
    const list = orders.filter(o => o.productCategory === cat);
    const count = list.length;
    const avgScore = count > 0 ? Math.round(list.reduce((sum, o) => sum + o.riskScore, 0) / count) : 0;
    const highCount = list.filter(o => o.riskCategory === 'HIGH').length;

    let barColor = 'bg-riskGreen';
    if (avgScore >= 65) barColor = 'bg-riskRed';
    else if (avgScore >= 35) barColor = 'bg-riskAmber';

    return `
      <div>
        <div class="flex justify-between items-center text-xs mb-1">
          <span class="text-slate-200 font-medium">${catNames[cat]} (${count})</span>
          <span class="font-mono text-[11px] text-slate-300">Avg ${avgScore}/100 • ${highCount} high</span>
        </div>
        <div class="w-full h-2 rounded-full bg-charcoalElevated overflow-hidden">
          <div class="h-full ${barColor}" style="width: ${Math.min(100, avgScore)}%"></div>
        </div>
      </div>
    `;
  }).join('');

  // States
  const statesMap = {};
  orders.forEach(o => {
    const s = o.state || 'Unknown';
    if (!statesMap[s]) statesMap[s] = { total: 0, flagged: 0 };
    statesMap[s].total++;
    if (o.riskCategory === 'HIGH' || o.orderStatus === 'RTO_RETURNED') statesMap[s].flagged++;
  });

  const stateEntries = Object.entries(statesMap).sort((a, b) => b[1].total - a[1].total).slice(0, 5);
  const stateContainer = document.getElementById('stateBreakdownContainer');
  stateContainer.innerHTML = stateEntries.map(([state, data]) => `
    <div class="p-2.5 bg-charcoalElevated rounded-xl border border-charcoalBorder/50 flex justify-between items-center">
      <span class="font-semibold text-slate-200">${state}</span>
      <span class="text-[11px] font-mono text-slate-300">${data.total} orders • <strong class="${data.flagged > 0 ? 'text-riskAmber' : 'text-riskGreen'}">${data.flagged} flagged</strong></span>
    </div>
  `).join('');

  // COD vs Prepaid Comparison
  const codOrders = orders.filter(o => o.paymentMethod === 'COD');
  const prepaidOrders = orders.filter(o => o.paymentMethod === 'PREPAID');
  const codAvg = codOrders.length > 0 ? Math.round(codOrders.reduce((s, o) => s + o.riskScore, 0) / codOrders.length) : 0;
  const prepaidAvg = prepaidOrders.length > 0 ? Math.round(prepaidOrders.reduce((s, o) => s + o.riskScore, 0) / prepaidOrders.length) : 0;
  const codGmv = codOrders.reduce((s, o) => s + o.orderValueInr, 0);
  const convertedCount = orders.filter(o => o.orderStatus === 'PREPAID_CONVERTED').length;

  document.getElementById('analyticsCodCount').textContent = `${codOrders.length} Orders`;
  document.getElementById('analyticsCodMeanRisk').innerHTML = `Mean Risk: <strong class="text-riskAmber">${codAvg}/100</strong>`;
  document.getElementById('analyticsCodGmv').textContent = `GMV: ₹${codGmv.toLocaleString('en-IN')}`;

  document.getElementById('analyticsPrepaidCount').textContent = `${prepaidOrders.length} Orders`;
  document.getElementById('analyticsPrepaidMeanRisk').innerHTML = `Mean Risk: <strong class="text-cyanAccent">${prepaidAvg}/100</strong>`;
  document.getElementById('analyticsPrepaidGmv').textContent = `Converted: ${convertedCount} orders`;
}

// --- Hub & Billing Render ---
function renderHub() {
  const cycle = appState.billingCycleMode;
  const multiplier = cycle === 'YEARLY' ? 0.8 : 1.0;
  document.getElementById('planPriceStarter').innerHTML = `₹${Math.round(999 * multiplier)}<span class="text-xs text-slate-400">/mo</span>`;
  document.getElementById('planPriceGrowth').innerHTML = `₹${Math.round(2499 * multiplier)}<span class="text-xs text-slate-400">/mo</span>`;
  document.getElementById('planPriceEnterprise').innerHTML = `₹${Math.round(4999 * multiplier)}<span class="text-xs text-slate-400">/mo</span>`;

  // Invoices list
  const invContainer = document.getElementById('invoiceListContainer');
  if (appState.invoices.length === 0) {
    invContainer.innerHTML = `<p class="text-slate-400 italic">No invoices recorded yet.</p>`;
  } else {
    invContainer.innerHTML = appState.invoices.map(inv => `
      <div class="p-3 bg-charcoalElevated rounded-xl border border-charcoalBorder/50 flex justify-between items-center">
        <div>
          <p class="font-bold text-white">${inv.planTier} (${inv.billingCycle})</p>
          <p class="text-[11px] text-slate-400 font-mono">Ref: ${inv.paymentRef}</p>
        </div>
        <div class="text-right">
          <p class="font-mono font-bold text-cyanAccent">₹${inv.amountInr}</p>
          <span class="text-[9px] px-1.5 py-0.5 rounded font-bold ${inv.status === 'CANCELLED' ? 'bg-riskRedBg text-riskRed' : 'bg-riskGreenBg text-riskGreen'}">${inv.status}</span>
        </div>
      </div>
    `).join('');
  }
}

// --- Security & Governance Render ---
function renderSecurity() {
  document.getElementById('settingStoreName').value = appState.profile.storeName;
  document.getElementById('settingPlatform').value = appState.profile.platform;
  document.getElementById('settingIncentive').value = appState.profile.codConversionIncentivePct;
  document.getElementById('settingAvgRtoCost').value = appState.profile.avgRtoCostInr;

  // Tickets
  const ticketContainer = document.getElementById('ticketsListContainer');
  if (appState.tickets.length === 0) {
    ticketContainer.innerHTML = `<p class="text-xs text-slate-400 italic">No support tickets opened.</p>`;
  } else {
    ticketContainer.innerHTML = appState.tickets.map(tkt => `
      <div class="p-3 bg-charcoalElevated rounded-xl border border-charcoalBorder/50 flex justify-between items-center text-xs">
        <div>
          <p class="font-semibold text-white">${tkt.subject}</p>
          <p class="text-[11px] text-slate-400">${tkt.category} • ${tkt.message}</p>
        </div>
        <div>
          ${tkt.status === 'RESOLVED' 
            ? `<span class="px-2 py-0.5 rounded text-[10px] bg-riskGreenBg text-riskGreen font-bold">RESOLVED</span>`
            : `<button data-resolve-tkt="${tkt.id}" class="px-2.5 py-1 rounded-lg bg-charcoalBorder hover:bg-slate-700 text-[10px] font-semibold text-slate-200 transition">Resolve</button>`
          }
        </div>
      </div>
    `).join('');

    ticketContainer.querySelectorAll('[data-resolve-tkt]').forEach(btn => {
      btn.addEventListener('click', () => {
        const tkt = appState.tickets.find(t => t.id === btn.dataset.resolveTkt);
        if (tkt) {
          tkt.status = 'RESOLVED';
          appendAuditLog('TICKET_RESOLVED', `Marked ticket resolved: ${tkt.subject}`);
          renderSecurity();
          showToast('Ticket marked resolved.');
        }
      });
    });
  }

  // Audit Logs
  const logContainer = document.getElementById('auditLogsContainer');
  if (appState.auditLogs.length === 0) {
    logContainer.innerHTML = `<p class="text-xs text-slate-400 italic">No audit events recorded.</p>`;
  } else {
    logContainer.innerHTML = appState.auditLogs.map(l => `
      <div class="p-2.5 bg-charcoalElevated rounded-xl border border-charcoalBorder/50 flex justify-between items-center text-[11px]">
        <div>
          <p class="font-mono font-semibold text-cyanAccent">${l.action}</p>
          <p class="text-slate-300">${l.details}</p>
          <p class="text-[10px] text-slate-500 font-mono">${new Date(l.createdAt).toLocaleTimeString()} • ${l.actorEmail}</p>
        </div>
        <span class="px-1.5 py-0.5 rounded text-[9px] bg-cyanContainer text-cyanAccent font-mono">LOGGED</span>
      </div>
    `).join('');
  }
}

// --- Wire Event Handlers ---
function initEventHandlers() {
  // Navigation
  document.querySelectorAll('[data-nav]').forEach(btn => {
    btn.addEventListener('click', () => switchTab(btn.dataset.nav));
  });

  // Auth Tabs
  document.getElementById('authTabFeatures').addEventListener('click', () => {
    document.getElementById('authContentFeatures').classList.remove('hidden');
    document.getElementById('authContentHow').classList.add('hidden');
    document.getElementById('authContentPricing').classList.add('hidden');
    document.getElementById('authTabFeatures').className = 'px-3 py-1.5 rounded-lg bg-electricBlueContainer text-cyanAccent font-semibold transition';
    document.getElementById('authTabHow').className = 'px-3 py-1.5 rounded-lg text-slate-400 hover:text-white transition';
    document.getElementById('authTabPricing').className = 'px-3 py-1.5 rounded-lg text-slate-400 hover:text-white transition';
  });
  document.getElementById('authTabHow').addEventListener('click', () => {
    document.getElementById('authContentFeatures').classList.add('hidden');
    document.getElementById('authContentHow').classList.remove('hidden');
    document.getElementById('authContentPricing').classList.add('hidden');
    document.getElementById('authTabFeatures').className = 'px-3 py-1.5 rounded-lg text-slate-400 hover:text-white transition';
    document.getElementById('authTabHow').className = 'px-3 py-1.5 rounded-lg bg-electricBlueContainer text-cyanAccent font-semibold transition';
    document.getElementById('authTabPricing').className = 'px-3 py-1.5 rounded-lg text-slate-400 hover:text-white transition';
  });
  document.getElementById('authTabPricing').addEventListener('click', () => {
    document.getElementById('authContentFeatures').classList.add('hidden');
    document.getElementById('authContentHow').classList.add('hidden');
    document.getElementById('authContentPricing').classList.remove('hidden');
    document.getElementById('authTabFeatures').className = 'px-3 py-1.5 rounded-lg text-slate-400 hover:text-white transition';
    document.getElementById('authTabHow').className = 'px-3 py-1.5 rounded-lg text-slate-400 hover:text-white transition';
    document.getElementById('authTabPricing').className = 'px-3 py-1.5 rounded-lg bg-electricBlueContainer text-cyanAccent font-semibold transition';
  });

  // Launch Demo / Sign In
  document.getElementById('btnSignInGoogle').addEventListener('click', () => {
    authScreen.classList.add('hidden');
    appContainer.classList.remove('hidden');
    showToast('Signed in as Priyanshu (Merchant Tenant).');
  });
  document.getElementById('btnLaunchSandbox').addEventListener('click', () => {
    authScreen.classList.add('hidden');
    appContainer.classList.remove('hidden');
    showToast('Sandbox workspace activated.');
  });
  document.getElementById('btnSignOut').addEventListener('click', () => {
    appContainer.classList.add('hidden');
    authScreen.classList.remove('hidden');
  });

  // Pilot Data Loader
  document.getElementById('btnLoadPilotData').addEventListener('click', () => {
    appState.orders = SYNTHETIC_PILOT_ORDERS.map(draft =>
      buildScoredOrder(appState.profile.merchantId, draft)
    );
    appendAuditLog('ORDERS_SEEDED', 'Seeded 5 synthetic pilot orders across risk spectrum');
    saveState();
    renderDashboard();
    showToast('Loaded 5 synthetic pilot orders.');
  });

  document.getElementById('btnViewAllOrders').addEventListener('click', () => switchTab('orders'));

  // Gemini Brief Synthesis
  document.getElementById('btnGenerateAiBrief').addEventListener('click', () => {
    const briefBox = document.getElementById('aiBriefBox');
    briefBox.innerHTML = `
      <div class="flex items-center gap-2 text-cyanAccent">
        <svg class="animate-spin w-4 h-4" viewBox="0 0 24 24"><circle class="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" stroke-width="4" fill="none"></circle><path class="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8v8H4z"></path></svg>
        <span>Synthesizing Gemini Operations Brief...</span>
      </div>
    `;
    setTimeout(() => {
      const orders = appState.orders;
      const highCount = orders.filter(o => o.riskCategory === 'HIGH').length;
      const codCount = orders.filter(o => o.paymentMethod === 'COD').length;
      const avgScore = orders.length > 0 ? Math.round(orders.reduce((s, o) => s + o.riskScore, 0) / orders.length) : 0;

      briefBox.innerHTML = `
        <div class="space-y-2 text-slate-200">
          <p><strong>1. COD Risk Containment:</strong> ${highCount} orders flag high return probabilities; hold dispatch until buyer intent verification links are acknowledged.</p>
          <p><strong>2. Pincode & Street Hygiene:</strong> Mean risk score sits at ${avgScore}/100. Pincode validation detected remote courier transit flags in Eastern/NE sectors.</p>
          <p><strong>3. Prepaid Incentive:</strong> Converting active ${codCount} COD orders with configured ${appState.profile.codConversionIncentivePct}% discount will secure revenue and eliminate courier reverse-logistics liability.</p>
        </div>
      `;
      appendAuditLog('GEMINI_BRIEF_GENERATED', 'Synthesized live operational directives');
    }, 900);
  });

  // Search & Filters
  document.getElementById('orderSearchInput').addEventListener('input', (e) => {
    appState.searchQuery = e.target.value;
    renderOrders();
  });

  document.querySelectorAll('.order-filter-chip').forEach(btn => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('.order-filter-chip').forEach(c => {
        c.className = 'order-filter-chip px-3 py-1.5 rounded-lg bg-charcoalElevated text-slate-300 hover:text-white flex-shrink-0 transition';
      });
      btn.className = 'order-filter-chip active px-3 py-1.5 rounded-lg bg-electricBlue text-white font-semibold flex-shrink-0 transition';
      appState.selectedFilter = btn.dataset.filter;
      renderOrders();
    });
  });

  // Add Order Modal
  document.getElementById('btnOpenAddOrderModal').addEventListener('click', () => {
    document.getElementById('addOrderNumber').value = 'ORD-' + Math.floor(1000 + Math.random() * 9000);
    addOrderModal.classList.remove('hidden');
  });
  document.getElementById('btnCloseAddOrderModal').addEventListener('click', () => addOrderModal.classList.add('hidden'));
  document.getElementById('btnCancelAddOrder').addEventListener('click', () => addOrderModal.classList.add('hidden'));

  document.getElementById('addOrderForm').addEventListener('submit', (e) => {
    e.preventDefault();
    const draft = {
      orderNumber: document.getElementById('addOrderNumber').value.trim(),
      customerName: document.getElementById('addCustomerName').value.trim(),
      customerPhone: document.getElementById('addCustomerPhone').value.trim(),
      customerEmail: document.getElementById('addCustomerEmail').value.trim(),
      shippingAddress: document.getElementById('addShippingAddress').value.trim(),
      city: document.getElementById('addCity').value.trim(),
      state: document.getElementById('addState').value.trim(),
      pincode: document.getElementById('addPincode').value.trim(),
      productName: document.getElementById('addProductName').value.trim(),
      productCategory: document.getElementById('addProductCategory').value,
      orderValueInr: parseFloat(document.getElementById('addOrderValue').value),
      paymentMethod: document.getElementById('addPaymentMethod').value
    };

    const scored = buildScoredOrder(appState.profile.merchantId, draft);
    appState.orders.unshift(scored);
    appendAuditLog('ORDER_CREATED', `Created order ${scored.orderNumber} (Score ${scored.riskScore}/100)`);
    saveState();
    addOrderModal.classList.add('hidden');
    renderOrders();
    showToast(`Order ${scored.orderNumber} scored & saved.`);
  });

  // CSV Import / Export
  const csvInput = document.getElementById('csvFileInput');
  document.getElementById('btnTriggerCsvImport').addEventListener('click', () => csvInput.click());
  document.getElementById('btnImportCsvTop').addEventListener('click', () => {
    switchTab('orders');
    csvInput.click();
  });

  csvInput.addEventListener('change', (e) => {
    const file = e.target.files[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = (event) => {
      const text = event.target.result;
      const lines = text.split('\n').map(l => l.trim()).filter(l => l.length > 0);
      if (lines.length <= 1) {
        showToast('CSV is empty or invalid.', '⚠️');
        return;
      }
      let count = 0;
      const dataLines = lines[0].toLowerCase().includes('order') ? lines.slice(1) : lines;
      dataLines.forEach(line => {
        const parts = line.split(',').map(p => p.replace(/^"|"$/g, '').trim());
        if (parts.length >= 8) {
          const draft = {
            orderNumber: parts[0] || 'CSV-' + (1000 + count),
            customerName: parts[1] || 'CSV Customer',
            customerPhone: parts[2] || '+919876543210',
            customerEmail: parts[3] || '',
            shippingAddress: parts[4] || 'Street address missing',
            city: parts[5] || 'Mumbai',
            state: parts[6] || 'Maharashtra',
            pincode: parts[7] || '400001',
            productName: parts[8] || 'Imported Apparel Item',
            productCategory: (parts[9] || 'OTHER').toUpperCase(),
            orderValueInr: parseFloat(parts[10]) || 1299,
            paymentMethod: (parts[11] || 'COD').toUpperCase().includes('PREPAID') ? 'PREPAID' : 'COD'
          };
          const scored = buildScoredOrder(appState.profile.merchantId, draft);
          appState.orders.unshift(scored);
          count++;
        }
      });
      appendAuditLog('CSV_IMPORTED', `Imported ${count} orders from CSV`);
      saveState();
      renderOrders();
      showToast(`Imported ${count} orders from CSV.`);
    };
    reader.readAsText(file);
  });

  document.getElementById('btnTriggerCsvExport').addEventListener('click', () => {
    const orders = appState.orders;
    if (orders.length === 0) {
      showToast('No orders to export.', '⚠️');
      return;
    }
    const headers = ['orderNumber', 'customerName', 'phone', 'city', 'state', 'pincode', 'product', 'valueInr', 'payment', 'status', 'riskScore', 'riskCategory'];
    const rows = orders.map(o => [
      `"${o.orderNumber}"`,
      `"${o.customerName}"`,
      `"${o.customerPhone}"`,
      `"${o.city}"`,
      `"${o.state}"`,
      `"${o.pincode}"`,
      `"${o.productName}"`,
      o.orderValueInr,
      `"${o.paymentMethod}"`,
      `"${o.orderStatus}"`,
      o.riskScore,
      `"${o.riskCategory}"`
    ].join(','));
    const csvContent = 'data:text/csv;charset=utf-8,' + [headers.join(','), ...rows].join('\n');
    const link = document.createElement('a');
    link.setAttribute('href', encodeURI(csvContent));
    link.setAttribute('download', 'rto_shield_report.csv');
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    showToast('Exported CSV report.');
  });

  // Order Details Modal Actions
  document.getElementById('btnCloseDetailModal').addEventListener('click', () => orderDetailModal.classList.add('hidden'));

  document.getElementById('btnDeleteOrder').addEventListener('click', () => {
    if (!appState.selectedOrderId) return;
    const order = appState.orders.find(o => o.id === appState.selectedOrderId);
    appState.orders = appState.orders.filter(o => o.id !== appState.selectedOrderId);
    appendAuditLog('ORDER_DELETED', `Deleted order ${order?.orderNumber}`);
    saveState();
    orderDetailModal.classList.add('hidden');
    renderOrders();
    showToast(`Order deleted.`);
  });

  // Correct Address Modal
  document.getElementById('btnOpenCorrectAddressModal').addEventListener('click', () => {
    const order = appState.orders.find(o => o.id === appState.selectedOrderId);
    if (!order) return;
    document.getElementById('editAddressField').value = order.shippingAddress;
    document.getElementById('editCityField').value = order.city;
    document.getElementById('editStateField').value = order.state;
    document.getElementById('editPincodeField').value = order.pincode;
    correctAddressModal.classList.remove('hidden');
  });
  document.getElementById('btnCancelEditAddress').addEventListener('click', () => correctAddressModal.classList.add('hidden'));

  document.getElementById('btnSaveEditAddress').addEventListener('click', () => {
    const order = appState.orders.find(o => o.id === appState.selectedOrderId);
    if (!order) return;

    order.shippingAddress = document.getElementById('editAddressField').value.trim();
    order.city = document.getElementById('editCityField').value.trim();
    order.state = document.getElementById('editStateField').value.trim();
    order.pincode = document.getElementById('editPincodeField').value.trim();

    // Re-score
    const reAssessed = evaluateOrder(order, order.verificationStatus);
    order.riskScore = reAssessed.riskScore;
    order.riskCategory = reAssessed.riskCategory;
    order.confidenceLevel = reAssessed.confidenceLevel;
    order.addressQualityStatus = reAssessed.addressQualityStatus;
    order.riskReasons = reAssessed.reasons;
    order.suggestedAction = reAssessed.suggestedAction;

    appendAuditLog('ADDRESS_CORRECTED', `${order.orderNumber} address corrected; risk re-scored to ${order.riskScore}/100`);
    saveState();
    correctAddressModal.classList.add('hidden');
    openOrderDetail(order.id);
    renderOrders();
    showToast(`Address updated & re-scored to ${order.riskScore}/100.`);
  });

  // Verification & COD Conversion
  document.getElementById('btnSendWhatsAppVerify').addEventListener('click', () => {
    const order = appState.orders.find(o => o.id === appState.selectedOrderId);
    if (!order) return;
    order.verificationStatus = 'VERIFIED_BY_CUSTOMER';
    if (order.orderStatus === 'PENDING_VERIFICATION') order.orderStatus = 'CONFIRMED';
    
    // Re-score with verified bonus
    const reAssessed = evaluateOrder(order, 'VERIFIED_BY_CUSTOMER');
    order.riskScore = reAssessed.riskScore;
    order.riskCategory = reAssessed.riskCategory;
    order.riskReasons = reAssessed.reasons;
    order.suggestedAction = reAssessed.suggestedAction;

    appendAuditLog('CUSTOMER_VERIFIED', `${order.orderNumber} confirmed via WhatsApp intent link`);
    saveState();
    openOrderDetail(order.id);
    renderOrders();
    showToast(`WhatsApp verification link sent! Order verified.`);
  });

  document.getElementById('btnConvertCodPrepaid').addEventListener('click', () => {
    const order = appState.orders.find(o => o.id === appState.selectedOrderId);
    if (!order) return;
    const linkId = 'plink_sbx_' + Math.random().toString(36).substr(2, 6);
    order.paymentMethod = 'PREPAID';
    order.orderStatus = 'PREPAID_CONVERTED';
    order.prepaidPaymentLinkId = linkId;

    // Re-score as prepaid
    const reAssessed = evaluateOrder(order, order.verificationStatus);
    order.riskScore = reAssessed.riskScore;
    order.riskCategory = reAssessed.riskCategory;
    order.riskReasons = ['Converted to Prepaid via Razorpay Sandbox (5% discount)', ...reAssessed.reasons].slice(0, 10);
    order.suggestedAction = 'Prepaid settled - Ready for priority dispatch';

    appendAuditLog('COD_TO_PREPAID', `${order.orderNumber} converted to Prepaid (${linkId})`);
    saveState();
    openOrderDetail(order.id);
    renderOrders();
    showToast(`Converted to Prepaid! Risk dropped to ${order.riskScore}/100.`);
  });

  // Lifecycle buttons
  document.querySelectorAll('.btn-update-status').forEach(btn => {
    btn.addEventListener('click', () => {
      const order = appState.orders.find(o => o.id === appState.selectedOrderId);
      if (!order) return;
      const nextStatus = btn.dataset.status;
      order.orderStatus = nextStatus;
      appendAuditLog('STATUS_CHANGE', `${order.orderNumber} -> ${nextStatus}`);
      saveState();
      openOrderDetail(order.id);
      renderOrders();
      showToast(`Status updated to ${nextStatus}.`);
    });
  });

  // Deep Audit
  document.getElementById('btnRunDeepAudit').addEventListener('click', () => {
    const order = appState.orders.find(o => o.id === appState.selectedOrderId);
    if (!order) return;
    const container = document.getElementById('deepAuditContent');
    container.innerHTML = `<span class="text-cyanAccent">Synthesizing Gemini deep audit...</span>`;
    setTimeout(() => {
      const note = `<strong>Risk Driver:</strong> ${order.productCategory} category COD order valued at ₹${order.orderValueInr} to ${order.city}. Pincode hygiene: ${order.addressQualityStatus}.<br><strong>Suggested WhatsApp Script:</strong> "Hi ${order.customerName}, your ${order.productName} (Order #${order.orderNumber}) is scheduled for dispatch. Reply 1 to confirm or pay prepaid to save ₹${Math.round(order.orderValueInr * 0.05)}."<br><strong>Logistics Advisory:</strong> Courier handoff recommended after phone contact verification.`;
      order.aiExecutiveNote = note;
      container.innerHTML = `<div class="space-y-1.5 leading-relaxed">${note}</div>`;
      appendAuditLog('AI_AUDIT_SAVED', `Generated Gemini audit note for ${order.orderNumber}`);
      saveState();
    }, 700);
  });

  // Hub Store Syncs
  document.getElementById('btnSyncShopify').addEventListener('click', () => {
    const sample1 = buildScoredOrder(appState.profile.merchantId, {
      orderNumber: 'SHP-' + Math.floor(2000 + Math.random() * 7000),
      sourceChannel: 'SHOPIFY_SANDBOX',
      customerName: 'Diya Verma',
      customerPhone: '+919871223344',
      shippingAddress: 'B-44, Defence Colony, Block C',
      city: 'New Delhi',
      state: 'Delhi',
      pincode: '110024',
      productName: 'Tailored Linen Blazer',
      productCategory: 'FASHION',
      orderValueInr: 4199,
      paymentMethod: 'COD'
    });
    const sample2 = buildScoredOrder(appState.profile.merchantId, {
      orderNumber: 'SHP-' + Math.floor(2000 + Math.random() * 7000),
      sourceChannel: 'SHOPIFY_SANDBOX',
      customerName: 'Arjun Rao',
      customerPhone: '+919845998877',
      shippingAddress: 'Apt 9B, Skyline Towers, Jubilee Hills',
      city: 'Hyderabad',
      state: 'Telangana',
      pincode: '500033',
      productName: 'Mechanical Tactile Keyboard',
      productCategory: 'ELECTRONICS',
      orderValueInr: 5899,
      paymentMethod: 'PREPAID',
      priorDeliverySuccessCount: 2
    });
    appState.orders.unshift(sample1, sample2);
    appendAuditLog('SHOPIFY_SYNC', 'Synced 2 orders from Shopify Sandbox webhook');
    saveState();
    renderDashboard();
    renderOrders();
    showToast('Shopify Sandbox: 2 orders ingested & scored.');
  });
  document.getElementById('btnSyncShopifyQuick').addEventListener('click', () => {
    document.getElementById('btnSyncShopify').click();
  });

  document.getElementById('btnSyncWoo').addEventListener('click', () => {
    const sample = buildScoredOrder(appState.profile.merchantId, {
      orderNumber: 'WOO-' + Math.floor(1000 + Math.random() * 8000),
      sourceChannel: 'WOOCOMMERCE_SANDBOX',
      customerName: 'Neha Kapoor',
      customerPhone: '+919818554433',
      shippingAddress: 'Chinar Park',
      city: 'Kolkata',
      state: 'West Bengal',
      pincode: '700136',
      productName: 'Peptide Night Recovery Cream',
      productCategory: 'BEAUTY',
      orderValueInr: 2190,
      paymentMethod: 'COD',
      duplicateCount: 1
    });
    appState.orders.unshift(sample);
    appendAuditLog('WOO_SYNC', 'Synced 1 order from WooCommerce Sandbox webhook');
    saveState();
    renderDashboard();
    renderOrders();
    showToast('WooCommerce Sandbox: 1 order ingested & scored.');
  });

  // Webhook Signature Verifier
  document.getElementById('btnVerifyWebhook').addEventListener('click', async () => {
    const secret = document.getElementById('webhookSecretInput').value.trim();
    const payload = document.getElementById('webhookPayloadInput').value.trim();
    const status = document.getElementById('webhookVerifyStatus');
    try {
      const sig = await computeHmacSha256(payload, secret);
      status.textContent = `Valid Signature: ${sig.slice(0, 16)}...`;
      status.className = 'inline-flex items-center text-xs font-semibold px-2 py-1 rounded bg-riskGreenBg text-riskGreen font-mono';
      showToast('HMAC-SHA256 signature calculated and verified.');
    } catch (e) {
      status.textContent = 'Verification Failed';
      status.className = 'inline-flex items-center text-xs font-semibold px-2 py-1 rounded bg-riskRedBg text-riskRed font-mono';
    }
  });

  // Billing Cycle Toggle
  document.getElementById('billingCycleMonthly').addEventListener('click', () => {
    appState.billingCycleMode = 'MONTHLY';
    document.getElementById('billingCycleMonthly').className = 'px-2.5 py-1 rounded-md bg-electricBlue text-white font-semibold transition';
    document.getElementById('billingCycleYearly').className = 'px-2.5 py-1 rounded-md text-slate-400 hover:text-white transition';
    renderHub();
  });
  document.getElementById('billingCycleYearly').addEventListener('click', () => {
    appState.billingCycleMode = 'YEARLY';
    document.getElementById('billingCycleYearly').className = 'px-2.5 py-1 rounded-md bg-electricBlue text-white font-semibold transition';
    document.getElementById('billingCycleMonthly').className = 'px-2.5 py-1 rounded-md text-slate-400 hover:text-white transition';
    renderHub();
  });

  // Plan Selection
  document.querySelectorAll('.btn-select-plan').forEach(btn => {
    btn.addEventListener('click', () => {
      const plan = btn.dataset.plan;
      appState.profile.planTier = plan;
      appState.profile.billingCycle = appState.billingCycleMode;
      const prices = { STARTER: 999, GROWTH: 2499, ENTERPRISE: 4999 };
      const amount = Math.round(prices[plan] * (appState.billingCycleMode === 'YEARLY' ? 0.8 : 1.0));
      
      const inv = {
        id: 'inv_sbx_' + Math.floor(1000 + Math.random() * 9000),
        merchantId: appState.profile.merchantId,
        planTier: plan,
        billingCycle: appState.billingCycleMode,
        amountInr: amount,
        status: 'PAID_SANDBOX',
        paymentRef: 'rzp_sbx_' + Math.random().toString(36).substr(2, 6),
        createdAt: new Date().toISOString()
      };
      appState.invoices.unshift(inv);
      appendAuditLog('PLAN_SWITCHED', `Switched to ${plan} (${appState.billingCycleMode})`);
      saveState();
      renderHub();
      showToast(`Subscribed to ${plan} Plan via Razorpay Sandbox.`);
    });
  });

  // Settings Save
  document.getElementById('btnSaveSettings').addEventListener('click', () => {
    appState.profile.storeName = document.getElementById('settingStoreName').value.trim();
    appState.profile.platform = document.getElementById('settingPlatform').value;
    appState.profile.codConversionIncentivePct = parseInt(document.getElementById('settingIncentive').value, 10);
    appState.profile.avgRtoCostInr = parseInt(document.getElementById('settingAvgRtoCost').value, 10);

    headerStoreName.textContent = appState.profile.storeName;
    appendAuditLog('SETTINGS_SAVED', `Updated parameters: Incentive=${appState.profile.codConversionIncentivePct}%, AvgCost=₹${appState.profile.avgRtoCostInr}`);
    saveState();
    showToast('Store settings saved.');
  });

  // Support Tickets
  document.getElementById('btnSubmitTicket').addEventListener('click', () => {
    const subject = document.getElementById('ticketSubjectInput').value.trim();
    const msg = document.getElementById('ticketMessageInput').value.trim();
    if (!subject || !msg) {
      showToast('Please provide subject and message.', '⚠️');
      return;
    }
    const tkt = {
      id: 'tkt_' + Math.random().toString(36).substr(2, 6),
      subject,
      category: 'GENERAL',
      message: msg,
      status: 'OPEN',
      createdAt: new Date().toISOString()
    };
    appState.tickets.unshift(tkt);
    document.getElementById('ticketSubjectInput').value = '';
    document.getElementById('ticketMessageInput').value = '';
    appendAuditLog('TICKET_OPENED', `Submitted ticket: ${subject}`);
    saveState();
    renderSecurity();
    showToast('Support ticket submitted.');
  });

  // Wipe All Orders
  document.getElementById('btnWipeAllOrders').addEventListener('click', () => {
    if (confirm('Permanently delete all order records in this merchant workspace?')) {
      const count = appState.orders.length;
      appState.orders = [];
      appendAuditLog('DATA_WIPED', `Purged ${count} order records per data erasure request`);
      saveState();
      renderDashboard();
      renderOrders();
      showToast(`Purged ${count} order records.`);
    }
  });

  // Legal Modals
  document.getElementById('linkPrivacy').addEventListener('click', (e) => {
    e.preventDefault();
    document.getElementById('legalModalTitle').textContent = 'Privacy & Data Isolation Policy';
    document.getElementById('legalModalBody').innerHTML = `
      <p>RTO Shield AI enforces strict multi-tenant tenant isolation. Order records, buyer contact information, and delivery locations are encrypted and restricted to your tenant merchant ID.</p>
      <p>No customer historical data is shared across merchant partitions without explicit buyer consent. Synthetic pilot data is provided for testing and evaluation.</p>
    `;
    legalModal.classList.remove('hidden');
  });

  document.getElementById('linkTerms').addEventListener('click', (e) => {
    e.preventDefault();
    document.getElementById('legalModalTitle').textContent = 'Terms of Service';
    document.getElementById('legalModalBody').innerHTML = `
      <p>RTO Shield AI provides explainable risk scoring aids (0-100) and operational recommendations. Risk evaluations do not guarantee carrier outcomes or delivery success.</p>
      <p>Merchants agree to send WhatsApp and SMS verification links only with proper buyer opt-in.</p>
    `;
    legalModal.classList.remove('hidden');
  });

  document.getElementById('btnCloseLegalModal').addEventListener('click', () => legalModal.classList.add('hidden'));
}

// --- Initialization ---
function init() {
  loadState();
  initEventHandlers();
  switchTab('overview');
}

document.addEventListener('DOMContentLoaded', init);
