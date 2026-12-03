# Implementation Plan: Total Stok Tersedia di Daftar Produk (Web & Aplikasi Manajemen)

**Klasifikasi**: INTERNAL

**Branch**: `096-product-list-total-stock` | **Date**: 2026-12-03 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/096-product-list-total-stock/spec.md`

## Summary

Daftar Produk web dan Aplikasi Manajemen tidak menampilkan stok, dan baris `GET /products?tab=` tidak membawa angka stok sama sekali.

Pendekatan:
1. **Server (aditif)**: service baru `ProductStockSummary` menghitung, sekali per halaman, ringkasan stok tiap produk di cakupan outlet daftar (filter `outlet_id[]` ∩ outlet yang boleh dilihat, minus outlet yang tidak membawa produk). Unit = stok tersedia (fisik − ditahan) varian aktif berstok unit, dijumlahkan atas outlet. Menu beresep = porsi varian tertinggi per outlet, dijumlahkan atas outlet. Modifier/tidak dilacak = jenis tanpa angka. Hasilnya bidang baris `stock_summary`. Aturan "tersedia" diekstrak dari `MenuStockService` menjadi satu fungsi murni yang dipakai pembaca lama dan baru.
2. **Web**: kolom **Stok** di `ItemTable` dan satu baris di `ItemCard`, lewat helper murni `stockSummaryView` + komponen `StockSummaryCell`.
3. **Aplikasi Manajemen**: `ProductRowDto.stockSummary` + fungsi murni `StockSummaryText` (JUnit), ditampilkan di `ProductRow`.

## Technical Context

**Language/Version**: PHP 8.x / Laravel 13 (server); Vue 3 + Tailwind v4 (web); Kotlin + Jetpack Compose (Material 3), modul `android-pos/manager/`

**Primary Dependencies**: Laravel Eloquent; vue-i18n; Retrofit + kotlinx.serialization (`ignoreUnknownKeys = true`)

**Storage**: MySQL 8: tabel yang sudah ada (`variant_outlet_stock`, resep/bahan, tab terbuka); tanpa migrasi

**Testing**: PHPUnit di `tests/Feature/` (MySQL nyata, `warkop_wjm_test`, dengan `-e` override); Vitest di `qa-tests/`; JUnit `:manager:testDebugUnitTest`

**Target Platform**: server Laravel (lokal atau server bersama); peramban; tablet/ponsel Android

**Project Type**: web-service + SPA + aplikasi mobile

**Performance Goals**: jumlah kueri daftar tetap terhadap banyaknya baris; halaman 50 produk tidak lebih dari 20% lebih lambat (SC-003)

**Constraints**: aditif (klien lama tetap jalan); klien tidak menghitung angka; outlet tidak pernah dari body; tanpa cache

**Scale/Scope**: puluhan–ratusan produk per outlet, 2–3 outlet (WJM); 1 endpoint, 2 layar web (tabel/kartu), 1 layar Android

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Prinsip | Status | Catatan |
|---|---|---|
| I. Logika di `app/Services/`, satu implementasi | PASS | `ProductStockSummary` satu-satunya penghitung ringkasan; aturan tersedia diekstrak ke `MenuStockService::availableFrom` dan dipakai juga oleh `availableStockForRequest` (D3); porsi lewat `forVariants` yang sudah ada (D5) |
| II. Tes (MySQL nyata, Vitest, verifikasi peramban) | PASS | tes Feature baru + tes jumlah kueri; Vitest helper + komponen; JUnit; verifikasi peramban dan perangkat dicatat di `evidence.md` (belum diverifikasi sampai dijalankan) |
| III. UX konsisten, token, Indonesia | PASS | token warna bahaya yang ada, i18n `id`/`en`, tanpa hex |
| IV. Keamanan / outlet | PASS | cakupan = `effectiveIds ∩ outlet_id[]` (hanya menyempitkan); tanpa izin baru (FR-012); bukan data uang/biaya |
| V. Kinerja | PASS | 1 kueri saldo per halaman + kueri per outlet hanya bila perlu; tanpa N+1; tanpa cache (angka harus segar) |
| Dokumentasi | PASS | `docs/openapi-pos-mvp.yaml` di commit yang sama; CLAUDE.md catatan bertanggal |

Re-check pasca desain: tidak ada pelanggaran; Complexity Tracking kosong.

## Project Structure

### Documentation (this feature)

```text
specs/096-product-list-total-stock/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/api-products-stock-summary.md
├── checklists/requirements.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
app/Services/
├── ProductStockSummary.php          # BARU — penghitung ringkasan stok per baris daftar
├── ProductCatalogQuery.php          # present() memanggil ProductStockSummary; eager-load varian + track_stock
└── MenuStockService.php             # availableFrom() diekstrak; availableStockForRequest() memakainya
tests/Feature/
├── ProductStockSummaryTest.php      # BARU
└── ProductCatalogTest.php           # tes jumlah kueri diperluas
docs/openapi-pos-mvp.yaml            # /products: stock_summary

resources/js/
├── utils/stockSummary.js            # BARU — stockSummaryView()
├── components/product/StockSummaryCell.vue   # BARU
├── components/product/ItemTable.vue # kolom Stok
├── components/product/ItemCard.vue  # baris stok
└── i18n/{id,en}.json                # products.col_stock, stock_*
qa-tests/unit/stockSummary.test.js   # BARU
qa-tests/component/StockSummaryCell.test.js  # BARU

android-pos/manager/src/main/java/com/warkop/manager/
├── data/dto/ProductDtos.kt          # StockSummaryDto, ProductRowDto.stockSummary
├── domain/StockSummaryText.kt       # BARU — aturan teks murni
└── ui/products/ProductsScreen.kt    # ProductRow menampilkan stok
android-pos/manager/src/test/java/com/warkop/manager/
├── domain/StockSummaryTextTest.kt   # BARU
└── data/dto/ServerJsonShapesTest.kt # sampel stock_summary
```

**Structure Decision**: Struktur repo yang ada (Laravel + SPA dalam satu repo, aplikasi Android di `android-pos/manager/`). Tidak ada modul baru.

## Complexity Tracking

Tidak ada pelanggaran Konstitusi.
