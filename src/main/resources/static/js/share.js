// Mesin berbagi lokasi bersama untuk semua halaman Locana. Dipakai lewat window.LocanaShare.
(function () {
  const userId = window.LOCANA_USER_ID;
  if (!window.LOCANA_TOKEN || !userId) return;

  const KEY = 'locana_sharing';        // isinya userId pemilik status berbagi
  const LEASE = 'locana_share_lease';  // penanda tab mana yang sedang mengirim
  const TAB_ID = Math.random().toString(36).slice(2);

  let watchId = null;
  let heartbeat = null;
  let stomp = null;
  let lastPos = null;
  let lastError = '';

  const isActive = () => watchId !== null;

  function notify() {
    window.dispatchEvent(new CustomEvent('locana:share'));
    renderPill();
  }

  /* ---------- Koneksi kirim ---------- */
  function connect() {
    if (stomp) return;
    if (typeof SockJS === 'undefined' || typeof StompJs === 'undefined') return;
    stomp = new StompJs.Client({
      webSocketFactory: () => new SockJS('/ws?token=' + window.LOCANA_TOKEN),
      reconnectDelay: 4000
    });
    stomp.onConnect = () => { if (lastPos) kirim(lastPos); };
    stomp.activate();
  }

  function putuskan() {
    if (stomp) {
      stomp.deactivate();
      stomp = null;
    }
  }

  // hanya satu tab yang boleh mengirim pada satu waktu
  function bolehKirim() {
    const now = Date.now();
    try {
      const l = JSON.parse(localStorage.getItem(LEASE) || 'null');
      if (l && l.id !== TAB_ID && now - l.t < 15000) return false;
      localStorage.setItem(LEASE, JSON.stringify({ id: TAB_ID, t: now }));
    } catch (e) { /* abaikan */ }
    return true;
  }

  function kirim(p) {
    if (!stomp || !stomp.connected || !bolehKirim()) return;
    stomp.publish({
      destination: '/app/location.update',
      body: JSON.stringify({ lat: p.lat, lng: p.lng, accuracy: p.accuracy, ts: Date.now() })
    });
  }

  /* ---------- GPS ---------- */
  function mulaiWatch() {
    if (watchId !== null) return true;
    if (!navigator.geolocation) {
      lastError = 'Browser ini tidak mendukung akses lokasi.';
      return false;
    }
    connect();
    watchId = navigator.geolocation.watchPosition((pos) => {
      lastPos = { lat: pos.coords.latitude, lng: pos.coords.longitude, accuracy: pos.coords.accuracy };
      kirim(lastPos);
    }, (err) => {
      if (err.code === 1) { // izin lokasi ditolak -> berhenti total
        lastError = 'Izin lokasi ditolak. Aktifkan izin lokasi di pengaturan browser.';
        localStorage.removeItem(KEY);
        berhentiWatch();
        notify();
      } else {
        console.warn('Lokasi belum tersedia:', err.message); // timeout/sinyal lemah: tetap mencoba
      }
    }, { enableHighAccuracy: true, maximumAge: 5000, timeout: 30000 });
    // kirim ulang posisi terakhir tiap 10 detik, supaya pemantau baru tetap menerima
    heartbeat = setInterval(() => { if (lastPos) kirim(lastPos); }, 10000);
    lastError = '';
    return true;
  }

  function berhentiWatch() {
    if (watchId !== null) {
      navigator.geolocation.clearWatch(watchId);
      watchId = null;
    }
    if (heartbeat) {
      clearInterval(heartbeat);
      heartbeat = null;
    }
    lastPos = null;
    try {
      const l = JSON.parse(localStorage.getItem(LEASE) || 'null');
      if (l && l.id === TAB_ID) localStorage.removeItem(LEASE);
    } catch (e) { /* abaikan */ }
    putuskan();
  }

  /* ---------- API publik ---------- */
  function start() {
    if (!mulaiWatch()) {
      notify();
      return false;
    }
    localStorage.setItem(KEY, userId);
    notify();
    return true;
  }

  function stop() {
    localStorage.removeItem(KEY);
    berhentiWatch();
    notify();
  }

  window.LocanaShare = { start, stop, isActive, error: () => lastError };

  /* ---------- Penanda di header ---------- */
  function renderPill() {
    const head = document.querySelector('.db-head');
    if (!head) return;
    let pill = document.getElementById('sharePill');
    if (!isActive()) {
      if (pill) pill.remove();
      return;
    }
    if (pill) return;
    pill = document.createElement('button');
    pill.type = 'button';
    pill.id = 'sharePill';
    pill.className = 'sh-pill';
    pill.title = 'Klik untuk berhenti membagikan lokasi';
    pill.innerHTML = '<span class="sh-dot"></span><span class="sh-txt">Lokasi dibagikan</span>';
    pill.addEventListener('click', () => {
      if (confirm('Berhenti membagikan lokasimu?')) stop();
    });
    head.insertBefore(pill, document.getElementById('menuBtn'));
  }

  /* ---------- Sinkron antar tab ---------- */
  window.addEventListener('storage', (e) => {
    if (e.key !== KEY) return;
    if (localStorage.getItem(KEY) === userId) mulaiWatch();
    else berhentiWatch();
    notify();
  });

  // lepas penanda tab pengirim saat halaman ditinggalkan, supaya halaman berikutnya bisa langsung mengirim
  window.addEventListener('pagehide', () => {
    try {
      const l = JSON.parse(localStorage.getItem(LEASE) || 'null');
      if (l && l.id === TAB_ID) localStorage.removeItem(LEASE);
    } catch (e) { /* abaikan */ }
  });

  /* ---------- Lanjut otomatis saat halaman dibuka ---------- */
  async function lanjutkan() {
    const v = localStorage.getItem(KEY);
    if (!v) return;
    if (v !== userId) { // status milik akun lain di browser ini
      localStorage.removeItem(KEY);
      return;
    }
    try {
      if (navigator.permissions) {
        const st = await navigator.permissions.query({ name: 'geolocation' });
        if (st.state !== 'granted') { // jangan memunculkan permintaan izin tanpa aksi pengguna
          localStorage.removeItem(KEY);
          return;
        }
      }
    } catch (e) { /* browser tanpa Permissions API: tetap coba */ }
    if (mulaiWatch()) notify();
  }
  lanjutkan();
})();