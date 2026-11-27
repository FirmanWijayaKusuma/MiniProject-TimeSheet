# Model Data Timesheet

Ringkasan ini mengikuti migration Flyway [V1__schema.sql](../backend/src/main/resources/db/migration/V1__schema.sql). PostgreSQL menjadi sumber data utama; model CDC/MongoDB tidak termasuk fase ini.

## Entitas

### `users`

| Kolom | Tipe | Aturan |
|---|---|---|
| `id` | `BIGINT` | Primary key, identity |
| `name` | `VARCHAR(150)` | Wajib |
| `email` | `VARCHAR(255)` | Wajib, unik |
| `password_hash` | `VARCHAR(255)` | Wajib; nilai BCrypt, tidak dikirim pada response API |
| `role` | `VARCHAR(20)` | Wajib; `USER` atau `ADMIN` |
| `active` | `BOOLEAN` | Wajib; default `TRUE` |
| `created_at`, `updated_at` | `TIMESTAMPTZ` | Waktu pembuatan dan perubahan |

### `projects`

| Kolom | Tipe | Aturan |
|---|---|---|
| `id` | `BIGINT` | Primary key, identity |
| `code` | `VARCHAR(50)` | Wajib, unik |
| `name` | `VARCHAR(150)` | Wajib |
| `active` | `BOOLEAN` | Wajib; hanya project aktif yang dapat dipilih untuk timesheet |

Project awal diisi melalui seed Flyway [V2__seed.sql](../backend/src/main/resources/db/migration/V2__seed.sql). Migration [V3__replace_seed_projects.sql](../backend/src/main/resources/db/migration/V3__replace_seed_projects.sql) menonaktifkan empat project seed lama dan menambahkan empat kategori baru. Migration [V4__rename_product_operations_project.sql](../backend/src/main/resources/db/migration/V4__rename_product_operations_project.sql) menetapkan nama Product Operations. ADMIN dapat menambah, mengubah, dan menonaktifkan project; penonaktifan tidak menghapus data atau relasi timesheet.

### `timesheets`

| Kolom | Tipe | Aturan |
|---|---|---|
| `id` | `BIGINT` | Primary key, identity |
| `user_id` | `BIGINT` | Foreign key ke `users.id`; pemilik diambil dari sesi |
| `project_id` | `BIGINT` | Foreign key ke `projects.id` |
| `work_date` | `DATE` | Tanggal aktivitas |
| `activity` | `VARCHAR(255)` | Wajib |
| `duration_minutes` | `INTEGER` | Wajib, constraint `> 0` |
| `notes` | `TEXT` | Opsional |
| `created_at`, `updated_at` | `TIMESTAMPTZ` | Waktu pembuatan dan perubahan |

Foreign key timesheet memakai `ON DELETE RESTRICT`, sehingga user atau project yang masih direferensikan tidak dapat dihapus begitu saja. Akun nonaktif tetap menjadi pemilik timesheet yang sudah ada.

## Relasi

```mermaid
erDiagram
    USERS ||--o{ TIMESHEETS : owns
    PROJECTS ||--o{ TIMESHEETS : categorizes
```

Satu user dapat memiliki banyak timesheet, dan satu project dapat digunakan pada banyak timesheet. Setiap timesheet mempunyai tepat satu user dan satu project.

## Indeks

- `idx_timesheets_user_date` mendukung pencarian berdasarkan user dan tanggal.
- `idx_timesheets_project_date` mendukung pencarian berdasarkan project dan tanggal.

Rekap mengelompokkan data timesheet berdasarkan user dan project setelah filter periode/project serta aturan akses diterapkan.
