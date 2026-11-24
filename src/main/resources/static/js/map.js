const $ = (id) => document.getElementById(id);
const authHeader = () => ({ 'Authorization': 'Bearer ' + window.LOCANA_TOKEN });
const ME = window.LOCANA_USER_ID;

/* ---------- Peta: awal tampil seluruh Indonesia ---------- */
const map = L.map('map', { zoomControl: false }).setView([-2.5, 118.0], 5);
L.control.zoom({ position: 'topright' }).addTo(map);
L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
  attribution: '&copy; OpenStreetMap contributors'
}).addTo(map);

/* ---------- State ---------- */
const targets = new Map(); // ownerId -> { username, marker, lat, lng, ts, sub }
let selectedId = null;     // target yang detailnya ditampilkan
let followId = null;       // target yang diikuti kamera secara live

// geser peta manual = berhenti diikuti, supaya kamera tidak ditarik balik
map.on('dragstart', () => { followId = null; });

/* ---------- Helper ---------- */
function el(tag, cls, text) {
  const e = document.createElement(tag);
  if (cls) e.className = cls;
  if (text !== undefined) e.textContent = text;
  return e;
}

function ago(ts) {
  const d = Math.max(0, Math.round((Date.now() - ts) / 1000));
  if (d < 5) return 'baru saja';
  if (d < 60) return d + ' dtk lalu';
  if (d < 3600) return Math.floor(d / 60) + ' mnt lalu';
  return Math.floor(d / 3600) + ' jam lalu';
}

const isLive = (t) => t.ts > 0 && Date.now() - t.ts < 25000;

/* ---------- Tampilan ---------- */
function render() {
  const list = $('targetList');
  list.innerHTML = '';
  if (!targets.size) {
    list.appendChild(el('li', 'db-empty', 'Belum ada izin aktif untuk dipantau'));
  }
  targets.forEach((t, id) => {
    const live = isLive(t);
    const li = el('li', 'db-item mp-item' + (id === selectedId ? ' sel' : ''));
    li.appendChild(el('div', 'db-av', t.username.charAt(0).toUpperCase()));
    const info = el('div', 'db-info');
    info.appendChild(el('div', 'db-name', t.username));
    info.appendChild(el('span', 'db-badge ' + (live ? 'db-b-active' : 'mp-b-off'),
      live ? 'Live' : (t.ts ? 'Terakhir ' + ago(t.ts) : 'Belum ada data')));
    li.appendChild(info);
    li.onclick = () => pilih(id);
    list.appendChild(li);
  });
  renderDetail();
}

function renderDetail() {
  const box = $('detail');
  const t = targets.get(selectedId);
  if (!t) { box.classList.add('mp-hidden'); return; }
  box.classList.remove('mp-hidden');
  $('dName').textContent = t.username;
  $('dStatus').textContent = isLive(t) ? 'Live' : (t.ts ? 'Tidak aktif' : 'Belum ada data');
  $('dTime').textContent = t.ts ? ago(t.ts) : '-';
  $('dCoord').textContent = t.marker ? t.lat.toFixed(5) + ', ' + t.lng.toFixed(5) : '-';
}

function pilih(id) {
  selectedId = id;
  followId = id;
  const t = targets.get(id);
  if (t && t.marker) {
    map.flyTo(t.marker.getLatLng(), Math.max(map.getZoom(), 16), { duration: 1.5 });
  }
  render();
}

function namaEl(nama) {
  const s = document.createElement('span');
  s.textContent = nama;
  return s;
}

/* ---------- Posisi masuk ---------- */
function onLocation(id, lat, lng) {
  const t = targets.get(id);
  if (!t) return;
  t.lat = lat;
  t.lng = lng;
  t.ts = Date.now();

  const first = !t.marker;
  if (first) {
    t.marker = L.marker([lat, lng]).addTo(map);
    t.marker.bindTooltip(namaEl(t.username), { permanent: true, direction: 'right' });
    t.marker.on('click', () => pilih(id));
    if (selectedId === null) { selectedId = id; followId = id; }
  } else {
    t.marker.setLatLng([lat, lng]);
  }

  if (followId === id) {
    if (first) map.flyTo([lat, lng], 16, { duration: 2 }); // dari peta Indonesia ke lokasi target
    else map.panTo([lat, lng], { animate: true, duration: 1 });
  }
  render();
}

/* ---------- Daftar target + langganan ---------- */
function langganan(id, t) {
  t.sub = stomp.subscribe('/topic/location.' + id + '.' + ME, (msg) => {
    const { lat, lng } = JSON.parse(msg.body);
    onLocation(id, lat, lng);
  });
}

function sinkron(owners) {
  const ids = new Set(owners.map(g => g.ownerId));

  // izin yang sudah tidak aktif: lepas langganan dan hapus marker
  targets.forEach((t, id) => {
    if (ids.has(id)) return;
    if (t.sub) { try { t.sub.unsubscribe(); } catch (e) { /* abaikan */ } }
    if (t.marker) map.removeLayer(t.marker);
    targets.delete(id);
    if (followId === id) followId = null;
    if (selectedId === id) selectedId = null;
  });

  owners.forEach(g => {
    const nama = g.ownerUsername || ('Pengguna ' + g.ownerId);
    let t = targets.get(g.ownerId);
    if (!t) {
      t = { username: nama, marker: null, lat: 0, lng: 0, ts: 0, sub: null };
      targets.set(g.ownerId, t);
    } else {
      t.username = nama;
      if (t.marker) t.marker.setTooltipContent(namaEl(nama));
    }
    if (!t.sub && stomp.connected) langganan(g.ownerId, t);
  });
  render();
}

async function loadTargets() {
  try {
    const res = await fetch('/api/consent/grants/i-can-watch', { headers: authHeader() });
    if (res.status === 401 || res.status === 403) {
      localStorage.removeItem('locana_token');
      localStorage.removeItem('locana_userId');
      window.location.href = '/login';
      return;
    }
    if (!res.ok) throw new Error('HTTP ' + res.status);
    sinkron(await res.json());
  } catch (ex) {
    const list = $('targetList');
    list.innerHTML = '';
    list.appendChild(el('li', 'db-empty', 'Gagal memuat daftar. Coba muat ulang halaman.'));
  }
}

/* ---------- Koneksi pantau (terima posisi + notifikasi izin) ---------- */
const stomp = new StompJs.Client({
  webSocketFactory: () => new SockJS('/ws?token=' + window.LOCANA_TOKEN),
  reconnectDelay: 4000 // sambung ulang otomatis kalau koneksi putus
});

stomp.onConnect = () => {
  targets.forEach(t => { t.sub = null; }); // langganan lama hilang bersama koneksi
  stomp.subscribe('/topic/consent.' + ME, () => loadTargets()); // izin disetujui/dicabut
  loadTargets();
};
stomp.onStompError = (f) => console.warn('STOMP:', f.headers && f.headers.message);
stomp.activate();

setInterval(loadTargets, 30000); // izin yang kedaluwarsa sendiri ikut terbaca
setInterval(render, 5000);       // segarkan teks "x detik lalu"

/* ---------- Tombol bagikan lokasi ---------- */
function renderShare() {
  const on = window.LocanaShare && window.LocanaShare.isActive();
  const btn = $('shareToggleBtn');
  btn.textContent = on ? 'Berhenti bagikan' : 'Mulai bagikan';
  btn.className = 'db-btn ' + (on ? 'db-btn-danger' : 'db-btn-primary');
  const st = $('shareStatus');
  st.textContent = on ? 'Sedang dibagikan secara live' : 'Tidak dibagikan';
  st.className = on ? 'on' : '';
  $('shareMsg').textContent = window.LocanaShare ? window.LocanaShare.error() : '';
}

$('shareToggleBtn').addEventListener('click', () => {
  if (!window.LocanaShare) return;
  if (window.LocanaShare.isActive()) window.LocanaShare.stop();
  else window.LocanaShare.start();
  renderShare();
});
window.addEventListener('locana:share', renderShare);
renderShare();

/* ---------- Panel (HP) ---------- */
$('panelToggle').addEventListener('click', () => $('panel').classList.toggle('mp-collapsed'));