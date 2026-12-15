export const categories = { FLIGHT: "항공", STAY: "숙소", TRANSPORT: "교통", FOOD: "식비", SHOPPING: "쇼핑", TOUR: "관광", ETC: "기타" };
export const payments = { CASH: "현금", CARD: "카드", IC: "교통카드", ETC: "기타" };
export const rates = { KRW: 1, JPY: 9.4, USD: 1400, EUR: 1600, CNY: 195, TWD: 44, HKD: 180, THB: 41, VND: .055, PHP: 24, SGD: 1080, MYR: 320, IDR: .085, GBP: 1850, CHF: 1700, AUD: 920, NZD: 820, CAD: 1010 };
export const unit = code => ["JPY", "VND", "IDR"].includes(code) ? 100 : 1;
export const dayLabel = day => day === 0 ? "여행준비" : `${day}일차`;
export const won = value => `${new Intl.NumberFormat("ko-KR").format(value)}원`;
export const unique = items => [...new Set(items)];
let lastId = 0;
export function newId() {
  lastId = Math.max(lastId + 1, Date.now() * 1000 + crypto.getRandomValues(new Uint16Array(1))[0] % 1000);
  return lastId;
}

function decimal(value) {
  const [mantissa, exponent = "0"] = String(value).split("e");
  const [integer, fraction = ""] = mantissa.split(".");
  const scale = fraction.length - Number(exponent);
  const factor = BigInt(integer + fraction);
  return scale < 0 ? [factor * 10n ** BigInt(-scale), 0] : [factor, scale];
}

export function krw(amount, rate) {
  const [a, sa] = decimal(amount);
  const [b, sb] = decimal(rate);
  const divisor = 10n ** BigInt(sa + sb);
  const product = a * b;
  const absolute = product < 0 ? -product : product;
  const rounded = (absolute * 2n + divisor) / (divisor * 2n);
  const result = Number(product < 0 ? -rounded : rounded);
  if (!Number.isSafeInteger(result)) throw new Error("원화 환산액이 너무 커요.");
  return result;
}

export function netKrw(expense) {
  const net = krw(expense.amount, expense.rate) - krw(expense.refund, expense.rate);
  if (!Number.isSafeInteger(net)) throw new Error("원화 결산액이 너무 커요.");
  return net;
}
const validMembers = (items, count) => unique(items.filter(i => Number.isInteger(i) && i >= 0 && i < count)).sort((a, b) => a - b);
export function peopleFor(expense, count) {
  const coPayers = validMembers(expense.coPayers || [], count);
  const payers = coPayers.length ? coPayers : [Math.min(count - 1, Math.max(0, expense.paidBy || 0))];
  if (!expense.shared) return { payers, split: payers };
  const participants = expense.participants || [];
  const valid = validMembers(participants, count);
  const split = participants.length === 0 ? Array.from({ length: count }, (_, i) => i) : valid.length ? valid : payers;
  return { payers, split };
}

function distribute(target, order, total) {
  const base = Math.floor(total / order.length);
  const remainder = total - base * order.length;
  order.forEach((member, i) => { target[member] += base + (i < remainder ? 1 : 0); });
}

export function settle(trip, expenses) {
  const members = trip.members;
  const paid = members.map(() => 0);
  const owed = members.map(() => 0);
  let sharedTotal = 0;
  const shared = [];
  for (const expense of expenses) {
    const { payers, split } = peopleFor(expense, members.length);
    if (payers.length === 1 && split.length === 1 && payers[0] === split[0]) continue;
    const total = netKrw(expense);
    shared.push(expense);
    sharedTotal += total;
    distribute(paid, payers, total);
    const first = payers[0];
    distribute(owed, split.includes(first) ? [first, ...split.filter(i => i !== first)] : split, total);
  }
  const balances = paid.map((amount, index) => ({ index, net: amount - owed[index] }));
  const compare = (a, b) => b.net - a.net || a.index - b.index;
  const creditors = balances.filter(b => b.net > 0).sort(compare);
  const debtors = balances.filter(b => b.net < 0).map(b => ({ ...b, net: -b.net })).sort(compare);
  const transfers = [];
  let debt = 0;
  let credit = 0;
  while (debt < debtors.length && credit < creditors.length) {
    const from = debtors[debt];
    const to = creditors[credit];
    const amount = Math.min(from.net, to.net);
    transfers.push({ from: members[from.index], to: members[to.index], krw: amount });
    from.net -= amount;
    to.net -= amount;
    if (!from.net) debt++;
    if (!to.net) credit++;
  }
  return { paid, owed, transfers, sharedTotal, shared };
}

const headers = ["일차", "항목명", "카테고리", "금액", "통화", "환율", "원화", "환급액", "결산액", "결산액(원)", "결제수단", "공동경비", "결제자", "메모", "나눌 사람", "장소"];
const names = value => unique(value.split(/[,/;·|\n]/).map(item => item.trim()).filter(Boolean));
const money = value => {
  const cleaned = value.replace(/[,\s₩¥$원]/g, "");
  return cleaned && Number.isFinite(Number(cleaned)) ? Number(cleaned) : null;
};

export function parseCsv(text) {
  const rows = [];
  let row = [];
  let value = "";
  let quoted = false;
  const source = text.replace(/^\uFEFF/, "");
  for (let i = 0; i < source.length; i++) {
    const char = source[i];
    if (char === '"') {
      if (quoted && source[i + 1] === '"') { value += '"'; i++; }
      else quoted = !quoted;
    } else if (quoted) {
      value += char;
    } else if (char === "," || char === "\n") {
      row.push(value);
      value = "";
      if (char === "\n") { rows.push(row); row = []; }
    } else if (char !== "\r") {
      value += char;
    }
  }
  if (quoted) throw new Error("CSV의 따옴표가 닫히지 않았어요.");
  if (value || row.length) rows.push([...row, value]);
  return rows;
}

export function readLedgerCsv(text) {
  const rows = parseCsv(text).map(row => row.map(cell => cell.trim().normalize("NFC")));
  const start = rows.findIndex(row => row.includes("항목명") && row.some(cell => cell.startsWith("금액")));
  if (start === -1) throw new Error("가계부 CSV에서 항목명과 금액 열을 찾을 수 없어요.");
  const header = rows[start];
  const yes = value => ["O", "Y", "YES", "TRUE", "1", "예", "공동", "V", "✓"].includes(value.toUpperCase());
  const category = value => Object.keys(categories).find(key => key === value.toUpperCase() || categories[key] === value) || "ETC";
  const records = [];
  for (const row of rows.slice(start + 1)) {
    const cell = (...prefixes) => row[header.findIndex(h => prefixes.some(p => h.startsWith(p)))] || "";
    const currency = (row[header.indexOf("통화")] || "KRW").toUpperCase();
    const code = /^[A-Z]{3}$/.test(currency) ? currency : "KRW";
    const title = cell("항목명");
    const amount = money(cell("금액"));
    const dayText = cell("일차", "날짜", "Day");
    const match = dayText.match(/^(?:day\s*)?(\d+)\s*(?:일차|일|day)?$/i);
    const day = dayText.includes("준비") ? 0 : match ? Number(match[1]) : dayText ? null : 1;
    if (!title || amount === null || day === null) continue;
    const perUnit = money(cell("통화 당 원화", "통화당 원화"));
    const quotedRate = money(cell("환율")) / unit(code);
    const local = money(cell("원화"));
    const implied = amount !== 0 && local !== null ? local / amount : 0;
    const comparable = implied > 0 && Math.abs(amount * quotedRate - local) > Math.max(2, Math.abs(local) * .01);
    const rate = code === "KRW" ? 1 : perUnit > 0 ? perUnit : quotedRate > 0 && !comparable ? quotedRate : implied > 0 ? implied : rates[code] || 1;
    const payment = cell("결제수단", "결제 수단");
    records.push({
      day, title, category: category(cell("카테고리", "분류")), amount, currency: code, rate,
      refund: money(cell("환급")) ?? 0,
      payment: Object.keys(payments).find(key => key === payment.toUpperCase() || payments[key] === payment)
        || (/현금/.test(payment || title) ? "CASH" : /IC|교통카드/i.test(payment || title) ? "IC" : "CARD"),
      shared: yes(cell("공동")), payerNames: names(cell("결제자", "결제한 사람")),
      splitNames: names(cell("나눌 사람", "나눌사람", "나눠 낼 사람", "나눠낼 사람", "참여자")),
      privateOnly: yes(cell("나만보기", "나만 보기")), place: cell("장소"), memo: cell("메모"),
    });
  }
  if (!records.length) throw new Error("가져올 지출을 찾을 수 없어요.");
  return { records, people: unique(records.flatMap(record => [...record.payerNames, ...record.splitNames])) };
}

export function importTrip(title, records, self, people) {
  const members = [self, ...people.filter(name => name !== self)];
  const trip = { id: newId(), name: title, members, currencies: unique(["KRW", ...records.map(e => e.currency)]), rates: {}, createdAt: Date.now() };
  const expenses = records.map(({ payerNames, splitNames, privateOnly, ...record }) => {
    const payers = privateOnly || !payerNames.length ? [0] : payerNames.map(name => members.indexOf(name)).sort((a, b) => a - b);
    const participants = privateOnly ? [] : splitNames.map(name => members.indexOf(name));
    const shared = !privateOnly && (record.shared || payers.length > 1 || participants.some(i => i !== payers[0]));
    return {
      ...record, id: newId(), tripId: trip.id, sortKey: newId(), shared, paidBy: payers[0],
      coPayers: payers.length > 1 ? payers : [], participants: shared ? participants : [],
    };
  });
  expenses.forEach(netKrw);
  return { trip, expenses };
}

export function exportLedgerCsv(trip, expenses) {
  const quote = value => `"${String(value).replaceAll('"', '""')}"`;
  const rows = expenses.map(e => {
    const { payers, split } = peopleFor(e, trip.members.length);
    return [
      dayLabel(e.day), e.title, categories[e.category], e.amount, e.currency,
      e.currency === "KRW" ? "" : e.rate * unit(e.currency), krw(e.amount, e.rate), e.refund || "",
      e.amount - e.refund, netKrw(e), payments[e.payment], e.shared ? "O" : "",
      payers.map(i => trip.members[i]).join("/"), e.memo, e.shared ? split.map(i => trip.members[i]).join("/") : "", e.place,
    ];
  });
  return "\uFEFF" + [headers, ...rows].map(row => row.map(quote).join(",")).join("\r\n");
}
