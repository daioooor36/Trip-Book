import { categories, dayLabel, exportLedgerCsv, importTrip, krw, netKrw, newId, payments, peopleFor, rates, readLedgerCsv, settle, unique, unit, won } from "./ledger.js";
import { read, readCovers, write, writeCover } from "./store.js";
import { cloud, downloadLedger, remoteStatus, updateShare, uploadLedger } from "./cloud.js";

const app = document.querySelector("#app");
const dialog = document.querySelector("#editor");
const form = document.querySelector("#form");
const csv = document.querySelector("#csv");
const notice = document.querySelector("#notice");
const currencyFormat = new Intl.NumberFormat("ko-KR", { maximumFractionDigits: 4 });
const escape = value => String(value ?? "").replace(/[&<>"']/g, char => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[char]);
const option = (value, text, selected) => `<option value="${escape(value)}"${value === selected ? " selected" : ""}>${escape(text)}</option>`;
const total = expenses => expenses.reduce((sum, expense) => sum + netKrw(expense), 0);
const epochDay = value => value ? Math.round(Date.parse(value) / 86400000) : null;
const dateInput = day => day == null ? "" : new Date(day * 86400000).toISOString().slice(0, 10);
let data;
let timer;
let writes = Promise.resolve();
let syncJob;
let syncTimer;
let cloudMessage = "";
let covers = new Map();
let activeTab = "ledger";
let categoryFilter = "";
let myOnly = false;
let statsRefund = false;
let latestRates = null;
let reordering = false;
let calcCode = "USD";
let calcAmount = "";
let calcRate = "";
let calcToKrw = true;
let googleLinking = false;

function toast(message) {
  clearTimeout(timer);
  notice.textContent = message;
  notice.hidden = false;
  timer = setTimeout(() => { notice.hidden = true; }, 4500);
}

function selectedTrip() {
  return data.trips.find(trip => String(trip.id) === new URLSearchParams(location.hash.slice(1)).get("trip"));
}

function expensesFor(trip) {
  return data.expenses.filter(expense => expense.tripId === trip.id).sort((a, b) => a.day - b.day || a.sortKey - b.sortKey || a.id - b.id);
}

function change(update, markDirty = true) {
  const saving = writes.then(async () => {
    const next = update(data);
    data = await write({ ...next, dirty: markDirty ? Boolean(next.uid) : next.dirty }, data.revision);
    render();
  });
  writes = saving.catch(() => {});
  return saving;
}

function syncSoon() {
  if (!data?.uid || !navigator.onLine) return;
  clearTimeout(syncTimer);
  syncTimer = setTimeout(() => sync().catch(error => { cloudMessage = error.message; render(); }), 700);
}

function sync() {
  if (syncJob) return syncJob;
  syncJob = (async () => {
    const connection = await cloud();
    const account = connection.auth.currentUser;
    if (!account || !account.emailVerified || account.uid !== data.uid) throw new Error("연결된 계정으로 로그인해 주세요.");
    await writes;
    if (data.dirty) {
      const snapshot = data;
      const parent = await uploadLedger(connection, snapshot);
      await change(current => ({ ...current, parent, dirty: current.revision !== snapshot.revision }), false);
      if (data.dirty) syncSoon();
    } else {
      const parent = await remoteStatus(connection, account.uid);
      if (parent !== data.parent) {
        const snapshot = data;
        const remote = await downloadLedger(connection, account.uid);
        await change(current => {
          if (current.revision !== snapshot.revision) throw new Error("이 기기의 가계부가 바뀌었어요. 다시 동기화해 주세요.");
          return remote;
        }, false);
      }
    }
    cloudMessage = "";
    render();
  })().finally(() => { syncJob = null; });
  return syncJob;
}

async function save(update) {
  await change(update);
  syncSoon();
}

const coverColors = [
  ["#14b8a6", "#0e7490"], ["#f59e42", "#e5534b"], ["#6366f1", "#8b5cf6"],
  ["#22c55e", "#0ea5e9"], ["#ec4899", "#f97316"], ["#64748b", "#334155"],
];
const categoryEmoji = { FLIGHT: "✈️", STAY: "🏨", TRANSPORT: "🚃", FOOD: "🍜", SHOPPING: "🛍️", TOUR: "🎡", ETC: "💬" };
const categoryColors = { FLIGHT: "#5b8def", STAY: "#9b7bea", TRANSPORT: "#3bb3c3", FOOD: "#f59e42", SHOPPING: "#ef6a8a", TOUR: "#56c271", ETC: "#9aa3ad" };
const iconPaths = {
  flight: "M21 16v-2l-8-5V3.5a1.5 1.5 0 0 0-3 0V9l-8 5v2l8-2.5V19l-2 1.5V22l3.5-1 3.5 1v-1.5L13 19v-5.5z",
  ledger: "M19 2H5a2 2 0 0 0-2 2v18l4-2 4 2 4-2 4 2 2-1V4a2 2 0 0 0-2-2zm-2 14H7v-2h10zm0-4H7v-2h10zm0-4H7V6h10z",
  stats: "M11 2v10l8.66 5A10 10 0 0 0 11 2zm-2 2a10 10 0 1 0 11 15.1L9 13z",
  settle: "M16 17l-3.5-3.5-1.5 1.5L7.5 11.5a3 3 0 0 0-4.2 4.2l3.5 3.5a3 3 0 0 0 4.2 0l1.5-1.5 1.5 1.5a3 3 0 0 0 4.2 0l3.5-3.5a3 3 0 0 0-4.2-4.2L16 13l-3.5-3.5 1.5-1.5a3 3 0 0 0-4.2-4.2L6.3 7.3a3 3 0 0 0 0 4.2L9.8 15l1.5-1.5z",
  calc: "M16 3l4 4-4 4V8H4V6h12zM8 21l-4-4 4-4v3h12v2H8z",
  tune: "M3 7h10v2H3zm14-3h2v2h2v2h-2v2h-2V8h-2V6h2zM3 15h4v2H3zm8-3h2v2h8v2h-8v2h-2v-2H9v-2h2z",
  add: "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6z",
  back: "M20 11H7.8l5.6-5.6L12 4 4 12l8 8 1.4-1.4L7.8 13H20z",
  trash: "M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6zm13-15h-3.5l-1-1h-5l-1 1H5v2h14z",
};
const svgIcon = (name, className = "") => '<svg class="' + className + '" viewBox="0 0 24 24" aria-hidden="true"><path d="' + iconPaths[name] + '"></path></svg>';
const tabs = [["ledger", "ledger", "가계부"], ["stats", "stats", "통계"], ["settle", "settle", "1/N 정산"], ["calc", "calc", "환율"]];

function coverStyle(trip) {
  let hash = 0;
  for (let i = 0; i < trip.name.length; i++) hash = (Math.imul(hash, 31) + trip.name.charCodeAt(i)) | 0;
  const photo = covers.get(trip.id);
  if (photo) return 'style="background:url(' + photo + ') center / cover"';
  const colors = coverColors[((hash % coverColors.length) + coverColors.length) % coverColors.length];
  return 'style="background:linear-gradient(135deg,' + colors.join(",") + ')"';
}

function localMoney(amount, code) {
  if (code === 'KRW') return won(amount);
  const absolute = currencyFormat.format(Math.abs(amount));
  return (amount < 0 ? '−' : '') + (currencySymbols[code] || code + ' ') + absolute;
}

function period(trip) {
  if (trip.startDate == null) return "날짜 미정";
  const start = dateInput(trip.startDate);
  const last = trip.endDate ?? trip.startDate;
  const end = dateInput(last);
  const count = Math.max(1, last - trip.startDate + 1);
  const display = text => text.replace(/-/g, ".");
  return display(start) + " – " + (start.slice(0, 4) === end.slice(0, 4) ? display(end.slice(5)) : display(end)) +
    " · " + (count > 1 ? (count - 1) + "박 " + count + "일" : "당일");
}

function tripStatus(trip) {
  if (trip.startDate == null) return '';
  const today = Math.floor((Date.now() + new Date().getTimezoneOffset() * -60000) / 86400000);
  if (today < trip.startDate) return 'D-' + (trip.startDate - today);
  if (today <= (trip.endDate ?? trip.startDate)) return '여행 중 · ' + (today - trip.startDate + 1) + '일차';
  return '';
}

function dayTitle(trip, day) {
  if (day === 0 || trip.startDate == null) return dayLabel(day);
  const date = new Date((trip.startDate + day - 1) * 86400000);
  return dayLabel(day) + ' · ' + (date.getUTCMonth() + 1) + '.' + date.getUTCDate() + ' (' + ['일','월','화','수','목','금','토'][date.getUTCDay()] + ')';
}

function action(name, text, extra = "") {
  return '<button type="button" data-action="' + name + '" ' + extra + '>' + text + '</button>';
}

function menu(items) {
  return '<details class="menu"><summary aria-label="메뉴">⋮</summary><div class="menu-items">' + items + '</div></details>';
}

function row(label, value) {
  return '<div class="data-row"><span>' + label + '</span><strong>' + value + '</strong></div>';
}

function ledgerView(trip, expenses) {
  const gross = expenses.reduce((sum, e) => sum + krw(e.amount, e.rate), 0);
  const refunds = gross - total(expenses);
  const used = Object.entries(categories).filter(([id]) => expenses.some(e => e.category === id));
  const myShare = expense => {
    const people = peopleFor(expense, trip.members.length);
    if (!people.split.includes(0)) return 0;
    const amount = netKrw(expense);
    const first = people.payers[0];
    const ordered = people.split.includes(first) ? [first, ...people.split.filter(i => i !== first)] : people.split;
    const base = Math.floor(amount / ordered.length);
    return base + (ordered.indexOf(0) < amount - base * ordered.length ? 1 : 0);
  };
  const visible = expenses.filter(e => (!categoryFilter || e.category === categoryFilter) && (!myOnly || myShare(e) !== 0));
  const days = unique(visible.map(e => e.day));
  const foreign = unique(expenses.map(e => e.currency));
  let html = '<section class="ledger-list"><div class="cover-hero" ' + coverStyle(trip) + '>' + svgIcon('flight', 'cover-plane') + '<div class="cover-shade"><p>' + escape(period(trip)) + '</p><div class="hero-spacer"></div><small>' + (myOnly ? escape(trip.members[0]) + '(나)가 쓴 돈' : '총 지출') + '</small><strong>' + won(myOnly ? expenses.reduce((sum, e) => sum + myShare(e), 0) : gross) + '</strong>' +
    (refunds && !myOnly ? '<p>면세 환급 −' + won(refunds) + ' → 결산 ' + won(total(expenses)) + '</p>' : '') +
    ((trip.members.length > 1 || foreign.some(code => code !== 'KRW')) && !myOnly ? '<div class="glass-chips">' +
      (trip.members.length > 1 ? '<span class="strong">👥 ' + trip.members.length + '명</span>' : '') +
      foreign.map(code => '<span>' + escape(code) + ' ' + escape(localMoney(expenses.filter(e => e.currency === code).reduce((sum, e) => sum + e.amount, 0), code)) + '</span>').join('') + '</div>' : '') + '</div></div>';
  html += '<div class="filters">' + (trip.members.length > 1 ? action('my-only', '🙋 내 비용만', 'class="' + (myOnly ? 'selected' : '') + '" aria-pressed="' + myOnly + '"') : '') + action('filter', '전체', 'data-filter="" class="' + (!categoryFilter ? 'selected' : '') + '"') +
    used.map(([id, label]) => action('filter', categoryEmoji[id] + ' ' + label, 'data-filter="' + id + '" class="' + (categoryFilter === id ? 'selected' : '') + '"')).join('') + '</div>';
  if (!expenses.length) html += '<section class="surface empty"><h2>아직 기록한 지출이 없어요</h2><p>항공권·숙소처럼 출발 전에 쓴 돈은 여행준비로, 현지 지출은 일차별로 기록하세요.</p></section>';
  else if (!visible.length) html += '<p class="empty">조건에 맞는 지출이 없어요</p>';
  for (const day of days) {
    const list = visible.filter(e => e.day === day);
    html += '<section class="day-group"><div class="day-heading"><div><strong>' + dayTitle(trip, day) + '</strong><small>' + list.length + '건 · ' + won(list.reduce((sum, e) => sum + (myOnly ? myShare(e) : krw(e.amount, e.rate)), 0)) + '</small></div>' +
      action('add-day', '<span class="circle-add">' + svgIcon('add') + '</span>', 'data-day="' + day + '" aria-label="' + dayLabel(day) + ' 지출 추가" class="icon-button"') + '</div>';
    html += list.map(e => {
      const names = peopleFor(e, trip.members.length).payers.map(i => trip.members[i]).join(', ');
      const meta = escape(e.place || payments[e.payment] || '') + (trip.members.length > 1 ? ' · ' + escape(names) + ' 결제' : '');
      return '<button type="button" class="expense-row" data-action="edit-expense" data-id="' + e.id + '"><span class="category-badge" style="--category-color:' + categoryColors[e.category] + '">' + categoryEmoji[e.category] + '</span>' +
        '<span class="expense-name"><strong>' + escape(e.title) + '</strong><small>' + meta + '</small></span><span class="expense-amount"><strong>' +
        escape(localMoney(e.amount, e.currency)) + '</strong>' + (e.currency === 'KRW' ? '' : '<small>' + won(krw(e.amount, e.rate)) + '</small>') +
        (e.refund ? '<small class="refund">환급 −' + escape(localMoney(e.refund, e.currency)) + '</small>' : '') + (myOnly ? '<small>내 몫 ' + won(myShare(e)) + '</small>' : '') + '</span></button>';
    }).join('') + '</section>';
  }
  const categoryTotals = Object.entries(categories).map(([id, name]) => ({ id, name, value: expenses.filter(e => e.category === id).reduce((sum, e) => sum + krw(e.amount, e.rate), 0) }))
    .filter(item => item.value > 0).sort((a, b) => b.value - a.value);
  const transfers = settle(trip, expenses).transfers;
  html += '</section><aside class="side-summary surface"><h2>한눈에 보기</h2><p>왼쪽 목록에서 지출을 누르면 이 자리에서 바로 수정할 수 있어요.</p>' +
    action('new-expense', svgIcon('add') + ' 지출 추가') +
    (categoryTotals.length ? '<h3>카테고리</h3>' + categoryTotals.map(item => '<div class="summary-stat"><span class="category-badge" style="--category-color:' + categoryColors[item.id] + '">' + categoryEmoji[item.id] + '</span><div><div><span>' + item.name + '</span><small>' + (item.value / Math.max(1, gross) * 100).toFixed(1) + '%</small><strong>' + won(item.value) + '</strong></div><div class="bar-track"><div style="width:' + Math.min(100, item.value / Math.max(1, gross) * 100) + '%;background:' + categoryColors[item.id] + '"></div></div></div></div>').join('') : '') +
    (trip.members.length > 1 && transfers.length ? '<h3>1/N 정산</h3>' + transfers.map(t => row(escape(t.from) + ' → ' + escape(t.to), won(t.krw))).join('') : '') + '</aside>';
  return html;
}

function statsView(trip, expenses) {
  if (!expenses.length) return '<section class="empty">지출을 기록하면 통계가 보여요</section>';
  const valueOf = expense => statsRefund ? netKrw(expense) : krw(expense.amount, expense.rate);
  const sum = expenses.reduce((n, expense) => n + valueOf(expense), 0);
  const categoriesUsed = Object.entries(categories).map(([id, name]) => ({
    id, name, value: expenses.filter(expense => expense.category === id).reduce((n, expense) => n + valueOf(expense), 0),
  })).filter(item => item.value > 0).sort((a, b) => b.value - a.value);
  let angle = 0;
  const arcs = categoriesUsed.map(item => {
    const end = angle + item.value / Math.max(1, sum) * 100;
    const part = categoryColors[item.id] + ' ' + angle + '% ' + Math.max(angle, end - .5) + '%, white ' + Math.max(angle, end - .5) + '% ' + end + '%';
    angle = end;
    return part;
  }).join(', ');
  const statBar = (label, value, max, color, detail = '', badge = '') => '<div class="stat-row">' +
    (badge ? '<span class="category-badge" style="--category-color:' + color + '">' + badge + '</span>' : '') +
    '<div class="stat-body"><div class="stat-line"><span>' + label + '</span><span class="stat-detail">' + detail + '</span><strong>' + won(value) + '</strong></div>' +
    '<div class="bar-track"><div style="width:' + Math.max(0, Math.min(100, value / Math.max(1, max) * 100)) + '%;background:' + color + '"></div></div></div></div>';
  const days = unique(expenses.map(e => e.day)).sort((a, b) => a - b).map(day => ({
    day, value: expenses.filter(e => e.day === day).reduce((n, e) => n + valueOf(e), 0),
  }));
  const currencyCodes = unique(expenses.map(e => e.currency));
  const gross = expenses.reduce((n, e) => n + krw(e.amount, e.rate), 0);
  const methods = Object.entries(payments).map(([id, name]) => ({ id, name, value: expenses.filter(e => e.payment === id).reduce((n, e) => n + krw(e.amount, e.rate), 0) })).filter(item => item.value);
  return '<div class="pane-grid stats-grid"><section class="surface"><h2>카테고리별 지출</h2>' +
    (expenses.some(e => e.refund) ? '<div class="filters">' + action('stats-refund', '결제 금액', 'data-refund="false" class="' + (!statsRefund ? 'selected' : '') + '"') + action('stats-refund', '환급 반영', 'data-refund="true" class="' + (statsRefund ? 'selected' : '') + '"') + '</div>' : '') +
    '<div class="donut" style="background:conic-gradient(' + (arcs || '#e5e8eb 0 100%') + ')"><span>' + (statsRefund ? '결산 합계' : '총 지출') + '<strong>' + won(sum) + '</strong></span></div>' +
    categoriesUsed.map(item => statBar(item.name, item.value, sum, categoryColors[item.id], (item.value / Math.max(1, sum) * 100).toFixed(1) + '%', categoryEmoji[item.id])).join('') + '</section>' +
    '<div><section class="surface"><h2>일차별 지출</h2>' + days.map(item => statBar(dayTitle(trip, item.day), item.value, Math.max(...days.map(d => d.value)), 'var(--green)')).join('') + '</section>' +
    '<section class="surface"><h2>통화별 금액</h2>' + currencyCodes.map(code => row(code, escape(localMoney(expenses.filter(e => e.currency === code).reduce((n, e) => n + e.amount, 0), code)))).join('') +
    currencyCodes.map(code => { const refund = expenses.filter(e => e.currency === code).reduce((n, e) => n + (e.refund || 0), 0); return refund ? row(code + ' 면세 환급', '−' + escape(localMoney(refund, code))) : ''; }).join('') +
    '<hr>' + row('총금액 (원화)', won(gross)) + (expenses.some(e => e.refund) ? row('환급 반영 결산', won(total(expenses))) : '') + '</section>' +
    '<section class="surface"><h2>결제수단별</h2>' + methods.map(item => statBar(item.name, item.value, gross, '#ec7855', Math.round(item.value / Math.max(1, gross) * 100) + '%')).join('') + '</section></div></div>';
}

function memberDot(name, index) {
  const colors = ['#0e9f92','#e5734a','#6366f1','#ec4899','#22a06b','#ca8a04','#0ea5e9','#9333ea'];
  return '<span class="member-dot" style="--member-color:' + colors[index % colors.length] + '">' + escape(name.slice(0, 1)) + '</span><strong>' + escape(name) + '</strong>';
}

function settleView(trip, expenses) {
  if (trip.members.length < 2) return '<section class="empty"><span class="empty-icon">🤝</span><h2>동행자를 추가하면 1/N 정산을 할 수 있어요</h2><p>결제한 사람과 나눠 낼 사람을 선택하면 송금액을 계산해 드려요.</p>' + action('edit-trip', '동행자 추가') + '</section>';
  const result = settle(trip, expenses);
  const paidTotal = result.paid.reduce((n, v) => n + v, 0);
  const owedTotal = result.owed.reduce((n, v) => n + v, 0);
  const transfersTotal = result.transfers.reduce((n, t) => n + t.krw, 0);
  const verified = paidTotal === result.sharedTotal && owedTotal === result.sharedTotal &&
    transfersTotal === result.paid.reduce((n, v, i) => n + Math.max(0, v - result.owed[i]), 0);
  const personals = trip.members.map((_, i) => expenses.filter(e => {
    const p = peopleFor(e, trip.members.length);
    return p.payers.length === 1 && p.split.length === 1 && p.payers[0] === i && p.split[0] === i;
  }).reduce((n, e) => n + netKrw(e), 0));
  const transfers = result.transfers.map(t => '<div class="transfer-row"><span>' + memberDot(t.from, trip.members.indexOf(t.from)) + '</span><b>→</b><span>' + memberDot(t.to, trip.members.indexOf(t.to)) + '</span><strong>' + won(t.krw) + '</strong></div>').join('');
  const people = trip.members.map((name, i) => {
    const balance = result.paid[i] - result.owed[i];
    return '<div class="member-item"><div class="settle-member-head"><span>' + memberDot(name + (i === 0 ? '(나)' : ''), i) + '</span><strong class="' + (balance < 0 ? 'outgoing' : '') + '">' +
      (balance > 0 ? '받을 돈 ' + won(balance) : balance < 0 ? '보낼 돈 ' + won(-balance) : '정산 완료') + '</strong></div>' +
      row('함께 쓴 돈 중 결제', won(result.paid[i])) + row('함께 쓴 돈 중 부담', won(result.owed[i])) +
      row('개인 지출', won(personals[i])) + row('총 사용액', won(result.owed[i] + personals[i])) + '</div>';
  }).join('');
  return '<div class="pane-grid settle-grid"><div><section class="cover-hero settlement-hero"><div class="cover-shade"><p>함께 쓴 돈 ' + result.shared.length + '건 · ' + trip.members.length + '명</p><strong>' + won(result.sharedTotal) + '</strong><span class="glass-chips"><span class="strong">송금 ' + result.transfers.length + '번이면 끝</span>' + (verified ? '<span>✓ 검산 완료</span>' : '') + '</span></div></section>' +
    '<section class="surface"><h2>보낼 돈</h2>' + (transfers || '<p>정산할 금액이 없어요 🎉</p>') +
    '<p class="verified">' + (verified ? '✓ 검산 완료 · 보낼 돈 합계 ' + won(transfersTotal) + ' = 받을 돈 합계, 부담액 합계 = 함께 쓴 돈' : '⚠ 검산 불일치') + '</p>' +
    action('share-settlement', '정산 결과 보내기 (카카오톡 등)', verified ? 'class="settle-share"' : 'class="settle-share" disabled') +
    '<p class="settle-note">지출마다 결산 원화(환급 반영)를 나눠 낼 사람 수로 나누고, 나누어떨어지지 않는 몇 원은 결제자부터 1원씩 더 부담해요. 외화는 기록한 환율로 원화로 바꿔 계산해요.</p></section></div>' +
    '<div><section class="surface"><h2>사람별 내역</h2>' + people + '</section>' + action('edit-trip', '동행자 편집', 'class="ghost"') + '</div></div>';
}

function calcResult() {
  const rate = Number(calcRate) / unit(calcCode);
  const value = Number(calcAmount);
  return !calcAmount || !Number.isFinite(value) || !rate ? '금액을 입력하세요' :
    calcToKrw ? won(Math.round(value * rate)) : localMoney(value / rate, calcCode);
}

function calcSteps(code, rate) {
  const perUnit = Number(rate) / unit(code);
  const steps = unit(code) >= 100 && perUnit < 1 ? [10000, 50000, 100000, 500000, 1000000] :
    unit(code) >= 100 ? [100, 500, 1000, 5000, 10000] : perUnit < 100 ? [10, 50, 100, 500, 1000] : [1, 5, 10, 50, 100];
  return steps.map(value => row(localMoney(value, code), won(Math.round(value * perUnit)))).join('');
}

function calcView(trip) {
  const available = unique([...(trip.currencies || []).filter(c => c !== 'KRW'), calcCode]);
  const originalRate = quoteRate(trip.rates?.[calcCode] ?? rates[calcCode] ?? 1, calcCode);
  return '<div class="pane-grid calc-grid"><div><section class="surface"><h2>환율 계산기</h2><div class="calc-currencies">' +
    available.map(code => action('calc-code', escape(code), 'data-code="' + escape(code) + '" class="' + (code === calcCode ? 'selected' : '') + '"')).join('') +
    '<select id="calc-other" aria-label="다른 통화"><option value="">다른 통화</option>' + Object.keys(rates).filter(code => code !== 'KRW' && !available.includes(code)).map(code => option(code, code + ' ' + (currencySymbols[code] || ''), '')).join('') + '</select></div>' +
    '<input id="calc-amount" inputmode="decimal" aria-label="' + (calcToKrw ? calcCode : '원화') + ' 금액" placeholder="' + (calcToKrw ? (currencyNames[calcCode] || calcCode) : '원화') + ' 금액" value="' + escape(calcAmount) + '">' +
    '<div class="calc-result"><strong id="calc-result">' + calcResult() + '</strong>' + action('calc-flip', '⇄ 바꾸기', 'class="calc-flip"') + '</div></section>' +
    '<section class="surface"><h2>빠른 환산표</h2><div id="calc-steps">' + calcSteps(calcCode, calcRate) + '</div></section></div>' +
    '<div><section class="surface"><h2>적용 환율</h2><div class="calc-rate-row"><span>' + unit(calcCode) + ' ' + calcCode + ' =</span><label><input id="calc-rate" type="number" step="any" min="0" value="' + escape(calcRate) + '"><span>원</span></label></div>' +
    '<p>여행 환율: ' + unit(calcCode) + ' ' + calcCode + ' = ' + escape(currencyFormat.format(originalRate)) + '원</p>' +
    action('calc-save', '여행 환율로 저장', 'class="ghost"') + '</section><section class="surface"><h2>최신 환율</h2><p>인터넷에서 오늘의 기준 환율을 받아와요(open.er-api.com). 카드사·환전소 환율과는 조금 다를 수 있어요.</p>' + action('calc-latest', '최신 환율 불러오기') +
    (latestRates ? '<div class="latest-rates">' + unique([calcCode, ...available]).map(code => latestRates[code] ? row(code, currencyFormat.format(quoteRate(latestRates[code], code)) + '원 / ' + unit(code) + ' ' + code) : '').join('') +
    action('calc-apply-latest', '이 여행의 기본 환율로 적용', 'class="ghost"') + '</div>' : '') + '</section></div></div>';
}

function render() {
  if (!data) return;
  const trip = selectedTrip();
  document.body.classList.toggle('trip-view', Boolean(trip));
  if (!trip) {
    const grandTotal = total(data.expenses);
    app.innerHTML = '<header class="native-top"><span class="home-brand">트립북</span>' + menu(
      action('account', '클라우드 백업') +
      (data.trips.length > 1 ? action('reorder', '여행 순서 조정') : '') +
      action('import', 'CSV로 여행 가져오기') +
      (window.TripBookOpenNative ? action('open-native', '기존 Android 화면 열기') : '')) + '</header>' +
      '<div class="home-title"><h1>내 여행</h1>' +
      (data.trips.length ? '<p>여행 ' + data.trips.length + '개 · 지출 ' + data.expenses.length + '건 · 총 ' + won(grandTotal) + '</p>' : '') + '</div>' +
      (data.trips.length ? '<div class="trips">' + data.trips.map((item, index) => {
        const expenses = expensesFor(item);
        return '<article class="trip-card" ' + coverStyle(item) + '><button class="trip-open" type="button" data-action="open" data-id="' + item.id + '" aria-label="' + escape(item.name) + ' 열기">' + svgIcon('flight', 'cover-plane') +
          (tripStatus(item) ? '<span class="trip-status glass-chips"><span>' + escape(tripStatus(item)) + '</span></span>' : '') +
          '<span class="card-content"><strong>' + escape(item.name) + '</strong><small>' + escape(period(item)) + '</small><span class="card-bottom"><span class="glass-chips"><span>' + expenses.length + '건</span>' +
          (item.members.length > 1 ? '<span>' + item.members.length + '명</span>' : '') +
          item.currencies.filter(code => code !== 'KRW').slice(0, 2).map(code => '<span>' + escape(code) + '</span>').join('') + '</span><b>' + won(total(expenses)) + '</b></span></span></button>' +
          '<div class="card-menu">' + menu(action('home-edit', '여행 정보·사진 수정', 'data-id="' + item.id + '"') + action('home-delete', '삭제', 'data-id="' + item.id + '" class="danger-text"')) + '</div>' +
          (reordering ? '<div class="order-controls">' + action('up', '↑ 위로', 'data-id="' + item.id + '"' + (index === 0 ? ' disabled' : '')) +
          action('down', '↓ 아래로', 'data-id="' + item.id + '"' + (index === data.trips.length - 1 ? ' disabled' : '')) + '</div>' : '') + '</article>';
      }).join('') + '</div>' : '<section class="empty home-empty"><span class="empty-icon">🧳</span><h2>첫 여행 가계부를 만들어 보세요</h2><p>일차별로 지출을 기록하고, 환율·카테고리 통계·1/N 정산까지 한 번에 확인할 수 있어요.</p>' +
        action('new-trip', '새 여행 만들기') + action('import', 'CSV 가져오기', 'class="ghost"') + '</section>') +
      (reordering ? '<div class="order-done">' + action('reorder', '순서 조정 완료', 'class="ghost"') + '</div>' : '') +
      action('new-trip', svgIcon('add') + ' 새 여행', 'class="fab"');
    return;
  }
  const expenses = expensesFor(trip);
  const name = escape(trip.name);
  app.innerHTML = '<header class="native-top trip-top">' + action('home', svgIcon('back'), 'class="icon-button" aria-label="여행 목록"') +
    '<h1>' + name + (activeTab === 'ledger' ? '' : ' · ' + tabs.find(t => t[0] === activeTab)[2]) + '</h1>' +
    action('edit-trip', svgIcon('tune'), 'class="icon-button" aria-label="여행 정보·동행자"') +
    menu(action('share', '읽기 전용 초대 링크') + action('export', 'CSV로 내보내기') + action('import', 'CSV 가져오기') + action('account', '클라우드') +
      (window.TripBookOpenNative ? action('open-native', '기존 Android 화면 열기') : '')) + '</header>' +
    '<div class="trip-layout"><nav class="trip-nav" aria-label="여행 메뉴">' +
    action('new-expense', svgIcon('add'), 'class="rail-add" aria-label="지출 추가"') +
    tabs.map(([key, icon, label]) => action('tab', '<span aria-hidden="true">' + svgIcon(icon) + '</span><span>' + label + '</span>', 'data-tab="' + key + '" class="' + (activeTab === key ? 'active' : '') + '" aria-current="' + (activeTab === key ? 'page' : 'false') + '"')).join('') +
    '</nav><div class="trip-content">' +
    (activeTab === 'ledger' ? ledgerView(trip, expenses) : activeTab === 'stats' ? statsView(trip, expenses) : activeTab === 'settle' ? settleView(trip, expenses) : calcView(trip)) +
    '</div></div>' + (activeTab === 'ledger' ? action('new-expense', svgIcon('add') + ' 지출 추가', 'class="fab"') : '');
}

function show(title, content, primary, submit, extra = "", mode = "normal") {
  dialog.dataset.mode = mode;
  form.className = mode === "trip" ? "trip-editor" : mode === "expense" ? "expense-editor" : "";
  if (mode === "trip") {
    form.innerHTML = '<header class="editor-top"><button type="button" class="icon-button" data-close aria-label="닫기">×</button><h2>' +
      title + '</h2><button type="submit">' + primary + '</button></header><div class="editor-scroll">' + content +
      '<p class="form-status" role="status"></p>' + extra + '</div>';
  } else {
    form.innerHTML = `<h2>${title}</h2>${content}<p class="form-status" role="status"></p>
      <div class="actions">${primary ? `<button type="submit">${primary}</button>` : ""}${extra}<button type="button" class="ghost" data-close>닫기</button></div>`;
  }
  form.querySelector("[data-close]").onclick = () => dialog.close();
  form.onsubmit = async event => {
    event.preventDefault();
    const button = event.submitter;
    if (button) button.disabled = true;
    try {
      await submit(new FormData(form));
    } catch (error) {
      form.querySelector(".form-status").textContent = error.message;
    } finally {
      if (button) button.disabled = false;
    }
  };
  if (!dialog.open) dialog.showModal();
}

const currencySymbols = { KRW: "₩", JPY: "¥", USD: "$", EUR: "€", CNY: "¥", TWD: "NT$", HKD: "HK$", THB: "฿", VND: "₫", PHP: "₱", SGD: "S$", MYR: "RM", IDR: "Rp", GBP: "£", CHF: "CHF", AUD: "A$", NZD: "NZ$", CAD: "C$" };
const currencyNames = { JPY: "일본 엔", USD: "미국 달러", EUR: "유로", CNY: "중국 위안", TWD: "대만 달러", HKD: "홍콩 달러", THB: "태국 바트", VND: "베트남 동", GBP: "영국 파운드" };
const quoteRate = (value, code) => Number((value * unit(code)).toPrecision(12));

async function resizeCover(file) {
  if (!file.type.startsWith("image/")) throw new Error("사진 파일을 선택해 주세요.");
  const bitmap = await createImageBitmap(file);
  const scale = Math.min(1, 1280 / Math.max(bitmap.width, bitmap.height));
  const canvas = document.createElement("canvas");
  canvas.width = Math.max(1, Math.round(bitmap.width * scale));
  canvas.height = Math.max(1, Math.round(bitmap.height * scale));
  canvas.getContext("2d").drawImage(bitmap, 0, 0, canvas.width, canvas.height);
  bitmap.close();
  return canvas.toDataURL("image/jpeg", .8);
}

function editTrip(trip) {
  const selectedCurrencies = trip?.currencies?.length ? trip.currencies : ["JPY", "KRW"];
  const members = trip?.members?.length ? trip.members : ["나"];
  let chosenCover = covers.get(trip?.id) || null;
  const title = trip ? "여행 정보" : "새 여행";
  const rateLine = code => '<label class="rate-row" data-rate="' + code + '"' +
    (selectedCurrencies.includes(code) ? '' : ' style="display:none"') + '><span>' + unit(code) + ' ' + code + ' =</span>' +
    '<input type="number" step="any" min="0.00000001" name="rate-' + code + '" value="' +
    escape(quoteRate(trip?.rates?.[code] ?? rates[code] ?? 1, code)) + '"><span>원</span></label>';
  const memberLine = (name, index) => '<div class="member-row" data-original="' + index + '">' +
    '<label>' + (index === 0 ? '나' : '동행자 ' + index) + '<input name="member" maxlength="80" value="' + escape(name) + '" required></label>' +
    (index === 0 ? '' : '<button type="button" class="icon-button remove-member" aria-label="동행자 삭제">×</button>') + '</div>';
  const content = '<section class="editor-section"><label class="name-field">여행 이름<input name="name" maxlength="120" placeholder="예: 삿포로 3박 4일" value="' + escape(trip?.name) + '" required></label></section>' +
    '<section class="editor-section"><h3>대표 사진</h3><button type="button" class="cover-picker" id="pick-cover">📷 ' +
    (chosenCover ? '사진 바꾸기' : '사진 고르기') + '</button><input type="file" accept="image/*" id="cover-file" hidden>' +
    '<button type="button" class="text-action" id="remove-cover"' + (chosenCover ? '' : ' hidden') + '>사진 없애기</button></section>' +
    '<section class="editor-section"><h3>여행 기간</h3><div class="form-pair"><label>출발일<input type="date" name="start" value="' + dateInput(trip?.startDate) +
    '"></label><label>종료일<input type="date" name="end" value="' + dateInput(trip?.endDate) +
    '"></label></div><p>기간을 정하면 일차마다 날짜가 표시돼요. 출발 전 지출은 여행준비로 기록하세요.</p></section>' +
    '<section class="editor-section"><h3>사용 통화</h3><div class="currency-chips">' +
    Object.keys(rates).map(code => '<label class="currency-chip"><input type="checkbox" name="currency" value="' + code +
      '"' + (selectedCurrencies.includes(code) ? ' checked' : '') + (code === 'KRW' ? ' disabled' : '') +
      '><span>' + code + ' ' + (currencySymbols[code] || '') + '</span></label>').join('') +
    '</div></section><section class="editor-section"><h3>환율 (지출 입력 시 기본값)</h3><div class="rate-list">' +
    Object.keys(rates).filter(code => code !== 'KRW').map(rateLine).join('') + '</div></section>' +
    '<section class="editor-section"><h3>동행자 (1/N 정산)</h3><div id="member-list">' +
    members.map(memberLine).join('') + '</div><div class="member-add"><input id="new-member" maxlength="80" placeholder="동행자 이름">' +
    '<button type="button" id="add-member" class="text-action">추가</button></div>' +
    '<p>결제한 지출이 있는 동행자는 지울 수 없어요. 지우면 그 사람이 나눠 내던 몫은 남은 사람끼리 다시 나눠요.</p></section>';
  show(title, content, "저장", async fields => {
    const name = String(fields.get("name") || "").trim();
    const startDate = epochDay(fields.get("start"));
    const endDate = epochDay(fields.get("end")) ?? startDate;
    if (!name || (startDate != null && endDate != null && endDate < startDate)) throw new Error("여행 이름과 기간을 확인해 주세요.");
    const rows = [...form.querySelectorAll(".member-row")];
    const nextMembers = rows.map(row => row.querySelector("input").value.trim());
    if (nextMembers.some(value => !value) || unique(nextMembers).length !== nextMembers.length) throw new Error("동행자 이름을 확인해 주세요.");
    const remap = new Map(rows.map((row, i) => [row.dataset.original, i])
      .filter(([old]) => old !== "").map(([old, i]) => [Number(old), i]));
    const addedMember = rows.some(row => row.dataset.original === "");
    const selected = [...form.querySelectorAll('input[name="currency"]:checked')].map(input => input.value).filter(code => code !== "KRW");
    const nextRates = {};
    for (const code of selected) {
      const quoted = Number(fields.get("rate-" + code));
      if (!Number.isFinite(quoted) || quoted <= 0) throw new Error(code + " 환율을 확인해 주세요.");
      nextRates[code] = quoted / unit(code);
    }
    const saved = { ...(trip ?? { id: newId(), createdAt: Date.now() }), name, startDate, endDate,
      members: nextMembers, currencies: [...selected, "KRW"], rates: nextRates };
    await save(current => {
      const expenses = current.expenses.map(expense => {
        if (!trip || expense.tripId !== trip.id) return expense;
        const payers = peopleFor(expense, trip.members.length).payers;
        if (payers.some(i => !remap.has(i))) throw new Error("결제 내역이 있는 동행자는 지울 수 없어요.");
        return { ...expense, paidBy: remap.get(expense.paidBy),
          coPayers: (expense.coPayers || []).map(i => remap.get(i)),
          participants: expense.shared && !(expense.participants || []).length && addedMember ?
            trip.members.map((_, i) => remap.get(i)).filter(i => i != null) :
            (expense.participants || []).map(i => remap.get(i)).filter(i => i != null) };
      });
      return { ...current, trips: trip ? current.trips.map(item => item.id === saved.id ? saved : item) : [saved, ...current.trips], expenses };
    });
    await writeCover(saved.id, chosenCover);
    if (chosenCover) covers.set(saved.id, chosenCover); else covers.delete(saved.id);
    dialog.close();
    location.hash = 'trip=' + saved.id;
    render();
  }, trip ? '<button type="button" class="danger" id="delete">여행 삭제</button>' : "", "trip");
  const preview = form.querySelector("#pick-cover");
  const paintCover = () => {
    if (chosenCover) preview.style.background = 'linear-gradient(#0004,#0006),url(' + chosenCover + ') center / cover';
    else {
      const colors = coverColors[0];
      preview.style.background = 'linear-gradient(125deg,' + colors.join(",") + ')';
    }
    preview.textContent = chosenCover ? "📷 사진 바꾸기" : "📷 사진 고르기";
    form.querySelector("#remove-cover").hidden = !chosenCover;
  };
  paintCover();
  preview.onclick = () => form.querySelector("#cover-file").click();
  form.querySelector("#cover-file").onchange = async event => {
    const file = event.target.files[0];
    if (!file) return;
    try { chosenCover = await resizeCover(file); paintCover(); }
    catch (error) { form.querySelector(".form-status").textContent = error.message; }
  };
  form.querySelector("#remove-cover").onclick = () => { chosenCover = null; paintCover(); };
  form.querySelectorAll('input[name="currency"]').forEach(input => {
    input.onchange = () => {
      const line = form.querySelector('[data-rate="' + input.value + '"]');
      if (line) line.style.display = input.checked ? "" : "none";
    };
  });
  form.querySelector("#add-member").onclick = () => {
    const input = form.querySelector("#new-member");
    const value = input.value.trim();
    if (!value) return;
    form.querySelector("#member-list").insertAdjacentHTML("beforeend", memberLine(value, ""));
    input.value = "";
  };
  form.querySelector("#member-list").onclick = event => {
    const button = event.target.closest(".remove-member");
    if (!button) return;
    const row = button.closest(".member-row");
    const index = Number(row.dataset.original);
    if (trip && row.dataset.original !== "" && data.expenses.some(e => e.tripId === trip.id &&
      peopleFor(e, trip.members.length).payers.includes(index))) {
      form.querySelector(".form-status").textContent = "결제 내역이 있는 동행자는 지울 수 없어요.";
      return;
    }
    row.remove();
  };
  if (trip) form.querySelector("#delete").onclick = async () => {
    if (!confirm("이 여행과 모든 지출을 삭제할까요?")) return;
    try {
      if (data.uid) {
        const connection = await cloud();
        if (connection.auth.currentUser?.uid !== data.uid) throw new Error("연결된 계정으로 다시 로그인해 주세요.");
        await updateShare(connection, data.uid, trip, [], true);
      }
      await save(current => ({ ...current, trips: current.trips.filter(t => t.id !== trip.id), expenses: current.expenses.filter(e => e.tripId !== trip.id) }));
      await writeCover(trip.id, null);
      covers.delete(trip.id);
      dialog.close();
      location.hash = "";
    } catch (error) { form.querySelector(".form-status").textContent = error.message; }
  };
}

function editExpense(trip, expense, day) {
  const all = trip.members.map((_, i) => i);
  const people = expense ? peopleFor(expense, all.length) : { payers: [0], split: all };
  const initialCode = expense?.currency || trip.currencies?.[0] || "KRW";
  const today = new Date();
  const todayDay = epochDay(dateInput(Math.floor((Date.now() - today.getTimezoneOffset() * 60000) / 86400000)));
  const defaultDay = day ?? (trip.startDate != null && todayDay >= trip.startDate && todayDay <= (trip.endDate ?? trip.startDate)
    ? todayDay - trip.startDate + 1 : expensesFor(trip).at(-1)?.day ?? (trip.startDate != null && todayDay < trip.startDate ? 0 : 1));
  const state = {
    code: initialCode, amount: String(Math.abs(expense?.amount ?? "")),
    refundKind: Number(expense?.amount) < 0, rate: String(quoteRate(expense?.rate ?? trip.rates?.[initialCode] ?? rates[initialCode] ?? 1, initialCode)),
    category: expense?.category || "FOOD", day: expense?.day ?? defaultDay, payment: expense?.payment || "CARD",
    payers: [...people.payers], split: [...people.split], keypad: !expense, more: Boolean(expense?.place || expense?.refund || expense?.memo), peopleExpanded: all.length < 5,
  };
  const days = Math.max(1, (trip.endDate ?? trip.startDate ?? 0) - (trip.startDate ?? 0) + 1, ...expensesFor(trip).map(e => e.day), state.day) + 1;
  const currencies = unique([...(trip.currencies || []), ...Object.keys(rates)]);
  const section = (label, body) => '<section class="expense-section"><h3>' + label + '</h3>' + body + '</section>';
  const chip = (group, key, label, selected) => '<button type="button" data-choice="' + group + '" data-value="' + key + '" class="' + (selected ? 'selected' : '') + '">' + label + '</button>';
  const personRow = (name, i) => '<div class="person-row"><span class="person-avatar" style="--person:' + ['#0fa394','#ee8a47','#617bd7','#a66ab9','#db6583'][i % 5] + '">' + escape(name[0]) + '</span><span class="person-info"><strong>' + escape(name) + (i === 0 ? ' (나)' : '') + '</strong><small></small></span><label><input type="checkbox" aria-label="' + escape(name) + ' 결제" data-person="payer" value="' + i + '"' + (state.payers.includes(i) ? ' checked' : '') + '></label><label><input type="checkbox" aria-label="' + escape(name) + ' 함께" data-person="split" value="' + i + '"' + (state.split.includes(i) ? ' checked' : '') + '></label></div>';
  const peopleRows = () => trip.members.map(personRow).join('');
  dialog.dataset.mode = "expense";
  form.className = expense ? "expense-editor editing" : "expense-editor";
  form.innerHTML = '<header class="expense-top"><button type="button" class="icon-button" data-close aria-label="닫기">×</button><h2>' + (expense ? '지출 수정' : '지출 추가') + '</h2><div class="kind-toggle">' + chip('kind', 'expense', '지출', !state.refundKind) + chip('kind', 'refund', '환불', state.refundKind) + '</div>' + (expense ? '<button type="button" class="icon-button danger-text" id="delete" aria-label="삭제">' + svgIcon('trash') + '</button>' : '') + '</header>' +
    '<div class="expense-scroll"><section class="amount-hero"><select name="currency" aria-label="통화">' + currencies.map(c => option(c, c + ' ' + (currencySymbols[c] || ''), state.code)).join('') + '</select><button type="button" id="open-keypad" class="amount-display"></button><span class="amount-krw"></span><label class="rate-chip"><span class="rate-unit">' + unit(state.code) + ' ' + state.code + ' =</span><input name="rate" inputmode="decimal" type="number" min="0.00000001" step="any" value="' + escape(state.rate) + '"><span>원 ✎</span></label></section>' +
    '<input class="expense-title" name="title" maxlength="180" placeholder="어디에 쓰셨나요?  예: 이치란 라멘" value="' + escape(expense?.title) + '">' +
    section('카테고리', '<div class="category-choices">' + Object.entries(categories).map(([id, name]) => '<button type="button" data-choice="category" data-value="' + id + '" style="--category-color:' + categoryColors[id] + '" class="' + (id === state.category ? 'selected' : '') + '"><span>' + categoryEmoji[id] + '</span>' + name + '</button>').join('') + '</div>') +
    section('언제', '<div class="day-choices">' + Array.from({length: days + 1}, (_, d) => chip('day', d, dayLabel(d) + (d === 0 ? '<small>출발 전</small>' : trip.startDate != null ? '<small>' + dateInput(trip.startDate + d - 1).slice(5).replace('-', '.') + '</small>' : ''), d === state.day)).join('') + '</div>') +
    section('결제수단', '<div class="payment-choices">' + Object.entries(payments).map(([id, name]) => chip('payment', id, name, id === state.payment)).join('') + '</div>') +
    section('함께한 사람', '<div class="people-card">' + (all.length > 1 ? '<button type="button" class="people-summary" id="people-summary"' + (all.length < 5 ? ' disabled' : '') + '></button>' : '') + '<div class="people-details"' + (state.peopleExpanded ? '' : ' hidden') + '><div class="people-head"><span></span><span>결제</span><button type="button" id="all-split">함께</button></div><div class="people-list">' + peopleRows() + '</div><button type="button" class="text-action" id="add-expense-member">+ 동행자 추가</button></div></div><p class="people-hint">' + (all.length === 1 ? '동행자를 추가하면 함께 쓴 돈을 1/N 정산할 수 있어요.' : "'함께'를 누르면 전원 ↔ 결제자만으로 바꿀 수 있어요.") + '</p>') +
    '<details class="expense-more"' + (state.more ? ' open' : '') + '><summary>장소 · 면세 환급 · 메모</summary><label>장소<input name="place" value="' + escape(expense?.place) + '"></label><div class="refund-panel"><strong>면세 환급 (택스리펀)</strong><label>환급받은 금액<input name="refund" type="number" min="0" step="any" value="' + escape(expense?.refund ?? 0) + '"></label><details class="refund-calc"><summary>세율로 계산</summary><div class="form-pair"><label>세율 %<input id="tax-rate" type="number" min="0" step="any" value="' + escape(localStorage.getItem('refund.tax.' + state.code) || (state.code === 'JPY' ? '10' : '20')) + '"></label><label>환급 수수료율 %<input id="tax-fee" type="number" min="0" step="any" value="' + escape(localStorage.getItem('refund.fee') || '0') + '"></label></div><label class="tax-included"><input id="tax-included" type="checkbox"' + (localStorage.getItem('refund.included') !== 'false' ? ' checked' : '') + '> 가격에 세금 포함</label><p id="tax-result"></p><button type="button" id="apply-refund" class="secondary">환급액에 넣기</button></details></div><label>메모<textarea name="memo" rows="2">' + escape(expense?.memo) + '</textarea></label></details><p class="form-status" role="status"></p></div>' +
    '<footer class="expense-footer"><div class="keypad"' + (state.keypad ? '' : ' hidden') + '>' + ['1','2','3','⌫','4','5','6','AC','7','8','9','완료','00','0','.'].map(key => '<button type="button" data-key="' + key + '">' + key + '</button>').join('') + '</div><div class="expense-actions"' + (state.keypad ? ' hidden' : '') + '>' + (expense ? '' : '<button type="button" class="ghost" id="save-more">저장 후 계속</button>') + '<button type="submit">' + (expense ? '수정 완료' : '저장') + '</button></div></footer>';
  const update = () => {
    form.querySelector('.amount-display').textContent = (state.refundKind ? '−' : '') + (currencySymbols[state.code] || state.code) + ' ' + (state.amount ? currencyFormat.format(Number(state.amount)) : '0');
    form.querySelector('.amount-display').classList.toggle('empty-amount', !state.amount);
    form.querySelector('.amount-krw').textContent = state.code === 'KRW' ? '' : '≈ ' + won(Math.round(Number(state.amount || 0) * Number(state.rate) / unit(state.code)));
    form.querySelector('.rate-chip').hidden = state.code === 'KRW';
    form.querySelector('.refund-panel').hidden = state.refundKind;
    form.querySelector('.keypad').hidden = !state.keypad;
    form.querySelector('.expense-actions').hidden = state.keypad;
    form.querySelector('.people-details').hidden = !state.peopleExpanded;
    const value = Number(state.amount || 0);
    const rate = Number(state.rate) / unit(state.code);
    let net = 0;
    if (Number.isFinite(value) && Number.isFinite(rate) && rate > 0) {
      try { net = krw(value * (state.refundKind ? -1 : 1), rate) - (state.refundKind ? 0 : krw(Number(form.elements.refund.value || 0), rate)); }
      catch { net = 0; }
    }
    const allocate = order => {
      const amounts = all.map(() => 0);
      if (!order.length) return amounts;
      const base = Math.floor(net / order.length);
      order.forEach((i, position) => { amounts[i] = base + (position < net - base * order.length ? 1 : 0); });
      return amounts;
    };
    const paid = allocate(state.payers);
    const order = state.split.includes(state.payers[0]) ? [state.payers[0], ...state.split.filter(i => i !== state.payers[0])] : state.split;
    const shares = allocate(order);
    form.querySelectorAll('.person-row').forEach((row, i) => {
      const details = [];
      if (state.payers.length > 1 && state.payers.includes(i) && value) details.push('결제 ' + won(paid[i]));
      if (all.length > 1 && state.split.includes(i) && value) details.push('부담 ' + won(shares[i]));
      row.querySelector('.person-info small').textContent = details.join(' · ');
    });
    const summary = form.querySelector('#people-summary');
    if (summary) {
      const payersText = state.payers.length <= 2 ? state.payers.map(i => trip.members[i]).join(', ') : trip.members[state.payers[0]] + ' 외 ' + (state.payers.length - 1) + '명';
      const splitAmounts = state.split.map(i => shares[i]);
      const perHead = splitAmounts.length > 1 && value ? '<small>1인 ' + won(Math.min(...splitAmounts)) + (Math.min(...splitAmounts) === Math.max(...splitAmounts) ? '' : '~' + won(Math.max(...splitAmounts))) + '</small>' : '';
      summary.innerHTML = '<span class="avatar-stack">' + state.split.slice(0, 4).map(i => '<i style="--person:' + ['#0e9f92','#e5734a','#6366f1','#ec4899'][i % 4] + '">' + escape(trip.members[i][0]) + '</i>').join('') + (state.split.length > 4 ? '<i>+' + (state.split.length - 4) + '</i>' : '') + '</span><span><strong>' + escape(payersText) + ' 결제 · ' + (state.split.length === all.length ? '전원 ' : '') + state.split.length + '명 함께</strong>' + perHead + '</span>' + (all.length >= 5 ? '<b>' + (state.peopleExpanded ? '⌃' : '⌄') + '</b>' : '');
    }
    form.querySelectorAll('[data-choice]').forEach(button => {
      const group = button.dataset.choice;
      button.classList.toggle('selected', group === 'kind' ? (button.dataset.value === 'refund') === state.refundKind : String(state[group]) === button.dataset.value);
    });
  };
  form.querySelector('[data-close]').onclick = () => dialog.close();
  form.querySelector('#open-keypad').onclick = () => { state.keypad = true; update(); };
  form.querySelector('[name="currency"]').onchange = event => {
    state.code = event.target.value;
    state.rate = String(quoteRate(trip.rates?.[state.code] ?? rates[state.code] ?? 1, state.code));
    form.elements.rate.value = state.rate;
    form.querySelector('.rate-unit').textContent = unit(state.code) + ' ' + state.code + ' =';
    update();
  };
  form.elements.rate.oninput = event => { state.rate = event.target.value; update(); };
  form.querySelector('.expense-scroll').addEventListener('focusin', event => {
    if (event.target.matches('input:not([name="currency"]), textarea')) { state.keypad = false; update(); }
  });
  form.querySelectorAll('[data-choice]').forEach(button => button.onclick = () => {
    const { choice, value } = button.dataset;
    if (choice === 'kind') state.refundKind = value === 'refund';
    else state[choice] = choice === 'day' ? Number(value) : value;
    update();
  });
  form.querySelectorAll('[data-key]').forEach(button => button.onclick = () => {
    const key = button.dataset.key;
    if (key === '완료') state.keypad = false;
    else if (key === 'AC') state.amount = '';
    else if (key === '⌫') state.amount = state.amount.slice(0, -1);
    else if (key === '.') { if (!state.amount.includes('.') && state.code !== 'KRW' && !['JPY','VND','IDR'].includes(state.code)) state.amount = (state.amount || '0') + '.'; }
    else {
      const next = state.amount === '0' ? key.replace(/^0+/, '') || '0' : state.amount + key;
      const [integer, fraction = ''] = next.split('.');
      if (integer.length <= 12 && fraction.length <= 2) state.amount = next;
    }
    update();
  });
  form.querySelector('.people-list').onchange = event => {
    const input = event.target;
    if (!input.matches('[data-person]')) return;
    const values = [...form.querySelectorAll('[data-person="' + input.dataset.person + '"]:checked')].map(item => Number(item.value));
    if (!values.length) { input.checked = true; return; }
    state[input.dataset.person === 'payer' ? 'payers' : 'split'] = values;
    update();
  };
  form.querySelector('#all-split').onclick = () => {
    state.split = state.split.length === all.length ? [...state.payers] : [...all];
    form.querySelectorAll('[data-person="split"]').forEach(input => { input.checked = state.split.includes(Number(input.value)); });
    update();
  };
  if (all.length >= 5) form.querySelector('#people-summary').onclick = () => { state.peopleExpanded = !state.peopleExpanded; update(); };
  form.querySelector('#add-expense-member').onclick = () => {
    const button = form.querySelector('#add-expense-member');
    button.insertAdjacentHTML('afterend', '<div class="expense-member-add"><input id="expense-member-name" maxlength="80" placeholder="동행자 이름" aria-label="동행자 이름"><button type="button" id="save-expense-member">추가</button><button type="button" class="ghost" id="cancel-expense-member">취소</button></div>');
    button.hidden = true;
    const editor = form.querySelector('.expense-member-add');
    editor.querySelector('#cancel-expense-member').onclick = () => { editor.remove(); button.hidden = false; };
    editor.querySelector('#expense-member-name').onkeydown = event => {
      if (event.key === 'Enter') { event.preventDefault(); editor.querySelector('#save-expense-member').click(); }
    };
    editor.querySelector('#save-expense-member').onclick = async () => {
      const name = editor.querySelector('#expense-member-name').value.trim();
      if (!name || trip.members.includes(name)) { form.querySelector('.form-status').textContent = '동행자 이름을 확인해 주세요.'; return; }
      const index = trip.members.length;
      try {
        await save(current => ({ ...current,
          trips: current.trips.map(item => item.id === trip.id ? { ...item, members: [...item.members, name] } : item),
          expenses: current.expenses.map(item => item.tripId === trip.id && item.shared && !(item.participants || []).length
            ? { ...item, participants: trip.members.map((_, i) => i) } : item),
        }));
        trip = selectedTrip();
        all.push(index);
        state.split.push(index);
        form.querySelector('.people-list').insertAdjacentHTML('beforeend', personRow(name, index));
        editor.remove();
        button.hidden = false;
        form.querySelector('.form-status').textContent = '';
        update();
      } catch (error) { form.querySelector('.form-status').textContent = error.message; }
    };
    editor.querySelector('#expense-member-name').focus();
  };
  const taxEstimate = () => {
    const amount = Number(state.amount);
    const taxRate = Number(form.querySelector('#tax-rate').value);
    const feeRate = Number(form.querySelector('#tax-fee').value);
    if (!amount || taxRate < 0 || feeRate < 0 || !Number.isFinite(taxRate) || !Number.isFinite(feeRate)) return null;
    const precision = ['KRW', 'JPY', 'VND', 'IDR'].includes(state.code) ? 1 : 100;
    const tax = Math.floor((form.querySelector('#tax-included').checked ? amount * taxRate / (100 + taxRate) : amount * taxRate / 100) * precision) / precision;
    const fee = Math.ceil(amount * feeRate / 100 * precision) / precision;
    return { tax, fee, refund: Math.max(0, Math.round((tax - fee) * precision) / precision) };
  };
  const paintTax = () => {
    const estimate = taxEstimate();
    form.querySelector('#tax-result').textContent = estimate ? '세금 ' + currencyFormat.format(estimate.tax) + ' − 수수료 ' + currencyFormat.format(estimate.fee) + ' = 예상 환급 ' + currencyFormat.format(estimate.refund) + ' ' + state.code : '금액과 세율을 입력해 주세요.';
  };
  for (const selector of ['#tax-rate', '#tax-fee', '#tax-included']) form.querySelector(selector).addEventListener('input', paintTax);
  form.querySelector('#apply-refund').onclick = () => {
    const estimate = taxEstimate();
    if (!estimate) return;
    form.elements.refund.value = estimate.refund;
    localStorage.setItem('refund.tax.' + state.code, form.querySelector('#tax-rate').value);
    localStorage.setItem('refund.fee', form.querySelector('#tax-fee').value);
    localStorage.setItem('refund.included', String(form.querySelector('#tax-included').checked));
    toast('예상 환급액을 입력했어요.');
  };
  form.querySelector('[name="currency"]').addEventListener('change', () => {
    form.querySelector('#tax-rate').value = localStorage.getItem('refund.tax.' + state.code) || (state.code === 'JPY' ? '10' : '20');
    paintTax();
  });
  form.querySelector('#open-keypad').addEventListener('click', paintTax);
  form.querySelectorAll('[data-key]').forEach(button => button.addEventListener('click', paintTax));
  paintTax();
  const persist = async keepOpen => {
    const amount = Number(state.amount) * (state.refundKind ? -1 : 1);
    const rate = state.code === 'KRW' ? 1 : Number(form.elements.rate.value) / unit(state.code);
    const refund = state.refundKind ? 0 : Number(form.elements.refund.value);
    if (!state.amount || !Number.isFinite(amount) || amount === 0 || !Number.isFinite(rate) || rate <= 0 || !Number.isFinite(refund) || refund < 0 || refund > Math.abs(amount) || !state.payers.length || !state.split.length) throw new Error('금액, 환율, 결제자와 함께한 사람을 확인해 주세요.');
    const shared = state.payers.length !== 1 || state.split.length !== 1 || state.payers[0] !== state.split[0];
    const saved = { id: expense?.id ?? newId(), tripId: trip.id, sortKey: expense?.sortKey ?? Date.now(), category: state.category, day: state.day, payment: state.payment,
      title: form.elements.title.value.trim() || categories[state.category], currency: state.code, rate, amount, refund: state.refundKind ? 0 : refund, shared,
      paidBy: state.payers[0], coPayers: state.payers.length > 1 ? [...state.payers] : [], participants: shared ? [...state.split] : [],
      place: form.elements.place.value, memo: form.elements.memo.value };
    netKrw(saved);
    await save(current => ({ ...current, expenses: [...current.expenses.filter(e => e.id !== saved.id), saved], trips: current.trips.map(item => item.id === trip.id ? {...item, rates: {...item.rates, [state.code]: rate}} : item) }));
    if (keepOpen) { state.amount = ''; state.keypad = true; form.elements.title.value = ''; update(); toast('저장했어요. 다음 지출을 입력하세요.'); }
    else dialog.close();
  };
  form.onsubmit = async event => { event.preventDefault(); try { await persist(false); } catch(error) { form.querySelector('.form-status').textContent = error.message; } };
  if (!expense) form.querySelector('#save-more').onclick = async () => { try { await persist(true); } catch(error) { form.querySelector('.form-status').textContent = error.message; } };
  if (expense) form.querySelector('#delete').onclick = async () => {
    if (!confirm('이 지출을 삭제할까요?')) return;
    try { await save(current => ({ ...current, expenses: current.expenses.filter(e => e.id !== expense.id) })); dialog.close(); }
    catch(error) { form.querySelector('.form-status').textContent = error.message; }
  };
  update();
  if (!dialog.open) dialog.showModal();
}

async function decodeFile(file) {
  const bytes = await file.arrayBuffer();
  try {
    return new TextDecoder("utf-8", { fatal: true }).decode(bytes);
  } catch {
    return new TextDecoder("euc-kr").decode(bytes);
  }
}

function importFiles(files) {
  if (!files.length) return;
  Promise.all(files.map(async file => ({
    name: file.name.replace(/\.csv$/i, "").normalize("NFC").trim(),
    ...readLedgerCsv(await decodeFile(file)),
  }))).then(ledgers => {
    show("가계부 가져오기", ledgers.map((ledger, i) => {
      const possibleOwners = unique(["나", ...ledger.people]);
      return `<label>${escape(ledger.name)} · ${ledger.records.length}건
        <select name="self-${i}">${possibleOwners.map(person => option(person, person, "나")).join("")}</select>
        <small>가계부에서 내 이름을 선택하세요.</small></label>`;
    }).join(""), "여행으로 가져오기", async fields => {
      const imported = ledgers.map((ledger, i) => importTrip(ledger.name, ledger.records, fields.get(`self-${i}`), ledger.people));
      await save(current => ({
        ...current, trips: [...imported.map(i => i.trip), ...current.trips],
        expenses: [...current.expenses, ...imported.flatMap(i => i.expenses)],
      }));
      dialog.close();
      toast(`여행 ${imported.length}개를 가져왔어요.`);
    });
  }).catch(error => toast(error.message));
}

function exportTrip(trip) {
  const text = exportLedgerCsv(trip, expensesFor(trip));
  const name = `${trip.name.replace(/[\\/]/g, "_")}.csv`;
  if (window.TripBookExport) {
    window.TripBookExport.postMessage(JSON.stringify({ name, csv: text }));
    return;
  }
  const link = document.createElement("a");
  link.href = URL.createObjectURL(new Blob([text], { type: "text/csv;charset=utf-8" }));
  link.download = name;
  link.click();
  setTimeout(() => URL.revokeObjectURL(link.href), 30000);
}

async function accountDialog() {
  show("클라우드", '<p class="muted">계정 상태를 확인하는 중…</p>', null);
  try {
    const connection = await cloud();
    if (!dialog.open) return;
    const { auth, authApi } = connection;
    if (!auth.currentUser) {
      show("클라우드 로그인", `
        <label>이메일<input name="email" type="email" required autocomplete="email"></label>
        <label>비밀번호<input name="password" type="password" required autocomplete="current-password"></label>
      `, "로그인", async fields => {
        await authApi.signInWithEmailAndPassword(auth, fields.get("email"), fields.get("password"));
        await accountDialog();
      }, '<button type="button" class="secondary" id="google-sign-in">Google 계정으로 계속</button><button type="button" class="ghost" id="sign-up">계정 만들기</button><button type="button" class="ghost" id="reset-password">비밀번호 재설정</button>');
      form.querySelector('#google-sign-in').onclick = async event => {
        const button = event.currentTarget;
        googleLinking = false;
        button.disabled = true;
        form.querySelector('.form-status').textContent = '';
        try {
          if (window.TripBookGoogleSignIn) {
            window.TripBookGoogleSignIn.postMessage('start');
            return;
          }
          if (window.TripBookOpenNative) {
            form.querySelector('.form-status').textContent = 'Google 로그인은 1.2.3 이상 APK에서 사용할 수 있어요.';
            return;
          }
          await authApi.signInWithPopup(auth, new authApi.GoogleAuthProvider());
          await accountDialog();
        } catch (error) {
          form.querySelector('.form-status').textContent = error.code === 'auth/popup-closed-by-user' ? 'Google 로그인을 취소했어요.' : 'Google 로그인에 실패했어요. Firebase 인증 설정을 확인해 주세요.';
        } finally { button.disabled = false; }
      };
      form.querySelector("#sign-up").onclick = async event => {
        const button = event.currentTarget;
        const fields = new FormData(form);
        button.disabled = true;
        try {
          const result = await authApi.createUserWithEmailAndPassword(auth, fields.get("email"), fields.get("password"));
          await authApi.sendEmailVerification(result.user);
          await accountDialog();
        } catch {
          if (auth.currentUser) await accountDialog();
          else form.querySelector(".form-status").textContent = "이메일과 비밀번호를 확인해 주세요.";
        } finally { button.disabled = false; }
      };
      form.querySelector("#reset-password").onclick = async () => {
        try {
          await authApi.sendPasswordResetEmail(auth, form.elements.email.value);
          form.querySelector(".form-status").textContent = "이메일로 재설정 안내를 요청했어요.";
        } catch { form.querySelector(".form-status").textContent = "이메일 주소를 확인해 주세요."; }
      };
      return;
    }
    const user = auth.currentUser;
    await authApi.reload(user);
    if (!dialog.open) return;
    if (!user.emailVerified) {
      show("이메일 확인", "<p>인증 메일의 링크를 여세요. 인증을 마치면 계정을 연결할 수 있어요.</p>",
        "인증 다시 확인", () => accountDialog(), '<button type="button" class="secondary" id="verify">인증 메일 보내기</button>');
      form.querySelector("#verify").onclick = async () => {
        try { await authApi.sendEmailVerification(user); toast("인증 메일을 보냈어요."); }
        catch { form.querySelector(".form-status").textContent = "인증 메일을 보내지 못했어요."; }
      };
      return;
    }
    await authApi.getIdToken(user, true);
    if (data.uid && data.uid !== user.uid) {
      show("클라우드", "<p>이 기기의 가계부에 연결된 계정으로 로그인해 주세요.</p>",
        "로그아웃", async () => { await authApi.signOut(auth); await accountDialog(); });
      return;
    }
    const linked = Boolean(data.uid);
    show("클라우드", `<p>${escape(user.email)}\n${linked ? "" : "<br>연결하면 가계부가 이 계정에 저장되고 온라인에서 자동으로 동기화돼요."}</p>
      ${cloudMessage ? `<p>${escape(cloudMessage)}</p>` : ""}`,
      linked ? "지금 동기화" : "이 계정에 연결", async () => {
        if (!linked) {
          const parent = await remoteStatus(connection, user.uid);
          await change(asyncState => {
            if (parent !== null && asyncState.trips.length) throw new Error("이 기기와 클라우드에 모두 가계부가 있어요. 기존 데이터를 유지했어요. 빈 브라우저에서 계정에 연결하면 백업을 가져올 수 있어요.");
            return { ...asyncState, uid: user.uid, parent: null, dirty: parent === null && asyncState.trips.length > 0 };
          }, false);
        }
        await sync();
        dialog.close();
        toast("클라우드 동기화가 완료됐어요.");
      }, '<button type="button" class="ghost" id="sign-out">로그아웃</button>' +
        (user.providerData.some(provider => provider.providerId === 'google.com') ? '' : '<button type="button" class="secondary" id="link-google">Google 계정 연결</button>'));
    const linkGoogle = form.querySelector('#link-google');
    if (linkGoogle) linkGoogle.onclick = async () => {
      googleLinking = true;
      linkGoogle.disabled = true;
      try {
        if (window.TripBookGoogleSignIn) {
          window.TripBookGoogleSignIn.postMessage('start');
          return;
        }
        if (window.TripBookOpenNative) {
          form.querySelector('.form-status').textContent = 'Google 계정 연결은 1.2.3 이상 APK에서 사용할 수 있어요.';
          return;
        }
        await authApi.linkWithPopup(user, new authApi.GoogleAuthProvider());
        await accountDialog();
      } catch {
        form.querySelector('.form-status').textContent = 'Google 계정을 연결하지 못했어요. 같은 Google 계정인지 확인해 주세요.';
      } finally { linkGoogle.disabled = false; }
    };
    form.querySelector("#sign-out").onclick = async () => {
      if (syncJob) { toast("동기화가 끝난 뒤 로그아웃해 주세요."); return; }
      await authApi.signOut(auth);
      dialog.close();
      toast("계정에서 로그아웃했어요. 이 기기의 가계부는 남아 있어요.");
    };
  } catch (error) {
    if (dialog.open) show("클라우드", `<p>${escape(error.message)}</p>`, null);
  }
}

window.TripBookGoogleSignInResult = async result => {
  if (!dialog.open) return;
  if (!result?.token) {
    form.querySelector('.form-status').textContent = result?.error || 'Google 로그인을 완료하지 못했어요.';
    return;
  }
  try {
    const connection = await cloud();
    const credential = connection.authApi.GoogleAuthProvider.credential(result.token);
    if (googleLinking && connection.auth.currentUser) await connection.authApi.linkWithCredential(connection.auth.currentUser, credential);
    else await connection.authApi.signInWithCredential(connection.auth, credential);
    googleLinking = false;
    await accountDialog();
  } catch {
    form.querySelector('.form-status').textContent = 'Firebase 계정 연결에 실패했어요. 기존 계정이라면 먼저 이메일로 로그인해 Google 계정을 연결해 주세요.';
  }
};

function shareTrip(trip) {
  show("읽기 전용 공유", "<p>링크를 받은 사람은 7일 동안 브라우저에서 공동 지출과 정산을 볼 수 있어요.</p>",
    "링크 만들기·갱신", async () => {
      const connection = await cloud();
      const user = connection.auth.currentUser;
      if (!data.uid || user?.uid !== data.uid || !user.emailVerified) throw new Error("클라우드에서 이메일을 확인하고 계정을 연결해 주세요.");
      const url = await updateShare(connection, user.uid, trip, expensesFor(trip));
      show("읽기 전용 공유", `<label>공유 링크<input value="${escape(url)}" readonly></label>`,
        "링크 복사", async () => { await navigator.clipboard.writeText(url); toast("링크를 복사했어요."); });
    }, '<button type="button" id="revoke" class="danger">공유 종료</button>');
  form.querySelector("#revoke").onclick = async event => {
    const button = event.currentTarget;
    button.disabled = true;
    try {
      const connection = await cloud();
      const user = connection.auth.currentUser;
      if (!data.uid || user?.uid !== data.uid || !user.emailVerified) throw new Error("연결한 계정으로 로그인해 주세요.");
      await updateShare(connection, user.uid, trip, [], true);
      dialog.close();
      toast("공유를 종료했어요.");
    } catch (error) { form.querySelector(".form-status").textContent = error.message; }
    finally { button.disabled = false; }
  };
}

app.addEventListener("click", async event => {
  const target = event.target.closest("[data-action]");
  if (!target) return;
  const trip = selectedTrip();
  const id = Number(target.dataset.id);
  const action = target.dataset.action;
  try {
    switch (action) {
      case "import": csv.click(); break;
      case "account": accountDialog(); break;
      case "open-native": window.TripBookOpenNative?.postMessage("open"); break;
      case "new-trip": editTrip(null); break;
      case "home-edit": editTrip(data.trips.find(t => t.id === id)); break;
      case "home-delete": {
        const item = data.trips.find(t => t.id === id);
        if (!item || !confirm("'" + item.name + "' 가계부와 모든 지출을 삭제할까요?")) break;
        if (data.uid) {
          const connection = await cloud();
          if (connection.auth.currentUser?.uid !== data.uid) throw new Error("연결된 계정으로 다시 로그인해 주세요.");
          await updateShare(connection, data.uid, item, [], true);
        }
        await save(current => ({ ...current, trips: current.trips.filter(t => t.id !== id), expenses: current.expenses.filter(e => e.tripId !== id) }));
        await writeCover(id, null);
        covers.delete(id);
        render();
        break;
      }
      case "edit-trip": editTrip(trip); break;
      case "open": location.hash = `trip=${id}`; break;
      case "home": location.hash = ""; break;
      case "new-expense": editExpense(trip, null); break;
      case "add-day": editExpense(trip, null, Number(target.dataset.day)); break;
      case "edit-expense": editExpense(trip, data.expenses.find(e => e.id === id)); break;
      case "export": exportTrip(trip); break;
      case "share": shareTrip(trip); break;
      case "reorder": reordering = !reordering; render(); break;
      case "filter": categoryFilter = target.dataset.filter; render(); break;
      case "my-only": myOnly = !myOnly; render(); break;
      case "tab": activeTab = target.dataset.tab; render(); break;
      case "stats-refund": statsRefund = target.dataset.refund === "true"; render(); break;
      case "calc-code":
        calcCode = target.dataset.code;
        calcRate = String((trip.rates?.[calcCode] ?? rates[calcCode] ?? 1) * unit(calcCode));
        render();
        break;
      case "calc-flip": calcToKrw = !calcToKrw; calcAmount = ""; render(); break;
      case "calc-save": {
        const rate = Number(calcRate) / unit(calcCode);
        if (!Number.isFinite(rate) || rate <= 0) throw new Error('환율을 확인해 주세요.');
        await save(current => ({ ...current, trips: current.trips.map(item => item.id === trip.id ? { ...item, rates: { ...item.rates, [calcCode]: rate }, currencies: unique([calcCode, ...item.currencies]) } : item) }));
        toast('여행 환율을 저장했어요.');
        break;
      }
      case "calc-latest": {
        const response = await fetch('https://open.er-api.com/v6/latest/KRW').catch(() => { throw new Error('인터넷 연결을 확인한 뒤 다시 시도해 주세요.'); });
        if (!response.ok) throw new Error('최신 환율을 불러오지 못했어요.');
        const body = await response.json();
        if (body.result !== 'success' || !body.rates) throw new Error('최신 환율을 확인하지 못했어요.');
        latestRates = Object.fromEntries(Object.keys(rates).filter(code => code !== 'KRW' && body.rates[code] > 0).map(code => [code, 1 / body.rates[code]]));
        render();
        break;
      }
      case "calc-apply-latest": {
        if (!latestRates) break;
        await save(current => ({ ...current, trips: current.trips.map(item => item.id === trip.id ? { ...item, rates: { ...item.rates, ...Object.fromEntries(item.currencies.filter(code => latestRates[code]).map(code => [code, latestRates[code]])) } } : item) }));
        calcRate = String((latestRates[calcCode] ?? trip.rates?.[calcCode] ?? rates[calcCode]) * unit(calcCode));
        toast('최신 환율을 여행에 적용했어요.');
        break;
      }
      case "share-settlement": {
        const result = settle(trip, expensesFor(trip));
        const message = trip.name + " 정산\n" + result.transfers.map(t => t.from + " → " + t.to + " " + won(t.krw)).join("\n");
        if (navigator.share) await navigator.share({ text: message });
        else { await navigator.clipboard.writeText(message); toast("정산 결과를 복사했어요."); }
        break;
      }
      case "up":
      case "down":
        await save(current => {
          const trips = [...current.trips];
          const index = trips.findIndex(t => t.id === id);
          const destination = index + (action === "up" ? -1 : 1);
          if (index >= 0 && destination >= 0 && destination < trips.length) {
            [trips[index], trips[destination]] = [trips[destination], trips[index]];
          }
          return { ...current, trips };
        });
        break;
    }
  } catch (error) { toast(error.message); }
});

csv.addEventListener("change", () => { importFiles([...csv.files]); csv.value = ""; });
app.addEventListener("input", event => {
  if (event.target.id === "calc-amount") calcAmount = event.target.value;
  else if (event.target.id === "calc-rate") calcRate = event.target.value;
  else return;
  const output = document.querySelector("#calc-result");
  if (output) output.textContent = calcResult();
  if (event.target.id === 'calc-rate') {
    const steps = document.querySelector('#calc-steps');
    if (steps) steps.innerHTML = calcSteps(calcCode, calcRate);
  }
});
app.addEventListener('change', event => {
  if (event.target.id !== 'calc-other' || !event.target.value) return;
  calcCode = event.target.value;
  const trip = selectedTrip();
  calcRate = String((trip.rates?.[calcCode] ?? rates[calcCode] ?? 1) * unit(calcCode));
  render();
});
window.addEventListener("hashchange", () => {
  activeTab = "ledger";
  categoryFilter = "";
  myOnly = false;
  const trip = selectedTrip();
  calcCode = trip?.currencies?.find(c => c !== "KRW") || "USD";
  calcRate = String((trip?.rates?.[calcCode] ?? rates[calcCode] ?? 1) * unit(calcCode));
  calcAmount = "";
  render();
});
window.addEventListener("online", syncSoon);
document.addEventListener("visibilitychange", () => { if (!document.hidden) syncSoon(); });
window.TripBookHandleBack = () => {
  if (dialog.open) { dialog.close(); return true; }
  const openMenu = document.querySelector(".menu[open]");
  if (openMenu) { openMenu.removeAttribute("open"); return true; }
  if (reordering) { reordering = false; render(); return true; }
  if (selectedTrip()) {
    history.replaceState(null, "", location.pathname + location.search);
    activeTab = "ledger";
    categoryFilter = "";
    render();
    return true;
  }
  return false;
};
try {
  data = await read();
  covers = await readCovers();
  const initialTrip = selectedTrip();
  if (initialTrip) {
    calcCode = initialTrip.currencies?.find(code => code !== "KRW") || "USD";
    calcRate = String((initialTrip.rates?.[calcCode] ?? rates[calcCode] ?? 1) * unit(calcCode));
  }
  render();
  syncSoon();
  if ("serviceWorker" in navigator) navigator.serviceWorker.register("/sw.js").catch(() => {});
} catch (error) {
  app.textContent = "기기의 가계부를 열지 못했어요. 브라우저에서 저장소 사용을 허용해 주세요.";
}
