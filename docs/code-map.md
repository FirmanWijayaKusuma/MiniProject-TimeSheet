# Peta Kode: Fitur → Frontend → API → Backend → Database

Dokumen ini menunjukkan letak kode setiap fitur. Semua nama file dan fungsi bisa diklik dan langsung membuka file di baris yang dimaksud, baik di VS Code (Ctrl+klik, atau klik di Markdown preview) maupun di GitHub.

Nomor baris mengikuti kode per 1 Desember 2026. Kalau kode berubah, nomor baris bisa bergeser beberapa baris, tetapi file yang dituju tetap sama.

## Daftar isi

1. [Alur umum satu request](#1-alur-umum-satu-request)
2. [Login, logout, dan sesi](#2-login-logout-dan-sesi)
3. [CRUD timesheet](#3-crud-timesheet)
4. [Timer (Start/Stop)](#4-timer-startstop)
5. [Tampilan mingguan](#5-tampilan-mingguan)
6. [Dashboard](#6-dashboard)
7. [Rekap (report)](#7-rekap-report)
8. [Manajemen user (ADMIN)](#8-manajemen-user-admin)
9. [Manajemen project (ADMIN)](#9-manajemen-project-admin)
10. [Keamanan lintas fitur](#10-keamanan-lintas-fitur)
11. [Database: migration dan seed](#11-database-migration-dan-seed)
12. [Tabel ringkas endpoint → kode](#12-tabel-ringkas-endpoint--kode)

---

## 1. Alur umum satu request

```
Halaman React (frontend/src/pages)
   │  getJson / sendJson / deleteResource
   ▼
frontend/src/api/http.ts  ── menambah header X-XSRF-TOKEN dan cookie sesi
   │  Vite proxy /api → http://localhost:8080
   ▼
SecurityConfiguration (aturan role) → ActiveAccountFilter (cek akun masih aktif)
   ▼
Controller  (api/*)        Presentation: DTO, validasi @Valid, status HTTP
   ▼
Service     (service/*)    Logic: aturan bisnis, izin akses, @Transactional
   ▼
Repository  (persistence/repository/*) → Entity (persistence/entity/*) → PostgreSQL
```

| Layer | Lokasi |
|---|---|
| Entry point frontend | [main.tsx](../frontend/src/main.tsx), [App.tsx](../frontend/src/App.tsx) |
| HTTP client frontend | [apiRequest()](../frontend/src/api/http.ts#L37), [getJson()](../frontend/src/api/http.ts#L67), [sendJson()](../frontend/src/api/http.ts#L77), [deleteResource()](../frontend/src/api/http.ts#L94) |
| Tipe data frontend | [types.ts](../frontend/src/api/types.ts) |
| Proxy dev ke backend | [vite.config.ts](../frontend/vite.config.ts) |
| Layout dan menu per role | [Workspace.tsx](../frontend/src/layouts/Workspace.tsx) (menu khusus ADMIN di [baris 135](../frontend/src/layouts/Workspace.tsx#L135)) |
| Entry point backend | [TimesheetApplication.java](../backend/src/main/java/com/eksad/timesheet/TimesheetApplication.java) |
| Konfigurasi aplikasi dan env | [application.yml](../backend/src/main/resources/application.yml), [.env.example](../.env.example) |
| Penanganan error terpusat | [ApiExceptionHandler.java](../backend/src/main/java/com/eksad/timesheet/api/error/ApiExceptionHandler.java), [ApiErrorResponse.java](../backend/src/main/java/com/eksad/timesheet/api/error/ApiErrorResponse.java) |

---

## 2. Login, logout, dan sesi

**Yang dilakukan:** login dengan email dan password, sesi disimpan di cookie `JSESSIONID`, `/api/me` mengembalikan user aktif, logout mengakhiri sesi.

| Langkah | Kode |
|---|---|
| Halaman login | [LoginPage.tsx → handleLogin()](../frontend/src/pages/LoginPage.tsx#L14) |
| Panggil API login | [auth.ts → login()](../frontend/src/api/auth.ts#L83) → `POST /api/auth/login` |
| Ambil token CSRF | [auth.ts → getCsrfToken()](../frontend/src/api/auth.ts#L25) |
| Cek sesi saat aplikasi dibuka | [App.tsx](../frontend/src/App.tsx#L17) → [auth.ts → getCurrentUser()](../frontend/src/api/auth.ts#L62) → `GET /api/me` |
| Logout | [App.tsx → handleLogout()](../frontend/src/App.tsx#L43) → `POST /api/auth/logout` |
| Controller login | [AuthController.login()](../backend/src/main/java/com/eksad/timesheet/api/auth/AuthController.java#L46) (simpan sesi di [baris 59–65](../backend/src/main/java/com/eksad/timesheet/api/auth/AuthController.java#L59)) |
| Controller logout | [AuthController.logout()](../backend/src/main/java/com/eksad/timesheet/api/auth/AuthController.java#L71) |
| Controller `/api/me` | [CurrentUserController.currentUser()](../backend/src/main/java/com/eksad/timesheet/api/auth/CurrentUserController.java#L12) |
| DTO | [LoginRequest.java](../backend/src/main/java/com/eksad/timesheet/api/auth/LoginRequest.java), [CurrentUserResponse.java](../backend/src/main/java/com/eksad/timesheet/api/auth/CurrentUserResponse.java) |
| Service autentikasi | [AuthenticationService.authenticate()](../backend/src/main/java/com/eksad/timesheet/service/AuthenticationService.java#L17) |
| Cari user dari email (case-insensitive) | [TimesheetUserDetailsService.loadUserByUsername()](../backend/src/main/java/com/eksad/timesheet/security/TimesheetUserDetailsService.java#L21) |
| Data user yang login | [TimesheetUserPrincipal.java](../backend/src/main/java/com/eksad/timesheet/security/TimesheetUserPrincipal.java) |
| Repository | [UserRepository.findByEmail()](../backend/src/main/java/com/eksad/timesheet/persistence/repository/UserRepository.java#L10) |
| Hash password BCrypt | [SecurityConfiguration, baris 43](../backend/src/main/java/com/eksad/timesheet/config/SecurityConfiguration.java#L43) |
| Akun nonaktif ditolak tiap request | [ActiveAccountFilter.java](../backend/src/main/java/com/eksad/timesheet/security/ActiveAccountFilter.java#L30) |
| Tes | [AuthenticationIntegrationTests.java](../backend/src/test/java/com/eksad/timesheet/AuthenticationIntegrationTests.java) |

Pesan gagal login sama untuk email tidak terdaftar dan password salah. Ini dicek oleh tes `unknownEmailAndWrongPasswordReturnTheSameError`.

---

## 3. CRUD timesheet

**Yang dilakukan:** tambah, lihat, ubah, dan hapus entri milik sendiri, dengan filter periode, filter project, dan pagination. ADMIN bisa membaca entri user lain, tetapi tidak bisa mengubah atau menghapusnya.

| Langkah | Kode |
|---|---|
| Halaman daftar dan form | [TimesheetsPage.tsx](../frontend/src/pages/TimesheetsPage.tsx#L63) |
| Ambil daftar dengan filter | [TimesheetsPage, baris 98](../frontend/src/pages/TimesheetsPage.tsx#L98) → `GET /api/timesheets?date_from&date_to&project_id&page&size` |
| Simpan (tambah atau ubah) | [saveTimesheet()](../frontend/src/pages/TimesheetsPage.tsx#L168) → `POST /api/timesheets` ([baris 199](../frontend/src/pages/TimesheetsPage.tsx#L199)) atau `PUT /api/timesheets/{id}` ([baris 202](../frontend/src/pages/TimesheetsPage.tsx#L202)) |
| Hapus | [removeTimesheet()](../frontend/src/pages/TimesheetsPage.tsx#L220) → `DELETE /api/timesheets/{id}` |
| Controller | [TimesheetController](../backend/src/main/java/com/eksad/timesheet/api/timesheet/TimesheetController.java#L23): [list](../backend/src/main/java/com/eksad/timesheet/api/timesheet/TimesheetController.java#L33), [get](../backend/src/main/java/com/eksad/timesheet/api/timesheet/TimesheetController.java#L47), [create](../backend/src/main/java/com/eksad/timesheet/api/timesheet/TimesheetController.java#L56), [update](../backend/src/main/java/com/eksad/timesheet/api/timesheet/TimesheetController.java#L64), [delete](../backend/src/main/java/com/eksad/timesheet/api/timesheet/TimesheetController.java#L74) |
| Validasi input (durasi integer > 0) | [CreateTimesheetRequest.java, baris 14](../backend/src/main/java/com/eksad/timesheet/api/timesheet/CreateTimesheetRequest.java#L14), [UpdateTimesheetRequest.java](../backend/src/main/java/com/eksad/timesheet/api/timesheet/UpdateTimesheetRequest.java) |
| Penolakan angka pecahan (`1.5`) | `accept-float-as-int: false` di [application.yml](../backend/src/main/resources/application.yml) |
| DTO respons | [TimesheetResponse.java](../backend/src/main/java/com/eksad/timesheet/api/timesheet/TimesheetResponse.java), [PageResponse.java](../backend/src/main/java/com/eksad/timesheet/api/timesheet/PageResponse.java) |
| Service: list dan filter | [TimesheetService.listTimesheets()](../backend/src/main/java/com/eksad/timesheet/service/TimesheetService.java#L42) (USER dibatasi ke datanya sendiri di [baris 55](../backend/src/main/java/com/eksad/timesheet/service/TimesheetService.java#L55)) |
| Service: validasi filter tanggal | [validateFilters()](../backend/src/main/java/com/eksad/timesheet/service/TimesheetService.java#L133) |
| Service: baca satu entri | [getTimesheet()](../backend/src/main/java/com/eksad/timesheet/service/TimesheetService.java#L79) |
| Service: tambah (pemilik dari sesi) | [createTimesheet()](../backend/src/main/java/com/eksad/timesheet/service/TimesheetService.java#L88) (pemilik diambil di [baris 92](../backend/src/main/java/com/eksad/timesheet/service/TimesheetService.java#L92)) |
| Service: ubah dan hapus | [updateTimesheet()](../backend/src/main/java/com/eksad/timesheet/service/TimesheetService.java#L108), [deleteTimesheet()](../backend/src/main/java/com/eksad/timesheet/service/TimesheetService.java#L127) |
| Cek kepemilikan (403 untuk entri orang lain) | [requireOwner()](../backend/src/main/java/com/eksad/timesheet/service/TimesheetService.java#L155), [owns()](../backend/src/main/java/com/eksad/timesheet/service/TimesheetService.java#L161) |
| Repository | [TimesheetRepository.java](../backend/src/main/java/com/eksad/timesheet/persistence/repository/TimesheetRepository.java#L12) (JPA Specification untuk filter) |
| Entity | [TimesheetEntity.java](../backend/src/main/java/com/eksad/timesheet/persistence/entity/TimesheetEntity.java) |
| Tes | [TimesheetIntegrationTests.java](../backend/src/test/java/com/eksad/timesheet/TimesheetIntegrationTests.java) |

---

## 4. Timer (Start/Stop)

**Yang dilakukan:** user memilih project dan aktivitas, lalu menekan Start dan Stop. Saat Stop, durasi dibulatkan ke menit (minimal 1), lalu disimpan lewat endpoint yang sama dengan CRUD. Tidak ada tabel atau endpoint baru, dan status timer hanya disimpan di frontend.

| Langkah | Kode |
|---|---|
| Panel timer | [TimerPanel.tsx](../frontend/src/pages/TimerPanel.tsx#L31) (ditampilkan oleh [Workspace, baris 169](../frontend/src/layouts/Workspace.tsx#L169)) |
| Start | [startTimer()](../frontend/src/pages/TimerPanel.tsx#L73) |
| Stop dan hitung durasi | [stopTimer()](../frontend/src/pages/TimerPanel.tsx#L91) → [calculateRoundedMinutes()](../frontend/src/utils/timer.js#L1) |
| Simpan ke backend | [saveEntry()](../frontend/src/pages/TimerPanel.tsx#L53) → `POST /api/timesheets` ([baris 58](../frontend/src/pages/TimerPanel.tsx#L58)) |
| Backend | Sama dengan [TimesheetService.createTimesheet()](../backend/src/main/java/com/eksad/timesheet/service/TimesheetService.java#L88) |
| Tes pembulatan | [timer.test.mjs](../frontend/tests/timer.test.mjs) |

---

## 5. Tampilan mingguan

**Yang dilakukan:** grid hari × project, berisi total menit per sel dan per hari. Datanya diambil dari `GET /api/timesheets`.

| Langkah | Kode |
|---|---|
| Halaman | [WeeklyPage.tsx](../frontend/src/pages/WeeklyPage.tsx#L22) |
| Hitung rentang Senin–Minggu | [dates.ts → getWeekRange()](../frontend/src/utils/dates.ts#L20), [startOfWeek()](../frontend/src/utils/dates.ts#L13), [shiftWeek()](../frontend/src/utils/dates.ts#L30) |
| Ambil data minggu ini | [WeeklyPage, baris 48](../frontend/src/pages/WeeklyPage.tsx#L48) → `GET /api/timesheets?date_from&date_to` |
| Backend | [TimesheetService.listTimesheets()](../backend/src/main/java/com/eksad/timesheet/service/TimesheetService.java#L42) |

---

## 6. Dashboard

**Yang dilakukan:** kartu total jam minggu ini, jumlah entri, dan distribusi menit per project. Datanya diambil dari endpoint rekap.

| Langkah | Kode |
|---|---|
| Halaman | [DashboardPage.tsx](../frontend/src/pages/DashboardPage.tsx#L13) |
| Rentang minggu ini | [DashboardPage, baris 14](../frontend/src/pages/DashboardPage.tsx#L14) |
| Ambil rekap | [DashboardPage, baris 19](../frontend/src/pages/DashboardPage.tsx#L19) → `GET /api/reports/timesheets` |
| Backend | Lihat [bagian 7](#7-rekap-report) |

---

## 7. Rekap (report)

**Yang dilakukan:** jumlah entri dan total durasi per user dan project, dalam menit dan format jam-menit. USER hanya melihat datanya sendiri. ADMIN bisa memfilter per user. Semua filter dan hak akses diterapkan di backend.

| Langkah | Kode |
|---|---|
| Halaman | [ReportsPage.tsx](../frontend/src/pages/ReportsPage.tsx#L21) |
| Terapkan filter | [applyFilters()](../frontend/src/pages/ReportsPage.tsx#L75) → `GET /api/reports/timesheets?date_from&date_to&project_id&user_id` ([baris 45](../frontend/src/pages/ReportsPage.tsx#L45)) |
| Controller | [TimesheetReportController.getTimesheetReport()](../backend/src/main/java/com/eksad/timesheet/api/report/TimesheetReportController.java#L25) |
| Service | [TimesheetReportService.getReport()](../backend/src/main/java/com/eksad/timesheet/service/TimesheetReportService.java#L28) |
| Tolak `date_from > date_to` (400) | [TimesheetReportService, baris 35](../backend/src/main/java/com/eksad/timesheet/service/TimesheetReportService.java#L35) |
| USER dipaksa ke datanya sendiri | [TimesheetReportService, baris 39–42](../backend/src/main/java/com/eksad/timesheet/service/TimesheetReportService.java#L39) |
| Database tidak tersedia (503) | [TimesheetReportService, baris 57](../backend/src/main/java/com/eksad/timesheet/service/TimesheetReportService.java#L57) → [ApiExceptionHandler.reportUnavailable()](../backend/src/main/java/com/eksad/timesheet/api/error/ApiExceptionHandler.java#L78) |
| Query agregasi (JPQL, parameterized) | [TimesheetRepository.aggregateReport()](../backend/src/main/java/com/eksad/timesheet/persistence/repository/TimesheetRepository.java#L16) |
| Proyeksi hasil query | [TimesheetReportProjection.java](../backend/src/main/java/com/eksad/timesheet/persistence/repository/TimesheetReportProjection.java) |
| Format jam-menit | [DurationFormatter.formatMinutes()](../backend/src/main/java/com/eksad/timesheet/api/report/DurationFormatter.java#L8) |
| Total keseluruhan | [TimesheetReportResponse.java](../backend/src/main/java/com/eksad/timesheet/api/report/TimesheetReportResponse.java), [TimesheetReportItem.java](../backend/src/main/java/com/eksad/timesheet/api/report/TimesheetReportItem.java) |
| Tes | [TimesheetReportIntegrationTests.java](../backend/src/test/java/com/eksad/timesheet/TimesheetReportIntegrationTests.java), [TimesheetReportServiceTests.java](../backend/src/test/java/com/eksad/timesheet/TimesheetReportServiceTests.java) |

---

## 8. Manajemen user (ADMIN)

**Yang dilakukan:** ADMIN membuat, mengubah, dan menonaktifkan akun. Email duplikat ditolak dengan 409.

| Langkah | Kode |
|---|---|
| Menu hanya untuk ADMIN | [Workspace, baris 209](../frontend/src/layouts/Workspace.tsx#L209) |
| Halaman | [UserManagementPage.tsx](../frontend/src/pages/UserManagementPage.tsx#L40) |
| Daftar user | [baris 66](../frontend/src/pages/UserManagementPage.tsx#L66) → `GET /api/users` |
| Buat user | [createUser()](../frontend/src/pages/UserManagementPage.tsx#L98) → `POST /api/users` |
| Ubah atau nonaktifkan | [updateUser()](../frontend/src/pages/UserManagementPage.tsx#L149) → `PATCH /api/users/{id}` |
| Batas role ADMIN di backend | [SecurityConfiguration, baris 127](../backend/src/main/java/com/eksad/timesheet/config/SecurityConfiguration.java#L127) |
| Controller | [UserController](../backend/src/main/java/com/eksad/timesheet/api/user/UserController.java#L18): [list](../backend/src/main/java/com/eksad/timesheet/api/user/UserController.java#L28), [create](../backend/src/main/java/com/eksad/timesheet/api/user/UserController.java#L34), [update](../backend/src/main/java/com/eksad/timesheet/api/user/UserController.java#L39) |
| DTO | [CreateUserRequest.java](../backend/src/main/java/com/eksad/timesheet/api/user/CreateUserRequest.java), [UpdateUserRequest.java](../backend/src/main/java/com/eksad/timesheet/api/user/UpdateUserRequest.java), [UserResponse.java](../backend/src/main/java/com/eksad/timesheet/api/user/UserResponse.java) |
| Service | [UserManagementService.listUsers()](../backend/src/main/java/com/eksad/timesheet/service/UserManagementService.java#L28), [createUser()](../backend/src/main/java/com/eksad/timesheet/service/UserManagementService.java#L35), [updateUser()](../backend/src/main/java/com/eksad/timesheet/service/UserManagementService.java#L51) |
| Hash password BCrypt | [UserManagementService, baris 44](../backend/src/main/java/com/eksad/timesheet/service/UserManagementService.java#L44) |
| Email duplikat (409) | [UserManagementService, baris 38](../backend/src/main/java/com/eksad/timesheet/service/UserManagementService.java#L38) → [ApiExceptionHandler.duplicateEmail()](../backend/src/main/java/com/eksad/timesheet/api/error/ApiExceptionHandler.java#L30) |
| Normalisasi email | [normalizeEmail()](../backend/src/main/java/com/eksad/timesheet/service/UserManagementService.java#L75) |
| Repository dan entity | [UserRepository.java](../backend/src/main/java/com/eksad/timesheet/persistence/repository/UserRepository.java), [UserEntity.java](../backend/src/main/java/com/eksad/timesheet/persistence/entity/UserEntity.java), [UserRole.java](../backend/src/main/java/com/eksad/timesheet/persistence/entity/UserRole.java) |
| Tes | [UserManagementIntegrationTests.java](../backend/src/test/java/com/eksad/timesheet/UserManagementIntegrationTests.java) |

---

## 9. Manajemen project (ADMIN)

**Yang dilakukan:** semua user bisa membaca daftar project aktif. ADMIN bisa menambah, mengubah, dan menonaktifkan project. Penghapusan bersifat soft delete, jadi histori timesheet tetap ada.

| Langkah | Kode |
|---|---|
| Project aktif untuk dropdown | [Workspace, baris 44](../frontend/src/layouts/Workspace.tsx#L44) → `GET /api/projects` |
| Halaman ADMIN | [ProjectManagementPage.tsx](../frontend/src/pages/ProjectManagementPage.tsx#L22) (ditampilkan oleh [Workspace, baris 204](../frontend/src/layouts/Workspace.tsx#L204)) |
| Simpan | [saveProject()](../frontend/src/pages/ProjectManagementPage.tsx#L95) → `POST /api/projects` atau `PUT /api/projects/{id}` |
| Nonaktifkan | [deactivateProject()](../frontend/src/pages/ProjectManagementPage.tsx#L130) → `DELETE /api/projects/{id}` |
| Batas role ADMIN | [SecurityConfiguration, baris 118–120](../backend/src/main/java/com/eksad/timesheet/config/SecurityConfiguration.java#L118) |
| Controller | [ProjectController](../backend/src/main/java/com/eksad/timesheet/api/project/ProjectController.java#L19): [list](../backend/src/main/java/com/eksad/timesheet/api/project/ProjectController.java#L29), [create](../backend/src/main/java/com/eksad/timesheet/api/project/ProjectController.java#L35), [update](../backend/src/main/java/com/eksad/timesheet/api/project/ProjectController.java#L40), [delete](../backend/src/main/java/com/eksad/timesheet/api/project/ProjectController.java#L49) |
| Service | [ProjectService.listActiveProjects()](../backend/src/main/java/com/eksad/timesheet/service/ProjectService.java#L23), [createProject()](../backend/src/main/java/com/eksad/timesheet/service/ProjectService.java#L30), [updateProject()](../backend/src/main/java/com/eksad/timesheet/service/ProjectService.java#L38), [deactivateProject()](../backend/src/main/java/com/eksad/timesheet/service/ProjectService.java#L50) |
| Repository dan entity | [ProjectRepository.java](../backend/src/main/java/com/eksad/timesheet/persistence/repository/ProjectRepository.java#L13), [ProjectEntity.java](../backend/src/main/java/com/eksad/timesheet/persistence/entity/ProjectEntity.java) |
| Tes | [ProjectIntegrationTests.java](../backend/src/test/java/com/eksad/timesheet/ProjectIntegrationTests.java) |

---

## 10. Keamanan lintas fitur

| Aspek | Kode |
|---|---|
| Rantai filter dan aturan per endpoint | [SecurityConfiguration.securityFilterChain()](../backend/src/main/java/com/eksad/timesheet/config/SecurityConfiguration.java#L101) |
| CSRF (cookie `XSRF-TOKEN` dan header `X-XSRF-TOKEN`) | [SecurityConfiguration, baris 110](../backend/src/main/java/com/eksad/timesheet/config/SecurityConfiguration.java#L110), [CsrfCookieFilter.java](../backend/src/main/java/com/eksad/timesheet/security/CsrfCookieFilter.java), frontend: [http.ts, baris 43](../frontend/src/api/http.ts#L43) |
| CORS untuk Vite | [SecurityConfiguration.corsConfigurationSource()](../backend/src/main/java/com/eksad/timesheet/config/SecurityConfiguration.java#L80) |
| 401 dan 403 dalam format JSON | [SecurityConfiguration, baris 130–136](../backend/src/main/java/com/eksad/timesheet/config/SecurityConfiguration.java#L130), [ApiErrorWriter.java](../backend/src/main/java/com/eksad/timesheet/api/error/ApiErrorWriter.java) |
| Cek akun aktif di setiap request | [ActiveAccountFilter.java](../backend/src/main/java/com/eksad/timesheet/security/ActiveAccountFilter.java#L30), didaftarkan di [SecurityConfiguration, baris 141](../backend/src/main/java/com/eksad/timesheet/config/SecurityConfiguration.java#L141) |
| Frontend kembali ke login saat 401 | [http.ts, baris 28](../frontend/src/api/http.ts#L28) |
| Swagger UI dan OpenAPI | [openapi.yaml](openapi.yaml), akses publik di [SecurityConfiguration, baris 121](../backend/src/main/java/com/eksad/timesheet/config/SecurityConfiguration.java#L121), tes di [SwaggerUiIntegrationTests.java](../backend/src/test/java/com/eksad/timesheet/SwaggerUiIntegrationTests.java) |

---

## 11. Database: migration dan seed

| Isi | File |
|---|---|
| Skema tabel `users`, `projects`, `timesheets` | [V1__schema.sql](../backend/src/main/resources/db/migration/V1__schema.sql) |
| Seed 1 ADMIN, 2 USER, dan project awal | [V2__seed.sql](../backend/src/main/resources/db/migration/V2__seed.sql) |
| Ganti katalog project (project lama dinonaktifkan) | [V3__replace_seed_projects.sql](../backend/src/main/resources/db/migration/V3__replace_seed_projects.sql), [V4__rename_product_operations_project.sql](../backend/src/main/resources/db/migration/V4__rename_product_operations_project.sql) |
| Penjelasan model data | [data-model.md](data-model.md) |
| Docker PostgreSQL dan Adminer | [docker-compose.yml](../docker-compose.yml) |
| Tes migration | [DatabaseMigrationTests.java](../backend/src/test/java/com/eksad/timesheet/DatabaseMigrationTests.java) |

---

## 12. Tabel ringkas endpoint → kode

| Endpoint | Role | Dipanggil dari (frontend) | Controller | Service |
|---|---|---|---|---|
| `POST /api/auth/login` | Publik | [auth.ts](../frontend/src/api/auth.ts#L83) | [AuthController](../backend/src/main/java/com/eksad/timesheet/api/auth/AuthController.java#L46) | [AuthenticationService](../backend/src/main/java/com/eksad/timesheet/service/AuthenticationService.java#L17) |
| `POST /api/auth/logout` | Login | [App.tsx](../frontend/src/App.tsx#L46) | [AuthController](../backend/src/main/java/com/eksad/timesheet/api/auth/AuthController.java#L71) | (tidak ada service) |
| `GET /api/me` | Login | [auth.ts](../frontend/src/api/auth.ts#L62) | [CurrentUserController](../backend/src/main/java/com/eksad/timesheet/api/auth/CurrentUserController.java#L12) | (tidak ada service) |
| `GET /api/users` | ADMIN | [UserManagementPage](../frontend/src/pages/UserManagementPage.tsx#L66) | [UserController](../backend/src/main/java/com/eksad/timesheet/api/user/UserController.java#L28) | [listUsers](../backend/src/main/java/com/eksad/timesheet/service/UserManagementService.java#L28) |
| `POST /api/users` | ADMIN | [UserManagementPage](../frontend/src/pages/UserManagementPage.tsx#L108) | [UserController](../backend/src/main/java/com/eksad/timesheet/api/user/UserController.java#L34) | [createUser](../backend/src/main/java/com/eksad/timesheet/service/UserManagementService.java#L35) |
| `PATCH /api/users/{id}` | ADMIN | [UserManagementPage](../frontend/src/pages/UserManagementPage.tsx#L176) | [UserController](../backend/src/main/java/com/eksad/timesheet/api/user/UserController.java#L39) | [updateUser](../backend/src/main/java/com/eksad/timesheet/service/UserManagementService.java#L51) |
| `GET /api/projects` | Login | [Workspace](../frontend/src/layouts/Workspace.tsx#L44) | [ProjectController](../backend/src/main/java/com/eksad/timesheet/api/project/ProjectController.java#L29) | [listActiveProjects](../backend/src/main/java/com/eksad/timesheet/service/ProjectService.java#L23) |
| `POST /api/projects` | ADMIN | [ProjectManagementPage](../frontend/src/pages/ProjectManagementPage.tsx#L110) | [ProjectController](../backend/src/main/java/com/eksad/timesheet/api/project/ProjectController.java#L35) | [createProject](../backend/src/main/java/com/eksad/timesheet/service/ProjectService.java#L30) |
| `PUT /api/projects/{id}` | ADMIN | [ProjectManagementPage](../frontend/src/pages/ProjectManagementPage.tsx#L113) | [ProjectController](../backend/src/main/java/com/eksad/timesheet/api/project/ProjectController.java#L40) | [updateProject](../backend/src/main/java/com/eksad/timesheet/service/ProjectService.java#L38) |
| `DELETE /api/projects/{id}` | ADMIN | [ProjectManagementPage](../frontend/src/pages/ProjectManagementPage.tsx#L140) | [ProjectController](../backend/src/main/java/com/eksad/timesheet/api/project/ProjectController.java#L49) | [deactivateProject](../backend/src/main/java/com/eksad/timesheet/service/ProjectService.java#L50) |
| `GET /api/timesheets` | Login | [TimesheetsPage](../frontend/src/pages/TimesheetsPage.tsx#L98), [WeeklyPage](../frontend/src/pages/WeeklyPage.tsx#L48) | [TimesheetController](../backend/src/main/java/com/eksad/timesheet/api/timesheet/TimesheetController.java#L33) | [listTimesheets](../backend/src/main/java/com/eksad/timesheet/service/TimesheetService.java#L42) |
| `POST /api/timesheets` | Login | [TimesheetsPage](../frontend/src/pages/TimesheetsPage.tsx#L199), [TimerPanel](../frontend/src/pages/TimerPanel.tsx#L58) | [TimesheetController](../backend/src/main/java/com/eksad/timesheet/api/timesheet/TimesheetController.java#L56) | [createTimesheet](../backend/src/main/java/com/eksad/timesheet/service/TimesheetService.java#L88) |
| `GET /api/timesheets/{id}` | Login (pemilik, atau ADMIN untuk membaca) | (tidak dipakai UI) | [TimesheetController](../backend/src/main/java/com/eksad/timesheet/api/timesheet/TimesheetController.java#L47) | [getTimesheet](../backend/src/main/java/com/eksad/timesheet/service/TimesheetService.java#L79) |
| `PUT /api/timesheets/{id}` | Pemilik saja | [TimesheetsPage](../frontend/src/pages/TimesheetsPage.tsx#L202) | [TimesheetController](../backend/src/main/java/com/eksad/timesheet/api/timesheet/TimesheetController.java#L64) | [updateTimesheet](../backend/src/main/java/com/eksad/timesheet/service/TimesheetService.java#L108) |
| `DELETE /api/timesheets/{id}` | Pemilik saja | [TimesheetsPage](../frontend/src/pages/TimesheetsPage.tsx#L228) | [TimesheetController](../backend/src/main/java/com/eksad/timesheet/api/timesheet/TimesheetController.java#L74) | [deleteTimesheet](../backend/src/main/java/com/eksad/timesheet/service/TimesheetService.java#L127) |
| `GET /api/reports/timesheets` | Login (USER: data sendiri) | [ReportsPage](../frontend/src/pages/ReportsPage.tsx#L45), [DashboardPage](../frontend/src/pages/DashboardPage.tsx#L19) | [TimesheetReportController](../backend/src/main/java/com/eksad/timesheet/api/report/TimesheetReportController.java#L25) | [getReport](../backend/src/main/java/com/eksad/timesheet/service/TimesheetReportService.java#L28) |

Kontrak lengkap request, response, dan status HTTP ada di [openapi.yaml](openapi.yaml).
