# Initimesheet

Kerangka aplikasi timesheet dengan backend Spring Boot dan frontend React + Vite.

## Struktur

- `backend/` — REST API, konfigurasi Spring, dan migrasi database.
- `frontend/` — aplikasi web React + TypeScript.
- `docs/` — kontrak API, model data, hasil acceptance test, dan prompt log.

## Menjalankan aplikasi

Backend membutuhkan JDK 25 LTS, Maven 3.6.3 atau lebih baru, Docker, dan Docker Compose.

1. Salin `.env.example` menjadi `.env` di root proyek. Nilainya fiktif untuk lokal; jangan commit `.env`.
2. Dari root proyek, jalankan `docker compose up -d`. Compose menjalankan `postgres:16-alpine`, membuat database `timesheet` dan `timesheet_test`, serta menandai service sehat setelah PostgreSQL siap.
3. Dari folder `backend/`, jalankan `mvn clean test`. Tes otomatis menggunakan profil `test` dan database `timesheet_test`.
4. Dari folder `backend/`, jalankan `mvn spring-boot:run`. Flyway membuat skema dan seed di database `timesheet`.
5. Dari folder `frontend/`, jalankan `npm install` lalu `npm run dev`.

Frontend berjalan di Vite dan meneruskan permintaan `/api` ke backend pada `http://localhost:8080`. Default CORS backend mengizinkan Vite pada `localhost:5173` dan alias loopback `127.0.0.1:5173`; `FRONTEND_ORIGIN` dapat dipakai untuk origin frontend kustom.

### Melihat database lewat browser (opsional)

Jalankan `docker compose --profile tools up -d`, lalu buka `http://localhost:8081/?pgsql=postgres&username=timesheet_app&db=timesheet` (Adminer; parameter `pgsql` langsung memilih PostgreSQL). Default Adminer adalah MySQL, jadi bila membuka `http://localhost:8081` biasa, ubah System ke PostgreSQL terlebih dahulu. Isi form login:

| Field | Nilai |
|---|---|
| System | PostgreSQL |
| Server | `postgres` |
| Username | nilai `POSTGRES_USER` di `.env` |
| Password | nilai `POSTGRES_PASSWORD` di `.env` |
| Database | `timesheet` (aplikasi) atau `timesheet_test` (tes) |

Port hanya terbuka di `127.0.0.1`. Service ini tidak ikut berjalan pada `docker compose up -d` biasa. Untuk menghentikannya saja: `docker compose stop adminer`.

### Akses berdasarkan role

| Role | Hak akses |
|---|---|
| USER | Login/logout, CRUD timesheet milik sendiri, dashboard, tampilan mingguan, dan rekap pribadi. |
| ADMIN | Hak USER, manajemen akun dan project, baca timesheet lintas user, dan rekap lintas user dengan filter user. ADMIN tetap hanya dapat mengubah atau menghapus timesheet miliknya sendiri. |

Setiap request memeriksa sesi dan status akun aktif. Akun nonaktif tidak dapat login atau melanjutkan akses. Owner timesheet berasal dari sesi, bukan request body.

## Deliverable API dan assessment

- [OpenAPI](docs/openapi.yaml) memuat endpoint, skema request/response, sesi, CSRF, role, dan status error. Swagger UI memakai kontrak ini sebagai sumber spesifikasi, yang disajikan aplikasi pada `GET /api/openapi.yaml`.
- [Model data](docs/data-model.md) merangkum tabel, constraint, indeks, serta relasi.
- [Peta kode](docs/code-map.md) menghubungkan setiap fitur ke file frontend, endpoint, controller, service, repository, dan tes, dengan link langsung ke baris kodenya.
- [Hasil acceptance test](docs/acceptance-tests.md) mencatat expected, actual, status, dan pemeriksaan manual yang masih perlu dilakukan.
- [Prompt log](docs/prompt-log.md) mencatat prompt penting dan batas metadata model yang tersedia.
- [API/service flow](.github/modernize/assessment/engines/facts/api-service-contracts.md) menjelaskan endpoint dan alur request lintas layer.

UI manajemen akun tersedia untuk ADMIN pada menu **Pengguna**. User biasa tidak mendapat menu tersebut; backend tetap menerapkan pembatasan role pada setiap request.

Untuk autentikasi browser, kirim request dengan cookie (`credentials: "include"`). Ambil cookie `XSRF-TOKEN` dari request awal `GET /api/me`, lalu kirim nilainya sebagai header `X-XSRF-TOKEN` pada login dan request yang mengubah data. Login mengembalikan identitas pengguna; `/api/me` mengembalikan identitas dari sesi aktif. Cookie sesi `JSESSIONID` bersifat `HttpOnly`, dengan SameSite `Lax` dan timeout idle 30 menit. Aktifkan `SESSION_COOKIE_SECURE=true` saat memakai HTTPS.

Halaman login React dapat dibuka melalui Vite setelah backend berjalan. Form mengirim `POST /api/auth/login` dengan cookie sesi dan token CSRF; kredensial tidak disimpan di browser. Respons login yang berhasil menampilkan nama dan role pengguna.

Manajemen akun hanya untuk ADMIN: `GET /api/users` membaca daftar, `POST /api/users` membuat akun dengan `name`, `email`, `password`, dan `role`, sedangkan `PATCH /api/users/{id}` menerima perubahan parsial `name`, `email`, `password`, `role`, dan/atau `active`. Email dinormalisasi menjadi huruf kecil; password minimal 8 karakter dan selalu disimpan sebagai BCrypt hash. Response tidak menyertakan password atau hash. Perubahan role dan status aktif berlaku pada request berikutnya, termasuk pada sesi yang sudah berjalan.

Timesheet tersedia melalui `GET/POST /api/timesheets` dan `GET/PUT/DELETE /api/timesheets/{id}`. Request tambah/ubah memakai `projectId`, `workDate`, `activity`, `durationMinutes`, dan opsional `notes`; pemilik selalu ditentukan dari sesi. Durasi harus integer positif. USER hanya membaca dan mengubah entri sendiri; ADMIN dapat membaca entri user lain, tetapi hanya boleh mengubah atau menghapus miliknya sendiri. Daftar mendukung `page` (mulai dari 0), `size` (1–100), `date_from`, `date_to` (inklusif, `YYYY-MM-DD`), dan `project_id`.

Daftar project aktif untuk form timesheet diambil dari `GET /api/projects`. Workspace frontend menyediakan dashboard minggu berjalan, grid mingguan, daftar/paginasi timesheet, dan rekap; ADMIN dapat melihat pemilik entri dan memfilter rekap menurut user. Dashboard mengambil rekap melalui `GET /api/reports/timesheets`; grid mingguan membaca seluruh halaman dari `GET /api/timesheets` untuk minggu yang dipilih. Timer berjalan hanya disimpan di state frontend; ketika dihentikan, durasi dibulatkan ke menit terdekat (minimum 1) lalu dibuat melalui `POST /api/timesheets`. Tombol ubah/hapus hanya tersedia untuk pemilik entri, termasuk saat yang melihatnya adalah ADMIN.

Manajemen project tersedia untuk ADMIN pada menu **Project**. `POST /api/projects` membuat project dan `PUT /api/projects/{id}` mengubah kode/nama; kode dinormalisasi menjadi huruf kapital dan harus unik. `DELETE /api/projects/{id}` menonaktifkan project (soft delete), menghilangkannya dari pilihan project aktif tanpa menghapus atau memutus relasi timesheet lama. USER hanya dapat melihat project aktif melalui `GET /api/projects`. Migration `V3__replace_seed_projects.sql` mengarsipkan project seed lama dan menambahkan kategori baru; `V4__rename_product_operations_project.sql` menetapkan nama Product Operations.

Tes unit frontend dijalankan dari folder `frontend/` dengan `npm test`; build produksi dengan `npm run build`.

### Swagger UI

Dependency `springdoc-openapi-starter-webmvc-ui` versi `2.10.1` digunakan karena lini springdoc 2.x mendukung Spring Boot 3. Jalankan backend dengan `mvn spring-boot:run`, lalu buka `http://localhost:8080/api/swagger-ui.html`. UI menggunakan kontrak di [docs/openapi.yaml](docs/openapi.yaml), yang Maven salin ke resource backend saat build. Kontrak mencakup endpoint auth, user, project, timesheet, dan report; UI dan spesifikasi dapat dibuka tanpa login. Endpoint API tetap menerapkan autentikasi, role, sesi, dan CSRF seperti biasa. File kontrak mentah tersedia di `http://localhost:8080/api/openapi.yaml`.

#### Login melalui Swagger UI

Login tetap membutuhkan CSRF token; 403 `Akses ditolak.` bukan berarti password salah. Untuk mendapat token:

1. Pada `GET /api/me`, klik **Try it out** lalu **Execute**. Status 401 sebelum login adalah expected; request ini membuat cookie `XSRF-TOKEN`.
2. Dari browser DevTools, buka **Application/Storage → Cookies → `http://localhost:8080`**, lalu salin nilai `XSRF-TOKEN`.
3. Klik **Authorize** di Swagger UI, isi skema `csrfHeader` dengan nilai cookie tersebut, lalu klik **Authorize** dan **Close**.
4. Coba `POST /api/auth/login` lagi. Pastikan contoh curl/request yang dihasilkan menyertakan header `X-XSRF-TOKEN`. Jika header tidak ada atau nilainya salah, server mengembalikan 403 sebelum memeriksa email/password.

Setelah login berhasil, jalankan `GET /api/me` sekali lagi untuk mendapatkan token CSRF baru sebelum mencoba operasi yang mengubah data.

### Verifikasi dari kondisi baru (tanpa menghapus volume aktif)

Untuk menguji setup pada volume terisolasi, pilih port host kosong dan nama Compose project baru. Contoh PowerShell:

```powershell
$env:POSTGRES_PORT = "5433"
docker compose --env-file .env.example -p initimesheet-at10 up -d
docker compose --env-file .env.example -p initimesheet-at10 ps
```

Jalankan `mvn clean test` dari `backend/`; jalankan `npm.cmd test` dan `npm.cmd run build` dari `frontend/`. Untuk membersihkan hanya lingkungan uji tersebut setelah selesai, jalankan `docker compose --env-file .env.example -p initimesheet-at10 down -v`. Jangan gunakan `down -v` tanpa project terisolasi bila ingin mempertahankan volume aplikasi lokal.

Verifikasi AT-10 pada database fresh telah dilakukan: backend berhasil berjalan pada port `18080`, dan request tanpa sesi ke `GET http://localhost:18080/api/me` menghasilkan `401 Autentikasi diperlukan` sesuai kontrak. Pengujian ini menggunakan volume Compose terpisah; volume PostgreSQL utama tetap dipertahankan.

Rekap tersedia melalui `GET /api/reports/timesheets` dengan filter opsional `date_from`, `date_to`, `project_id`, dan `user_id`. Filter tanggal bersifat inklusif; rentang terbalik atau format tanggal yang salah menghasilkan 400. USER selalu dibatasi ke rekap miliknya sendiri, termasuk jika mengirim `user_id`; ADMIN dapat melihat rekap lintas user atau membatasinya dengan `user_id`. Response berisi total entri dan durasi, serta rincian per kombinasi user/project. Durasi ditampilkan sebagai menit dan teks jam-menit. Hasil tanpa entri mengembalikan total 0 dan `items` kosong; rekap yang sumber datanya tidak tersedia menghasilkan 503 dengan pesan aman.

Troubleshooting:

- **Port 5432 bentrok:** ubah `POSTGRES_PORT` di `.env` (contoh `5433`) dan samakan port pada `SPRING_DATASOURCE_URL` serta `SPRING_TEST_DATASOURCE_URL`.
- **Volume lama:** init script hanya berjalan saat volume PostgreSQL pertama kali dibuat. Untuk menerapkan ulang pada database lokal, backup data terlebih dahulu lalu jalankan `docker compose down -v` dan `docker compose up -d`. Perintah `down -v` menghapus seluruh data dalam volume proyek.

Akun seed hanya untuk pengembangan lokal:

| Role | Email | Password |
|---|---|---|
| ADMIN | `admin@example.test` | `Admin123!` |
| USER | `user1@example.test` | `User123!` |
| USER | `user2@example.test` | `User123!` |
