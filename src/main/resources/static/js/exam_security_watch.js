/**
 * F2R 시험 감시 모드(/easy/exam-security/watch, 원장 2026-12-19).
 *
 * 감독관 휴대폰의 코디 앱이 시험 동안 주변 와이파이·블루투스 신호를 주기적으로 읽는다. 시험 전 빈 교실에서 잰 「기준」에 없던 신호가
 * 가까이(신호 세기 기준 이상) 새로 나타나면 「확인 필요」로 알린다. 휴대폰 핫스팟처럼 보이는 와이파이와 알려진 스마트안경 블루투스는
 * 먼 신호라도 알린다.
 * - 판정하지 않는다: 결과는 「의심 없음 / 확인 필요」뿐이고 처리는 감독관이 한다.
 * - 이름·주소는 코디 앱이 가려서 넘긴다(짧은 표시값만). 서버로 보내지 않고 이 화면에만 둔다.
 * - 못 잡는 것: 비행모드에서 도는 AI, 이동통신 직접 연결, 조용한 이어폰, 신호 없는 카메라(LIMITS.md).
 */
(function (root, factory) {
  const api = factory();
  if (typeof module === 'object' && module.exports) module.exports = api;
  else root.ExamWatch = api;
  if (typeof document !== 'undefined') {
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', api.mountPage);
    else api.mountPage();
  }
})(typeof self !== 'undefined' ? self : this, function () {
  const DEFAULTS = { nearRssi: -70, intervalMs: 40000 };
  const KIND_LABEL = {
    hotspot: '휴대폰 핫스팟처럼 보이는 와이파이',
    hidden: '이름을 숨긴 와이파이',
    router: '와이파이 공유기',
    glasses: '스마트안경 블루투스',
    other: '블루투스 기기',
  };
  const ALWAYS = { hotspot: true, glasses: true };

  /** 한 번 읽은 결과를 [{source, id, kind, rssi}] 한 줄로 편다. */
  function flatten(scan) {
    const out = [];
    for (const w of (scan && scan.wifi) || []) out.push({ source: 'wifi', id: w.id, kind: w.kind, rssi: w.rssi });
    for (const b of (scan && scan.ble) || []) out.push({ source: 'ble', id: b.id, kind: b.kind, rssi: b.rssi });
    return out;
  }

  /** 기준(빈 교실) 표시값 모음. 여러 번 읽은 것을 합친다. */
  function baselineOf(scans) {
    const ids = new Set();
    for (const scan of scans || []) for (const d of flatten(scan)) ids.add(d.source + ':' + d.id);
    return ids;
  }

  /** 기준에 없던 신호 중 알릴 것: 가까운 것, 또는 핫스팟·스마트안경. 센 것부터. */
  function newSignals(baseline, scan, nearRssi) {
    const near = typeof nearRssi === 'number' ? nearRssi : DEFAULTS.nearRssi;
    const seen = baseline || new Set();
    return flatten(scan)
      .filter((d) => !seen.has(d.source + ':' + d.id))
      .filter((d) => ALWAYS[d.kind] || (typeof d.rssi === 'number' && d.rssi >= near))
      .sort((a, b) => (b.rssi || -999) - (a.rssi || -999));
  }

  /** 신호 세기를 사람 말로. */
  function closeness(rssi) {
    if (typeof rssi !== 'number') return '세기 모름';
    if (rssi >= -60) return '아주 가까움';
    if (rssi >= -70) return '가까움';
    return '멂';
  }

  /** 화면 결과: NONE(의심 없음) / REVIEW(확인 필요). 「부정행위」라고 쓰지 않는다. */
  function verdict(signals) {
    if (!signals || signals.length === 0) return { level: 'NONE', title: '의심 없음', detail: '기준에 없던 가까운 신호가 없습니다.' };
    const lines = signals.slice(0, 5).map((s) => (KIND_LABEL[s.kind] || '기기') + ' · ' + closeness(s.rssi));
    return { level: 'REVIEW', title: '확인 필요 ' + signals.length + '건', detail: lines.join('\n') };
  }

  function mountPage() {
    const app = document.getElementById('watchApp');
    if (!app) return;
    const plugin = window.Capacitor && window.Capacitor.Plugins && window.Capacitor.Plugins.CodiExamWatch;
    const baseBtn = document.getElementById('watchBase');
    const startBtn = document.getElementById('watchStart');
    const stopBtn = document.getElementById('watchStop');
    const status = document.getElementById('watchStatus');
    const result = document.getElementById('watchResult');
    const log = document.getElementById('watchLog');
    let baseline = null;
    let timer = null;
    let lock = null;
    const reported = new Set();

    function say(text) { status.textContent = text; }
    function show(v) {
      result.dataset.level = v.level;
      result.querySelector('strong').textContent = v.title;
      result.querySelector('span').textContent = v.detail;
    }
    function note(text) {
      const li = document.createElement('li');
      li.textContent = new Date().toLocaleTimeString('ko-KR', { hour: '2-digit', minute: '2-digit' }) + ' ' + text;
      log.prepend(li);
    }
    async function readOnce() {
      const scan = await plugin.scan();
      if (scan.wifiOn === false && scan.bluetoothOn === false) say('와이파이와 블루투스가 모두 꺼져 있어요. 둘 다 켜 주세요(연결은 안 해도 됩니다).');
      return scan;
    }

    if (!plugin) {
      say('이 화면은 코디 앱에서 열어야 주변 신호를 읽을 수 있어요.');
      baseBtn.disabled = true;
      return;
    }

    baseBtn.addEventListener('click', async () => {
      baseBtn.disabled = true;
      say('빈 교실 기준을 재는 중입니다(약 15초). 학생이 들어오기 전에 눌러 주세요.');
      try {
        const first = await readOnce();
        const second = await readOnce();
        baseline = baselineOf([first, second]);
        reported.clear();
        say('기준 ' + baseline.size + '개를 기억했습니다. 시험이 시작되면 [감시 시작]을 누르세요.');
        note('기준 ' + baseline.size + '개');
        startBtn.disabled = false;
      } catch (e) {
        say((e && e.message) || '신호를 읽지 못했어요.');
      } finally {
        baseBtn.disabled = false;
      }
    });

    async function tick() {
      try {
        const signals = newSignals(baseline, await readOnce());
        show(verdict(signals));
        for (const s of signals) {
          const key = s.source + ':' + s.id;
          if (reported.has(key)) continue;
          reported.add(key);
          note('확인 필요: ' + (KIND_LABEL[s.kind] || '기기') + ' · ' + closeness(s.rssi));
          if (navigator.vibrate) navigator.vibrate(300);
        }
      } catch (e) {
        say((e && e.message) || '신호를 읽지 못했어요. 다음 차례에 다시 읽습니다.');
      }
    }

    startBtn.addEventListener('click', async () => {
      if (!baseline) return;
      startBtn.disabled = true;
      stopBtn.disabled = false;
      baseBtn.disabled = true;
      try { if (navigator.wakeLock) lock = await navigator.wakeLock.request('screen'); } catch (e) { lock = null; }
      say('감시 중입니다. 화면을 켜 둔 채 교탁에 두세요. 약 40초마다 읽습니다.');
      note('감시 시작');
      tick();
      timer = setInterval(tick, DEFAULTS.intervalMs);
    });

    stopBtn.addEventListener('click', () => {
      clearInterval(timer);
      timer = null;
      if (lock) { lock.release().catch(() => {}); lock = null; }
      startBtn.disabled = false;
      stopBtn.disabled = true;
      baseBtn.disabled = false;
      say('감시를 멈췄습니다.');
      note('감시 멈춤');
    });
  }

  return { DEFAULTS, KIND_LABEL, flatten, baselineOf, newSignals, closeness, verdict, mountPage };
});
