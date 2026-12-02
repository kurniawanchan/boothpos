# Feature Specification: Varian Nonaktif Ringkas & Stok Terkini di Formulir Ubah Produk (Aplikasi Manajemen)

**Klasifikasi**: INTERNAL

**Feature Branch**: `095-manager-product-variant-stock`

**Created**: 2026-12-02

**Status**: Draft

**Input**: User description: "for android management app, in Produk edit page, hide the nonactive varian detail and stock, when aktifkan clicked detail and stock can then show. in stock section, show latest stock number, right now it is empty eventhough it has stock"

## Latar

Formulir **Ubah Produk** di Aplikasi Manajemen (094) punya dua bagian yang dibahas di sini:

- **Varian & harga**: setiap varian, termasuk yang **nonaktif**, menampilkan semua isian (nama, harga jual, harga modal, ambang stok menipis, lacak stok, foto, harga per outlet). Varian nonaktif hanya diberi label "· nonaktif" dan tombol **Aktifkan**. Akibatnya formulir panjang dan berisi isian yang tidak dipakai.
- **Stok di outlet terpilih**: kolom **Stok** tiap varian **kosong** walaupun varian itu punya stok. Layar Stok menampilkan angka yang benar untuk varian yang sama. Layar **detail Produk** (sebelum masuk Ubah) juga tidak pernah menampilkan "stok N" pada baris varian, karena sebabnya sama.

Kolom stok yang kosong lebih dari sekadar masalah tampilan. Koreksi stok dihitung dari selisih angka baru dengan angka awal. Dengan angka awal kosong (dianggap 0), pengguna yang mengetik stok sebenarnya (mis. 12 untuk varian yang memang berstok 12) malah menambah stok sebesar +12, sehingga saldo outlet menjadi 24.

Istilah:

| Istilah | Arti |
|---|---|
| Varian aktif / nonaktif | Status varian. Varian nonaktif tidak dijual, tetapi riwayatnya tetap ada |
| Detail varian | Isian varian selain judul barisnya: nama, harga jual, harga modal, ambang stok menipis, lacak stok, foto, harga per outlet |
| Baris ringkas | Tampilan varian nonaktif: satu baris berisi nama varian, penanda "nonaktif", dan tombol **Aktifkan** |
| Stok terkini | Saldo fisik varian di outlet terpilih saat formulir dibuka (atau sesudah disimpan) |
| Ditahan | Bagian saldo produk-bahan (093) yang sudah dijanjikan untuk tab terbuka; layar Stok menampilkan saldo dikurangi bagian ini |

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Kolom stok menampilkan stok terkini (Priority: P1)

Manajer membuka **Ubah Produk** untuk produk yang variannya berstok. Di bagian **Stok di outlet terpilih**, kolom **Stok** tiap varian sudah terisi saldo terkini di outlet terpilih. Manajer bisa langsung mengoreksi angka itu, dan selisihnya dihitung dari saldo yang benar.

**Why this priority**: Hari ini kolom kosong menyesatkan dan bisa membuat koreksi stok salah hitung (stok berlipat). Ini masalah kebenaran data, bukan sekadar kenyamanan.

**Independent Test**: Siapkan varian berstok 12 di outlet A. Login ke Aplikasi Manajemen di outlet A, buka Ubah Produk: kolom Stok menampilkan 12, sama dengan layar Stok. Ubah ke 10, isi alasan, simpan: saldo di layar Stok menjadi 10 (koreksi −2).

**Acceptance Scenarios**:

1. **Given** varian melacak stok dan bersaldo 12 di outlet terpilih, **When** formulir Ubah Produk dibuka, **Then** kolom Stok varian itu menampilkan 12.
2. **Given** varian melacak stok dan belum pernah punya saldo di outlet terpilih, **When** formulir dibuka, **Then** kolom Stok menampilkan 0, bukan kosong.
3. **Given** kolom Stok menampilkan 12, **When** manajer mengubahnya ke 10, mengisi alasan, lalu menyimpan, **Then** stok outlet terpilih dikoreksi −2 (bukan +10) dan kolom kini menampilkan 10 sebagai angka awal baru.
4. **Given** produk punya stok di outlet A dan outlet B, **When** manajer login di outlet B dan membuka formulir, **Then** kolom Stok menampilkan saldo outlet B saja, bukan total semua outlet.
5. **Given** stok varian berubah dari tempat lain (penjualan kasir, layar Stok) sejak formulir terakhir dibuka, **When** manajer membuka formulir itu lagi, **Then** kolom Stok menampilkan saldo terbaru.
6. **Given** saldo stok tidak dapat dimuat (mis. galat jaringan sebagian), **When** formulir dibuka, **Then** kolom Stok tidak tampil kosong seolah 0; aplikasi memberi tahu bahwa stok gagal dimuat dan tidak mengizinkan koreksi stok sampai saldo berhasil dimuat ulang.

---

### User Story 2 - Varian nonaktif tampil ringkas (Priority: P2)

Manajer membuka Ubah Produk untuk produk yang punya varian nonaktif. Varian nonaktif tampil sebagai **baris ringkas**: nama varian, penanda "nonaktif", dan tombol **Aktifkan**. Detail varian disembunyikan, dan varian itu tidak muncul di bagian Stok.

**Why this priority**: Membuat formulir pendek dan jelas, tetapi tidak menyangkut kebenaran data, jadi di bawah US1.

**Independent Test**: Produk dengan tiga varian, satu nonaktif. Buka Ubah Produk: dua varian aktif tampil lengkap, varian nonaktif hanya satu baris tanpa isian, dan bagian Stok hanya memuat dua varian aktif.

**Acceptance Scenarios**:

1. **Given** produk punya varian nonaktif, **When** formulir dibuka, **Then** varian itu tampil sebagai baris ringkas (nama + penanda "nonaktif" + **Aktifkan**) tanpa detail varian.
2. **Given** produk punya varian nonaktif yang melacak stok, **When** formulir dibuka, **Then** varian itu tidak muncul di bagian Stok.
3. **Given** semua varian yang melacak stok nonaktif, **When** formulir dibuka, **Then** bagian Stok menampilkan keterangan singkat bahwa tidak ada varian aktif yang melacak stok, bukan bagian kosong tanpa penjelasan.
4. **Given** varian nonaktif yang disembunyikan detailnya, **When** manajer menyimpan formulir tanpa mengaktifkannya, **Then** data varian itu (nama, harga, ambang, foto, stok) tidak berubah sama sekali.

---

### User Story 3 - Mengaktifkan varian menampilkan detail dan stoknya (Priority: P2)

Manajer menekan **Aktifkan** pada baris ringkas. Detail varian langsung tampil dan bisa disunting, dan bila varian itu melacak stok, barisnya muncul di bagian Stok dengan stok terkini.

**Why this priority**: Pasangan US2; tanpa ini varian nonaktif tidak bisa diperiksa sebelum diaktifkan kembali.

**Independent Test**: Pada produk US2, tekan **Aktifkan** pada varian nonaktif: detail tampil dengan nilai tersimpannya, varian muncul di bagian Stok dengan saldo terkini outlet terpilih. Simpan: varian menjadi aktif di server.

**Acceptance Scenarios**:

1. **Given** varian tampil ringkas, **When** manajer menekan **Aktifkan**, **Then** detail varian tampil dengan nilai tersimpannya (bukan isian kosong) dan bisa disunting.
2. **Given** varian nonaktif melacak stok dan bersaldo 5 di outlet terpilih, **When** manajer menekan **Aktifkan**, **Then** varian muncul di bagian Stok dengan angka 5.
3. **Given** manajer menekan **Aktifkan**, **When** manajer meninggalkan formulir tanpa menyimpan, **Then** varian tetap nonaktif di server.
4. **Given** manajer menekan **Aktifkan** lalu menyimpan, **When** penyimpanan berhasil, **Then** varian aktif di server dan detailnya tetap tampil.
5. **Given** varian aktif yang sudah tersimpan, **When** manajer menekan tombol nonaktifkan (×) pada varian itu, **Then** varian langsung berubah menjadi baris ringkas dan keluar dari bagian Stok (perilaku cermin dari **Aktifkan**).
6. **Given** manajer menekan **Aktifkan** dan mengubah stok varian itu, **When** menyimpan, **Then** aturan alasan perubahan stok berlaku sama seperti varian aktif lain.

---

### Edge Cases

- **Sumber stok Modifier**: perilaku bagian Stok tidak berubah (tetap keterangan bahwa stok varian tidak dilacak). Varian nonaktif tetap tampil ringkas di bagian Varian & harga.
- **Varian yang tidak melacak stok**: tidak muncul di bagian Stok, sama seperti sekarang, baik aktif maupun nonaktif.
- **Varian beresep** (stok menu dihitung dari bahan resep, 092): kolom Stok menampilkan jumlah porsi yang dihitung server sebagai informasi, ditandai "dihitung dari bahan resep", dan **tidak bisa** dikoreksi dari formulir ini (stok varian ini memang tidak dicatat sendiri). *ASSUMPTION*: lihat Asumsi.
- **Varian nonaktif dengan galat simpan**: bila server menolak penyimpanan karena isian varian nonaktif yang sedang disembunyikan, varian itu harus tampil terbuka supaya pesan galatnya terlihat dan bisa diperbaiki.
- **Baris varian baru yang belum disimpan**: tombol × tetap menghapus baris itu (tidak menjadi baris ringkas), seperti sekarang.
- **Produk satu varian**: varian satu-satunya tidak bisa dinonaktifkan dari formulir (aturan sekarang tidak berubah), jadi baris ringkas tidak muncul.
- **Formulir Tambah Produk**: tidak terpengaruh; varian baru selalu aktif, dan kolom Stok di sana tetap stok awal opsional.
- **Produk-bahan dengan saldo ditahan** (093): kolom Stok menampilkan saldo fisik, dengan keterangan berapa yang sedang ditahan tab terbuka.
- **Isian formulir tersimpan sementara** (094, formulir dipulihkan setelah aplikasi dibuka ulang): status tampil ringkas/terbuka mengikuti status aktif varian di isian yang dipulihkan, dan angka awal stok tidak boleh dipulihkan dari salinan lama bila saldo terbaru tersedia.

## Requirements *(mandatory)*

### Functional Requirements

**Stok terkini (US1)**

- **FR-001**: Formulir Ubah Produk MUST mengisi kolom Stok setiap varian aktif yang melacak stok dengan saldo varian itu di outlet terpilih saat formulir dibuka.
- **FR-002**: Angka di kolom Stok MUST sama dengan angka layar Stok Aplikasi Manajemen untuk varian dan outlet yang sama pada saat yang sama. Pengecualian: bila sebagian saldo produk-bahan sedang ditahan tab terbuka, kolom Stok menampilkan saldo fisik dan MUST menyebut jumlah yang ditahan, supaya koreksi hitung fisik tidak salah.
- **FR-003**: Varian yang belum punya saldo di outlet terpilih MUST ditampilkan berstok 0, bukan kosong.
- **FR-004**: Kolom Stok MUST menampilkan saldo outlet terpilih saja, tidak pernah total semua outlet.
- **FR-005**: Koreksi stok saat menyimpan MUST dihitung sebagai selisih angka baru terhadap saldo terkini yang dimuat (FR-001), sehingga mengetik saldo yang sama dengan saldo terkini tidak menghasilkan koreksi apa pun.
- **FR-006**: Bila saldo stok tidak dapat dimuat, aplikasi MUST memberi tahu pengguna dan MUST NOT mengizinkan koreksi stok varian itu sampai saldo berhasil dimuat; aplikasi MUST NOT memperlakukan saldo yang gagal dimuat sebagai 0.
- **FR-007**: Setelah penyimpanan berhasil, kolom Stok MUST menampilkan saldo baru sebagai angka awal untuk penyuntingan berikutnya.
- **FR-008**: Varian beresep MUST menampilkan jumlah porsinya sebagai informasi baca-saja dan MUST NOT menawarkan koreksi stok varian dari formulir ini.

**Varian nonaktif ringkas (US2, US3)**

- **FR-009**: Varian yang sudah tersimpan dan berstatus nonaktif MUST ditampilkan sebagai baris ringkas berisi nama varian, penanda "nonaktif", dan tombol **Aktifkan**, tanpa detail varian.
- **FR-010**: Varian nonaktif MUST NOT muncul di bagian Stok.
- **FR-011**: Bila tidak ada varian aktif yang melacak stok, bagian Stok MUST menampilkan keterangan singkat yang menjelaskannya.
- **FR-012**: Menekan **Aktifkan** MUST langsung menampilkan detail varian dengan nilai tersimpannya dan, bila varian melacak stok, menambahkan barisnya ke bagian Stok dengan saldo terkini outlet terpilih.
- **FR-013**: Menonaktifkan varian tersimpan dari formulir MUST langsung mengubahnya menjadi baris ringkas dan mengeluarkannya dari bagian Stok.
- **FR-014**: Menyembunyikan detail MUST NOT mengubah, mengosongkan, atau membuang nilai varian; menyimpan formulir tanpa mengaktifkan varian nonaktif MUST NOT mengubah data varian itu.
- **FR-015**: Perubahan status aktif dari formulir MUST baru berlaku di server saat formulir disimpan; meninggalkan formulir tanpa menyimpan MUST NOT mengubah status varian.
- **FR-016**: Bila penyimpanan gagal karena isian varian yang sedang tampil ringkas, varian itu MUST ditampilkan terbuka bersama pesan galatnya.

**Batasan cakupan**

- **FR-017**: Layar detail Produk Aplikasi Manajemen MUST menampilkan stok tiap varian di outlet terpilih (angka yang sama dengan layar Stok), memakai sumber angka yang sama dengan formulir.
- **FR-018**: Formulir Tambah Produk, formulir web, dan aplikasi kasir MUST NOT berubah perilakunya karena fitur ini.

### Key Entities

- **Varian produk**: nama, harga jual, harga modal, ambang stok menipis, lacak stok, foto, status aktif/nonaktif. Status aktif menentukan tampil lengkap atau ringkas.
- **Saldo stok varian per outlet**: jumlah stok satu varian di satu outlet. Sumber angka kolom Stok dan dasar perhitungan koreksi.
- **Koreksi stok**: perubahan saldo satu varian di outlet terpilih beserta alasannya. Nilainya = angka baru − saldo terkini.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Pada 100% varian aktif yang melacak stok dan tidak sedang ditahan, angka di kolom Stok saat formulir dibuka sama dengan angka di layar Stok untuk outlet yang sama.
- **SC-002**: 0 koreksi stok yang dihitung dari angka awal kosong: mengetik ulang saldo yang sama lalu menyimpan tidak pernah mengubah saldo.
- **SC-003**: Varian nonaktif memakan tepat satu baris di formulir, sehingga produk dengan N varian nonaktif tampil dengan N baris ringkas, bukan N blok isian.
- **SC-004**: Manajer dapat membuka detail dan stok varian nonaktif dengan satu ketukan (**Aktifkan**).
- **SC-005**: Menyimpan formulir tanpa menyentuh varian nonaktif tidak mengubah satu pun nilai varian nonaktif di server (diverifikasi dengan membandingkan data sebelum dan sesudah simpan).

## Assumptions

- **Fakta (dari kode saat ini)**: detail produk yang dimuat formulir Ubah Produk tidak membawa saldo stok per outlet, sedangkan formulir membaca angka awalnya dari saldo itu. Inilah penyebab kolom Stok kosong, dan juga penyebab layar detail Produk tidak menampilkan stok. Layar Stok memakai sumber yang memang membawa saldo per outlet, jadi angkanya benar di sana. Rinciannya untuk tahap perencanaan.
- **Fakta**: formulir menghitung koreksi stok dari selisih angka baru terhadap angka awal; angka awal kosong dihitung 0. Inilah risiko stok berlipat di Latar.
- **ASSUMPTION**: "stok terkini" berarti saldo di **outlet terpilih** (sesuai judul bagian "Stok di outlet terpilih" dan outlet tujuan koreksi), bukan total semua outlet. Formulir web saat ini memakai total; perbedaan ini disengaja karena koreksi dari aplikasi ditulis ke outlet terpilih.
- **ASSUMPTION**: angka dimuat sekali saat formulir dibuka dan sesudah simpan berhasil; tidak diperbarui otomatis terus-menerus selama formulir terbuka. Bila stok berubah dari tempat lain selama formulir terbuka, perlindungan terhadap koreksi bertabrakan mengikuti aturan simpan yang sudah ada (di luar cakupan fitur ini).
- **ASSUMPTION**: varian beresep diperlakukan baca-saja di bagian Stok karena stoknya dihitung dari bahan (092), bukan dicatat sendiri.
- **ASSUMPTION**: status aktif varian tetap baru berlaku saat simpan, sama dengan perilaku **Aktifkan** dan × sekarang; fitur ini hanya mengubah apa yang ditampilkan.
- Bila perbaikan stok membutuhkan perubahan di server (mis. detail produk ikut membawa saldo outlet terpilih), perubahan itu harus menambah bidang tanpa mengubah bentuk respons yang dibaca web dan aplikasi kasir.
- Bergantung pada formulir produk Aplikasi Manajemen dari 094 (branch `094-android-management-app`, belum digabung ke `main`).
