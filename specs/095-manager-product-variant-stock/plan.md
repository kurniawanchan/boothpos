# Implementation Plan: Varian Nonaktif Ringkas & Stok Terkini di Formulir Ubah Produk (Aplikasi Manajemen)

**Klasifikasi**: INTERNAL

**Branch**: `095-manager-product-variant-stock` | **Date**: 2026-12-02 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/095-manager-product-variant-stock/spec.md`

## Summary

Kolom Stok formulir Ubah Produk (dan "stok N" di layar detail Produk) kosong karena `GET /products/{id}` tidak pernah memasang outlet stok, jadi `outlet_stock` selalu `null`. Karena koreksi dikirim sebagai selisih terhadap angka awal yang kosong (= 0), mengetik saldo sebenarnya menggandakan stok.

Pendekatan:
1. **Server (aditif, opt-in)**: `GET /products/{id}?stock_outlet=` memasang outlet stok dengan aturan yang sama dengan `GET /variants/lookup` (satu helper). Varian membawa `outlet_stock` yang kini terisi, ditambah `outlet_on_hand` (saldo fisik, dasar koreksi) dan `outlet_held` (tahanan 093) hanya bila parameter itu sah.
2. **Aplikasi Manajemen**: detail dimuat dengan outlet terpilih; formulir memakai `outlet_on_hand` sebagai dasar, menandai stok yang gagal dimuat, memperlakukan varian beresep sebagai baca-saja, dan memperbarui dasar saat formulir dipulihkan.
3. **Aplikasi Manajemen**: varian nonaktif tampil sebagai baris ringkas dan keluar dari bagian Stok; aturan tampil ada di satu fungsi murni `VariantDisplay` yang diuji JUnit.

## Technical Context

**Language/Version**: PHP 8.x / Laravel 13 (server); Kotlin + Jetpack Compose (Material 3), modul `android-pos/manager/` (aplikasi), berbagi `:core-network`/`:core-domain`

**Primary Dependencies**: Retrofit + kotlinx.serialization (`FlexIntSerializer` untuk angka); Laravel JsonResource (`ProductVariantResource`)

**Storage**: MySQL 8: tabel yang sudah ada `variant_outlet_stock` dan baris tab terbuka; tanpa migrasi

**Testing**: PHPUnit Feature (`tests/Feature/`) di MySQL `warkop_wjm_test` dengan `-e` override; JUnit modul manajer (`android-pos/manager/src/test`); verifikasi perangkat di HP uji MIUI

**Target Platform**: server Laravel lokal/bersama; ponsel/tablet Android (aplikasi Manajemen)

**Project Type**: mobile + API (klien Android kedua dari server yang sama)

**Performance Goals**: detail produk tetap konstan jumlah query: `OutletPriceBook` memuat semua saldo outlet dalam 1 query per permintaan; tahanan memakai penghitung yang sudah di-cache per permintaan

**Constraints**: respons tanpa `stock_outlet` tidak berubah sedikit pun (web, kasir, APK lama); klien tidak menghitung angka stok; outlet tidak pernah dari body

**Scale/Scope**: 1 endpoint (param opt-in), 1 resource, ±6 berkas Kotlin, 1 berkas tes Feature, 2–3 berkas JUnit

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Prinsip | Status | Catatan |
|---|---|---|
| I. Satu jalur per urusan | ✅ | Tidak ada penulis stok baru: koreksi tetap `POST /stock/adjustments` → `StockService`. Angka dibaca lewat penghitung tunggal yang ada (`OutletPriceBook::orderingStockOrNull`, `MenuStockService`). Aturan `stock_outlet` dipindah ke satu helper untuk `show()` dan `lookupVariants()`. Aturan tampil varian di satu fungsi (`VariantDisplay`). |
| II. Verifikasi | ✅ (rencana) | Tes Feature di MySQL; JUnit untuk pemetaan, selisih, aturan tampil, pemulihan; verifikasi perangkat per quickstart §3. Konstitusi mewajibkan peramban untuk layar web; di sini layar Android → perangkat nyata, hasil di `evidence.md`. |
| III. Konsistensi UX | ✅ | Salinan UI berbahasa Indonesia; varian nonaktif disembunyikan detailnya, bukan ditampilkan dalam keadaan terkunci. Baris stok "tidak dapat dimuat" adalah keadaan galat, bukan kontrol yang ditolak peran. |
| IV. Keamanan | ✅ | `stock_outlet` hanya menyempitkan ke outlet yang `isPermitted`; outlet tidak diambil dari body. Selisih stok tetap dicatat server lewat `StockService` + log aktivitas yang ada. Otorisasi `ProductPolicy::view` tidak berubah. |
| V. Performa | ✅ | Muatan tambahan opt-in (`stock_outlet`); tanpa N+1 (saldo outlet satu query, tahanan sudah di-prime per permintaan). |
| Dokumentasi | ✅ (rencana) | `docs/openapi-pos-mvp.yaml` di commit yang sama dengan perubahan respons; catatan bertanggal di CLAUDE.md. |

Re-check setelah Phase 1: tidak ada pelanggaran baru. Complexity Tracking kosong.

## Project Structure

### Documentation (this feature)

```text
specs/095-manager-product-variant-stock/
├── spec.md
├── plan.md                     # berkas ini
├── research.md                 # D1–D7
├── data-model.md
├── quickstart.md
├── contracts/
│   └── product-detail-stock-outlet.md
├── checklists/requirements.md
└── tasks.md                    # /speckit-tasks (belum)
```

### Source Code (repository root)

```text
app/
├── Http/Controllers/Api/ProductController.php     # show(): stock_outlet; helper bersama dengan lookupVariants()
└── Http/Resources/ProductVariantResource.php      # outlet_on_hand, outlet_held (mergeWhen stock_outlet sah)

tests/Feature/
└── ProductDetailStockOutletTest.php               # BARU

docs/openapi-pos-mvp.yaml                          # /products/{id}: param + 2 bidang

android-pos/manager/src/main/java/com/warkop/manager/
├── data/ManagerApi.kt                             # product(id, stockOutlet)
├── data/ProductRepository.kt                      # detail(id) mengirim outlet terpilih
├── data/dto/ProductDtos.kt                        # outletOnHand, outletHeld, stockBasis, stockTracked
├── domain/ProductForm.kt                          # VariantRow: stockKnown, stockBasis, stockTracked, heldStock, recipePortions; stockDeltas()
├── domain/ProductFormMapping.kt                   # fromDetail() dari outlet_on_hand; refreshStock() untuk pemulihan (D5)
├── domain/VariantDisplay.kt                       # BARU — aturan tampil (D6)
├── ui/products/ProductViewModels.kt               # detail dengan outlet; muat ulang stok; pemulihan
├── ui/products/ProductFormPane.kt                 # VariantSection/StockSection membaca VariantDisplay
└── ui/products/ProductsScreen.kt                  # detail: "stok N" kini terisi (tanpa perubahan logika selain repo)

android-pos/manager/src/test/java/com/warkop/manager/
├── domain/VariantDisplayTest.kt                   # BARU
├── ui/products/ProductFormViewModelTest.kt        # pemetaan on_hand, selisih, stockKnown, pemulihan
└── data/dto/ServerJsonShapesTest.kt               # bentuk JSON detail dengan/tanpa bidang baru
```

**Structure Decision**: mobile + API yang sudah ada. Perubahan server dibatasi ke controller (penentuan outlet, bukan logika bisnis) dan resource (membaca penghitung yang ada); tidak ada service baru karena tidak ada aturan bisnis baru. Aplikasi kasir `:app` dan web tidak disentuh.

## Urutan kerja

1. **Server**: helper `stockOutletFor(Request)` + `show()` memasang `useOrderingOutlet`; resource menambah dua bidang; tes Feature (tanpa param = tidak berubah, param sah = on_hand/held benar, 0 bila tanpa baris, outlet tak diizinkan = diabaikan, varian beresep = porsi, varian nonaktif ikut); openapi.
2. **Aplikasi — data & domain**: DTO, `VariantRow`, `fromDetail`, `stockDeltas()` dengan penjaga, `VariantDisplay`, `refreshStock()`; JUnit dulu (TDD).
3. **Aplikasi — UI**: `VariantSection` (baris ringkas + Aktifkan), `StockSection` (Editable/Unavailable/RecipeReadOnly + keterangan kosong + "N ditahan"), view model (muat ulang stok, pemulihan).
4. **Verifikasi**: suite JUnit manajer, tes Feature, perangkat per quickstart §3 → `evidence.md`.

## Risiko

- **Saldo minus** (087 mengizinkan minus untuk bahan, bukan varian): `outlet_on_hand` bisa negatif bila data lama minus; `IntInput` harus menerima tanda minus. Periksa saat implementasi.
- **Server lama + APK baru**: tanpa `outlet_on_hand`, semua baris stok jadi "tidak dapat dimuat". Ini disengaja (lebih aman daripada dasar 0), tetapi berarti koreksi stok dari formulir tidak mungkin sampai server diperbarui; koreksi tetap bisa lewat layar Stok.

## Complexity Tracking

Tidak ada pelanggaran konstitusi.
