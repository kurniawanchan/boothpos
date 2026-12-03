# Evidence: 096 Total Stok Tersedia di Daftar Produk

**Klasifikasi**: INTERNAL

Status ringkas: server, web, dan Aplikasi Manajemen terimplementasi dan teruji otomatis. **Belum terverifikasi**: tampilan di peramban nyata (T020, T036) dan di ponsel uji (T027, T036).

## T001 — Garis dasar (2026-12-03, sebelum perubahan, branch `096-product-list-total-stock` @ `1e89cb13`)

| Suite | Perintah | Hasil |
|---|---|---|
| Server (terkait) | `--filter='ProductCatalogTest\|ProductCatalogOutletFilterTest\|ProductSummaryTest\|OutletScopeRegistryTest\|MenuStock'` (dengan `-e` override) | 95 lulus (458 asersi) |
| Web | `npx vitest run` | 2163 lulus, 2 dilewati. Run pertama: 1 gagal dengan galat `socket hang up` (tidak stabil); run kedua dan ketiga lulus semua |
| Aplikasi Manajemen | `./gradlew :manager:testDebugUnitTest` | 96 lulus, 0 gagal |

Kegagalan yang sudah ada sebelumnya di suite server penuh (dari 095, belum diperiksa ulang di sini): `SelfServiceQrTokenTest`, `ShiftReportParityTest`.

## Server (T002–T011)

- `tests/Feature/ProductStockSummaryTest.php` (20 tes) dan `tests/Feature/MenuStockAvailableFromTest.php` (2 tes). Sebelum implementasi: 18 gagal karena `stock_summary` tidak ada (fixture menemukan semua baris); 2 lulus trivial (jumlah kueri, bentuk lama). Sesudah: **22 lulus (126 asersi)**.
- Tes terkait sesudah perubahan (`ProductStockSummaryTest|MenuStockAvailableFromTest|ProductCatalogTest|ProductCatalogOutletFilterTest|ProductSummaryTest|OutletScopeRegistryTest|MenuStock|Ingredient|OutletIsolation`): **244 lulus (1188 asersi)**. `OutletScopeRegistryTest` tidak meminta entri baru (saldo dibaca lewat Eloquent `VariantOutletStock`).
- Kasus "saldo unit minus" (rencana T002 (i)) dihapus: `variant_outlet_stock` punya `CHECK (current_stock >= 0)` (migrasi `2026_12_04_000001_create_outlet_stock`), jadi tidak bisa terjadi.
- Pint: berkas baru bersih. `MenuStockService.php` dan `ProductCatalogQuery.php` sudah gagal Pint di HEAD sebelum 096 (diperiksa terhadap `git show HEAD:`), tidak diubah gayanya di sini.
- `docs/openapi-pos-mvp.yaml` `/products`: `stock_summary` didokumentasikan; YAML valid.

### Bentuk nyata di DB dev (read-only lewat `artisan tinker`, mode LIVE, outlet 9 WJM3 dan 10 WJM2)

219 item menu; 100 baris pertama: 97 `units`, 3 `portions`. Contoh: `{"kind":"units","units":100,...}`, `{"kind":"portions","units":null,"portions":0,...,"sold_out":true}`. Bentuk ini dipakai di `ServerJsonShapesTest.kt`.

Login API dev dengan akun seed (`owner`/`password123`) DITOLAK (kata sandi dev sudah diganti); tidak ada token yang dibuat. Pengukuran memakai tinker sebagai pengguna owner/admin pertama.

## Web (T012–T019, T028–T035)

- Baru: `qa-tests/unit/stockSummary.test.js`, `qa-tests/component/StockSummaryCell.test.js`. Gagal sebelum berkas ada; sesudah lulus.
- `ProductsViewTable.test.js` dan `ProductsViewGrid.test.js` diperbarui dengan sengaja: daftar kolom kini memuat "Stok", dan `productsViewHarness.ROW` membawa `stock_summary` nyata (tanpa itu, penanda "—" harga dan stok bentrok di `getByText`). Keduanya menegaskan angka 12 di tabel dan kartu.
- Berkas terkait (13 berkas): 96 lulus. `npm run build`: berhasil.
- Suite penuh `npx vitest run`: lihat T038.

## Aplikasi Manajemen (T021–T026, T030, T034)

- `StockSummaryTextTest.kt` (8 tes) dan 2 tes baru di `ServerJsonShapesTest.kt`. `./gradlew :manager:testDebugUnitTest`: **106 lulus, 0 gagal** (96 + 10). `:manager:assembleDebug`: APK dibangun 09:49.

## T039 — Kinerja (SC-003)

Diukur di DB dev nyata (Docker di macOS), `per_page=50`, tab menu.

1. **Temuan dan perbaikan.** Versi pertama menambah ±72–103 ms per halaman. Diprofilkan per bagian (median 5): saldo 3,0 ms, tahanan 1,0 ms, porsi resep 6,6 ms (7 kueri) — kecil. Penyebab: `RecipeDrivenVariants::has()` menghitung ulang kunci memo (`BusinessDay::today()` 0,58 ms + `ModeGate::current()` 0,36 ms) di tiap panggilan; 60 panggilan = **53 ms**. Perbaikan: `ProductStockSummary` membaca `ids()` sekali per halaman dan memakai `isset`. Sesudahnya ringkasan stok 11–19 ms.
2. **Respons HTTP penuh** (kernel Laravel di kontainer, tanpa jaringan; stub `ProductStockSummary` = "sebelum"). Pengukuran berurutan sangat berisik (dua run: +4–6% dan +22–40%). Pengukuran SELANG-SELING 20× sebelum/sesudah:

| Cakupan | Sebelum (median) | Sesudah (median) | Selisih |
|---|---|---|---|
| outlet 9 | 316 ms | 326 ms | +9 ms (+3%) |
| outlet 9 + 10 | 340 ms | 361 ms | +21 ms (+6%) |
| semua outlet (= 9, 10) | 357 / 298 ms | 383 / 307 ms | +27 / +9 ms (+8% / +3%) |

Satu run "semua outlet" memberi +39% dengan garis dasar yang ikut melonjak (538 ms); diulang dua kali → +8% dan +3%. Kesimpulan: dalam batas SC-003 (≤ 20%) pada pengukuran selang-seling.

**Temuan di luar cakupan:** pola `has()` per varian yang sama dipakai `ProductVariant::tracksOwnStock()`, `ProductVariantResource`, dan `MenuStockService::ingredientHeldForRequest`, jadi payload POS/detail ikut membayar ±0,9 ms per varian. Tidak diubah di 096.

## T038 — Suite penuh

| Suite | Hasil |
|---|---|
| Web `npx vitest run` | **2176 lulus, 2 dilewati** (garis dasar 2163 + 13 baru). Run yang bersamaan dengan suite server: 5–10 gagal karena timeout 5 s / `socket hang up` di berkas yang tidak disentuh 096 (`ProductFormCreate`, `UsersView`); lulus saat diulang sendiri. Satu run bersih lain: 1 gagal di `SalesView` (tidak disentuh, lulus sendiri, run berikutnya lulus semua) |
| Aplikasi Manajemen | 106 lulus, 0 gagal |
| Server penuh | **TIDAK SELESAI.** Run berhenti dengan exit 255 setelah 1796 tes lulus, di `RecipeUnversionMigrationTest` (satu tes 446,88 s lalu `⨯`). Saat diulang, daemon Docker sudah mati (`failed to connect to the docker API ... docker.sock`), jadi penghentian itu adalah daemon Docker yang hilang, bukan asersi. Belum ada kegagalan tes yang teramati sebelum titik itu. Perlu diulang setelah Docker Desktop hidup |

## Belum terverifikasi

- **T020 / T036 peramban**: MCP Playwright dan chrome-devtools gagal terhubung di sesi ini. Perlu dicek manual di `http://localhost:8010/products` (quickstart.md).
- **T027 / T036 ponsel**: `adb devices` kosong (tidak ada perangkat). APK debug terbaru: `android-pos/manager/build/outputs/apk/debug/manager-debug.apk`.
