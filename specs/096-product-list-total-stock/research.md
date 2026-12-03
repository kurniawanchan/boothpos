# Research: Total Stok Tersedia di Daftar Produk

**Klasifikasi**: INTERNAL
**Feature**: [spec.md](spec.md) | **Plan**: [plan.md](plan.md) | **Date**: 2026-12-03

Temuan kode diperiksa di branch `096-product-list-total-stock` (dari `develop-warkop-wjm` @ `1e89cb13`).

## Keadaan sekarang (fakta)

- `GET /products?tab=` dibangun `ProductCatalogQuery::page()` → `present()`. Baris berisi id, kode, nama, kategori, stasiun, status, harga, ringkasan varian, modifier, `availability`, `food_cost_pct`, `quality`. **Tidak ada bidang stok.** Eager-load varian hanya `id,product_id,sku,variant_name,sell_price,cost_price,is_active` (tanpa `track_stock`).
- Web `ItemTable.vue` (kolom Item/SKU/Varian/Harga/Ketersediaan/Status) dan `ItemCard.vue` tidak menampilkan stok. Aplikasi Manajemen `ProductsScreen.kt::ProductRow` juga tidak; `ProductRowDto` tidak punya bidang stok.
- Kedua klien meminta daftar dengan `outlet_id[]` **tanpa** header `X-Outlet-Id` (web: `skipOutletHeader`, 070; aplikasi: `@NoOutletHeader`, 094). Server memotong lewat `ProductCatalogQuery::requestedOutletIds()` = `OutletContext::effectiveIds() ∩ outlet_id[]`; tanpa `outlet_id[]` = tanpa filter.
- Aturan stok yang sudah ada:
  - Tersedia varian biasa = `MenuStockService::availableStockForRequest()`: saldo `variant_outlet_stock` di outlet pemesanan, dikurangi tahanan (093) bila varian itu bahan resep (`IngredientVariants`); `held = 0` → saldo apa adanya (boleh minus), `held > 0` → `max(0, saldo − held)`. Aturan ini terikat ke **satu outlet pemesanan per permintaan**.
  - Porsi menu beresep = `MenuStockService::forVariants(ids, outletId)`: batch per outlet, jumlah kueri tetap terhadap banyaknya varian; `portions = null` = tak ada bahan pembatas aktif.
  - Tahanan per outlet = `MenuStockService::heldVariantsBy(outletId)`.
  - Varian melacak stok sendiri = `ProductVariant::tracksOwnStock()`: `track_stock` hidup, tidak beresep (`RecipeDrivenVariants`), produk `stock_source = variant`.
- Tes pola yang ada: `tests/Feature/ProductCatalogTest.php::test_the_number_of_queries_does_not_grow_with_the_rows` (jumlah kueri tetap); `ServerJsonShapesTest.kt` (bentuk JSON nyata di aplikasi).

## D1 — Di mana angka dihitung

**Decision**: Satu service baru `app/Services/ProductStockSummary.php` dengan `forProducts(Collection $products, array $outletIds): array<int, array>` (product_id → ringkasan). `ProductCatalogQuery::present()` memanggilnya sekali per halaman dan menaruh hasilnya di bidang baris `stock_summary`.

**Rationale**: Konstitusi I (logika di `app/Services/`, satu implementasi) dan FR-005 (server menghitung, klien menampilkan). `ProductCatalogQuery` sudah besar dan berurusan dengan penyaringan; ringkasan stok punya aturan sendiri (empat jenis stok, banyak outlet) dan diuji terpisah.

**Alternatives considered**: (a) menghitung di `present()` langsung: mencampur aturan stok ke kelas penyaring. (b) klien menjumlahkan `variants[].outlet_stock`: melanggar FR-005, dan web/Android bisa berbeda; juga payload daftar tidak membawa varian lengkap.

## D2 — Cakupan outlet

**Decision**: Cakupan = `requestedOutletIds($f) ?? OutletContext::effectiveIds()`, lalu per produk dibuang outlet yang **tidak membawa** produk itu (`outletItemSettings` dengan `is_carried = false`, sudah di-eager-load di `base()`). Satu angka gabungan (jumlah atas outlet), sesuai klarifikasi Q1.

**Rationale**: Memakai pemotongan yang sama dengan penyaringan daftar dan chip ketersediaan (Konstitusi IV: permintaan hanya menyempitkan). Web tanpa filter dan aplikasi dengan satu outlet keduanya tercakup tanpa cabang khusus.

**Alternatives considered**: Memakai `chipOutlets`: kosong saat instalasi satu outlet, jadi tidak bisa dipakai sebagai cakupan.

## D3 — Satu aturan "tersedia" untuk banyak outlet

**Decision**: Ekstrak aturan murni `MenuStockService::availableFrom(int $balance, int $held): int` (`held = 0` → `balance`; selain itu `max(0, balance − held)`). `availableStockForRequest()` diubah memakainya, dan `ProductStockSummary` memakainya per (varian, outlet) dengan saldo dari satu kueri `VariantOutletStock` (`whereIn variant_id` halaman × `whereIn outlet_id` cakupan) dan tahanan dari `heldVariantsBy(outletId)`.

**Rationale**: FR-004 dan SC-002 (angka sama dengan POS/layar Stok) hanya terjamin bila rumusnya satu. Pembaca lama terikat outlet pemesanan tunggal, jadi aturannya dipisah dari cara mengambil saldo.

**Alternatives considered**: Menyalin `max(0, …)` ke service baru: dua rumus yang bisa menyimpang (Konstitusi I).

## D4 — Klasifikasi varian

**Decision**: Hanya varian **aktif**. Urutan (sama dengan urutan `ProductVariantResource` dan `tracksOwnStock()`):
1. beresep (`RecipeDrivenVariants::has`) → porsi;
2. produk `stock_source = modifier` → modifier;
3. `track_stock` mati → tidak dilacak;
4. sisanya → unit (setara `tracksOwnStock() === true`).

Tes menjaga kesetaraan langkah 4 dengan `tracksOwnStock()` supaya klasifikasi tidak menyimpang dari aturan tunggal itu. Eager-load varian ditambah kolom `track_stock`.

**Rationale**: Beresep diperiksa dulu karena `outlet_stock` di POS memakai porsi untuk varian beresep terlepas dari `track_stock`.

## D5 — Porsi menu beresep

**Decision**: Per outlet: `forVariants(drivenIds, outletId)`; ambil porsi **tertinggi** di antara varian aktif beresep yang punya angka (`portions !== null`). Gabungan = **jumlah atas outlet** dari porsi tertinggi tiap outlet (bahan tiap outlet terpisah). Porsi antarvarian tidak pernah dijumlahkan (klarifikasi Q2). Varian beresep dengan `portions = null` (tanpa bahan pembatas aktif) tidak memberi angka; bila semua varian beresep produk itu `null`, bagian porsi = tidak dibatasi (`portions_unbounded = true`).

**Rationale**: Klarifikasi Q2 + `forVariants` sudah batch, jadi tidak ada rumus porsi kedua.

**Alternatives considered**: Maks atas varian dari jumlah lintas outlet: lebih kecil dan tidak mencerminkan bahwa tiap outlet menjual variannya sendiri.

## D6 — Bentuk bidang

**Decision**: Bidang aditif `stock_summary` di setiap baris `GET /products?tab=` (lihat [contracts/api-products-stock-summary.md](contracts/api-products-stock-summary.md)). Berisi `kind` (`units` | `portions` | `mixed` | `modifier` | `untracked` | `none`), `units`, `portions`, `portions_unbounded`, `partially_untracked`, `sold_out`. Klien menurunkan teks dari bidang ini; tidak menghitung.

**Rationale**: FR-011 (aditif; web lama tidak membaca, Android `ignoreUnknownKeys = true`). `sold_out` dihitung server supaya kedua klien sepakat (FR-009).

`sold_out` = setiap angka yang ditampilkan ≤ 0 (unit ≤ 0 bila ada bagian unit; porsi ≤ 0 bila ada bagian porsi berangka). Jenis `modifier`, `untracked`, `none` → `sold_out = false`.

## D7 — Kinerja

**Decision**: Jumlah kueri tetap terhadap banyaknya baris: 1 kueri saldo varian untuk seluruh halaman; per outlet di cakupan hanya bila perlu: `heldVariantsBy` (bila ada varian halaman di `IngredientVariants`) dan `forVariants` (bila ada varian beresep). Tes jumlah kueri yang ada diperluas; tes baru memastikan baris tambahan tidak menambah kueri.

**Rationale**: Konstitusi V (tanpa N+1), SC-003. Jumlah outlet per organisasi kecil (2–3 di WJM), jadi biaya linear terhadap outlet bisa diterima; dicatat sebagai batas yang disengaja.

**Alternatives considered**: Cache: tidak perlu untuk angka yang harus segar setelah penjualan (SC-005), dan Konstitusi V menuntut kunci cache lengkap bila dipakai.

## D8 — Tampilan web

**Decision**: Satu helper murni `resources/js/utils/stockSummary.js::stockSummaryView(summary)` → `{ parts: [{key, n}], soldOut, partial }`, dirender oleh komponen kecil `components/product/StockSummaryCell.vue` dan dipakai `ItemTable` (kolom baru **Stok** setelah Harga, tidak bisa diurutkan) dan `ItemCard`. Teks lewat i18n (`products.stock_units`, `stock_portions_upto`, `stock_from_modifier`, `stock_untracked`, `stock_partial`, `stock_sold_out`, `col_stock`) di `id.json`/`en.json`. Penanda habis memakai token warna bahaya yang sudah ada (tanpa hex).

**Rationale**: Konstitusi III (token, Indonesia), satu tempat untuk tabel dan kartu.

## D9 — Tampilan Aplikasi Manajemen

**Decision**: `ProductRowDto.stockSummary: StockSummaryDto? = null`; aturan teks satu fungsi murni domain `StockSummaryText` (`manager/domain`, JUnit) yang dipakai `ProductRow` (kolom kanan, di bawah harga; merah bila `soldOut`). `null` (server lama) → tidak menampilkan apa pun. Sampel JSON ditambah ke `ServerJsonShapesTest`.

**Rationale**: Pola 094/095 (`VariantDisplay`): aturan tampil di fungsi murni yang diuji tanpa perangkat; klien tidak menghitung angka.
