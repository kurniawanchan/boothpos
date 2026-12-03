# Tasks: Total Stok Tersedia di Daftar Produk (Web & Aplikasi Manajemen)

**Klasifikasi**: INTERNAL

**Input**: Design documents from `specs/096-product-list-total-stock/`
**Prerequisites**: plan.md, spec.md, research.md (D1–D9), data-model.md, contracts/api-products-stock-summary.md, quickstart.md

**Tests**: WAJIB. Konstitusi II mewajibkan tes untuk perubahan server (`tests/Feature/`, MySQL nyata) dan web (`qa-tests/`), ditambah verifikasi peramban. Tes ditulis dulu dan harus GAGAL sebelum implementasi.

**Perintah tes server** (SELALU dengan `-e` override; tanpanya DB dev terhapus, lihat CLAUDE.md):
`docker compose exec -e APP_ENV=testing -e DB_DATABASE=warkop_wjm_test -e CACHE_STORE=array -e SESSION_DRIVER=array app php artisan test --filter=<Nama>`
Jangan menjalankan tes terfilter selagi suite penuh berjalan di DB tes yang sama.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: bisa paralel (berkas berbeda, tanpa ketergantungan pada tugas yang belum selesai)
- **[Story]**: US1 (web), US2 (Aplikasi Manajemen), US3 (jenis stok non-unit)

---

## Phase 1: Setup

**Purpose**: Garis dasar sebelum perubahan.

- [X] T001 Jalankan garis dasar `--filter='ProductCatalogTest|ProductCatalogOutletFilterTest|ProductSummaryTest|OutletScopeRegistryTest|MenuStock'` (perintah server di atas), `npm test`, dan `cd android-pos && ./gradlew :manager:testDebugUnitTest`; catat hasil dan kegagalan yang sudah ada sebelumnya (mis. `SelfServiceQrTokenTest`, `ShiftReportParityTest` dari 095) di `specs/096-product-list-total-stock/evidence.md` (buat berkas, header `**Klasifikasi**: INTERNAL`)

---

## Phase 2: Foundational (server: `stock_summary`)

**Purpose**: Satu penghitung di server (FR-003–FR-008, FR-010–FR-013). Semua user story hanya menampilkan bidang ini.

**⚠️ CRITICAL**: Tidak ada pekerjaan klien sebelum fase ini selesai.

### Tests (tulis dulu, harus GAGAL)

- [X] T002 Buat `tests/Feature/ProductStockSummaryTest.php` (pola `ProductCatalogTest`: `RefreshDatabase`, owner login, `GET /api/v1/products?tab=menu&outlet_id[]=…` TANPA header `X-Outlet-Id`). Isi saldo HANYA lewat `StockService::applyMovement()` dengan `outletId` (bukan `current_stock` langsung, karena `variant_outlet_stock` adalah sumbernya). Kasus unit: (a) dua varian aktif 5 + 7 di outlet A → `stock_summary.kind = units`, `units = 12`; (b) varian nonaktif berstok 4 tidak ikut; (c) produk-bahan 093 saldo 10 dengan 3 ditahan tab terbuka → `units = 7`; (d) filter A+B (A 12, B 3) → `units = 15` satu angka; (e) outlet B tidak membawa produk (`outlet_item_settings.is_carried = false`) → hanya A dihitung; (f) `outlet_id[]` berisi outlet yang tidak boleh dilihat pengguna → diabaikan; (g) tanpa `outlet_id[]` → semua outlet yang boleh dilihat; (h) semua 0 → `sold_out = true`; (i) DIHAPUS saat implementasi: `variant_outlet_stock` punya CHECK `current_stock >= 0`, jadi saldo unit tidak pernah minus; (j) semua varian nonaktif → `kind = none`, `sold_out = false`
- [X] T003 Di `tests/Feature/ProductStockSummaryTest.php` tambahkan kasus jenis lain: (k) menu beresep varian Panas 15 porsi + Dingin 8 porsi berbagi bahan → `kind = portions`, `portions = 15` (bukan 23); (l) beresep di A (maks 15) dan B (maks 4) → `portions = 19`; (m) beresep tanpa bahan pembatas aktif → `kind = untracked`, `portions_unbounded = true`; (n) produk `stock_source = modifier` → `kind = modifier`, `units = null`; (o) semua varian `track_stock = false` → `kind = untracked`; (p) sebagian dilacak (5) sebagian tidak → `units = 5`, `partially_untracked = true`; (q) varian unit 12 + varian beresep 8 → `kind = mixed`, `units = 12`, `portions = 8`; (r) untuk setiap varian aktif berjenis unit di semua fixture, `tracksOwnStock() === true`, dan sebaliknya (invarian D4)
- [X] T004 Di `tests/Feature/ProductStockSummaryTest.php` tambahkan: (s) jumlah kueri `GET /products?tab=menu` sama untuk 3 dan 12 produk yang memuat varian unit, beresep, dan produk-bahan (pola `ProductCatalogTest::test_the_number_of_queries_does_not_grow_with_the_rows`); (t) mode DEMO dan LIVE tidak bercampur; (u) kasir yang boleh membuka daftar juga menerima `stock_summary` (FR-012); (v) daftar mode lama (tanpa `tab`) tidak membawa `stock_summary`
- [X] T005 [P] Tambahkan tes unit aturan tersedia di `tests/Feature/MenuStockAvailableFromTest.php`: `availableFrom(10, 0) = 10`, `availableFrom(-2, 0) = -2`, `availableFrom(10, 3) = 7`, `availableFrom(2, 5) = 0`; dan `availableStockForRequest` tetap menghasilkan angka yang sama dengan sebelumnya untuk varian produk-bahan dengan tahanan (regresi 093)

### Implementation

- [X] T006 Ekstrak `public function availableFrom(int $balance, int $held): int` di `app/Services/MenuStockService.php` (`$held === 0 ? $balance : max(0, $balance - $held)`, komentar Indonesia: satu aturan "tersedia" untuk POS dan daftar Produk, 096 D3) dan ubah `availableStockForRequest()` memakainya
- [X] T007 Buat `app/Services/ProductStockSummary.php` dengan `forProducts(Collection $products, array $outletIds): array` (product_id → ringkasan sesuai contracts/api-products-stock-summary.md). Langkah: (1) varian aktif dari relasi yang sudah dimuat; klasifikasi beresep (`RecipeDrivenVariants::has`) → modifier (`$product->stock_source === Product::STOCK_MODIFIER`) → tidak dilacak (`! track_stock`) → unit; (2) cakupan per produk = `$outletIds` minus `outletItemSettings` `is_carried = false`; (3) SATU kueri `VariantOutletStock::query()->whereIn('variant_id', …)->whereIn('outlet_id', …)` untuk varian unit; (4) per outlet: `MenuStockService::heldVariantsBy($outletId, null)` HANYA bila ada varian unit halaman di `IngredientVariants`, dan `forVariants($drivenIds, $outletId)` HANYA bila ada varian beresep; (5) unit = Σ outlet Σ varian `availableFrom(saldo ?? 0, tahanan ?? 0)`; porsi = Σ outlet max varian berangka; (6) `kind`, `portions_unbounded`, `partially_untracked`, `sold_out` sesuai contract. Docblock: 096, satu-satunya penghitung ringkasan stok daftar, jumlah kueri tetap terhadap baris (D7)
- [X] T008 Sambungkan di `app/Services/ProductCatalogQuery.php`: tambah `track_stock` pada eager-load `variants:` di `base()`; di `page()` hitung cakupan `$this->requestedOutletIds($f) ?? app(OutletContext::class)->effectiveIds()` dan teruskan ke `present()`; di `present()` panggil `ProductStockSummary::forProducts()` SEKALI untuk seluruh koleksi lalu tambahkan `'stock_summary' => $summaries[$p->id]` ke tiap baris
- [X] T009 Jalankan `--filter='ProductStockSummaryTest|MenuStockAvailableFromTest|ProductCatalogTest|ProductCatalogOutletFilterTest|OutletScopeRegistryTest|MenuStock'`; semua lulus. Bila `OutletScopeRegistryTest` meminta, daftarkan pembacaan `variant_outlet_stock` di `app/Support/OutletScopeRegistry.php` dengan jalur pembatasnya (cakupan dari `OutletContext::effectiveIds`)
- [X] T010 [P] Perbarui `docs/openapi-pos-mvp.yaml` path `/products` (sekitar baris 1672): dokumentasikan objek `stock_summary` per baris katalog (bidang, arti, aturan `kind`, cakupan outlet) sesuai contract; harus berada di commit yang sama dengan T006–T008
- [X] T011 Jalankan `./vendor/bin/pint --test app/Services/ProductStockSummary.php app/Services/ProductCatalogQuery.php app/Services/MenuStockService.php tests/Feature/ProductStockSummaryTest.php tests/Feature/MenuStockAvailableFromTest.php` dan perbaiki gaya bila gagal

**Checkpoint**: `GET /products?tab=` membawa `stock_summary` yang benar untuk semua jenis; klien belum berubah.

---

## Phase 3: User Story 1 - Total stok di daftar Produk web (Priority: P1) 🎯 MVP

**Goal**: Tabel dan kartu Produk web menampilkan total stok unit + penanda habis.

**Independent Test**: Produk dua varian 5 + 7 di outlet A, filter outlet A → baris `12`; jual 2 → `10`; kartu = tabel.

### Tests for User Story 1 (tulis dulu, harus GAGAL)

- [X] T012 [P] [US1] Buat `qa-tests/unit/stockSummary.test.js` untuk `stockSummaryView(summary)`: `units` 12 → bagian `{ key: 'units', n: 12 }`, `soldOut = false`; `units` 0 dan −2 dengan `sold_out` → `soldOut = true` dan angka apa adanya; `kind = none` → tanpa bagian (tampil "—"); `summary` `undefined`/`null` (server lama) → tanpa bagian, tidak melempar
- [X] T013 [P] [US1] Buat `qa-tests/component/StockSummaryCell.test.js`: merender `12`; merender `0` + label habis (`products.stock_sold_out`) dengan kelas token bahaya; merender `—` untuk `none` dan untuk prop kosong

### Implementation for User Story 1

- [X] T014 [US1] Buat `resources/js/utils/stockSummary.js` dengan `export function stockSummaryView(summary)` → `{ parts: [{ key, n }], soldOut, partial }` (murni, tanpa i18n; klien TIDAK menghitung, hanya memetakan bidang server). Untuk US1: `units` dan `none`/kosong; jenis lain dikembalikan tanpa bagian sampai US3
- [X] T015 [P] [US1] Tambah kunci `products.col_stock` ("Stok"/"Stock"), `products.stock_sold_out` ("Habis"/"Sold out") di `resources/js/locales/id.json` dan `resources/js/locales/en.json`
- [X] T016 [US1] Buat `resources/js/components/product/StockSummaryCell.vue` (prop `summary`, `compact` opsional untuk kartu): angka `tabular-nums` rata kanan, `—` bila tanpa bagian, label Habis dengan token warna bahaya yang sudah dipakai `StatusPill`/`AvailabilityChips` (tanpa hex, Konstitusi III)
- [X] T017 [US1] Tambah kolom `{ key: 'stock', label: t('products.col_stock') }` (tidak `sortable`) setelah `price` di `resources/js/components/product/ItemTable.vue` dan slot `#cell-stock` yang merender `<StockSummaryCell :summary="row.stock_summary" />`
- [X] T018 [US1] Tampilkan stok di `resources/js/components/product/ItemCard.vue` di samping harga (`<StockSummaryCell :summary="item.stock_summary" compact />`)
- [X] T019 [US1] Jalankan `npm test -- stockSummary StockSummaryCell ItemTable ItemCard ProductsView` dan `npm run build`; semua lulus
- [ ] T020 [US1] Verifikasi peramban nyata di `http://localhost:8010/products` (quickstart.md, baris tabel web untuk produk A, filter satu dan dua outlet, kartu, habis); catat hasil atau "belum terverifikasi" beserta alasannya di `specs/096-product-list-total-stock/evidence.md`

**Checkpoint**: Web menampilkan total stok unit; MVP siap didemokan.

---

## Phase 4: User Story 2 - Total stok di Aplikasi Manajemen (Priority: P1)

**Goal**: Baris Produk aplikasi menampilkan angka yang sama dengan web untuk outlet terpilih.

**Independent Test**: Data US1, aplikasi di outlet A → baris `12`; ganti ke outlet B → angka B.

### Tests for User Story 2 (tulis dulu, harus GAGAL)

- [X] T021 [P] [US2] Tambah sampel JSON baris katalog nyata berisi `stock_summary` (semua bidang, termasuk `units: null`, `portions: null`) dan sampel TANPA `stock_summary` (server lama) ke `android-pos/manager/src/test/java/com/warkop/manager/data/dto/ServerJsonShapesTest.kt`; keduanya harus terurai ke `ProductRowDto`
- [X] T022 [P] [US2] Buat `android-pos/manager/src/test/java/com/warkop/manager/domain/StockSummaryTextTest.kt`: `units` 12 → `"Stok 12"`, `soldOut` false; `units` 0/−2 + `sold_out` → `"Stok 0"`/`"Stok -2"` dan `soldOut` true; `none` → `"Stok —"`, `soldOut` false; `stockSummary == null` (server lama) → `null` (baris tidak menampilkan stok)

### Implementation for User Story 2

- [X] T023 [US2] Tambah `@Serializable data class StockSummaryDto(kind: String = "none", units: Int? = null, portions: Int? = null, @SerialName("portions_unbounded") portionsUnbounded: Boolean = false, @SerialName("partially_untracked") partiallyUntracked: Boolean = false, @SerialName("sold_out") soldOut: Boolean = false)` dan `@SerialName("stock_summary") val stockSummary: StockSummaryDto? = null` pada `ProductRowDto` di `android-pos/manager/src/main/java/com/warkop/manager/data/dto/ProductDtos.kt` (angka memakai `FlexIntSerializer` bila pola DTO di berkas itu memakainya)
- [X] T024 [US2] Buat `android-pos/manager/src/main/java/com/warkop/manager/domain/StockSummaryText.kt`: `object StockSummaryText { fun of(s: StockSummaryDto?): Line? }` dengan `data class Line(val text: String, val soldOut: Boolean, val note: String?)`; US2: `units` dan `none`; jenis lain menghasilkan `"Stok —"` sampai US3 (sama dengan web, tidak pernah 0) (komentar Indonesia: klien tidak menghitung, 096 D9)
- [X] T025 [US2] Tampilkan `StockSummaryText.of(p.stockSummary)` di kolom kanan `ProductRow` di `android-pos/manager/src/main/java/com/warkop/manager/ui/products/ProductsScreen.kt`, di bawah harga; warna `ManagerColors.danger.fg` bila `soldOut`, selain itu `onSurfaceVariant`
- [X] T026 [US2] Jalankan `cd android-pos && ./gradlew :manager:testDebugUnitTest :manager:assembleDebug`; semua lulus
- [ ] T027 [US2] Verifikasi di ponsel uji (memori: pasang lewat USB + cabut-colok, `adb reverse tcp:8010 tcp:8010`, pengembang yang mengoperasikan UI): daftar Produk outlet A = web berfilter A; ganti outlet → angka berubah. Catat hasil atau "belum terverifikasi" di `specs/096-product-list-total-stock/evidence.md`

**Checkpoint**: Web dan aplikasi menampilkan angka unit yang sama.

---

## Phase 5: User Story 3 - Produk tanpa stok varian biasa tampil jujur (Priority: P2)

**Goal**: Menu beresep (`s/d N porsi`), campuran, modifier, tidak dilacak, dan sebagian tidak dilacak tampil dengan label yang tepat, tidak pernah `0` palsu (SC-004).

**Independent Test**: Menu beresep 15/8 porsi → `s/d 15 porsi`; produk modifier → "Stok dari modifier"; semua tidak dilacak → "Tidak dilacak"; campuran → `12 unit · s/d 8 porsi`.

### Tests for User Story 3 (tulis dulu, harus GAGAL)

- [X] T028 [P] [US3] Perluas `qa-tests/unit/stockSummary.test.js`: `portions` 15 → `{ key: 'portions_upto', n: 15 }`; `mixed` → dua bagian unit lalu porsi; `modifier` → `{ key: 'from_modifier' }`; `untracked` (juga dengan `portions_unbounded`) → `{ key: 'untracked' }`; `partially_untracked` → `partial = true`; porsi 0 + `sold_out` → `soldOut = true`
- [X] T029 [P] [US3] Perluas `qa-tests/component/StockSummaryCell.test.js`: teks `s/d 15 porsi`, `12 unit · s/d 8 porsi`, `Stok dari modifier`, `Tidak dilacak`, catatan "sebagian tidak dilacak"; tidak ada yang merender `0` untuk modifier/tidak dilacak
- [X] T030 [P] [US3] Perluas `android-pos/manager/src/test/java/com/warkop/manager/domain/StockSummaryTextTest.kt` dengan kasus yang sama (`"s/d 15 porsi"`, `"12 unit · s/d 8 porsi"`, `"Stok dari modifier"`, `"Tidak dilacak"`, `note = "sebagian tidak dilacak"`)

### Implementation for User Story 3

- [X] T031 [US3] Lengkapi `stockSummaryView` di `resources/js/utils/stockSummary.js` untuk `portions`, `mixed`, `modifier`, `untracked`, `partially_untracked`
- [X] T032 [P] [US3] Tambah kunci `products.stock_units` ("{n} unit"), `products.stock_portions_upto` ("s/d {n} porsi" / "up to {n} portions"), `products.stock_from_modifier` ("Stok dari modifier"), `products.stock_untracked` ("Tidak dilacak"), `products.stock_partial` ("sebagian tidak dilacak") di `resources/js/locales/id.json` dan `resources/js/locales/en.json` (periksa dulu `products.stock_from_modifier` yang sudah dipakai `ProductVariantsTable.vue`; pakai ulang bila maknanya sama)
- [X] T033 [US3] Render semua bagian dan catatan `partial` di `resources/js/components/product/StockSummaryCell.vue` (bagian dipisah " · "; `unit` hanya ditulis bila `mixed`)
- [X] T034 [US3] Lengkapi `StockSummaryText.of` di `android-pos/manager/src/main/java/com/warkop/manager/domain/StockSummaryText.kt` untuk jenis yang sama, lalu tampilkan `note` (bila ada) sebagai teks kecil di `ProductRow` di `android-pos/manager/src/main/java/com/warkop/manager/ui/products/ProductsScreen.kt`
- [X] T035 [US3] Jalankan `npm test -- stockSummary StockSummaryCell` dan `cd android-pos && ./gradlew :manager:testDebugUnitTest`; semua lulus
- [ ] T036 [US3] Verifikasi peramban dan ponsel untuk produk B/C/D dan produk campuran (quickstart.md); catat di `specs/096-product-list-total-stock/evidence.md`

**Checkpoint**: Semua jenis stok tampil jujur di kedua klien.

---

## Phase 6: Polish & Cross-Cutting

- [X] T037 Tambah catatan bertanggal (2026-12-03, 096) di bagian "Domain rules" `CLAUDE.md`: `ProductStockSummary` satu-satunya penghitung `stock_summary`; cakupan = `outlet_id[]` ∩ boleh dilihat minus tidak dibawa, satu angka gabungan; unit memakai `MenuStockService::availableFrom`; beresep = porsi varian tertinggi per outlet dijumlahkan atas outlet (bukan antarvarian); klien tidak menghitung
- [ ] T038 Jalankan suite server penuh di latar (perintah server tanpa `--filter`, tunggu selesai, JANGAN jalankan tes lain bersamaan), `npm test`, dan `./gradlew :manager:testDebugUnitTest`; bandingkan dengan garis dasar T001 dan catat angka lulus/gagal di `specs/096-product-list-total-stock/evidence.md`
- [X] T039 Ukur SC-003: waktu `GET /api/v1/products?tab=menu&per_page=50` di API dev (`:8010`) sebelum (stash/branch dasar) dan sesudah, 5 kali masing-masing; catat median dan selisih % di `specs/096-product-list-total-stock/evidence.md`
- [X] T040 Tinjau diff (`git diff develop-warkop-wjm...`): tidak ada hex di komponen, tidak ada outlet dari body, `openapi` ikut berubah, komentar dan teks UI berbahasa Indonesia

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: tanpa ketergantungan
- **Foundational (Phase 2)**: setelah Setup; MEMBLOKIR semua user story (klien hanya menampilkan `stock_summary`)
- **US1 (Phase 3)** dan **US2 (Phase 4)**: setelah Phase 2; saling bebas (web vs Android)
- **US3 (Phase 5)**: setelah Phase 2; menyentuh berkas yang dibuat US1 (`stockSummary.js`, `StockSummaryCell.vue`) dan US2 (`StockSummaryText.kt`, `ProductsScreen.kt`), jadi kerjakan setelah US1 dan US2
- **Polish (Phase 6)**: setelah story yang diinginkan selesai

### Within Phase 2

T002–T004 (satu berkas, berurutan) dan T005 [P] → T006 → T007 → T008 → T009 → T010 [P setelah T008] → T011

### Within Each Story

Tes dulu (harus gagal) → helper/DTO → komponen/layar → jalankan tes → verifikasi nyata

### Parallel Opportunities

- T005 paralel dengan T002–T004
- T010 paralel dengan T009/T011
- Setelah Phase 2: seluruh US1 (web) paralel dengan seluruh US2 (Android)
- Dalam US1: T012, T013, T015 paralel; dalam US2: T021, T022 paralel; dalam US3: T028, T029, T030, T032 paralel

---

## Parallel Example: setelah Phase 2

```text
# Jalur web (US1)
T012 qa-tests/unit/stockSummary.test.js
T013 qa-tests/component/StockSummaryCell.test.js
T015 resources/js/locales/{id,en}.json

# Jalur Android (US2), bersamaan
T021 .../data/dto/ServerJsonShapesTest.kt
T022 .../domain/StockSummaryTextTest.kt
```

---

## Implementation Strategy

### MVP First (US1)

1. Phase 1 → Phase 2 (server lengkap untuk semua jenis)
2. Phase 3 (web unit) → verifikasi peramban → **STOP dan demo**

### Incremental Delivery

1. Phase 2 → server siap (klien lama tetap jalan karena aditif)
2. US1 → web menampilkan unit
3. US2 → aplikasi menampilkan unit
4. US3 → label porsi/modifier/tidak dilacak di kedua klien
5. Polish → catatan CLAUDE.md, suite penuh, ukuran kinerja, bukti

### Catatan risiko

- Sebelum US3 selesai, produk beresep/modifier/tidak dilacak tampil "—" (bukan 0), jadi rilis antara tetap jujur (SC-004).
- Klasifikasi D4 harus tetap setara `tracksOwnStock()`; tes (r) di T003 menjaganya.
