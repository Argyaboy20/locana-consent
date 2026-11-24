(function () {
  const listEl = document.getElementById('historyList');
  const emptyEl = document.getElementById('historyEmpty');
  const tabs = document.querySelectorAll('[data-filter]');
  let semua = [];
  let filterAktif = 'ALL';

  function formatDurasi(menit) {
    if (menit == null) return 'sampai dicabut';
    if (menit < 60) return `${menit} menit`;
    const jam = Math.round(menit / 60);
    return jam >= 24 && jam % 24 === 0 ? `${jam / 24} hari` : `${jam} jam`;
  }

  function formatWaktu(iso) {
    const selisih = Date.now() - new Date(iso).getTime();
    const menit = Math.floor(selisih / 60000);
    if (menit < 1) return 'Baru saja';
    if (menit < 60) return `${menit} menit lalu`;
    const jam = Math.floor(menit / 60);
    if (jam < 24) return `${jam} jam lalu`;
    const hari = Math.floor(jam / 24);
    if (hari < 30) return `${hari} hari lalu`;
    return new Date(iso).toLocaleDateString('id-ID', { day: 'numeric', month: 'short', year: 'numeric' });
  }

  // OUT = aku pemantau, IN = aku pemilik lokasi
  function deskripsi(e) {
    const n = e.otherUsername;
    const out = e.direction === 'OUT';
    switch (e.type) {
      case 'REQUEST_SENT':     return { teks: `Kamu meminta memantau ${n}`, badge: 'Permintaan', kelas: 'badge-permanent' };
      case 'REQUEST_RECEIVED': return { teks: `${n} meminta memantaumu`, badge: 'Permintaan', kelas: 'badge-permanent' };
      case 'APPROVED':
        return {
          teks: out
            ? `${n} menyetujui permintaanmu (${formatDurasi(e.durationMinutes)})`
            : `Kamu mengizinkan ${n} memantau (${formatDurasi(e.durationMinutes)})`,
          badge: 'Disetujui', kelas: 'badge-active'
        };
      case 'REJECTED':
        return { teks: out ? `${n} menolak permintaanmu` : `Kamu menolak permintaan ${n}`, badge: 'Ditolak', kelas: 'badge-expired' };
      case 'GRANT_REVOKED':
        return { teks: out ? `${n} mencabut izinmu` : `Kamu mencabut izin ${n}`, badge: 'Dicabut', kelas: 'badge-expired' };
      case 'GRANT_EXPIRED':
        return { teks: out ? `Izinmu memantau ${n} berakhir` : `Izin ${n} memantaumu berakhir`, badge: 'Kedaluwarsa', kelas: 'badge-neutral' };
      case 'REQUEST_EXPIRED':
        return { teks: out ? `Permintaanmu ke ${n} kedaluwarsa tanpa jawaban` : `Permintaan dari ${n} kedaluwarsa`, badge: 'Kedaluwarsa', kelas: 'badge-neutral' };
      default:
        return { teks: `${e.type} · ${n}`, badge: '-', kelas: 'badge-neutral' };
    }
  }

  function render() {
    listEl.innerHTML = '';
    const data = filterAktif === 'ALL' ? semua : semua.filter(e => e.direction === filterAktif);
    emptyEl.hidden = data.length > 0;
    data.forEach(e => {
      const d = deskripsi(e);
      const li = document.createElement('li');
      li.className = 'history-item';

      const avatar = document.createElement('div');
      avatar.className = 'history-avatar';
      avatar.textContent = (e.otherUsername || '?').charAt(0).toUpperCase();

      const isi = document.createElement('div');
      isi.className = 'history-body';
      const teks = document.createElement('div');
      teks.className = 'history-text';
      teks.textContent = d.teks;
      const waktu = document.createElement('div');
      waktu.className = 'history-time';
      waktu.textContent = formatWaktu(e.at);
      waktu.title = new Date(e.at).toLocaleString('id-ID');
      isi.append(teks, waktu);

      const badge = document.createElement('span');
      badge.className = `badge ${d.kelas}`;
      badge.textContent = d.badge;

      li.append(avatar, isi, badge);
      listEl.appendChild(li);
    });
  }

  tabs.forEach(t => t.addEventListener('click', () => {
    filterAktif = t.dataset.filter;
    tabs.forEach(x => x.classList.toggle('active', x === t));
    render();
  }));

  async function muat() {
    try {
      const res = await fetch('/api/consent/history', { headers: { Authorization: 'Bearer ' + window.LOCANA_TOKEN } });
      if (!res.ok) throw new Error(res.status);
      semua = await res.json();
    } catch (err) {
      semua = [];
      console.error('Gagal memuat riwayat', err);
    }
    render();
  }
  muat();
})();