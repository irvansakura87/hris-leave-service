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

### Daftar permintaan cuti

`GET /api/leaves`

Menampilkan permintaan cuti untuk ditinjau HR dan manager. Semua filter opsional dan digabung dengan AND.

| Parameter | Tipe | Keterangan |
|---|---|---|
| `employeeId` | `Long` | Batasi pada permintaan milik karyawan ini. |
| `departmentId` | `Long` | Batasi pada karyawan di departemen ini. |
| `status` | `PENDING`, `APPROVED`, `REJECTED` | Filter berdasarkan status. |
| `fromDate` | `yyyy-MM-dd` | Awal periode pencarian. |
| `toDate` | `yyyy-MM-dd` | Akhir periode pencarian. |
| `page` | integer | Indeks halaman, mulai dari 0. |
| `size` | integer | Ukuran halaman; default 20, maksimum 100. |
| `sort` | string | Field dan arah, misalnya `createdAt,desc`. Bisa diulang. |

```http
GET /api/leaves?employeeId=1&status=PENDING&fromDate=2027-01-01&toDate=2027-01-31&page=0&size=20&sort=createdAt,desc
```

Filter tanggal memakai aturan tumpang tindih: sebuah permintaan ikut terambil jika periodenya bersinggungan
dengan periode pencarian (`leave.startDate <= toDate` dan `leave.endDate >= fromDate`), termasuk saat hanya
bersinggungan tepat di tanggal batas. Berbeda dengan pengajuan cuti, tanggal lampau tetap ditampilkan di sini
karena riwayat justru yang dicari.

Jika tidak ada yang cocok, respons tetap HTTP 200 dengan `content` kosong — termasuk saat `employeeId` atau
`departmentId` tidak ada di database. Endpoint ini melaporkan apa yang ada, bukan memverifikasi id.

Sort default `createdAt,desc`. Field yang dapat diurutkan: `id`, `createdAt`, `decidedAt`, `startDate`,
`endDate`, `status`, `workingDays`. Field `id` otomatis ditambahkan sebagai urutan terakhir agar baris dengan
nilai sort yang sama tidak berpindah posisi antar halaman.

HTTP 400 diberikan untuk rentang tanggal terbalik, status di luar ketiga nilai di atas, `page` negatif, `size`
di luar 1-100, serta field `sort` yang tidak didukung.

## Catatan implementasi

### Paginasi daftar cuti tidak memakai resolver `Pageable`

`GET /api/employees` menerima `Pageable` yang di-resolve Spring, sedangkan `GET /api/leaves` menerima `page`,
`size`, dan `sort` sebagai request parameter biasa lalu memvalidasinya sendiri di
`LeavePageRequestFactory`.

Alasannya: resolver `Pageable` memperbaiki input invalid secara diam-diam — `page=-1` menjadi `0` dan `size`
yang berlebihan dipangkas — sehingga HTTP 400 yang diminta spesifikasi listing tidak mungkin dihasilkan.
Efek sampingnya positif: setiap parameter terdokumentasi sendiri di Swagger UI.

Field `sort` juga divalidasi terhadap daftar putih sebelum menyentuh query. Tanpa itu, nama properti yang
tidak dikenal akan lolos sampai Spring Data dan muncul sebagai HTTP 500.

### Perubahan perilaku pada `GET /api/employees`

Handler baru untuk `PropertyReferenceException` mengubah respons endpoint yang sudah ada:
`GET /api/employees?sort=namaFieldTidakDikenal` sebelumnya HTTP 500, sekarang HTTP 400 dengan format
`ApiError` yang sama seperti endpoint lain.

Endpoint tersebut me-resolve `Pageable` secara langsung, sehingga nama properti yang salah lolos sampai
Spring Data. Membiarkannya tetap HTTP 500 berarti ada jalur di service ini yang melanggar prinsip yang sama
dengan yang diminta untuk endpoint baru. Tidak ada input valid yang berubah responsnya. Regresinya ditutup
dua test di `ApiErrorFormatIntegrationTest`: satu memastikan perilaku baru, satu memastikan paginasi valid
(`page=0&size=5&sort=id,desc`) tetap HTTP 200.

Handler baru untuk `MethodArgumentTypeMismatchException` hanya mengubah *bentuk* body: parameter yang tidak
bisa dikonversi, misalnya `status=CANCELLED` atau `fromDate=31-01-2027`, sebelumnya sudah HTTP 400 tetapi
dengan body default Spring, sekarang memakai `ApiError` dan menyebutkan parameter mana yang salah beserta
nilai yang diharapkan.

### Menghindari N+1 saat memuat data karyawan

`LeaveRequest.employee` bersifat lazy sementara respons membutuhkan `employeeName`, sehingga pemetaan per
baris berpotensi memicu satu query per baris. Query listing memakai `join fetch l.employee` dengan
`countQuery` terpisah tanpa fetch, jadi satu halaman selalu menghabiskan jumlah query yang tetap berapa pun
jumlah barisnya. Hal ini diuji di `LeaveListingIntegrationTest` memakai statistik Hibernate.

## Pengujian

```shell
mvn test
```
