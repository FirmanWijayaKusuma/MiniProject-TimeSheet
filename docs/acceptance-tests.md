# Hasil Acceptance Test

Tanggal verifikasi: 26 November 2026. Data uji menggunakan database PostgreSQL 16 pada test suite dan seed fiktif. AT-10 dijalankan pada Docker Compose project dan volume terpisah; volume lokal `eksad_postgres_data` tidak disentuh.

## Status acceptance

| ID | Skenario | Expected | Actual | Status | Command / bukti |
|---|---|---|---|---|---|
| AT-01 | Login/logout, kredensial salah, akun nonaktif, akses setelah logout/nonaktif | Akun aktif login; pesan kredensial salah generik; sesi logout/nonaktif ditolak | Tes autentikasi memverifikasi login 200, kredensial salah 401 dengan pesan sama, logout 204, akses sesudah logout/nonaktif 401, CSRF, serta preflight CORS. Login juga tidak membedakan huruf besar-kecil email (`User1@Example.TEST` diterima), sejalan dengan email yang disimpan dalam huruf kecil. | PASS | `backend`: `mvn clean test` — `AuthenticationIntegrationTests` (8 tes), exit 0. |
| AT-02 | Admin membuat/mengubah/menonaktifkan akun, email duplikat, batas role | Operasi ADMIN berhasil; duplikat 409; USER tidak dapat memakai API Admin | Tes API memverifikasi BCrypt, validasi duplikat, perubahan role/status dan izin. Browser memverifikasi menu Admin, pembuatan akun dan penonaktifan; login akun nonaktif ditolak. | PASS | `mvn clean test` — `UserManagementIntegrationTests` (6 tes), exit 0; UI-01/02 di browser terintegrasi. |
| AT-03 | CRUD timesheet, kepemilikan, durasi, pagination/filter | Durasi integer positif tersimpan; nilai kosong/nol/negatif/pecahan ditolak; data berubah sesuai operasi | Tes API memverifikasi CRUD, filter, pagination, validasi dan owner. UI menampilkan validasi untuk field kosong dan durasi pecahan tanpa mengirim POST. | PASS | `mvn clean test` — `TimesheetIntegrationTests` (5 tes) dan `TimesheetReportIntegrationTests` (4 tes), exit 0; UI-04. |
| AT-04 | USER hanya data sendiri; ADMIN dapat membaca lintas user tetapi hanya mengubah miliknya | Akses baca mengikuti role; perubahan/penghapusan entri orang lain ditolak, termasuk untuk ADMIN | Tes API memverifikasi USER tidak membaca entri user lain, ADMIN dapat membaca lintas user, dan update/delete lintas kepemilikan mendapat 403. | PASS | `mvn clean test` — `TimesheetIntegrationTests` dan `TimesheetReportIntegrationTests`, exit 0. |
| AT-05 | Rekap, filter tanggal/project/user, rentang terbalik dan hasil kosong | Batas tanggal inklusif; rentang terbalik 400; hasil kosong total 0; agregat mengikuti create/update/delete | Tes report memverifikasi filter/otorisasi, hasil kosong serta urutan total 90+30=120, update menjadi 90, lalu delete menjadi 60 menit. | PASS | `mvn clean test` — `TimesheetReportIntegrationTests` (4 tes) dan `TimesheetReportServiceTests` (1 tes), exit 0. |
| AT-10 | Setup dari database/volume baru hingga Docker, migration, seed, aplikasi dan test | Prosedur README berjalan tanpa memakai atau menghapus volume/data lama | Diulang 26 Nov 2026 setelah migration V3/V4 pada volume baru `eksad-at10-v4-20261126_postgres_data`. PostgreSQL sehat; Flyway menjalankan 4 migration; seed berisi 3 user (1 ADMIN) serta 4 project aktif dan 4 project lama nonaktif. Backend startup pada port 18081; `GET /api/me` tanpa sesi 401; login ADMIN seed 200; `GET /api/projects` 200. | PASS | `POSTGRES_PORT=5434 docker compose --env-file .env.example -p eksad-at10-v4-20261126 up -d`; `mvn clean test` dengan `SPRING_TEST_DATASOURCE_URL=jdbc:postgresql://localhost:5434/timesheet_test` (34/34 lulus); `mvn spring-boot:run` dengan `SPRING_DATASOURCE_URL=...:5434/timesheet` dan `SERVER_PORT=18081`; seed diperiksa via `docker exec ... psql`. Volume utama tidak disentuh. |
| SW-01 | Membuka Swagger UI dan memuat kontrak API | Swagger UI dan OpenAPI dapat diakses; endpoint auth, user, project, timesheet, dan report tercantum. Login melalui UI menyertakan CSRF token. | `GET /api/swagger-ui.html` menghasilkan HTTP 200 dan memuat `/api/openapi.yaml` (10 paths, 16 operasi). `POST /api/auth/login` tanpa token CSRF menghasilkan 403 yang diharapkan sebelum kredensial diperiksa; tes login dengan token CSRF valid lulus. | PASS | `mvn clean test` — `SwaggerUiIntegrationTests` (2 tes) dan `AuthenticationIntegrationTests` (7 tes), exit 0; YAML 3.0.3, 77 `$ref` internal valid. Langkah Authorize `csrfHeader` didokumentasikan di README. |
| PRJ-01 | Katalog project dan CRUD ADMIN | Empat project aktif baru; hanya ADMIN dapat menambah/mengubah/menghapus; penghapusan mempertahankan histori | Katalog aktif berisi Product Operations, Administration, Data Analytics, Engineering; empat project seed lama nonaktif. Tes memverifikasi create/update, kode duplikat, validasi, akses USER 403, soft delete 204, serta timesheet lama tetap terhubung. | PASS | `backend`: `mvn clean test` — `ProjectIntegrationTests` (5 tes) dan `DatabaseMigrationTests` (2 tes), exit 0; total 33 tes. |

### Pemeriksaan UI-01 sampai UI-04

| ID | Langkah | Expected | Actual | Status | Bukti |
|---|---|---|---|---|---|
| UI-01 | ADMIN membuka Pengguna dan membuat akun baru | Menu tersedia; akun berhasil dibuat dan tampil | Browser sebelumnya memverifikasi pembuatan akun Admin; akun temporer dibersihkan setelah pengujian. Pada verifikasi ini, login ADMIN dan halaman manajemen pengguna tampil serta seed menampilkan 3 akun. | PASS | Browser terintegrasi, `http://localhost:5173`; `UserManagementIntegrationTests`. |
| UI-02 | ADMIN mengubah/menonaktifkan akun dan mencoba login sebagai akun nonaktif | Status berubah; akun nonaktif tidak bisa login | Browser sebelumnya memverifikasi penonaktifan dan login akun nonaktif ditolak; perubahan role/status juga dicakup tes API. Tidak ada akun seed yang diubah pada run ini. | PASS | Browser terintegrasi sebelumnya; `UserManagementIntegrationTests` dan `AuthenticationIntegrationTests`. |
| UI-03 | USER membuka workspace | Menu Pengguna tidak tersedia; API Admin tetap terlarang | Login `user1@example.test` berhasil; menu Pengguna tidak tampil. | PASS | Browser terintegrasi, `http://localhost:5173`; role restriction API dalam `UserManagementIntegrationTests`. |
| UI-04 | Submit field wajib kosong dan durasi pecahan | Pesan field muncul; data tidak terkirim | Pesan aktivitas/durasi wajib tampil; nilai `1.5` ditolak; jumlah request POST timesheet teramati tetap 0. | PASS | Browser terintegrasi, `http://localhost:5173`; validasi API dalam `TimesheetIntegrationTests`. |

## Bukti validasi perintah

| Perintah / pemeriksaan | Hasil |
|---|---|
| `backend`: `mvn clean test` (26 Nov 2026, setelah normalisasi email login) | Exit 0; 34 tes, 0 failure, 0 error, 0 skipped. |
| `backend`: test suite pada database AT-10 terpisah (volume baru, port 5434) | Exit 0; 34 tes, termasuk migration V1–V4. |
| `frontend`: `npm.cmd test` | Exit 0; 3 tes timer lulus. |
| `frontend`: `npm.cmd run build` | Exit 0; TypeScript check dan Vite production build lulus. |
| Parser OpenAPI (PyYAML) | OpenAPI 3.0.3; 10 paths, 16 operasi; seluruh 77 `$ref` internal terselesaikan. Termasuk POST `/projects`, PUT `/projects/{id}`, DELETE `/projects/{id}`. |
| Swagger UI | `GET /api/swagger-ui.html` berhasil di HTTP integration test; konfigurasi menunjuk ke kontrak repository `/api/openapi.yaml`. |
| Migration project | V3/V4 mempertahankan empat seed lama sebagai nonaktif dan menambahkan empat kategori aktif baru; schema tidak berubah. |
| AT-10 Docker/seed/startup | Diulang 26 Nov 2026: Compose project `eksad-at10-v4-20261126` sehat; `timesheet` memiliki 4 migration, 3 akun seed, 4 project aktif dan 4 nonaktif. Backend fresh berjalan pada port 18081; `GET /api/me` tanpa sesi 401, login ADMIN 200. |

## Status dan gap tersisa

- AT-01 sampai AT-05: **PASS**.
- UI-01 sampai UI-04: **PASS**.
- AT-10: **PASS**. Diulang setelah migration V3/V4 pada volume baru: migration, seed, 34 tes, startup backend, `GET /api/me` 401 tanpa sesi, dan login ADMIN 200 berhasil. Volume utama tidak dihapus atau diubah.
- SW-01: **PASS**. Swagger UI memakai kontrak OpenAPI yang ada dan endpoint project terbaru sudah tercantum.
- PRJ-01: **PASS**. User hanya dapat membaca project aktif; create/update/soft-delete dibatasi ke ADMIN. Timesheet tetap menunjuk ke project yang dinonaktifkan.
- UI manajemen project sudah lolos TypeScript/Vite build; belum ada pemeriksaan visual browser untuk halaman baru pada run ini.
- OpenAPI dan README telah diperiksa untuk endpoint, setup, role, akun seed, CSRF, dan perintah verifikasi.
- Skema PostgreSQL tidak berubah; V3/V4 hanya mengarsipkan seed lama dan memperbarui katalog project.
