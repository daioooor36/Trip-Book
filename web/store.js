const open = new Promise((resolve, reject) => {
  const request = indexedDB.open("tripbook", 1);
  request.onupgradeneeded = () => request.result.createObjectStore("ledger");
  request.onsuccess = () => resolve(request.result);
  request.onerror = () => reject(request.error);
});

export const initial = () => ({
  version: 1, trips: [], expenses: [], uid: null, parent: null, dirty: false, revision: 0,
});

export async function read() {
  const db = await open;
  return new Promise((resolve, reject) => {
    const request = db.transaction("ledger").objectStore("ledger").get("current");
    request.onsuccess = () => resolve(request.result || initial());
    request.onerror = () => reject(request.error);
  });
}

export async function write(next, previous) {
  const db = await open;
  return new Promise((resolve, reject) => {
    const transaction = db.transaction("ledger", "readwrite");
    const store = transaction.objectStore("ledger");
    const request = store.get("current");
    let changed = false;
    const value = { ...next, revision: previous + 1 };
    request.onsuccess = () => {
      if ((request.result?.revision ?? 0) !== previous) {
        changed = true;
        transaction.abort();
      } else {
        store.put(value, "current");
      }
    };
    transaction.oncomplete = () => resolve(value);
    transaction.onabort = () => reject(new Error(changed ? "다른 창에서 가계부가 바뀌었어요. 화면을 새로 열고 다시 시도해 주세요." : "기기에 가계부를 저장하지 못했어요."));
  });
}
