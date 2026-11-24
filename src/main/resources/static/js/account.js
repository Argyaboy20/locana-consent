const authHeader = () => ({ 'Authorization': 'Bearer ' + window.LOCANA_TOKEN, 'Content-Type': 'application/json' });
const $ = (id) => document.getElementById(id);

const USERNAME_RE = /^[A-Za-z0-9_]{3,30}$/;
const EMAIL_RE = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;

let asli = { username: '', email: '' };

function bersihkanSesi() {
  localStorage.removeItem('locana_token');
  localStorage.removeItem('locana_userId');
  localStorage.removeItem('locana_sharing');
  localStorage.removeItem('locana_share_lease');
}

function sesiHabis(res) {
  if (res.status === 401 || res.status === 403) {
    bersihkanSesi();
    window.location.href = '/login';
    return true;
  }
  return false;
}

async function bacaError(res, cadangan) {
  try {
    const j = await res.json();
    return j.error || cadangan;
  } catch (ex) {
    return cadangan;
  }
}

function setMsg(id, teks, ok) {
  const e = $(id);
  e.className = 'db-msg' + (teks ? (ok ? ' ok' : ' err') : '');
  e.textContent = teks;
}

/* ---------- Tampilan profil ---------- */
function tampilkanAvatar(avatar, username) {
  const box = $('avatar');
  box.innerHTML = '';
  if (avatar) {
    const img = document.createElement('img');
    img.alt = 'Foto profil';
    img.src = avatar;
    box.appendChild(img);
  } else {
    box.textContent = (username || '?').charAt(0).toUpperCase();
  }
  $('photoDelete').classList.toggle('ac-hidden', !avatar);
}

function isiProfil(me) {
  asli = { username: me.username, email: me.email };
  $('username').value = me.username;
  $('email').value = me.email;
  $('newPassword').value = '';
  $('currentPassword').value = '';
  $('confirmName').textContent = me.username;
  tampilkanAvatar(me.avatar, me.username);
  perbarui();
}

async function muatProfil() {
  try {
    const res = await fetch('/api/account/me', { headers: authHeader() });
    if (sesiHabis(res)) return;
    if (!res.ok) throw new Error('HTTP ' + res.status);
    const me = await res.json();
    const tgl = new Date(me.createdAt).toLocaleDateString('id-ID', { day: 'numeric', month: 'long', year: 'numeric' });
    $('joined').textContent = 'Bergabung sejak ' + tgl;
    isiProfil(me);
  } catch (ex) {
    setMsg('saveMsg', 'Gagal memuat profil. Coba muat ulang halaman.', false);
  }
}
muatProfil();

/* ---------- Form edit ---------- */
function perbarui() {
  const emailBerubah = $('email').value.trim() !== asli.email;
  const passBaru = $('newPassword').value !== '';
  const berubah = $('username').value.trim() !== asli.username || emailBerubah || passBaru;
  $('currentWrap').classList.toggle('ac-hidden', !(emailBerubah || passBaru));
  $('saveBtn').disabled = !berubah;
}
['username', 'email', 'newPassword'].forEach(id => $(id).addEventListener('input', perbarui));

$('profileForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  setMsg('saveMsg', '', true);

  const username = $('username').value.trim();
  const email = $('email').value.trim();
  const newPassword = $('newPassword').value;
  const currentPassword = $('currentPassword').value;

  if (username !== asli.username && !USERNAME_RE.test(username)) {
    return setMsg('saveMsg', 'Username 3-30 karakter, hanya huruf, angka, dan _', false);
  }
  if (email !== asli.email && !EMAIL_RE.test(email)) {
    return setMsg('saveMsg', 'Format email tidak valid', false);
  }
  if (newPassword && newPassword.length < 8) {
    return setMsg('saveMsg', 'Password baru minimal 8 karakter', false);
  }
  if ((email !== asli.email || newPassword) && !currentPassword) {
    return setMsg('saveMsg', 'Isi password saat ini untuk mengganti email atau password', false);
  }

  const btn = $('saveBtn');
  btn.disabled = true;
  btn.textContent = 'Menyimpan...';
  try {
    const res = await fetch('/api/account/me', {
      method: 'PUT', headers: authHeader(),
      body: JSON.stringify({ username, email, newPassword, currentPassword })
    });
    if (sesiHabis(res)) return;
    if (!res.ok) {
      setMsg('saveMsg', await bacaError(res, 'Gagal menyimpan perubahan.'), false);
      return;
    }
    const data = await res.json();
    // token diterbitkan ulang karena membawa username
    localStorage.setItem('locana_token', data.token);
    window.LOCANA_TOKEN = data.token;
    asli = { username: data.username, email: data.email };
    $('username').value = data.username;
    $('email').value = data.email;
    $('newPassword').value = '';
    $('currentPassword').value = '';
    $('confirmName').textContent = data.username;
    if (!$('avatar').querySelector('img')) $('avatar').textContent = data.username.charAt(0).toUpperCase();
    setMsg('saveMsg', 'Perubahan tersimpan.', true);
  } catch (ex) {
    setMsg('saveMsg', 'Tidak bisa terhubung ke server.', false);
  } finally {
    btn.textContent = 'Simpan Perubahan';
    perbarui();
  }
});

/* ---------- Foto profil ---------- */
// Potong persegi dari tengah, kecilkan ke 256x256, simpan sebagai JPEG
function kecilkanFoto(file) {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file);
    const img = new Image();
    img.onload = () => {
      URL.revokeObjectURL(url);
      const sisi = Math.min(img.width, img.height);
      const sx = (img.width - sisi) / 2;
      const sy = (img.height - sisi) / 2;
      const canvas = document.createElement('canvas');
      canvas.width = 256;
      canvas.height = 256;
      const ctx = canvas.getContext('2d');
      ctx.fillStyle = '#fff';
      ctx.fillRect(0, 0, 256, 256);
      ctx.drawImage(img, sx, sy, sisi, sisi, 0, 0, 256, 256);
      let kualitas = 0.85;
      let out = canvas.toDataURL('image/jpeg', kualitas);
      while (out.length > 100000 && kualitas > 0.4) {
        kualitas -= 0.1;
        out = canvas.toDataURL('image/jpeg', kualitas);
      }
      resolve(out);
    };
    img.onerror = () => { URL.revokeObjectURL(url); reject(new Error('gambar')); };
    img.src = url;
  });
}

$('photoBtn').addEventListener('click', () => $('photoInput').click());

$('photoInput').addEventListener('change', async () => {
  const file = $('photoInput').files[0];
  $('photoInput').value = '';
  if (!file) return;
  setMsg('photoMsg', '', true);
  if (!file.type.startsWith('image/')) return setMsg('photoMsg', 'File harus berupa gambar.', false);
  if (file.size > 10 * 1024 * 1024) return setMsg('photoMsg', 'Ukuran foto maksimal 10 MB.', false);

  $('photoBtn').disabled = true;
  try {
    const dataUrl = await kecilkanFoto(file);
    const res = await fetch('/api/account/avatar', {
      method: 'PUT', headers: authHeader(), body: JSON.stringify({ avatar: dataUrl })
    });
    if (sesiHabis(res)) return;
    if (!res.ok) {
      setMsg('photoMsg', await bacaError(res, 'Gagal menyimpan foto.'), false);
      return;
    }
    tampilkanAvatar(dataUrl, asli.username);
    setMsg('photoMsg', 'Foto profil diperbarui.', true);
  } catch (ex) {
    setMsg('photoMsg', 'Foto tidak bisa dibaca. Coba gambar lain.', false);
  } finally {
    $('photoBtn').disabled = false;
  }
});

$('photoDelete').addEventListener('click', async () => {
  setMsg('photoMsg', '', true);
  try {
    const res = await fetch('/api/account/avatar', { method: 'DELETE', headers: authHeader() });
    if (sesiHabis(res)) return;
    if (!res.ok) throw new Error('HTTP ' + res.status);
    tampilkanAvatar(null, asli.username);
    setMsg('photoMsg', 'Foto profil dihapus.', true);
  } catch (ex) {
    setMsg('photoMsg', 'Gagal menghapus foto.', false);
  }
});

/* ---------- Keluar Akun ---------- */
$('logoutAccountBtn').addEventListener('click', () => {
  if (!confirm('Keluar dari akun ini?')) return;
  bersihkanSesi();
  window.location.href = '/';
});

/* ---------- Hapus Akun ---------- */
const modal = $('deleteModal');
const input = $('confirmInput');
const btnHapus = $('deleteConfirm');

function bukaModal() {
  if (!asli.username) return;
  input.value = '';
  $('deleteMsg').textContent = '';
  btnHapus.disabled = true;
  modal.classList.add('ac-open');
  input.focus();
}

function tutupModal() {
  modal.classList.remove('ac-open');
}

$('deleteOpenBtn').addEventListener('click', bukaModal);
$('deleteCancel').addEventListener('click', tutupModal);
modal.addEventListener('click', (e) => { if (e.target === modal) tutupModal(); });
document.addEventListener('keydown', (e) => { if (e.key === 'Escape') tutupModal(); });

input.addEventListener('input', () => {
  btnHapus.disabled = !(asli.username && input.value === asli.username);
});

btnHapus.addEventListener('click', async () => {
  btnHapus.disabled = true;
  btnHapus.textContent = 'Menghapus...';
  $('deleteMsg').textContent = '';
  try {
    const res = await fetch('/api/account/me', {
      method: 'DELETE', headers: authHeader(),
      body: JSON.stringify({ confirmUsername: input.value })
    });
    if (!res.ok) throw new Error('HTTP ' + res.status);
    bersihkanSesi();
    window.location.href = '/';
  } catch (ex) {
    $('deleteMsg').textContent = 'Gagal menghapus akun. Coba lagi.';
    btnHapus.disabled = false;
    btnHapus.textContent = 'Hapus Permanen';
  }
});