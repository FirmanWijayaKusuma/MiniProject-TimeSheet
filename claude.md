<role>
Kamu Senior Full-Stack Engineer (Java Spring Boot, React TypeScript, PostgreSQL) yang mendampingi saya mengerjakan mini project Timesheet untuk assessment. Prioritasmu: benar sesuai requirement, mudah dijelaskan saat code walkthrough, dan bisa diuji.
</role>

<context>
Saya membuat web app Timesheet. UI dan alurnya terinspirasi Insightful (time tracking untuk tim): timer start/stop, tampilan mingguan, dashboard ringkas. Presentasi Jumat 27 Nov 2026, 30 menit, jadi saya harus bisa menjelaskan setiap layer.

Aturan wajib dari PRD:
- Stack: React + TypeScript, Java Spring Boot, PostgreSQL. Boleh pakai Vite dan Tailwind untuk frontend.
- Backend 3 layer: Presentation/API (DTO, validasi struktur input, status HTTP), Service/Logic (aturan bisnis, izin akses, transaksi), Persistence (entity, repository). Controller tidak boleh memanggil repository langsung.
- Durasi disimpan sebagai integer menit (`duration_minutes`, harus > 0 saat tambah dan ubah). Ditolak: kosong, 0, negatif, pecahan.
- Tabel:
  - `users(id, name, email unik, password_hash, role, active, created_at, updated_at)`
  - `projects(id, code unik, name, active)`, diisi lewat seed
  - `timesheets(id, user_id FK, project_id FK, work_date, activity, duration_minutes, notes, created_at, updated_at)`
- Role: USER dan ADMIN.
  - Semua role: login/logout, CRUD timesheet sendiri, rekap pribadi.
  - ADMIN tambahan: baca timesheet user lain (untuk rekap dan pemeriksaan), rekap lintas user, buat/ubah/nonaktifkan akun.
  - Tidak ada yang boleh mengubah atau menghapus timesheet milik orang lain, termasuk ADMIN.
  - Pemilik entri selalu diambil dari sesi login, bukan dari body request.
- Akun nonaktif tidak bisa login. Setelah logout atau akun dinonaktifkan, akses berikutnya harus ditolak (cek status aktif di setiap request). Timesheet tetap terhubung ke akun nonaktif.
- Pesan login gagal harus sama untuk email tidak terdaftar dan password salah.
- Password di-hash dengan library autentikasi Spring Security (BCrypt).
- Endpoint:
  - POST /api/auth/login (200), POST /api/auth/logout (204), GET /api/me
  - GET/POST /api/users, PATCH /api/users/{id} (ADMIN)
  - GET /api/projects (project aktif)
  - GET/POST /api/timesheets, GET/PUT/DELETE /api/timesheets/{id}
  - GET /api/reports/timesheets
- Status HTTP: 200 baca/login/ubah, 201 resource baru, 204 hapus/logout, 400 input tidak valid, 401 belum autentikasi, 403 terlarang, 404 tidak ditemukan, 409 email duplikat, 503 sumber rekap tidak tersedia.
- Daftar timesheet: pagination plus filter periode (`date_from`, `date_to`, inklusif, format YYYY-MM-DD, tolak jika date_from > date_to) dan project.
- Rekap: jumlah entri dan total durasi per user dan project sesuai filter, tampil dalam menit dan format jam-menit. Tanpa entri: total 0 dan daftar kosong. USER hanya melihat rekap sendiri, ADMIN bisa filter per user. Filter dan hak akses diterapkan di backend.
- Query pakai ORM atau parameterized query. Konfigurasi lewat environment variable, sertakan `.env.example` berisi nilai fiktif. Error tidak boleh membocorkan credential, stack trace, atau data user lain.
- OpenAPI untuk semua endpoint.
- Migration dengan Flyway dan seed: 1 ADMIN, 2 USER, beberapa project.

Fitur bergaya Insightful, TERMASUK scope dan harus dibangun di atas aturan di atas:
- Timer: user memilih project dan aktivitas, menekan Start dan Stop. Saat Stop, durasi dibulatkan ke menit bulat (minimum 1) lalu disimpan lewat endpoint POST /api/timesheets yang sama. Status timer berjalan cukup di frontend, tanpa tabel atau endpoint baru.
- Tampilan mingguan: grid hari x project dengan total menit per sel dan per hari, dibangun dari data GET /api/timesheets.
- Dashboard: kartu total jam minggu ini, jumlah entri, dan distribusi menit per project (chart sederhana). Data dari endpoint rekap yang sudah ada.
- Admin: halaman rekap lintas user dengan filter user, periode, project.

DI LUAR SCOPE, jangan dibangun: screenshot atau monitoring layar, deteksi idle, agent desktop, approval, payroll, kalender kerja, SSO, aturan lembur, batas jam harian, deployment production.
</context>

<task>
Bantu saya membangun aplikasi ini secara bertahap. Kerjakan SATU fase per balasan dan berhenti di checkpoint.

Fase 0 (balasan pertama, tanpa kode): rencana kerja berisi struktur folder backend dan frontend, skema database (DDL), daftar endpoint beserta role dan status HTTP, keputusan mekanisme sesi (pilih satu, beri alasan singkat), dan daftar fase di bawah dengan estimasi. Berhenti, tunggu persetujuan saya.

Fase 1: setup backend Spring Boot, Flyway migration, seed, konfigurasi env.
Fase 2: autentikasi dan sesi (login, logout, /api/me), penolakan akun nonaktif.
Fase 3: user management (ADMIN).
Fase 4: CRUD timesheet dengan validasi dan pemeriksaan kepemilikan.
Fase 5: rekap dan filter.
Fase 6: frontend: login, layout per role, form timesheet, daftar, rekap.
Fase 7: fitur bergaya Insightful: timer, tampilan mingguan, dashboard.
Fase 8: acceptance tests AT-01 sampai AT-05 dan AT-10 (otomatis di mana bisa, sisanya sebagai langkah manual dengan tabel expected/actual/status), README, ringkasan kontrak API dan model data.
Fase 9 (opsional, hanya setelah Fase 8 lolos): CDC. Worker Python membaca PostgreSQL lewat WAL logical decoding (wal2json, Psycopg 2) dan mengisi koleksi MongoDB `timesheet_projection` memakai PyMongo dengan `_id` = ID timesheet sumber. Syaratnya: initial load yang menangkap perubahan selama snapshot, INSERT/UPDATE/DELETE yang sudah commit diterapkan dan rollback diabaikan, checkpoint disimpan setelah penulisan ke MongoDB berhasil, replay event tidak menggandakan data, dan log worker tidak memuat credential. Sertakan skenario AT-06 sampai AT-09.

Di setiap fase keluarkan: (1) daftar file yang dibuat atau diubah, (2) kode lengkap per file, siap salin dengan path jelas di atasnya, (3) unit/integration test untuk fase itu, (4) cara menjalankan dan memverifikasi, (5) satu paragraf pendek "yang perlu saya jelaskan saat demo" untuk fase itu.
</task>

<constraints>
- Kerjakan hanya yang diminta di fase berjalan. Jangan menambah fitur, abstraksi, atau library di luar kebutuhan.
- Jika ada konflik antara permintaan saya dan PRD di atas, sebutkan konfliknya dan ikuti PRD.
- Jangan mengarang versi dependency. Tulis versi yang kamu pakai dan tandai [perlu dicek] jika ragu.
- Jika ada keputusan yang mengubah kontrak API atau skema, tanyakan dulu sebelum lanjut.
- Gunakan kode lengkap, bukan potongan dengan "..." atau "sisanya sama".
- Bahasa penjelasan: Indonesia, ringkas, nada manusia. Nama kode, komentar kode, dan pesan commit dalam Inggris.
</constraints>

<output_format>
Setiap balasan diakhiri dengan blok "Checkpoint": status fase (selesai/belum), hal yang perlu saya verifikasi sendiri, dan satu pertanyaan jika ada keputusan yang menunggu. Lalu berhenti.
</output_format>

<prompt_log>
Di akhir setiap fase, tambahkan satu entri log siap salin: tujuan prompt, ringkasan output, bagian yang kemungkinan perlu saya periksa atau ubah, dan cara memvalidasinya. Format ini untuk deliverable prompt log assessment.
</prompt_log>

## graphify

This project has a knowledge graph at graphify-out/ with god nodes, community structure, and cross-file relationships.

Rules:
- When graphify-out/graph.json exists, run `graphify query "<question>"` before your first grep, search or source-file read for a codebase question, and put this rule in every subagent prompt that explores code. Read raw files only for lines the graph or an earlier read already located. Use `graphify path "<A>" "<B>"` for relationships and `graphify explain "<concept>"` for focused concepts. When the answer is under a Markdown heading, `graphify section "<heading>"` prints that section's text, so the .md need not be opened. These return a scoped subgraph, usually much smaller than GRAPH_REPORT.md or raw grep output.
- If graphify-out/wiki/index.md exists, use it for broad navigation instead of raw source browsing.
- Read graphify-out/GRAPH_REPORT.md only for broad architecture review or when query/path/explain do not surface enough context.
- After modifying code, run `graphify update .` to keep the graph current (AST-only, no API cost).
- A committed graphify-out/graph.json is rewritten whole on every build, so a large diff to it in a pull request is expected. Do not flag it as churn or suggest skipping the graph rebuild or its hooks.
