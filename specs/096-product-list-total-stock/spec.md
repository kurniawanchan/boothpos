# Feature Specification: Total Stok Tersedia di Daftar Produk (Web & Aplikasi Manajemen)

**Klasifikasi**: INTERNAL

**Feature Branch**: `096-product-list-total-stock`

**Created**: 2026-12-03

**Status**: Draft

**Input**: User description: "show total stock available in Product list web and mobile app android management app"

## Latar

Daftar **Produk** di web (tampilan tabel dan kartu) dan di **Aplikasi Manajemen** Android (094) tidak menampilkan stok sama sekali. Tabel web hanya berisi Item, SKU, Varian, Harga, Ketersediaan, dan Status. Baris di aplikasi hanya berisi nama, kode, kategori, ringkasan varian, harga, dan status. Untuk tahu sisa stok sebuah produk, pengguna harus membuka detailnya satu per satu atau pindah ke layar Stok, yang tersusun per varian dan bukan per produk.

Istilah:

| Istilah | Arti |
|---|---|
| Stok tersedia | Saldo yang masih bisa dijual: saldo fisik dikurangi bagian yang **ditahan** (093). Angka ini sama dengan yang dipakai POS dan layar Stok |
| Total stok produk | Jumlah stok tersedia seluruh varian **aktif** produk yang melacak stok sendiri, di cakupan outlet yang sedang dilihat |
| Cakupan outlet | Outlet yang angkanya dihitung. Di web: outlet pada filter Outlet halaman Produk. Di aplikasi: outlet terpilih |
| Menu beresep | Varian yang stoknya dihitung dari bahan resep (092), dalam satuan **porsi** |
| Sumber stok modifier | Produk yang stoknya dipotong lewat bahan pilihan modifier (087), sehingga varian tidak punya stok sendiri |
| Tidak dilacak | Varian dengan "lacak stok" mati |

## Clarifications

### Session 2026-12-03

- Q: Bila filter Outlet web memuat lebih dari satu outlet, baris menampilkan apa? → A: SATU angka gabungan seluruh outlet dalam filter, tanpa rincian per outlet.
- Q: Menu beresep yang variannya berbagi bahan menampilkan angka apa? → A: Porsi varian TERTINGGI, ditampilkan "s/d N porsi"; porsi antarvarian tidak dijumlahkan.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Total stok di daftar Produk web (Priority: P1)

Owner, admin, atau staf inventori membuka halaman **Produk** di web. Setiap baris tabel, dan setiap kartu di tampilan kartu, menampilkan total stok tersedia produk itu di cakupan outlet yang sedang dipilih. Pengguna bisa memindai produk mana yang stoknya tinggal sedikit atau habis tanpa membuka detail.

**Why this priority**: Halaman Produk web adalah tempat utama mengelola katalog. Menampilkan stok di sini menghilangkan bolak-balik ke detail atau layar Stok.

**Independent Test**: Siapkan produk dengan dua varian aktif berstok 5 dan 7 di outlet A. Buka halaman Produk dengan filter outlet A: baris produk menampilkan stok 12. Lakukan penjualan 2 unit di POS, muat ulang halaman: baris menampilkan 10.

**Acceptance Scenarios**:

1. **Given** produk dengan varian aktif berstok 5 dan 7 di outlet A, **When** pengguna membuka daftar Produk dengan filter outlet A, **Then** baris produk menampilkan total stok 12.
2. **Given** produk yang salah satu variannya nonaktif dengan stok 4, **When** daftar dibuka, **Then** stok varian nonaktif tidak ikut dijumlahkan.
3. **Given** produk dengan 3 unit ditahan untuk tab terbuka dari saldo fisik 10, **When** daftar dibuka, **Then** baris menampilkan 7, sama dengan angka di layar Stok untuk outlet yang sama.
4. **Given** semua varian aktif produk berstok 0, **When** daftar dibuka, **Then** baris menampilkan 0 dengan penanda habis yang terlihat jelas.
5. **Given** pengguna mengganti filter Outlet, **When** daftar dimuat ulang, **Then** angka stok mengikuti cakupan outlet yang baru. Bila filter memuat lebih dari satu outlet (atau "semua outlet" yang boleh diakses pengguna), baris menampilkan SATU angka gabungan seluruh outlet itu, tanpa rincian per outlet (mis. outlet A 12 + outlet B 3 = 15).
6. **Given** tampilan kartu dipakai, **When** daftar dibuka, **Then** setiap kartu menampilkan total stok yang sama dengan baris tabelnya.

---

### User Story 2 - Total stok di daftar Produk Aplikasi Manajemen (Priority: P1)

Manajer membuka layar **Produk** di Aplikasi Manajemen Android. Setiap baris menampilkan total stok tersedia produk di outlet terpilih, dengan aturan dan angka yang sama dengan web.

**Why this priority**: Manajer di lapangan memakai aplikasi ini untuk memeriksa stok dengan cepat. Satu aturan di kedua klien mencegah dua angka berbeda untuk produk yang sama.

**Independent Test**: Dengan data yang sama seperti US1, login ke Aplikasi Manajemen di outlet A: baris produk menampilkan stok 12, sama dengan web untuk outlet A.

**Acceptance Scenarios**:

1. **Given** produk berstok total 12 di outlet A, **When** manajer membuka daftar Produk di outlet A, **Then** baris menampilkan stok 12.
2. **Given** manajer berpindah ke outlet B tempat produk itu berstok 3, **When** daftar dimuat ulang, **Then** baris menampilkan 3.
3. **Given** produk yang sama, **When** angka di web (filter satu outlet A) dan di aplikasi (outlet A) dibandingkan, **Then** keduanya sama.
4. **Given** aplikasi versi lama yang tidak mengenal angka stok di daftar, **When** daftar dibuka, **Then** daftar tetap tampil seperti sebelumnya tanpa galat.

---

### User Story 3 - Produk tanpa stok varian biasa tampil jujur (Priority: P2)

Untuk produk yang stoknya tidak berupa angka unit varian biasa (menu beresep, sumber stok modifier, atau semua varian tidak dilacak), daftar menampilkan keterangan yang tepat, bukan angka 0 yang menyesatkan.

**Why this priority**: Warkop banyak menjual menu beresep. Menampilkan 0 untuk menu yang sebenarnya masih bisa dibuat akan memicu kepanikan atau koreksi stok yang salah.

**Independent Test**: Siapkan satu menu beresep (bahan cukup untuk 8 porsi), satu produk bersumber stok modifier, dan satu produk yang semua variannya tidak dilacak. Buka daftar: masing-masing menampilkan keterangannya sendiri, bukan 0.

**Acceptance Scenarios**:

1. **Given** menu beresep yang bahannya cukup untuk 8 porsi, **When** daftar dibuka, **Then** baris menampilkan stok dalam satuan porsi sebagai "s/d 8 porsi".
2. **Given** menu beresep dengan varian Panas (bahan cukup 15 porsi) dan Dingin (8 porsi) yang berbagi bahan, **When** daftar dibuka, **Then** baris menampilkan porsi varian TERTINGGI, "s/d 15 porsi", bukan jumlah 23 (porsi antarvarian tidak pernah dijumlahkan karena bahannya sama).
3. **Given** produk bersumber stok modifier, **When** daftar dibuka, **Then** baris menampilkan keterangan "stok dari modifier" (atau padanannya), bukan angka.
4. **Given** produk yang semua varian aktifnya tidak dilacak, **When** daftar dibuka, **Then** baris menampilkan keterangan "tidak dilacak", bukan angka.
5. **Given** produk yang sebagian varian aktifnya dilacak dan sebagian tidak, **When** daftar dibuka, **Then** total hanya menjumlahkan varian yang dilacak, dan baris memberi tanda bahwa sebagian varian tidak dilacak.

---

### Edge Cases

- **Produk tanpa varian aktif** (semua nonaktif atau draft tanpa varian): baris menampilkan tanda kosong ("—"), bukan 0.
- **Produk campuran** (sebagian varian aktif beresep, sebagian berstok unit): baris menampilkan keduanya, mis. "12 unit · s/d 8 porsi". Unit dan porsi tidak pernah dijumlahkan.
- **Menu beresep yang bahannya habis**: porsi tertinggi 0, jadi baris menampilkan "0 porsi" dengan penanda habis.
- **Stok minus**: total ditampilkan apa adanya (mis. −2) dengan penanda habis, tidak dibulatkan ke 0, supaya selisih terlihat.
- **Produk-bahan (093)** yang sebagian saldonya ditahan: total memakai stok tersedia (fisik − ditahan), sama dengan layar Stok.
- **Varian belum pernah punya saldo** di outlet yang dilihat: dihitung 0 untuk outlet itu.
- **Produk tidak dijual di outlet yang dilihat**: daftar sudah memfilter produk per outlet (070), jadi produk itu tidak muncul. Bila tetap muncul karena filter gabungan, hanya outlet yang menjualnya yang dihitung.
- **Pengguna mengurutkan atau mencari**: angka stok ikut tampil di semua hasil dan halaman paginasi, tanpa mengubah urutan bawaan.
- **Angka stok gagal dihitung** untuk satu produk: baris itu menampilkan "—", daftar lainnya tetap tampil.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Daftar Produk web (tabel dan kartu) MUST menampilkan total stok tersedia setiap produk.
- **FR-002**: Daftar Produk di Aplikasi Manajemen MUST menampilkan total stok tersedia setiap produk di outlet terpilih.
- **FR-003**: Total stok MUST dihitung dari varian **aktif** yang melacak stok sendiri saja. Varian nonaktif, tidak dilacak, beresep, atau bersumber modifier tidak dijumlahkan sebagai unit.
- **FR-004**: "Tersedia" MUST berarti saldo fisik dikurangi bagian yang ditahan, dengan definisi yang sama dengan POS dan layar Stok.
- **FR-005**: Angka MUST dihitung di server dengan satu aturan, dan kedua klien hanya menampilkannya. Web dan aplikasi untuk produk dan outlet yang sama MUST menampilkan angka yang sama.
- **FR-006**: Cakupan outlet di web MUST mengikuti filter Outlet halaman Produk, dan hanya mencakup outlet yang boleh diakses pengguna. Untuk filter lebih dari satu outlet, daftar MUST menampilkan SATU angka gabungan (jumlah atas outlet dalam cakupan), tanpa rincian per outlet.
- **FR-007**: Produk menu beresep MUST menampilkan stok dalam satuan porsi dengan label "s/d N porsi" yang jelas membedakannya dari unit, sesuai aturan stok menu beresep (092). N = porsi varian aktif beresep TERTINGGI di satu outlet. Porsi antarvarian MUST NOT dijumlahkan. Untuk cakupan banyak outlet, N = jumlah atas outlet dari porsi tertinggi di tiap outlet (bahan tiap outlet terpisah).
- **FR-008**: Produk bersumber stok modifier dan produk yang semua varian aktifnya tidak dilacak MUST menampilkan keterangan teks, bukan angka.
- **FR-009**: Produk dengan total stok 0 atau kurang MUST diberi penanda habis yang terlihat, di kedua klien.
- **FR-010**: Menampilkan angka stok di daftar MUST NOT mengubah filter, pengurutan, paginasi, hitungan tab, atau angka kepala halaman Produk yang sudah ada.
- **FR-011**: Klien lama (aplikasi atau web yang belum diperbarui) MUST tetap bisa memakai daftar Produk tanpa galat. Tambahan data bersifat aditif.
- **FR-012**: Angka stok MUST terlihat oleh siapa pun yang sudah boleh membuka daftar Produk. Tidak ada izin baru.
- **FR-013**: Waktu muat daftar Produk MUST tetap layak setelah angka stok ditambahkan (lihat SC-003).

### Key Entities

- **Ringkasan stok produk**: data per baris daftar Produk. Berisi total stok tersedia, satuannya (unit atau porsi), jenis stoknya (unit, porsi, modifier, tidak dilacak, kosong), penanda sebagian varian tidak dilacak, dan penanda habis. Diturunkan dari saldo varian per outlet. Tidak disimpan sebagai data baru.
- **Saldo varian per outlet**: saldo fisik dan bagian yang ditahan per varian per outlet (sudah ada). Ini sumber angka ringkasan.
- **Cakupan outlet**: himpunan outlet yang dihitung: filter halaman di web, outlet terpilih di aplikasi, selalu dibatasi outlet yang boleh diakses pengguna.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Pengguna bisa mengetahui sisa stok produk mana pun di daftar Produk tanpa membuka detail atau layar lain, di web dan di aplikasi (0 klik tambahan).
- **SC-002**: Untuk 100% produk uji, angka di daftar web (satu outlet), daftar aplikasi (outlet yang sama), dan jumlah stok tersedia varian aktif di layar Stok untuk outlet yang sama sama persis.
- **SC-003**: Halaman pertama daftar Produk dengan 50 produk tetap tampil dalam waktu tidak lebih dari 20% lebih lama dibanding sebelum fitur ini, pada data dev WJM.
- **SC-004**: Tidak ada produk beresep, bersumber modifier, atau tidak dilacak yang tampil sebagai "0" di daftar.
- **SC-005**: Setelah penjualan atau koreksi stok, angka di daftar sesuai saldo baru saat daftar dimuat ulang.

## Assumptions

- Pengguna sasaran adalah pemegang menu Produk (owner, admin, inventori, dan peran yang diberi menu itu), serta peran yang boleh membuka Aplikasi Manajemen. Tidak ada perubahan izin.
- "Total" berarti jumlah atas varian berstok unit, dijumlahkan atas outlet dalam cakupan (FR-006). Menu beresep memakai porsi tertinggi, bukan jumlah (FR-007).
- Pengguna yang butuh rincian per outlet memakai filter satu outlet atau layar Stok; rincian per outlet di daftar di luar cakupan.
- Angka diperbarui saat daftar dimuat atau dimuat ulang. Pembaruan langsung (real-time) tanpa muat ulang di luar cakupan.
- Mengurutkan atau memfilter daftar berdasarkan stok, serta penanda "stok menipis" berdasarkan ambang per varian, di luar cakupan fitur ini. Keduanya bisa jadi lanjutan.
- POS Android kasir (`:app`) dan layar POS web tidak berubah. Keduanya sudah menampilkan stok per varian.
- Bergantung pada aturan yang sudah ada: stok tersedia (093), stok menu beresep (092), sumber stok modifier (087), filter outlet halaman Produk (070), dan saldo outlet di Aplikasi Manajemen (095).
