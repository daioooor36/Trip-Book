const status = document.querySelector("#status");
const won = new Intl.NumberFormat("ko-KR", { maximumFractionDigits: 0 });

function row(list, label, detail) {
  const item = document.createElement("li");
  item.textContent = label;
  if (detail) {
    const note = document.createElement("small");
    note.textContent = detail;
    item.append(note);
  }
  document.querySelector(list).append(item);
}

async function showLedger() {
  const token = location.hash.slice(1);
  if (!/^[a-f0-9-]{36}$/.test(token)) {
    status.textContent = "유효한 초대 링크를 열어 주세요.";
    return;
  }

  const configResponse = await fetch("/__/firebase/init.json");
  if (!configResponse.ok) throw new Error("Firebase Hosting configuration unavailable");
  const config = await configResponse.json();
  const project = encodeURIComponent(config.projectId);
  const url = new URL(`https://firestore.googleapis.com/v1/projects/${project}/databases/(default)/documents/tripShares/${token}`);
  url.searchParams.set("key", config.apiKey);
  const response = await fetch(url, { cache: "no-store", referrerPolicy: "no-referrer" });
  if ([403, 404].includes(response.status)) {
    status.textContent = "공유가 만료됐거나 종료됐어요.";
    return;
  }
  if (!response.ok) throw new Error("Could not load trip");
  const result = await response.json();
  const ledger = JSON.parse(result.fields.payload.stringValue);

  document.querySelector("#title").textContent = ledger.name;
  document.querySelector("#total").textContent = `결산 ${won.format(ledger.netKrw)}원`;
  for (const expense of ledger.expenses) {
    const day = expense.day === 0 ? "여행준비" : `${expense.day}일차`;
    const money = new Intl.NumberFormat("ko-KR", { style: "currency", currency: expense.currency });
    const refund = expense.refund ? ` · 환급 ${money.format(expense.refund)}` : "";
    row("#expenses", `${expense.title} · ${won.format(expense.netKrw)}원`,
      `${day} · ${expense.category} · ${money.format(expense.amount)}${refund}`);
  }
  if (ledger.expenses.length === 0) row("#expenses", "공동 지출이 없어요.");
  for (const transfer of ledger.transfers) {
    row("#transfers", `${transfer.from} → ${transfer.to} · ${won.format(transfer.krw)}원`);
  }
  if (ledger.transfers.length === 0) row("#transfers", "보낼 금액이 없어요.");
  status.textContent = "읽기 전용";
  document.querySelector("#ledger").hidden = false;
}

showLedger().catch(() => {
  status.textContent = "가계부를 불러오지 못했어요. 잠시 후 다시 열어 주세요.";
});
