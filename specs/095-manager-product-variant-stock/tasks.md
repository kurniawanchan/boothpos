# Tasks: Varian Nonaktif Ringkas & Stok Terkini di Formulir Ubah Produk (Aplikasi Manajemen)

**Klasifikasi**: INTERNAL

**Input**: `specs/095-manager-product-variant-stock/` — plan.md, spec.md, research.md (D1–D7), data-model.md, contracts/product-detail-stock-outlet.md, quickstart.md

**Tests**: WAJIB (Konstitusi II): tes Feature server di MySQL + JUnit modul manajer, ditulis DULU dan harus gagal sebelum implementasi. Layar Android diverifikasi di perangkat (quickstart §3).

**Aturan menjalankan tes server**: SELALU
`docker compose exec -T -e APP_ENV=testing -e DB_DATABASE=warkop_wjm_test -e CACHE_STORE=array -e SESSION_DRIVER=array app php artisan test --filter=<Nama>`.
Tanpa `-e`, DB dev terhapus. (Bentuk di CLAUDE.md yang menaruh `-e CACHE_STORE…` SESUDAH `artisan test` ditolak PHPUnit: `Unknown option "-e"`, temuan T001.) Jangan menjalankan tes filter selagi suite penuh berjalan.

**Konvensi**: komentar kode, salinan UI, dan pesan commit berbahasa Indonesia; komentar menjelaskan *mengapa* (kutip 095 / D-nomor).

## Format: `[ID] [P?] [Story] Description`

- **[P]**: bisa paralel (berkas berbeda, tidak bergantung tugas yang belum selesai)
- **[Story]**: US1 = stok terkini (P1), US2 = varian nonaktif ringkas (P2), US3 = Aktifkan menampilkan detail+stok (P2)

Path singkatan: `MGR` = `android-pos/manager/src/main/java/com/warkop/manager`, `MGRT` = `android-pos/manager/src/test/java/com/warkop/manager`.

---

## Phase 1: Setup

- [X] T001 Pastikan basis hijau sebelum mengubah apa pun: jalankan `cd android-pos && ./gradlew :manager:testDebugUnitTest` dan `--filter=ProductDetail` (perintah server di atas); catat jumlah lulus di `specs/095-manager-product-variant-stock/evidence.md` (buat berkas, label **Klasifikasi: INTERNAL** di atas)

---

## Phase 2: Foundational (server — memblokir US1 dan US3)

**Tujuan**: `GET /products/{id}?stock_outlet=` membawa `outlet_stock` terisi + `outlet_on_hand` + `outlet_held` (contracts/product-detail-stock-outlet.md). Tanpa parameter: respons tidak berubah.

### Tes (tulis dulu, harus GAGAL)

- [X] T002 Buat `tests/Feature/ProductDetailStockOutletTest.php` (pola `ProductDetailOutletsTest`: `use OutletFixtures, RefreshDatabase`, owner lewat `actingAs(..., 'sanctum')`), dengan kasus:
  (a) tanpa `stock_outlet`: varian tidak punya kunci `outlet_on_hand`/`outlet_held`, dan `outlet_stock` null (varian non-resep), sama dengan perilaku sekarang;
  (b) `?stock_outlet={A}` dengan saldo 12 di A dan 7 di B (tulis saldo lewat `StockService::applyMovement(..., outletId)`, bukan insert langsung): `outlet_on_hand` = 12, `outlet_stock` = 12, `outlet_held` = 0;
  (c) varian tanpa baris saldo di outlet itu → `outlet_on_hand` = 0 (bukan null);
  (d) `stock_outlet` = outlet yang TIDAK diizinkan pengguna (pengguna non-owner yang ditugaskan ke A saja, minta B) → kunci `outlet_on_hand` tidak ada, status 200;
  (e) varian nonaktif ikut membawa `outlet_on_hand`;
  (f) varian beresep (resep aktif, 092): `stock_basis` = `recipe` dan `outlet_stock` = porsi dari `MenuStockService`;
  (g) produk-bahan yang ditahan tab terbuka (093; pola fixture dari `tests/Feature/IngredientHistoryTest.php`): `outlet_held` > 0 dan `outlet_stock` = `outlet_on_hand − outlet_held`.
  Jalankan: harus gagal pada (b)–(g).

### Implementasi

- [X] T003 Di `app/Http/Controllers/Api/ProductController.php`, ekstrak penentuan `$stockOutlet` dari `lookupVariants()` (baris ±631–632) ke helper privat `stockOutletFrom(Request $request): ?int` (pakai `OutletContext::isPermitted`; tidak diizinkan → null). `lookupVariants()` memakai helper itu (perilaku identik). Komentar: satu aturan untuk dua endpoint (095 D1)
- [X] T004 Di `ProductController::show()` (±214), sebelum membangun `ProductResource`: bila `stockOutletFrom($request)` tidak null, panggil `app(OutletPriceBook::class)->useOrderingOutlet($id)` dan tandai permintaan (`$request->attributes->set('stock_outlet_editor', true)`). Tanpa parameter tidak ada yang berubah (depends T003)
- [X] T005 Di `app/Http/Resources/ProductVariantResource.php`, tambah `$this->mergeWhen($request->attributes->get('stock_outlet_editor') === true, fn () => ['outlet_on_hand' => OutletPriceBook::orderingStockOrNull($this->id), 'outlet_held' => MenuStockService::ingredientHeldForRequest($request, $this->id)])` (lewat `app(...)`). Jangan mengubah rumus `outlet_stock`. Komentar: dasar koreksi = saldo fisik, bukan tersedia (095 D2) (depends T004)
- [X] T006 Jalankan `--filter=ProductDetailStockOutletTest` sampai hijau, lalu regresi `--filter=ProductDetail`, `--filter=VariantLookup` (atau nama tes lookup yang ada; cari `variants/lookup` di `tests/Feature`) dan `--filter=Ingredient`; catat hasil di `evidence.md`
- [X] T007 [P] Perbarui `docs/openapi-pos-mvp.yaml` path `/products/{id}` (±baris 1771): query param `stock_outlet` (integer, opsional; diabaikan bila outlet tidak diizinkan) dan properti varian `outlet_on_hand`, `outlet_held` (integer, hanya bila `stock_outlet` sah). Commit yang sama dengan T003–T005

**Checkpoint**: kontrak server siap; web/kasir tidak berubah (kasus a).

---

## Phase 3: User Story 1 — Kolom stok menampilkan stok terkini (P1) 🎯 MVP

**Goal**: formulir Ubah dan layar detail Produk menampilkan saldo outlet terpilih; koreksi dihitung dari saldo fisik; gagal dimuat = diblokir, bukan 0.

**Independent Test**: varian bersaldo 12 di outlet sesi → Ubah menampilkan 12; ketik 12 + Simpan = tanpa koreksi; ubah ke 10 = koreksi −2; outlet lain tanpa saldo = 0.

### Tes (tulis dulu, harus GAGAL)

- [X] T008 [P] [US1] Di `MGRT/data/dto/ServerJsonShapesTest.kt`, tambah: JSON detail dengan `outlet_on_hand`, `outlet_held`, `stock_basis`, `stock_tracked` terurai ke `ProductVariantDto`; JSON tanpa keempatnya (server lama) terurai dengan bawaan `outletOnHand = null`, `outletHeld = 0`, `stockBasis = "variant"`, `stockTracked = true`; `outlet_on_hand` negatif (`-3`) dan berbentuk string (`"12"`) tetap terbaca (FlexInt)
- [X] T009 [P] [US1] Di `MGRT/ui/products/ProductFormViewModelTest.kt`, tambah tes `ProductFormMapping.fromDetail`: `originalStock`/`currentStock` = `outlet_on_hand` (bukan `outlet_stock`, uji dengan on_hand 12, outlet_stock 10); on_hand null → `stockKnown = false`; `stock_basis = recipe` → `recipePortions` dari `outlet_stock` (null → ""); `heldStock` dari `outlet_held`
- [X] T010 [P] [US1] Di `MGRT/ui/products/ProductFormViewModelTest.kt` (atau `MGRT/domain/ProductSaveOrchestratorTest.kt` bila `stockDeltas` diuji di sana), tambah: `stockDeltas()` mengabaikan baris `stockKnown = false`, `stockBasis = "recipe"`, `stockTracked = false`; on_hand 12 diketik 12 → tanpa selisih; 12 → 10 = −2; saldo negatif −3 → 0 = +3
- [X] T011 [P] [US1] Di `MGRT/ui/products/ProductFormViewModelTest.kt`, tambah tes `ProductFormMapping.refreshStock(form, detail)` (D5): baris yang belum diubah (`currentStock == originalStock`) → keduanya jadi saldo baru; baris yang sudah diketik → `currentStock` tetap, `originalStock` jadi saldo baru; field non-stok (nama, harga) tidak berubah; baris baru (`id == null`) tidak disentuh

### Implementasi

- [X] T012 [P] [US1] Di `MGR/data/dto/ProductDtos.kt` `ProductVariantDto`, tambah `@Serializable(with = FlexIntSerializer::class) @SerialName("outlet_on_hand") val outletOnHand: Int? = null`, `@SerialName("outlet_held") val outletHeld: Int = 0` (FlexInt), `@SerialName("stock_basis") val stockBasis: String = "variant"`, `@SerialName("stock_tracked") val stockTracked: Boolean = true`. Periksa `FlexIntSerializer` menerima negatif
- [X] T013 [US1] Di `MGR/data/ManagerApi.kt`, ubah `product(@Path("id") id: Long)` menjadi `product(@Path("id") id: Long, @Query("stock_outlet") stockOutlet: Long? = null)`; di `MGR/data/ProductRepository.kt`, `detail(id: Long, stockOutletId: Long? = null)`. Pemanggil di `LinkRecipeViewModels.kt` tetap tanpa outlet (tidak butuh stok)
- [X] T014 [US1] Di `MGR/domain/ProductForm.kt` `VariantRow`, tambah `stockKnown: Boolean = true`, `stockBasis: String = "variant"`, `stockTracked: Boolean = true`, `heldStock: Int = 0`, `recipePortions: String = ""` (bawaan wajib supaya SavedForm lama tetap terpulihkan); helper `editableStock(stockSource)` = `stockKnown && stockBasis == "variant" && stockTracked && trackStock && stockSource != "modifier"`; `ProductForm.stockDeltas()` hanya memuat baris aktif dengan `editableStock` (perbarui juga `stockChanged` dan `localErrors` bila memakai daftar yang sama) (depends T012)
- [X] T015 [US1] Di `MGR/domain/ProductFormMapping.kt`, `fromDetail` mengisi stok dari `v.outletOnHand` (null → `stockKnown = false`, angka kosong), `stockBasis`, `stockTracked`, `heldStock = v.outletHeld`, `recipePortions = v.outletStock?.toString().orEmpty()` bila basis recipe; perbarui KDoc ("Stok asal = `outlet_on_hand`, saldo FISIK — 095 D2"). Tambah `fun refreshStock(form: ProductForm, d: ProductDetailDto): ProductForm` sesuai T011 (cocokkan baris lewat `id`) (depends T014)
- [X] T016 [US1] Di `MGR/ui/products/ProductViewModels.kt` `ProductFormViewModel`: muat detail dengan `repo.detail(productId, outletId)`; bila `form.restored` dan sedang ubah, tetap panggil detail lalu `form.set(ProductFormMapping.refreshStock(form.current, d))` tanpa menampilkan pemuat penuh; tambah `fun reloadStock()` (panggil detail, `refreshStock`) untuk tombol muat ulang; galat tetap lewat `onSessionError`/`FormStatus` (depends T013, T015)
- [X] T017 [US1] Di `MGR/ui/products/ProductViewModels.kt` `ProductDetailViewModel`, tambah parameter konstruktor `outletId: Long` dan muat `repo.detail(productId, outletId)`; perbarui pemanggil di `MGR/ui/products/ProductsScreen.kt:105` (`ProductDetailViewModel(repoOf(c), id, outlet.id, onSessionError)`). Baris varian di detail (`ProductsScreen.kt:226`) otomatis menampilkan "stok N"; untuk varian beresep tampilkan "N porsi" (depends T013)
- [X] T018 [US1] Di `MGR/ui/products/ProductFormPane.kt` `StockSection`: baris per varian yang `editableStock` memakai `IntInput(..., signed = true)` dengan helper "sebelumnya N" + bila `heldStock > 0` "· N ditahan pesanan terbuka"; baris `!stockKnown` = `IntInput` `enabled = false` + teks "Stok tidak dapat dimuat" + `TextButton("Muat ulang") { vm.reloadStock() }`; baris `stockBasis == "recipe"` = teks baca-saja "{porsi} porsi · dihitung dari bahan resep" (kosong → "tanpa batas bahan"). (Penyaringan varian nonaktif dikerjakan di US2.) (depends T014, T016)
- [X] T019 [US1] Jalankan `./gradlew :manager:testDebugUnitTest` sampai T008–T011 hijau; catat di `evidence.md`

**Checkpoint**: US1 bisa didemokan sendiri: angka stok benar, koreksi benar.

---

## Phase 4: User Story 2 — Varian nonaktif tampil ringkas (P2)

**Goal**: varian tersimpan yang nonaktif = satu baris (nama · nonaktif · Aktifkan), tidak ada di bagian Stok; bagian Stok tanpa baris memberi keterangan.

**Independent Test**: produk 3 varian (1 nonaktif) → 2 blok lengkap + 1 baris ringkas; bagian Stok hanya 2 varian; simpan tanpa menyentuh = varian nonaktif tidak berubah di server.

### Tes (tulis dulu, harus GAGAL)

- [X] T020 [P] [US2] Buat `MGRT/domain/VariantDisplayTest.kt`: varian tersimpan nonaktif → `showDetail = false`, `stockRow = null`; baris baru (`id == null`) selalu `showDetail = true`; varian nonaktif dengan galat `variants.{i}.sell_price` di `FormStatus` → `showDetail = true` (D6); `title` = nama varian, kosong → "Varian {i+1}"; semua varian pelacak stok nonaktif → `hasStockRows = false`; sumber stok modifier → tanpa baris stok; varian aktif `!stockKnown` → `StockRow.Unavailable`; basis recipe → `StockRow.RecipeReadOnly`; selain itu `StockRow.Editable`

### Implementasi

- [X] T021 [US2] Buat `MGR/domain/VariantDisplay.kt` (fungsi murni, tanpa Compose): `data class VariantView(key, index, title, showDetail, stockRow: StockRow?)`, `sealed interface StockRow { Editable(base, held); Unavailable; RecipeReadOnly(portions) }`, `object VariantDisplay { fun of(form: ProductForm, status: FormStatus): List<VariantView>; fun hasStockRows(...) }`. Aturan dari data-model.md §aturan tampil; gunakan `VariantRow.editableStock` (T014). Komentar KDoc: satu aturan untuk dua bagian formulir (095 D6) (depends T014)
- [X] T022 [US2] Di `MGR/ui/products/ProductFormPane.kt` `VariantSection`: iterasi `VariantDisplay.of(f, s)`; bila `!showDetail` tampilkan HANYA baris judul (`title` + penanda "nonaktif" + `TextButton("Aktifkan")`), tanpa isian/foto/"Harga per outlet"; bila `showDetail` tampilkan blok lengkap seperti sekarang (judul kini memakai `title`, bukan "Varian N") (depends T021)
- [X] T023 [US2] Di `MGR/ui/products/ProductFormPane.kt` `StockSection`: ganti iterasi `f.variants` dengan `VariantDisplay.of(f, s).filter { it.stockRow != null }` dan render per jenis `StockRow` (pindahkan rendering T018 ke sini); bila kosong tampilkan `Muted("Tidak ada varian aktif yang melacak stok.")`. Kolom "Alasan perubahan stok" tetap mengikuti `f.stockChanged` (depends T018, T021)
- [X] T024 [US2] Tambah tes di `MGRT/domain/ProductSaveOrchestratorTest.kt`: formulir dengan varian nonaktif yang tidak disentuh → body `PUT /variants/{id}` untuk varian itu membawa nilai tersimpannya apa adanya (atau tidak dikirim, sesuai perilaku orkestrator sekarang), dan `stockDeltas()` tidak memuatnya (FR-014)
- [X] T025 [US2] Jalankan `./gradlew :manager:testDebugUnitTest` sampai T020, T024 hijau; catat di `evidence.md`

**Checkpoint**: US2 bisa didemokan; US1 tetap benar.

---

## Phase 5: User Story 3 — Aktifkan menampilkan detail dan stok (P2)

**Goal**: **Aktifkan** langsung menampilkan detail (nilai tersimpan) dan baris Stok dengan saldo terkini; × pada varian tersimpan langsung meringkas; tidak ada perubahan server sebelum Simpan.

**Independent Test**: tekan Aktifkan pada varian nonaktif bersaldo 5 → detail dengan nilai tersimpan + baris Stok "5"; keluar tanpa Simpan → tetap nonaktif di server.

### Tes (tulis dulu, harus GAGAL)

- [X] T026 [P] [US3] Di `MGRT/domain/VariantDisplayTest.kt`, tambah: setelah `isActive = true` pada varian nonaktif yang bersaldo 5 (`originalStock = "5"`, `stockKnown = true`) → `showDetail = true` dan `stockRow = Editable(base = 5)`; nilai nama/harga sama dengan sebelum diaktifkan; setelah `removeVariant` (× pada varian tersimpan) → `showDetail = false`, `stockRow = null`
- [X] T027 [P] [US3] Di `MGRT/ui/products/ProductFormViewModelTest.kt`, tambah: `fromDetail` untuk varian nonaktif tetap mengisi stok dari `outlet_on_hand` (jadi angka siap saat diaktifkan, FR-012); Aktifkan + ubah stok → `stockChanged = true` sehingga alasan wajib (FR US3-6)

### Implementasi

- [X] T028 [US3] Pastikan `MGR/ui/products/ProductFormPane.kt` tombol **Aktifkan** memanggil `vm.editVariant(r.key) { it.copy(isActive = true) }` lewat baris ringkas T022, dan tombol × tetap `vm.removeVariant` (perilaku 094); tidak ada panggilan jaringan pada keduanya (FR-015). Bila T026–T027 sudah hijau tanpa perubahan kode, catat "tanpa perubahan" di `evidence.md`
- [X] T029 [US3] Jalankan `./gradlew :manager:testDebugUnitTest`; catat di `evidence.md`

**Checkpoint**: semua cerita berfungsi bersama.

---

## Phase 6: Polish & Verifikasi

- [ ] T030 Pasang APK debug manajer ke HP uji MIUI (memori proyek: USB + replug, `adb reverse tcp:8010 tcp:8010`, pengembang yang mengetuk UI) dan jalankan quickstart §3 langkah 1–10; catat hasil per langkah di `evidence.md` ("terverifikasi" / "belum diverifikasi" + alasan). Jangan menyatakan selesai tanpa bukti sesi ini
- [X] T031 [P] Jalankan quickstart §2 (curl dengan/tanpa `stock_outlet`) terhadap DB dev; catat bentuk respons (tanpa token) di `evidence.md`
- [X] T032 [P] Tambah catatan bertanggal (2026-12-02, 095) di bagian "Domain rules" `CLAUDE.md` di bawah butir Aplikasi Android manajemen (094): `stock_outlet` opt-in di `GET /products/{id}`, `outlet_on_hand` = dasar koreksi (bukan `outlet_stock`), `VariantDisplay` satu aturan tampil, stok gagal dimuat = koreksi diblokir
- [X] T033 Regresi server penuh sekali (tidak paralel dengan tes lain) dengan perintah `-e` di atas; catat jumlah lulus/gagal di `evidence.md`
- [X] T034 Perbarui `specs/095-manager-product-variant-stock/checklists/requirements.md` catatan akhir dan tandai tugas selesai di berkas ini

---

## Dependencies & Execution Order

- **Phase 1 (T001)** → **Phase 2 (T002–T007)**: server memblokir US1 (angka) dan US3 (angka saat diaktifkan).
- **US1 (T008–T019)**: setelah Phase 2. Inti MVP.
- **US2 (T020–T025)**: memakai `VariantRow.editableStock` (T014) dan rendering baris stok (T018) dari US1; bisa dimulai setelah T014 selesai, tetapi T023 menunggu T018.
- **US3 (T026–T029)**: setelah US2 (baris ringkas T022 adalah tempat tombol Aktifkan).
- **Polish (T030–T034)**: setelah semua cerita.

```
T001 → T002 → T003 → T004 → T005 → T006
                                  ↘ T007 [P]
T006 → T008,T009,T010,T011 [P] → T012 → T013 → T014 → T015 → T016 → T017,T018 → T019
T014 → T020 [P] → T021 → T022 → T023 (+T018) → T024 → T025
T025 → T026,T027 [P] → T028 → T029 → T030..T034
```

## Parallel Examples

- **Phase 2**: T007 (openapi) paralel dengan T003–T006.
- **US1 tes**: T008 (`ServerJsonShapesTest.kt`), T009/T011 (`ProductFormViewModelTest.kt`, satu berkas → kerjakan berurutan atau satu agen), T010 — T008 dan T009 paralel.
- **US2**: T020 bisa ditulis begitu T014 selesai, paralel dengan T015–T018.
- **Polish**: T031 dan T032 paralel; T033 TIDAK paralel dengan tes server lain (satu DB tes).

## Implementation Strategy

1. **MVP = Phase 2 + US1**: menutup risiko data (stok berlipat) dan mengisi detail Produk. Bisa dirilis sendiri.
2. **Tambah US2 + US3** bersama (keduanya menyentuh `VariantSection`; terpisah supaya bisa diuji per cerita).
3. **Verifikasi perangkat** (T030) sebelum menyatakan selesai; yang tidak bisa dicoba di perangkat ditandai "belum diverifikasi" di `evidence.md`.
4. Commit per fase (server+openapi; aplikasi US1; aplikasi US2+US3; dokumen). Push/PR hanya dengan izin eksplisit pengembang.
