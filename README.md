# Locana Consent — Location Sharing Berbasis Izin

Prototipe backend+frontend untuk berbagi lokasi **hanya dengan persetujuan eksplisit** si pemilik lokasi.
Lokasi diambil dari GPS perangkat pemilik sendiri (browser Geolocation API), bukan dari triangulasi jaringan operator.

## Stack
Java 17 + Spring Boot 3 (Web, WebSocket/STOMP, Security, Data JPA) · PostgreSQL + PostGIS · Flyway ·
Thymeleaf + Leaflet.js (peta OSM) · JWT.

## Menjalankan di lokal

1. Siapkan Postgres dengan extension PostGIS (atau pakai image `postgis/postgis`):
   ```
   docker run -d --name locana-db -e POSTGRES_USER=locana -e POSTGRES_PASSWORD=locana \
     -e POSTGRES_DB=locana -p 5432:5432 postgis/postgis:16-3.4
   ```
2. Set environment variable (`DATABASE_*` boleh dibiarkan default karena cocok dengan perintah di atas; `JWT_SECRET` WAJIB diisi, tidak ada default):
   ```
   DATABASE_URL=jdbc:postgresql://localhost:5432/locana
   DATABASE_USER=locana
   DATABASE_PASSWORD=locana
   JWT_SECRET=ganti-dengan-string-acak-panjang
   ```
3. Jalankan:
   ```
   mvn spring-boot:run
   ```
4. Buka `http://localhost:8080` → daftar 2 akun (A dan B) di tab/browser berbeda untuk uji alur consent.

## Alur uji cepat
1. Daftar user **A** dan **B**.
2. Login sebagai **A** → di Dashboard, isi "Minta pantau orang lain" dengan username **B** → kirim.
3. Login sebagai **B** (tab lain) → notifikasi permintaan baru muncul di Dashboard → pilih durasi → **Setujui**.
4. Login sebagai **B**, buka halaman **/map**, izinkan akses lokasi browser (device B mulai share GPS-nya).
5. Login sebagai **A**, buka **/map** → marker lokasi **B** muncul dan bergerak real-time.
6. Di Dashboard **B**, klik **Cabut izin** → marker di peta **A** berhenti update (grant mati).

## Deploy ke Fly.io

```
fly launch --no-deploy          # generate app, pilih nama/region (sudah diisi di fly.toml)
fly postgres create             # buat Postgres managed Fly, lalu attach ke app
fly postgres attach <nama-db>   # otomatis set DATABASE_URL di secrets
fly secrets set JWT_SECRET=$(openssl rand -base64 48)
fly deploy
```

Setelah Postgres Fly aktif, jalankan sekali untuk mengaktifkan PostGIS
(Fly Postgres managed biasanya sudah menyertakan extension ini; kalau belum,
connect manual lewat `fly postgres connect -a <nama-db>` dan jalankan
`CREATE EXTENSION IF NOT EXISTS postgis;` sebelum Flyway migration jalan pertama kali).

**Catatan:** `auto_stop_machines = false` di `fly.toml` sengaja dimatikan karena
koneksi WebSocket perlu tetap hidup — kalau mesin di-suspend, semua koneksi live-location putus.

## Yang masih perlu ditambah sebelum produksi sungguhan
- Rate limiting endpoint `/api/auth/*` dan `/app/location.update` (cegah spam/brute force).
- Halaman "Siapa saja yang bisa request pantau saya" (allow-list / block-list user tertentu).
- Push notification (Web Push/FCM) kalau tab dashboard tidak sedang terbuka saat ada request masuk.
- Audit log terpisah (tabel `consent_audit_log`) untuk semua perubahan status consent.
- Validasi lebih ketat di `AuthController` (format email, kekuatan password) + global exception handler
  supaya pesan error konsisten sebagai JSON, bukan stack trace default Spring.
