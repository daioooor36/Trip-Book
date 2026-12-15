import { categories, dayLabel, exportLedgerCsv, importTrip, krw, netKrw, newId, payments, peopleFor, rates, readLedgerCsv, settle, unique, unit, won } from "./ledger.js";
import { read, write } from "./store.js";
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
let activeTab = "ledger";
let categoryFilter = "";
let reordering = false;
let calcCode = "USD";
let calcAmount = "";
let calcRate = "";
let calcToKrw = true;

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
const categoryEmoji = { FLIGHT: "✈️", STAY: "🏨", TRANSPORT: "🚕", FOOD: "🍽️", SHOPPING: "🛍️", TOUR: "🎟️", ETC: "🧾" };
const tabs = [["ledger", "▤", "가계부"], ["stats", "◕", "통계"], ["settle", "↔", "1/N 정산"], ["calc", "⇄", "환율"]];

function coverStyle(name) {
  let hash = 0;
  for (const char of name) hash = (Math.imul(hash, 31) + char.codePointAt(0)) | 0;
  const colors = coverColors[Math.abs(hash) % coverColors.length];
  return 'style="background:linear-gradient(125deg,' + colors.join(",") + ')"';
}

function period(trip) {
  if (trip.startDate == null) return "날짜 미정";
  const start = dateInput(trip.startDate);
  const end = trip.endDate == null ? "" : dateInput(trip.endDate);
  return start + (end && end !== start ? " ~ " + end : "");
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
  const visible = expenses.filter(e => !categoryFilter || e.category === categoryFilter);
  const days = unique(visible.map(e => e.day));
  let html = '<section class="ledger-list"><div class="cover-hero" ' + coverStyle(trip.name) + '><div class="cover-shade"><p>' + escape(period(trip)) + '</p><div class="hero-spacer"></div><small>총 지출</small><strong>' + won(gross) + '</strong>' +
    (refunds ? '<p>면세 환급 −' + won(refunds) + ' → 결산 ' + won(total(expenses)) + '</p>' : '') +
    '<div class="glass-chips"><span>👥 ' + trip.members.length + '명</span>' +
    unique(expenses.map(e => e.currency)).filter(c => c !== 'KRW').map(c => '<span>' + escape(c) + '</span>').join('') + '</div></div></div>';
  html += '<div class="filters">' + action('filter', '전체', 'data-filter="" class="' + (!categoryFilter ? 'selected' : '') + '"') +
    used.map(([id, label]) => action('filter', categoryEmoji[id] + ' ' + label, 'data-filter="' + id + '" class="' + (categoryFilter === id ? 'selected' : '') + '"')).join('') + '</div>';
  if (!expenses.length) html += '<section class="surface empty"><h2>아직 기록한 지출이 없어요</h2><p>항공권·숙소처럼 출발 전에 쓴 돈은 여행준비로, 현지 지출은 일차별로 기록하세요.</p></section>';
  else if (!visible.length) html += '<p class="empty">조건에 맞는 지출이 없어요</p>';
  for (const day of days) {
    const list = visible.filter(e => e.day === day);
    html += '<section class="day-group"><div class="day-heading"><div><strong>' + dayLabel(day) + '</strong><small>' + list.length + '건 · ' + won(total(list)) + '</small></div>' +
      action('add-day', '⊕', 'data-day="' + day + '" aria-label="' + dayLabel(day) + ' 지출 추가" class="icon-button"') + '</div>';
    html += list.map(e => {
      const names = peopleFor(e, trip.members.length).payers.map(i => trip.members[i]).join(', ');
      const meta = escape(e.place || payments[e.payment] || '') + (trip.members.length > 1 ? ' · ' + escape(names) + ' 결제' : '');
      return '<button type="button" class="expense-row" data-action="edit-expense" data-id="' + e.id + '"><span class="category-badge">' + categoryEmoji[e.category] + '</span>' +
        '<span class="expense-name"><strong>' + escape(e.title) + '</strong><small>' + meta + '</small></span><span class="expense-amount"><strong>' +
        (e.currency === 'KRW' ? won(e.amount) : escape(currencyFormat.format(e.amount)) + ' ' + escape(e.currency)) + '</strong>' + (e.currency === 'KRW' ? '' : '<small>' + won(krw(e.amount, e.rate)) + '</small>') +
        (e.refund ? '<small class="refund">환급 −' + escape(currencyFormat.format(e.refund)) + '</small>' : '') + '</span></button>';
    }).join('') + '</section>';
  }
  html += '</section><aside class="side-summary surface"><h2>가계부 요약</h2>' + row('총 지출', won(gross)) +
    row('결산', won(total(expenses))) + row('함께 쓴 돈', won(settle(trip, expenses).sharedTotal)) +
    '<p>지출을 선택하면 내용을 수정할 수 있어요.</p>' + action('new-expense', '+ 지출 추가') + '</aside>';
  return html;
}

function statsView(trip, expenses) {
  if (!expenses.length) return '<section class="empty">지출을 기록하면 통계가 보여요</section>';
  const byCategory = Object.entries(categories).map(([id, name]) => ({ id, name, value: expenses.filter(e => e.category === id).reduce((sum, e) => sum + krw(e.amount, e.rate), 0) })).filter(x => x.value);
  const max = Math.max(1, ...byCategory.map(x => x.value));
  const groups = unique(expenses.map(e => e.day));
  const currencies = unique(expenses.map(e => e.currency));
  const methods = Object.entries(payments).filter(([id]) => expenses.some(e => e.payment === id));
  const bar = (label, value, scale) => '<div class="stat-item">' + row(label, won(value)) + '<div class="bar-track"><div style="width:' + Math.max(0, Math.min(100, value / scale * 100)) + '%"></div></div></div>';
  return '<div class="pane-grid"><section class="surface"><h2>카테고리별 지출</h2><div class="donut" style="--arc:' + (byCategory[0]?.value || 0) / Math.max(1, byCategory.reduce((s, x) => s + x.value, 0)) * 100 + '%"><span>총 지출<br><strong>' +
    won(expenses.reduce((sum, e) => sum + krw(e.amount, e.rate), 0)) + '</strong></span></div>' +
    byCategory.map(x => bar(categoryEmoji[x.id] + ' ' + x.name, x.value, max)).join('') + '</section><div><section class="surface"><h2>일차별 지출</h2>' +
    groups.map(day => bar(dayLabel(day), expenses.filter(e => e.day === day).reduce((sum, e) => sum + krw(e.amount, e.rate), 0), Math.max(1, ...groups.map(d => expenses.filter(e => e.day === d).reduce((s, e) => s + krw(e.amount, e.rate), 0))))).join('') +
    '</section><section class="surface"><h2>통화별 금액</h2>' + currencies.map(code => row(code, escape(currencyFormat.format(expenses.filter(e => e.currency === code).reduce((s, e) => s + e.amount, 0))) + ' ' + escape(code))).join('') +
    row('총금액 (원화)', won(expenses.reduce((s, e) => s + krw(e.amount, e.rate), 0))) + '</section><section class="surface"><h2>결제수단별</h2>' +
    methods.map(([id, name]) => row(name, won(expenses.filter(e => e.payment === id).reduce((s, e) => s + krw(e.amount, e.rate), 0)))).join('') + '</section></div></div>';
}

function settleView(trip, expenses) {
  if (trip.members.length < 2) return '<section class="empty"><span class="empty-icon">🤝</span><h2>동행자를 추가하면 1/N 정산을 할 수 있어요</h2><p>결제한 사람과 나눠 낼 사람을 선택하면 송금액을 계산해 드려요.</p>' + action('edit-trip', '동행자 추가') + '</section>';
  const result = settle(trip, expenses);
  return '<div class="pane-grid"><div><section class="cover-hero settlement-hero"><div class="cover-shade"><p>함께 쓴 돈 ' + result.shared.length + '건 · ' + trip.members.length + '명</p><strong>' + won(result.sharedTotal) + '</strong><span class="glass-chips"><span>송금 ' + result.transfers.length + '번이면 끝</span></span></div></section>' +
    '<section class="surface"><h2>보낼 돈</h2>' + (result.transfers.length ? result.transfers.map(t => row(escape(t.from) + ' → ' + escape(t.to), won(t.krw))).join('') : '<p>정산할 금액이 없어요 🎉</p>') +
    '<p class="verified">✓ 검산 완료 · 보낼 돈 합계와 받을 돈 합계가 같아요.</p>' +
    action('share-settlement', '정산 결과 보내기') + '</section></div><section class="surface"><h2>사람별 내역</h2>' +
    trip.members.map((name, i) => '<div class="member-item"><h3>' + escape(name) + (i === 0 ? ' (나)' : '') + '</h3>' +
      row('함께 쓴 돈 중 결제', won(result.paid[i])) + row('함께 쓴 돈 중 부담', won(result.owed[i])) +
      row('잔액', won(result.paid[i] - result.owed[i])) + '</div>').join('') +
    action('edit-trip', '동행자 편집', 'class="ghost"') + '</section></div>';
}

function calcResult() {
  const rate = Number(calcRate) / unit(calcCode);
  const value = Number(calcAmount);
  return !calcAmount || !Number.isFinite(value) || !rate ? '금액을 입력하세요' :
    calcToKrw ? '= ' + won(Math.round(value * rate)) : '= ' + currencyFormat.format(value / rate) + ' ' + calcCode;
}

function calcView(trip) {
  const available = unique([...(trip.currencies || []).filter(c => c !== 'KRW'), calcCode]);
  return '<div class="pane-grid"><div><section class="surface"><h2>환율 계산기</h2><div class="filters">' +
    available.map(code => action('calc-code', escape(code), 'data-code="' + escape(code) + '" class="' + (code === calcCode ? 'selected' : '') + '"')).join('') +
    '</div><label>' + (calcToKrw ? calcCode + ' 금액' : '원화 금액') + '<input id="calc-amount" inputmode="decimal" value="' + escape(calcAmount) + '"></label>' +
    '<div class="calc-result"><strong id="calc-result">' + calcResult() + '</strong>' + action('calc-flip', '⇄ 바꾸기', 'class="ghost"') + '</div></section>' +
    '<section class="surface"><h2>빠른 환산표</h2>' + [1, 5, 10, 50, 100].map(value => row(currencyFormat.format(value) + ' ' + calcCode, won(Math.round(value * Number(calcRate) / unit(calcCode))))).join('') + '</section></div>' +
    '<section class="surface"><h2>적용 환율</h2><label>' + unit(calcCode) + ' ' + calcCode + ' =<input id="calc-rate" type="number" step="any" min="0" value="' + escape(calcRate) + '"></label><p>이 화면의 환율은 계산에만 사용돼요.</p></section></div>';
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
      action('import', 'CSV로 여행 가져오기')) + '</header>' +
      '<div class="home-title"><h1>내 여행</h1>' +
      (data.trips.length ? '<p>여행 ' + data.trips.length + '개 · 지출 ' + data.expenses.length + '건 · 총 ' + won(grandTotal) + '</p>' : '') + '</div>' +
      (data.trips.length ? '<div class="trips">' + data.trips.map((item, index) => {
        const expenses = expensesFor(item);
        return '<article class="trip-card" ' + coverStyle(item.name) + '><button class="trip-open" type="button" data-action="open" data-id="' + item.id + '" aria-label="' + escape(item.name) + ' 열기"><span class="cover-plane" aria-hidden="true">✈</span>' +
          '<span class="card-content"><strong>' + escape(item.name) + '</strong><small>' + escape(period(item)) + '</small><span class="card-bottom"><span class="glass-chips"><span>' + expenses.length + '건</span>' +
          (item.members.length > 1 ? '<span>' + item.members.length + '명</span>' : '') + '</span><b>' + won(total(expenses)) + '</b></span></span></button>' +
          '<div class="card-menu">' + menu(action('home-edit', '여행 정보 수정', 'data-id="' + item.id + '"')) + '</div>' +
          (reordering ? '<div class="order-controls">' + action('up', '↑ 위로', 'data-id="' + item.id + '"' + (index === 0 ? ' disabled' : '')) +
          action('down', '↓ 아래로', 'data-id="' + item.id + '"' + (index === data.trips.length - 1 ? ' disabled' : '')) + '</div>' : '') + '</article>';
      }).join('') + '</div>' : '<section class="empty home-empty"><span class="empty-icon">🧳</span><h2>첫 여행 가계부를 만들어 보세요</h2><p>일차별로 지출을 기록하고, 환율·카테고리 통계·1/N 정산까지 한 번에 확인할 수 있어요.</p>' +
        action('new-trip', '새 여행 만들기') + action('import', 'CSV 가져오기', 'class="ghost"') + '</section>') +
      (reordering ? '<div class="order-done">' + action('reorder', '순서 조정 완료', 'class="ghost"') + '</div>' : '') +
      action('new-trip', '+ 새 여행', 'class="fab"');
    return;
  }
  const expenses = expensesFor(trip);
  const name = escape(trip.name);
  app.innerHTML = '<header class="native-top trip-top">' + action('home', '←', 'class="icon-button" aria-label="여행 목록"') +
    '<h1>' + name + (activeTab === 'ledger' ? '' : ' · ' + tabs.find(t => t[0] === activeTab)[2]) + '</h1>' +
    action('edit-trip', '⚙', 'class="icon-button" aria-label="여행 정보·동행자"') +
    menu(action('share', '읽기 전용 초대 링크') + action('export', 'CSV로 내보내기') + action('import', 'CSV 가져오기') + action('account', '클라우드')) + '</header>' +
    '<div class="trip-layout"><nav class="trip-nav" aria-label="여행 메뉴">' +
    action('new-expense', '+', 'class="rail-add" aria-label="지출 추가"') +
    tabs.map(([key, icon, label]) => action('tab', '<span aria-hidden="true">' + icon + '</span><span>' + label + '</span>', 'data-tab="' + key + '" class="' + (activeTab === key ? 'active' : '') + '" aria-current="' + (activeTab === key ? 'page' : 'false') + '"')).join('') +
    '</nav><div class="trip-content">' +
    (activeTab === 'ledger' ? ledgerView(trip, expenses) : activeTab === 'stats' ? statsView(trip, expenses) : activeTab === 'settle' ? settleView(trip, expenses) : calcView(trip)) +
    '</div></div>' + (activeTab === 'ledger' ? action('new-expense', '+ 지출 추가', 'class="fab"') : '');
}

function show(title, content, primary, submit, extra = "") {
  form.innerHTML = `<h2>${title}</h2>${content}<p class="form-status" role="status"></p>
    <div class="actions">${primary ? `<button type="submit">${primary}</button>` : ""}${extra}<button type="button" class="ghost" data-close>닫기</button></div>`;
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

function editTrip(trip) {
  show(trip ? "여행 설정" : "새 여행", `
    <label>여행 이름<input required maxlength="120" name="name" value="${escape(trip?.name)}"></label>
    <div class="form-pair"><label>출발일<input type="date" name="start" value="${dateInput(trip?.startDate)}"></label>
    <label>종료일<input type="date" name="end" value="${dateInput(trip?.endDate)}"></label></div>
    ${trip ? `<p class="muted">동행자 · ${escape(trip.members.join(", "))}</p>` : '<label>내 이름<input name="self" value="나" maxlength="80"></label>'}
    <label>${trip ? "추가할 동행자" : "동행자"}<textarea name="members" rows="3" placeholder="한 줄에 한 명씩"></textarea></label>
  `, "저장", async fields => {
    const name = fields.get("name").trim();
    const self = trip ? trip.members[0] : fields.get("self").trim() || "나";
    const added = fields.get("members").split(/\n/).map(text => text.trim()).filter(Boolean);
    const startDate = epochDay(fields.get("start"));
    const endDate = epochDay(fields.get("end"));
    if (!name || (startDate != null && endDate != null && endDate < startDate)) throw new Error("여행 이름과 기간을 확인해 주세요.");
    const saved = { ...(trip ?? { id: newId(), currencies: ["KRW"], rates: {}, createdAt: Date.now() }),
      name, startDate, endDate, members: unique([self, ...(trip?.members.slice(1) || []), ...added]) };
    await save(current => ({
      ...current,
      trips: trip ? current.trips.map(t => t.id === saved.id ? saved : t) : [saved, ...current.trips],
      expenses: trip && trip.members.length < saved.members.length ? current.expenses.map(e =>
        e.tripId === trip.id && e.shared && !e.participants?.length ? { ...e, participants: trip.members.map((_, i) => i) } : e) : current.expenses,
    }));
    dialog.close();
    location.hash = `trip=${saved.id}`;
  }, trip ? '<button type="button" class="danger" id="delete">여행 삭제</button>' : "");
  if (trip) form.querySelector("#delete").onclick = async () => {
    if (!confirm("이 여행과 모든 지출을 삭제할까요?")) return;
    try {
      // If a share exists, revoke it before forgetting the trip's management link.
      if (data.uid) {
        const connection = await cloud();
        if (connection.auth.currentUser?.uid !== data.uid) throw new Error("연결된 계정으로 다시 로그인해 주세요.");
        await updateShare(connection, data.uid, trip, [], true);
      }
      await save(current => ({ ...current, trips: current.trips.filter(t => t.id !== trip.id), expenses: current.expenses.filter(e => e.tripId !== trip.id) }));
      dialog.close();
      location.hash = "";
    } catch (error) { form.querySelector(".form-status").textContent = error.message; }
  };
}

function editExpense(trip, expense, day = 1) {
  const code = expense?.currency || trip.currencies?.[0] || "KRW";
  const payers = expense ? peopleFor(expense, trip.members.length) : { payers: [0], split: [0] };
  const choices = (name, items) => trip.members.map((member, i) =>
    `<label class="check"><input type="checkbox" name="${name}" value="${i}"${items.includes(i) ? " checked" : ""}>${escape(member)}</label>`).join("");
  show(expense ? "지출 수정" : "지출 추가", `
    <label>항목명<input required maxlength="180" name="title" value="${escape(expense?.title)}"></label>
    <div class="form-pair">
      <label>일차 (0은 여행준비)<input type="number" required min="0" max="9999" name="day" value="${expense?.day ?? day}"></label>
      <label>카테고리<select name="category">${Object.entries(categories).map(([id, text]) => option(id, text, expense?.category || "FOOD")).join("")}</select></label>
    </div>
    <div class="form-pair"><label>통화<select name="currency">${unique([code, ...Object.keys(rates)]).map(value => option(value, value, code)).join("")}</select></label>
      <label>금액<input name="amount" type="number" step="any" required value="${expense?.amount ?? ""}"></label></div>
    <div class="form-pair"><label><span id="rate-label">${unit(code)} ${code}당 원화</span><input name="rate" type="number" min="0.00000001" step="any" required value="${(expense?.rate ?? trip.rates?.[code] ?? rates[code] ?? 1) * unit(code)}"></label>
      <label>환급액<input name="refund" type="number" step="any" value="${expense?.refund ?? 0}"></label></div>
    <div class="form-pair"><label>결제수단<select name="payment">${Object.entries(payments).map(([id, text]) => option(id, text, expense?.payment || "CARD")).join("")}</select></label>
      <label>장소<input name="place" value="${escape(expense?.place)}"></label></div>
    <div class="form-pair"><fieldset><legend>결제한 사람</legend>${choices("payer", payers.payers)}</fieldset>
      <fieldset><legend>나눌 사람</legend>${choices("participant", payers.split)}</fieldset></div>
    <label>메모<textarea name="memo" rows="2">${escape(expense?.memo)}</textarea></label>
  `, "저장", async fields => {
    const paid = fields.getAll("payer").map(Number);
    const split = fields.getAll("participant").map(Number);
    const currency = fields.get("currency");
    const rate = currency === "KRW" ? 1 : Number(fields.get("rate")) / unit(currency);
    const amount = Number(fields.get("amount"));
    const refund = Number(fields.get("refund"));
    const title = fields.get("title").trim();
    if (!paid.length || !split.length || !title || !Number.isFinite(amount) || !rate) throw new Error("항목명, 금액, 결제자와 나눌 사람을 확인해 주세요.");
    const shared = paid.length !== 1 || split.length !== 1 || paid[0] !== split[0];
    const saved = {
      id: expense?.id ?? newId(), tripId: trip.id, sortKey: expense?.sortKey ?? Date.now(),
      category: fields.get("category"), day: Number(fields.get("day")), payment: fields.get("payment"),
      title, currency, rate, amount, refund, shared, paidBy: paid[0], coPayers: paid.length > 1 ? paid : [],
      participants: shared ? split : [], place: fields.get("place"), memo: fields.get("memo"),
    };
    netKrw(saved);
    await save(current => ({ ...current, expenses: [...current.expenses.filter(e => e.id !== saved.id), saved] }));
    dialog.close();
  }, expense ? '<button type="button" class="danger" id="delete">지출 삭제</button>' : "");
  form.elements.currency.onchange = () => {
    const currency = form.elements.currency.value;
    form.querySelector("#rate-label").textContent = `${unit(currency)} ${currency}당 원화`;
    form.elements.rate.value = (trip.rates?.[currency] ?? rates[currency] ?? 1) * unit(currency);
  };
  if (expense) form.querySelector("#delete").onclick = async () => {
    if (!confirm("이 지출을 삭제할까요?")) return;
    try {
      await save(current => ({ ...current, expenses: current.expenses.filter(e => e.id !== expense.id) }));
      dialog.close();
    } catch (error) { form.querySelector(".form-status").textContent = error.message; }
  };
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
      }, '<button type="button" class="secondary" id="sign-up">계정 만들기</button><button type="button" class="ghost" id="reset-password">비밀번호 재설정</button>');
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
      }, '<button type="button" class="ghost" id="sign-out">로그아웃</button>');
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
      case "new-trip": editTrip(null); break;
      case "home-edit": editTrip(data.trips.find(t => t.id === id)); break;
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
      case "tab": activeTab = target.dataset.tab; render(); break;
      case "calc-code":
        calcCode = target.dataset.code;
        calcRate = String((trip.rates?.[calcCode] ?? rates[calcCode] ?? 1) * unit(calcCode));
        render();
        break;
      case "calc-flip": calcToKrw = !calcToKrw; calcAmount = ""; render(); break;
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
});
window.addEventListener("hashchange", () => {
  activeTab = "ledger";
  categoryFilter = "";
  const trip = selectedTrip();
  calcCode = trip?.currencies?.find(c => c !== "KRW") || "USD";
  calcRate = String((trip?.rates?.[calcCode] ?? rates[calcCode] ?? 1) * unit(calcCode));
  calcAmount = "";
  render();
});
window.addEventListener("online", syncSoon);
document.addEventListener("visibilitychange", () => { if (!document.hidden) syncSoon(); });
try {
  data = await read();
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
