// Used by the composer and the same-origin logout handler. Only the verified owner can write.
(function (scope) {
  'use strict';
  const DAY = 86400000;
  const dbName = 'codi-local-attachments';
  let connection, opening;
  function open() {
    if (!opening) opening = new Promise((resolve, reject) => {
      const req = indexedDB.open(dbName, 1);
      req.onupgradeneeded = () => {
        req.result.createObjectStore('session');
        req.result.createObjectStore('items', {keyPath:['owner','id']}).createIndex('expires','expires');
      };
      req.onerror = () => { opening = null; reject(req.error); };
      req.onsuccess = () => {
        const db = connection = req.result;
        db.onversionchange = () => { db.close(); connection = opening = null; };
        db.onclose = () => { if (connection === db) connection = opening = null; };
        resolve(db);
      };
    });
    return opening;
  }
  // Submit edits to IndexedDB immediately. Transactions for these stores commit in creation order,
  // even when the page navigates before a previous edit's completion callback can run.
  function transaction(work) {
    function run(db) {
      return new Promise((resolve, reject) => {
        const tx = db.transaction(['session','items'], 'readwrite');
        const session = tx.objectStore('session'), items = tx.objectStore('items');
        const req = session.get('owner');
        let output;
        tx.oncomplete = () => resolve(output);
        tx.onabort = () => reject(tx.error || Error('저장 실패'));
        req.onsuccess = () => work(req.result, session, items, value => { output = value; });
      });
    }
    return connection ? run(connection) : open().then(run);
  }
  function prune(items) {
    const req = items.index('expires').openKeyCursor(IDBKeyRange.upperBound(Date.now()));
    req.onsuccess = () => {
      const cursor = req.result;
      if (cursor) { items.delete(cursor.primaryKey); cursor.continue(); }
    };
  }
  function activate(owner) {
    return transaction((active, session, items) => {
      if (active !== owner) { items.clear(); session.put(owner,'owner'); }
      else prune(items);
    });
  }
  function read(owner,id) {
    return transaction((active, session, items, result) => {
      if (!owner || active !== owner) return;
      const req = items.get([owner,id]);
      req.onsuccess = () => {
        if (!req.result) return;
        if (req.result.expires <= Date.now()) items.delete([owner,id]);
        else result(req.result.value);
      };
    });
  }
  function write(owner,id,value,ttl) {
    return transaction((active,session,items) => {
      if (!owner || owner !== active) return;
      if (value == null) items.delete([owner,id]);
      else items.put({owner,id,value,expires:Date.now()+ttl});
    });
  }
  function sent(owner, requestId, previews) {
    return transaction((active,session,items) => {
      if (owner !== active || !owner) return;
      if (previews.length) items.put({owner,id:'sent/' + requestId,value:previews,expires:Date.now()+7*DAY});
      const draft = items.get([owner,'draft']);
      draft.onsuccess = () => {
        if (draft.result?.value.pendingId === requestId) items.delete([owner,'draft']);
      };
    });
  }
  function delegation(owner, room, cardId, source, requestId) {
    return transaction((active, session, items) => {
      if (!owner || owner !== active || !room || !cardId) return;
      const id = 'delegation/' + room;
      const req = items.get([owner,id]);
      req.onsuccess = () => {
        const previous = req.result?.expires > Date.now() ? req.result.value : null;
        if (source && previous?.cardId !== cardId) return;
        const value = previous?.cardId === cardId ? previous : {cardId};
        if (source) value[source] = requestId;
        items.put({owner,id,value,expires:Date.now()+DAY});
      };
    });
  }
  scope.codiLocalAttachments = {activate, read, sent,
    handoff:(owner,id,value) => write(owner,'handoff/'+id,value,7*DAY),
    handoffs:owner => transaction((active,session,items,result) => {
      const rows = [];
      result(rows);
      if (!owner || owner !== active) return;
      const request = items.openCursor(IDBKeyRange.bound([owner,'handoff/'],[owner,'handoff/\uffff']));
      request.onsuccess = () => {
        const cursor = request.result;
        if (!cursor) return;
        if (cursor.value.expires > Date.now()) rows.push(cursor.value.value);
        cursor.continue();
      };
    }),
    delegation, draft:(owner,value) => write(owner,'draft',value,DAY),
    // 서버에 보낸 뒤 아직 답을 받지 못한 턴(requestId·글·첨부). 화면이 돌아오면 다시 보내지 않고 이 턴에 다시 붙는다.
    turn:(owner,value) => write(owner,'turn',value,DAY),
    // 서버가 그 턴을 받았다고 적는다(한 번의 읽고-쓰기). 이미 지운 턴은 되살리지 않는다.
    acceptTurn:(owner,requestId) => transaction((active,session,items) => {
      if (!owner || owner !== active) return;
      const req = items.get([owner,'turn']);
      req.onsuccess = () => {
        const row = req.result;
        if (row?.value?.requestId === requestId && !row.value.accepted && row.expires > Date.now())
          items.put({...row, value:{...row.value, accepted:true}});
      };
    }),
    purge:() => transaction((active,session,items) => prune(items))};
})(globalThis);
