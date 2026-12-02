# Research: 095 — Varian Nonaktif Ringkas & Stok Terkini (Aplikasi Manajemen)

**Klasifikasi**: INTERNAL · **Tanggal**: 2026-12-02

Semua "Fakta" dibaca dari kode di branch ini. Yang bukan fakta ditandai ASSUMPTION.

## Temuan awal (penyebab)

- **Fakta**: `ProductFormMapping.fromDetail` (`android-pos/manager/.../domain/ProductFormMapping.kt:30`) mengisi `originalStock`/`currentStock` dari `ProductVariantDto.outletStock` (`outlet_stock`).
- **Fakta**: `GET /products/{id}` (`ProductController::show`, :214) tidak pernah memanggil `OutletPriceBook::useOrderingOutlet()`. Tanpa outlet pemesanan, `OutletPriceBook::orderingStockOrNull()` mengembalikan `null` (:34), jadi `outlet_stock` di detail SELALU `null` (kecuali varian beresep, yang juga `null` tanpa outlet).
- **Fakta**: hanya `GET /products?pos=1` (:71) dan `GET /variants/lookup?pos=1|stock_outlet=` (:630–633) yang memasang outlet pemesanan. Layar Stok Aplikasi Manajemen memakai `lookup?stock_outlet=` (`StockRepository.kt:25`), sehingga angkanya benar di sana.
- **Fakta**: layar detail Produk (`ProductsScreen.kt:226`) membaca `outletStock` dari detail yang sama → "stok N" tidak pernah tampil.
- **Fakta**: koreksi stok dikirim sebagai selisih (`ProductSaveOrchestrator.kt:116–124`, `AdjustItem.qty_change = currentStock − originalStock`); `VariantRow.stockDelta()` menganggap kosong = 0 (`ProductForm.kt:29`). Mengetik saldo sebenarnya ke kolom kosong menggandakan stok.
- **Fakta**: formulir web memakai `current_stock` (TOTAL semua outlet) sebagai angka awal (`ProductFormDrawer.vue:264`). Aplikasi Manajemen menulis koreksi ke outlet terpilih (`AdjustBody.outlet_id`), jadi total tidak boleh dipakai sebagai dasar di aplikasi.

## D1 — Sumber angka stok di detail produk: parameter opt-in `stock_outlet`

**Decision**: `GET /products/{id}` menerima `?stock_outlet={id}` opsional, dengan aturan yang SAMA dengan `GET /variants/lookup`: dipakai hanya bila `OutletContext::isPermitted()`; jika tidak, diabaikan (bidang stok outlet tidak diisi). Penentuan outlet itu dipindah ke satu helper privat di `ProductController` yang dipakai `show()` dan `lookupVariants()` (satu aturan, Konstitusi I).

**Rationale**: Konstitusi V (muatan tambahan harus opt-in); respons web dan aplikasi kasir tidak berubah karena mereka tidak mengirim parameter itu. Outlet tidak diambil dari body (Konstitusi IV); parameter hanya *menyempitkan* ke outlet yang diizinkan.

**Alternatives considered**:
- *Otomatis memakai `OutletContext::singleId()` dari header `X-Outlet-Id`*: mengubah respons detail untuk SEMUA klien yang mengirim header (web), tanpa diminta. Ditolak.
- *Klien memanggil `/variants/lookup?stock_outlet=` per varian*: lookup berbasis pencarian teks, N panggilan, dan hasilnya harus dicocokkan id. Ditolak.
- *Menolak outlet tak diizinkan dengan 403*: `lookup` mengabaikannya; dua aturan berbeda untuk parameter yang sama lebih buruk. Tidak ada data bocor karena bidangnya tidak diisi; klien menampilkan "stok gagal dimuat" (D4).

## D2 — Bidang respons: `outlet_stock` terisi + dua bidang baru `outlet_on_hand`, `outlet_held`

**Decision**: Dengan `stock_outlet` yang sah, setiap varian di detail membawa:
- `outlet_stock` — angka yang sudah ada maknanya: saldo tersedia (dikurangi tahanan 093) atau porsi menu beresep (092). Dipakai layar detail Produk (FR-017), sama dengan layar Stok.
- `outlet_on_hand` (BARU, integer) — saldo fisik varian di outlet itu dari `OutletPriceBook::orderingStockOrNull()` (0 bila belum ada baris). Dasar koreksi di formulir.
- `outlet_held` (BARU, integer) — jumlah ditahan tab terbuka dari `MenuStockService::ingredientHeldForRequest()` (0 untuk varian bukan bahan).

Kedua bidang baru HANYA muncul bila permintaan membawa `stock_outlet` sah (`mergeWhen` di `ProductVariantResource`), jadi payload POS dan web tidak berubah.

**Rationale**: koreksi diterapkan ke saldo fisik (`variant_outlet_stock`), jadi dasarnya harus saldo fisik. Bila dasarnya saldo tersedia (fisik − ditahan), hitung fisik "ada 10" pada saldo fisik 10 dengan tahanan 2 menghasilkan +2 yang salah. Klien tidak menghitung angka (aturan 094), jadi tahanan dikirim server, tidak diturunkan dari `on_hand − outlet_stock`. Keduanya memakai penghitung tunggal yang sudah ada (tidak ada rumus baru).

**Alternatives considered**: hanya `outlet_stock` (salah untuk produk-bahan yang ditahan); mengganti makna `outlet_stock` (merusak klien lama yang membacanya sebagai saldo tersedia).

## D3 — Varian beresep dan varian yang tidak mencatat stok sendiri

**Decision**: Baris di bagian Stok formulir ditentukan dari `stock_basis` dan `stock_tracked` (sudah dikirim resource, belum dibaca DTO aplikasi):
- `stock_basis = "recipe"` → baris baca-saja "N porsi · dihitung dari bahan resep" dari `outlet_stock`; `null` → "tanpa batas bahan". Tidak pernah ikut selisih koreksi.
- `stock_tracked = false` dan bukan resep (mis. sumber modifier) → tidak ada baris (bagian Modifier tetap seperti sekarang).
- Selain itu → baris yang bisa disunting dengan dasar `outlet_on_hand`.

**Rationale**: `ProductVariant::tracksOwnStock()` false untuk varian beresep (092), jadi koreksi stok varian ditolak/tidak bermakna. Hari ini formulir memakai `track_stock` mentah, sehingga varian beresep tampil sebagai baris koreksi.

**ASSUMPTION**: tidak ada pengguna yang sengaja mengoreksi stok varian beresep lewat formulir ini (memang tidak berpengaruh pada stok menu).

## D4 — Saldo gagal/tidak tersedia

**Decision**: `VariantRow` mencatat apakah dasar stok diketahui (`stockKnown`). Bila detail tidak membawa `outlet_on_hand` (server lama tanpa 095, atau outlet ditolak), baris Stok tampil nonaktif dengan "Stok tidak dapat dimuat" dan baris itu dikecualikan dari `stockDeltas()`. Tombol muat ulang memanggil ulang detail dan hanya memperbarui angka stok.

**Rationale**: FR-006; kasus nyata adalah APK baru terhadap server yang belum diperbarui (instalasi lokal per toko).

## D5 — Formulir yang dipulihkan (SavedForm, 094)

**Decision**: Formulir ubah yang dipulihkan (`form.restored`) tetap memanggil detail untuk memperbarui ANGKA STOK SAJA (field lain tetap isian pengguna). Per baris: bila pengguna belum mengubah stok (`currentStock == originalStock` lama), keduanya diganti saldo baru; bila sudah, `currentStock` (target yang diketik) dipertahankan dan `originalStock` diganti saldo baru, sehingga selisih membawa saldo ke angka yang diketik.

**Rationale**: angka yang diketik adalah target absolut ("stoknya jadi 10"), bukan selisih. Dasar basi menghasilkan koreksi salah.

## D6 — Aturan tampil varian di satu fungsi murni

**Decision**: aturan "detail tampil?" dan "masuk bagian Stok?" di satu tempat di `domain/` (mis. `VariantDisplay`), diuji JUnit:
- detail tampil = `isActive` ATAU `id == null` ATAU ada galat `variants.{i}.*` di `FormStatus`.
- baris Stok = detail aktif (`isActive`) DAN (D3) baris stok ada.
- bagian Stok tanpa baris → keterangan "Tidak ada varian aktif yang melacak stok."

`VariantSection`/`StockSection` hanya membaca fungsi ini. Judul baris ringkas = nama varian (atau "Varian N" bila kosong) + "nonaktif" + **Aktifkan**.

**Rationale**: modul manajer hanya punya JUnit (tanpa tes UI Compose); logika tampil yang bisa diuji harus di luar `@Composable`. Satu aturan untuk dua bagian mencegah keduanya berbeda.

## D7 — Cakupan yang tidak berubah

Web (`ProductFormDrawer.vue`, tetap memakai total), aplikasi kasir (`:app`), formulir Tambah Produk, endpoint simpan/koreksi (`POST /stock/adjustments`). Status aktif tetap baru berlaku saat Simpan (perilaku × / **Aktifkan** sekarang).
