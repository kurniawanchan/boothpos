# Evidence: 095 — Varian Nonaktif Ringkas & Stok Terkini

**Klasifikasi**: INTERNAL

## T001 — Basis (2026-12-02, sebelum perubahan)

| Suite | Perintah | Hasil |
|---|---|---|
| Server `--filter=ProductDetail` | `docker compose exec -T -e APP_ENV=testing -e DB_DATABASE=warkop_wjm_test -e CACHE_STORE=array -e SESSION_DRIVER=array app php artisan test --filter=ProductDetail` | 10 lulus (45 asersi) |
| Manajer JUnit | `./gradlew :manager:testDebugUnitTest` | 74 lulus, 0 gagal |

Temuan: perintah di CLAUDE.md (`... artisan test -e CACHE_STORE=array -e SESSION_DRIVER=array`) ditolak PHPUnit 12 (`Unknown option "-e"`); `-e` harus diberikan ke `docker compose exec`.

## Server (T002–T007) — 2026-12-03

- Kode: `ProductController::stockOutletFrom` (dipakai `show()` dan `lookupVariants()`), `show()` memasang outlet stok bila `stock_outlet` sah, `ProductVariantResource::EDITOR_STOCK` + `outlet_on_hand`/`outlet_held` lewat `mergeWhen`. `php -l` lolos untuk kedua berkas.
- `docs/openapi-pos-mvp.yaml`: param `stock_outlet` + 2 properti; YAML terurai (`yaml.safe_load`).
- Docker Desktop berhenti normal pukul 00:01 WIB (log: "shutting down vital services"); setelah dinyalakan lagi, kontainer `warkop_wjm` dan image `mysql:8.0` sudah tidak ada (tampak pembersihan Docker), tetapi volume `warkop_wjm_mysql_data` utuh: DB dev 424 produk, 604 baris saldo outlet. `mysql:8.0` ditarik ulang, hanya `mysql` + `app` dinyalakan.

### T006 — 2026-12-03

| Langkah | Hasil |
|---|---|
| `--filter=ProductDetailStockOutletTest` dengan kode 095 | **7 lulus** (36 asersi) |
| Bukti merah: dua berkas server dikembalikan sementara ke HEAD, tes yang sama dijalankan, lalu kode 095 dipulihkan (`git diff --stat` dicek: 33 baris kembali) | **5 gagal, 2 lulus**. Yang lulus = kasus penjaga "tanpa parameter tidak berubah" dan "outlet tak diizinkan diabaikan", memang harus lulus sebelum dan sesudah |
| Regresi terkait `--filter='ProductDetail\|ProductStockSourceTest\|Ingredient\|OrderingScreensOutletTest\|ModifierPortionAndStockTest\|RecipeMenuStock\|ModifierQuantityTest\|ModifierExclusionTest\|ProductTest\|StockAdjust'` | **280 lulus** (1201 asersi) |

### T031 — API di DB dev (2026-12-03)

Login `owner`/`password123` ditolak di DB dev (kata sandi sudah diganti; TIDAK direset). Diperiksa di dalam proses lewat `tinker` (`Sanctum::actingAs` pengguna ber-menu settings+products, tanpa token tersimpan, tanpa tulis DB), varian dengan saldo outlet terbesar:

| Permintaan | `outlet_stock` | `outlet_on_hand` | `outlet_held` | Saldo DB |
|---|---|---|---|---|
| `GET /products/{id}` | `null` (bug yang dilaporkan) | tidak ada | tidak ada | 105 |
| `GET /products/{id}?stock_outlet={outlet}` | 105 | 105 | 0 | 105 |

## Aplikasi Manajemen JUnit (T008–T029) — 2026-12-03

`./gradlew :manager:testDebugUnitTest`: awalnya 96 tes, 94 lulus (2 tes D5 menunggu `rebase`). Setelah `ProductFormMapping.rebase` ditulis (opsi a: angka yang diketik = target, dasar = saldo segar; permintaan pengembang 2026-12-03): **96 lulus, 0 gagal**. Semua tes 094 lama tetap lulus (74), termasuk tes stok lama yang diubah dari `outlet_stock` ke `outlet_on_hand`.

| Tes baru | Berkas | Status |
|---|---|---|
| DTO: bidang baru, server lama, negatif/string | `ServerJsonShapesTest` | lulus |
| `fromDetail`: dasar = fisik, tidak diketahui, porsi resep | `ProductFormViewModelTest` | lulus |
| `stockDeltas`/`stockChanged`: sama = 0, −2, +3, baris dikecualikan | `ProductFormViewModelTest` | lulus |
| `refreshStock` (D5), 2 tes | `ProductFormViewModelTest` | lulus |
| `VariantDisplay` (US2 + US3), 11 tes | `VariantDisplayTest` | lulus |
| FR-014: varian nonaktif tak disentuh, tanpa koreksi | `ProductSaveOrchestratorTest` | lulus |

UI Compose (`ProductFormPane.kt`, `ProductsScreen.kt`) dikompilasi lewat tugas tes yang sama; **perangkat belum diverifikasi** (T030).

## T033 — Suite server penuh (2026-12-03 00:19–00:25 WIB)

`docker compose exec -T -e APP_ENV=testing -e DB_DATABASE=warkop_wjm_test -e CACHE_STORE=array -e SESSION_DRIVER=array app php artisan test`: **2864 lulus, 1 dilewati, 2 gagal** (22348 asersi, 321,8 dtk).

| Tes gagal | Asersi | Dengan kode 095 | Dengan `ProductController.php`/`ProductVariantResource.php` dari HEAD |
|---|---|---|---|
| `SelfServiceQrTokenTest` › a freshly issued token opens the right table without login | `data.available` = false, diharapkan true (:53) | gagal | gagal |
| `ShiftReportParityTest` › the summary keeps every existing key and value | `expected_cash` ada di ringkasan, diharapkan tidak ada (:61) | gagal | gagal |

Keduanya **sudah ada sebelum 095** (gagal sama persis tanpa perubahan server 095) dan di luar area fitur ini (pesan mandiri 090, ringkasan shift 048). ASSUMPTION (belum diselidiki): `available` pesan mandiri mungkin bergantung jam/hari bisnis (dijalankan ±00:20 WIB). Tidak diperbaiki di sini.

## T030 — Perangkat

APK `android-pos/manager/build/outputs/apk/debug/manager-debug.apk` dibangun 2026-12-03 00:21. **BELUM DIVERIFIKASI**: belum ada perangkat tersambung (`adb devices` kosong).
