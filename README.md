# hris-leave-service

REST API sederhana untuk manajemen karyawan dan pengajuan cuti menggunakan Java 25 (LTS), Spring Boot, Spring Data JPA, dan PostgreSQL/H2.

## Menjalankan aplikasi

Prasyarat: JDK 25 (LTS) dan Maven 3.8+.

```shell
mvn spring-boot:run
```

Default menggunakan H2 in-memory. H2 console tersedia di `http://localhost:8080/h2-console` dengan JDBC URL `jdbc:h2:mem:hris`, username `sa`, dan password kosong.

Untuk memakai PostgreSQL, jalankan profile `postgres` dan atur `DATABASE_URL`, `DATABASE_USERNAME`, serta `DATABASE_PASSWORD` bila diperlukan:

```shell
mvn spring-boot:run -Dspring-boot.run.profiles=postgres
```

## API

Semua request body menggunakan JSON.

### Swagger UI

Setelah aplikasi berjalan, buka `http://localhost:8080/swagger-ui/index.html` untuk mencoba endpoint melalui browser. Spesifikasi OpenAPI tersedia di `http://localhost:8080/v3/api-docs`.

### Membuat karyawan

`POST /api/employees`

```json
{
  "fullName": "Ayu Putri",
  "email": "ayu@example.com",
  "position": "Analyst",
  "departmentName": "Finance",
  "managerId": null,
  "annualLeaveBalance": 12
}
```

`departmentName` dibuat otomatis jika departemen belum ada. `annualLeaveBalance` dan `managerId` opsional; saldo default adalah 12 hari.

### Daftar karyawan

`GET /api/employees?page=0&size=20&departmentId=1`

`departmentId` opsional. Respons menggunakan format pagination Spring Data.

### Mengajukan cuti

`POST /api/leaves`

```json
{
  "employeeId": 1,
  "startDate": "2027-01-11",
  "endDate": "2027-01-15",
  "reason": "Keperluan keluarga"
}
```

Rentang tanggal dihitung inklusif; Sabtu dan Minggu tidak dihitung sebagai hari cuti. Tanggal lampau, rentang terbalik, rentang tanpa hari kerja, saldo tidak cukup, dan tanggal yang bertumpang tindih dengan permintaan `PENDING`/`APPROVED` akan ditolak.

### Persetujuan dan penolakan

- `PATCH /api/leaves/{id}/approve` — menyetujui permintaan dan memotong saldo secara atomik.
- `PATCH /api/leaves/{id}/reject` — menolak permintaan.

Hanya permintaan berstatus `PENDING` yang dapat diproses. Saldo diperiksa kembali saat persetujuan agar beberapa permintaan pending tidak membuat saldo negatif. Konflik bisnis mengembalikan HTTP 409, validasi request HTTP 400, dan resource yang tidak ditemukan HTTP 404.

### Daftar pengajuan cuti

`GET /api/leaves`

Mengembalikan daftar pengajuan cuti dengan pagination untuk HR dan manajer. Semua filter opsional dan dapat dikombinasikan; seluruh filter diterapkan bersama dengan logika AND.

| Parameter | Tipe | Keterangan |
|---|---|---|
| `employeeId` | `Long` | Batasi ke pengajuan milik karyawan ini. |
| `departmentId` | `Long` | Batasi ke karyawan pada departemen ini. |
| `status` | `PENDING`, `APPROVED`, `REJECTED` | Filter berdasarkan status pengajuan. |
| `fromDate` | `yyyy-MM-dd` | Awal periode pencarian. |
| `toDate` | `yyyy-MM-dd` | Akhir periode pencarian. |
| `page` | integer | Indeks halaman berbasis nol; default `0`. |
| `size` | integer | Ukuran halaman; default `20`, maksimum `100`. |
| `sort` | string | Field dan arah, mis. `createdAt,desc`. Field yang didukung: `id`, `createdAt`, `startDate`, `endDate`, `status`, `decidedAt`. Default `createdAt,desc`. |

Bila filter tanggal dipakai, pengajuan disertakan jika rentang tanggalnya bertumpang tindih dengan periode pencarian (`leave.startDate <= toDate` dan `leave.endDate >= fromDate`). Jika keduanya diisi, `fromDate` tidak boleh setelah `toDate`.

Contoh:

```http
GET /api/leaves?employeeId=1&status=PENDING&fromDate=2027-01-01&toDate=2027-01-31&page=0&size=20&sort=createdAt,desc
```

Respons memakai format pagination Spring Data. Setiap item pada `content` memuat:

```json
{
  "id": 10,
  "employeeId": 1,
  "employeeName": "Ayu Putri",
  "startDate": "2027-01-11",
  "endDate": "2027-01-15",
  "workingDays": 5,
  "reason": "Keperluan keluarga",
  "status": "PENDING",
  "createdAt": "2026-12-01T10:00:00",
  "decidedAt": null
}
```

Jika tidak ada data yang cocok, endpoint tetap mengembalikan HTTP 200 dengan halaman kosong. Input tidak valid — rentang tanggal terbalik, status tidak dikenal, indeks halaman negatif, atau ukuran halaman di luar rentang 1–100 — mengembalikan HTTP 400 memakai format error standar. Endpoint beserta seluruh filternya terdokumentasi di Swagger UI.

## Pengujian

```shell
mvn test
```
