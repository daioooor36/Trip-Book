import { initial } from "./store.js";
import { categories, netKrw, settle } from "./ledger.js";

const sdk = "https://www.gstatic.com/firebasejs/11.10.0";
const chunkSize = 384 * 1024;
const maxChunks = 20;
let project;

async function connect() {
  const response = await fetch("/__/firebase/init.json", { cache: "no-store" });
  if (!response.ok) throw new Error("Firebase Hosting에 연결된 주소에서 클라우드를 사용할 수 있어요.");
  const options = await response.json();
  if (!options.projectId || !options.apiKey || !options.appId) throw new Error("Firebase 프로젝트 설정이 필요해요.");
  const [appApi, authApi, dbApi] = await Promise.all([
    import(`${sdk}/firebase-app.js`), import(`${sdk}/firebase-auth.js`), import(`${sdk}/firebase-firestore.js`),
  ]);
  const app = appApi.initializeApp(options);
  const auth = authApi.getAuth(app);
  await auth.authStateReady();
  return { auth, authApi, db: dbApi.getFirestore(app), dbApi, projectId: options.projectId };
}

export function cloud() {
  project ??= connect().catch(error => { project = null; throw error; });
  return project;
}

function backupDoc({ db, dbApi }, uid) {
  return dbApi.doc(db, "ledgerBackups", uid);
}

export async function remoteStatus(connection, uid) {
  const doc = await connection.dbApi.getDocFromServer(backupDoc(connection, uid));
  return doc.exists() ? doc.data().revision : null;
}

async function unpack(chunks) {
  const stream = new Blob(chunks).stream().pipeThrough(new DecompressionStream("gzip"));
  const reader = stream.getReader();
  const parts = [];
  let size = 0;
  try {
    for (;;) {
      const { value, done } = await reader.read();
      if (done) break;
      size += value.byteLength;
      if (size > 128 * 1024 * 1024) throw new Error("백업 데이터가 너무 커요.");
      parts.push(value);
    }
  } finally {
    await reader.cancel();
  }
  return JSON.parse(await new Blob(parts).text());
}

function validate(backup) {
  if (backup.version !== 1 || !Array.isArray(backup.trips) || !Array.isArray(backup.expenses)) throw new Error("읽을 수 없는 백업 형식이에요.");
  const ids = new Set(backup.trips.map(trip => trip.id));
  if (ids.size !== backup.trips.length || new Set(backup.expenses.map(expense => expense.id)).size !== backup.expenses.length ||
      backup.trips.some(t => !Number.isSafeInteger(t.id) || t.id < 1 || typeof t.name !== "string" || !Array.isArray(t.members) ||
        !t.members.length || !t.members.every(name => typeof name === "string")) ||
      backup.expenses.some(e => !ids.has(e.tripId) || !Number.isSafeInteger(e.id) || e.id < 1 ||
        ![e.amount, e.rate, e.refund].every(Number.isFinite) || e.rate <= 0 || typeof e.title !== "string")) {
    throw new Error("여행이나 지출 구조가 올바르지 않은 백업이에요.");
  }
  backup.expenses.forEach(netKrw);
  return backup;
}

export async function downloadLedger({ dbApi, db }, uid) {
  const ref = backupDoc({ dbApi, db }, uid);
  const snapshot = await dbApi.runTransaction(db, async tx => {
    const header = await tx.get(ref);
    if (!header.exists()) return { parent: null, chunks: [] };
    const { revision: parent, chunks: count } = header.data();
    if (!Number.isInteger(count) || count < 1 || count > maxChunks) throw new Error("클라우드 백업 형식이 올바르지 않아요.");
    const parts = await Promise.all(Array.from({ length: count }, (_, i) => tx.get(dbApi.doc(ref, "parts", String(i)))));
    const chunks = parts.map(part => {
      if (part.data()?.revision !== parent) throw new Error("백업이 갱신됐어요. 다시 시도해 주세요.");
      return part.data().payload.toUint8Array();
    });
    return { parent, chunks };
  });
  const data = snapshot.parent === null ? initial() : validate(await unpack(snapshot.chunks));
  return { ...data, uid, dirty: false, parent: snapshot.parent };
}

export async function uploadLedger({ dbApi, db }, data) {
  const { version, trips, expenses, uid, parent } = data;
  const payload = JSON.stringify({ version, trips, expenses });
  const stream = new Blob([payload]).stream().pipeThrough(new CompressionStream("gzip"));
  const packed = new Uint8Array(await new Response(stream).arrayBuffer());
  if (packed.byteLength > chunkSize * maxChunks) throw new Error("클라우드 백업 크기 한도를 넘었어요.");
  const chunks = [];
  for (let offset = 0; offset < packed.length; offset += chunkSize) chunks.push(packed.subarray(offset, offset + chunkSize));
  const ref = backupDoc({ dbApi, db }, uid);
  const revision = crypto.randomUUID();
  await dbApi.runTransaction(db, async tx => {
    const header = (await tx.get(ref)).data();
    if ((header?.revision ?? null) !== parent) throw new Error("다른 기기에서 클라우드 백업을 변경했어요. 이 기기의 변경은 보존했어요.");
    const previous = header?.chunks ?? 0;
    if (!Number.isInteger(previous) || previous < 0 || previous > maxChunks) throw new Error("백업 조각 개수가 올바르지 않아요.");
    chunks.forEach((chunk, i) => tx.set(dbApi.doc(ref, "parts", String(i)), { revision, payload: dbApi.Bytes.fromUint8Array(chunk) }));
    for (let i = chunks.length; i < previous; i++) tx.delete(dbApi.doc(ref, "parts", String(i)));
    tx.set(ref, { revision, chunks: chunks.length, savedAt: dbApi.serverTimestamp() });
  });
  return revision;
}

export async function updateShare({ dbApi, db, projectId }, uid, trip, expenses, revoke = false) {
  const privateRef = dbApi.doc(db, "tripShareOwners", uid, "trips", `${trip.id}-${trip.createdAt}`);
  const generated = crypto.randomUUID();
  const expiresAt = new Date(Date.now() + 7 * 86400000);
  const settlement = settle(trip, expenses.filter(expense => expense.shared));
  const payload = JSON.stringify({
    name: trip.name, transfers: settlement.transfers, netKrw: settlement.sharedTotal,
    expenses: settlement.shared.map(expense => ({
      day: expense.day, title: expense.title, category: categories[expense.category] || "기타",
      currency: expense.currency, amount: expense.amount, refund: expense.refund, netKrw: netKrw(expense),
    })),
  });
  if (!revoke && new TextEncoder().encode(payload).length >= 600000) throw new Error("공유할 지출 내역이 너무 커요.");
  const token = await dbApi.runTransaction(db, async tx => {
    const previous = (await tx.get(privateRef)).data();
    const active = previous?.expiresAt?.toMillis() > Date.now();
    const id = active ? previous.token : generated;
    if (previous?.token && (revoke || !active)) tx.delete(dbApi.doc(db, "tripShares", previous.token));
    if (revoke) tx.delete(privateRef);
    else {
      const expiry = dbApi.Timestamp.fromDate(expiresAt);
      tx.set(dbApi.doc(db, "tripShares", id), { owner: uid, expiresAt: expiry, payload, schema: 1 });
      tx.set(privateRef, { token: id, expiresAt: expiry });
    }
    return id;
  });
  return revoke ? null : `https://${projectId}.web.app/share.html#${token}`;
}
