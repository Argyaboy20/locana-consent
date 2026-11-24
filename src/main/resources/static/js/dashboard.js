const authHeader = () => ({ 'Authorization': 'Bearer ' + window.LOCANA_TOKEN, 'Content-Type': 'application/json' });

/* ---------- Helper ---------- */
function el(tag, cls, text) {
  const e = document.createElement(tag);
  if (cls) e.className = cls;
  if (text !== undefined) e.textContent = text;
  return e;
}

async function getJson(url) {
  const res = await fetch(url, { headers: authHeader() });
  if (res.status === 401 || res.status === 403) {
    localStorage.removeItem('locana_token');
    localStorage.removeItem('locana_userId');
    window.location.href = '/login';
    throw new Error('unauthorized');
  }
  if (!res.ok) throw new Error('HTTP ' + res.status);
  return res.json();
}

// Pakai username kalau server sudah mengirimnya (Langkah 3b), kalau belum tampil "Pengguna <id>"
function namaPengguna(username, id) {
  return username || ('Pengguna ' + id);
}

function setEmpty(list, teks) {
  list.innerHTML = '';
  list.appendChild(el('li', 'db-empty', teks));
}

function formatSisaWaktu(validUntil) {
  if (!validUntil) return { teks: 'Sampai dicabut manual', aktif: true, kelas: 'db-b-permanent' };
  const sisaMs = new Date(validUntil).getTime() - Date.now();
  if (sisaMs <= 0) return { teks: 'Kedaluwarsa', aktif: false, kelas: 'db-b-expired' };
  const totalMenit = Math.floor(sisaMs / 60000);
  const jam = Math.floor(totalMenit / 60);
  const menit = totalMenit % 60;
  const teks = jam > 0 ? `Aktif · sisa ${jam}j ${menit}m` : `Aktif · sisa ${menit}m`;
  return { teks, aktif: true, kelas: 'db-b-active' };
}

// Baris orang: avatar inisial + nama + (opsional) badge + tombol-tombol
function barisOrang(nama, status, aksi) {
  const li = el('li', 'db-item');
  li.appendChild(el('div', 'db-av', nama.charAt(0).toUpperCase()));

  const info = el('div', 'db-info');
  info.appendChild(el('div', 'db-name', nama));
  if (status) info.appendChild(el('span', 'db-badge ' + status.kelas, status.teks));
  li.appendChild(info);

  if (aksi && aksi.length) {
    const act = el('div', 'db-act');
    aksi.forEach(a => act.appendChild(a));
    li.appendChild(act);
  }
  return li;
}

/* ---------- Form minta pantau ---------- */
document.getElementById('requestForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const btn = document.getElementById('requestBtn');
  const msgEl = document.getElementById('requestMsg');
  const input = document.getElementById('targetUsername');
  msgEl.className = 'db-msg';
  msgEl.textContent = '';
  btn.disabled = true;
  try {
    const res = await fetch('/api/consent/request', {
      method: 'POST', headers: authHeader(),
      body: JSON.stringify({ targetUsername: input.value })
    });
    if (res.ok) {
      msgEl.classList.add('ok');
      msgEl.textContent = 'Permintaan terkirim, menunggu persetujuan.';
      input.value = '';
    } else {
      msgEl.classList.add('err');
      msgEl.textContent = 'Gagal mengirim permintaan.';
    }
  } catch (ex) {
    msgEl.classList.add('err');
    msgEl.textContent = 'Tidak bisa terhubung ke server.';
  } finally {
    btn.disabled = false;
  }
});

/* ---------- Daftar izin ---------- */
function renderWatchingMe(daftar) {
  const list = document.getElementById('watchingMeList');
  document.getElementById('statWatching').textContent =
    daftar.filter(g => formatSisaWaktu(g.validUntil).aktif).length;
  if (!daftar.length) return setEmpty(list, 'Belum ada yang memantau');

  list.innerHTML = '';
  daftar.forEach(g => {
    const btn = el('button', 'db-btn db-btn-danger', 'Cabut izin');
    btn.onclick = async () => {
      const yakin = confirm('Yakin cabut akses pemantau ini?\nDia akan langsung kehilangan akses melihat lokasimu.');
      if (!yakin) return;
      await fetch(`/api/consent/grants/${g.id}/revoke`, { method: 'POST', headers: authHeader() });
      loadGrants();
    };
    const nama = namaPengguna(g.granteeUsername, g.granteeId);
    list.appendChild(barisOrang(nama, formatSisaWaktu(g.validUntil), [btn]));
  });
}

function renderICanWatch(daftar) {
  const list = document.getElementById('iCanWatchList');
  document.getElementById('statICanWatch').textContent = daftar.length;
  if (!daftar.length) return setEmpty(list, 'Belum ada izin aktif');

  list.innerHTML = '';
  daftar.forEach(g => {
    const lihat = el('a', 'db-btn db-btn-ghost', 'Lihat di Peta');
    lihat.href = '/map';
    const status = g.validUntil !== undefined ? formatSisaWaktu(g.validUntil) : null;
    const nama = namaPengguna(g.ownerUsername, g.ownerId);
    list.appendChild(barisOrang(nama, status, [lihat]));
  });
}

async function loadGrants() {
  try {
    const [watchingMe, iCanWatch] = await Promise.all([
      getJson('/api/consent/grants/outgoing-to-me'),
      getJson('/api/consent/grants/i-can-watch'),
    ]);
    renderWatchingMe(watchingMe);
    renderICanWatch(iCanWatch);
  } catch (ex) {
    if (ex.message === 'unauthorized') return;
    setEmpty(document.getElementById('watchingMeList'), 'Gagal memuat data. Coba muat ulang halaman.');
    setEmpty(document.getElementById('iCanWatchList'), 'Gagal memuat data. Coba muat ulang halaman.');
  }
}
loadGrants();
setInterval(loadGrants, 30000); // refresh badge countdown tiap 30 detik

/* ---------- Permintaan masuk ---------- */
function updateIncomingCount() {
  const list = document.getElementById('incomingRequests');
  const n = list.querySelectorAll('.db-item').length;
  document.getElementById('incomingCount').textContent = n;
  document.getElementById('statIncoming').textContent = n;
  if (n === 0) setEmpty(list, 'Tidak ada permintaan baru');
}

function renderIncomingRequest(body) {
  const list = document.getElementById('incomingRequests');
  if (list.querySelector(`[data-request-id="${body.requestId}"]`)) return;
  const kosong = list.querySelector('.db-empty');
  if (kosong) kosong.remove();

  const select = document.createElement('select');
  [['60', '1 jam'], ['480', '8 jam'], ['1440', '24 jam'], ['', 'Sampai dicabut']].forEach(([val, label]) => {
    const opt = document.createElement('option');
    opt.value = val;
    opt.textContent = label;
    select.appendChild(opt);
  });

  const setuju = el('button', 'db-btn db-btn-primary', 'Setujui');
  const tolak = el('button', 'db-btn db-btn-danger', 'Tolak');

  const nama = namaPengguna(body.requesterUsername, body.requesterId);
  const li = barisOrang(nama, null, [select, setuju, tolak]);
  li.dataset.requestId = body.requestId;
  setuju.onclick = () => respondRequest(body.requestId, true, select.value, li);
  tolak.onclick = () => respondRequest(body.requestId, false, null, li);

  list.appendChild(li);
  updateIncomingCount();
}

function respondRequest(requestId, approve, durationMinutes, liEl) {
  stomp.publish({
    destination: '/app/consent.respond',
    body: JSON.stringify({
      requestId, approve,
      durationMinutes: durationMinutes ? parseInt(durationMinutes) : null
    })
  });
  liEl.remove();
  updateIncomingCount();
  loadGrants();
}

/* ---------- Notifikasi consent real-time ---------- */
const socket = new SockJS('/ws?token=' + window.LOCANA_TOKEN);
const stomp = new StompJs.Client({ webSocketFactory: () => socket });
stomp.onConnect = () => {
  stomp.subscribe('/topic/consent.' + window.LOCANA_USER_ID, (msg) => {
    const body = JSON.parse(msg.body);
    if (body.type === 'NEW_REQUEST') {
      renderIncomingRequest(body);
    } else {
      loadGrants();
    }
  });
};
stomp.activate();

/* ---------- Muat permintaan pending saat halaman dibuka ---------- */
async function loadIncoming() {
  try {
    const daftar = await getJson('/api/consent/requests/incoming');
    daftar.forEach(r => renderIncomingRequest(r));
  } catch (ex) {
    // kegagalan memuat tidak menghentikan halaman; notifikasi real-time tetap jalan
  }
}
loadIncoming();