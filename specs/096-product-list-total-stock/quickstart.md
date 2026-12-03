# Quickstart: Verifikasi 096

**Klasifikasi**: INTERNAL

## Tes otomatis

```bash
# Server — SELALU dengan -e override (CLAUDE.md: tanpa ini DB dev terhapus)
docker compose exec -e APP_ENV=testing -e DB_DATABASE=warkop_wjm_test -e CACHE_STORE=array -e SESSION_DRIVER=array \
  app php artisan test --filter='ProductStockSummaryTest|ProductCatalogTest|ProductCatalogOutletFilterTest|OutletScopeRegistryTest'

# Web
npm test -- stockSummary ItemTable

# Aplikasi Manajemen
cd android-pos && ./gradlew :manager:testDebugUnitTest
```

Jangan menjalankan tes terfilter selagi suite penuh berjalan di DB tes yang sama.

## Data uji (DB dev, mode DEMO)

1. Produk A, dua varian aktif berstok unit: 5 dan 7 di outlet WJ3; satu varian nonaktif berstok 4.
2. Produk B beresep, varian Panas (bahan cukup 15 porsi) dan Dingin (8 porsi).
3. Produk C bersumber modifier; Produk D semua varian `track_stock` mati.
4. Produk E (produk-bahan 093) saldo 10 di WJ3, 3 ditahan oleh tab terbuka.

## Periksa di web (`http://localhost:8010/products`)

| Langkah | Harapan |
|---|---|
| Filter outlet WJ3, tampilan tabel | A `12`, B `s/d 15 porsi`, C `Stok dari modifier`, D `Tidak dilacak`, E `7` |
| Jual 2 unit A di POS, muat ulang | A `10` |
| Filter WJ3 + WDM (A di WDM = 3) | A `13` (satu angka) |
| Tampilan kartu | angka sama dengan tabel |
| Set semua stok A ke 0 | `0` dengan penanda Habis |

## Periksa di Aplikasi Manajemen (outlet WJ3)

Baris Produk menampilkan angka yang sama dengan web berfilter WJ3. Ganti outlet → angka mengikuti.

## Bandingkan (SC-002)

Untuk A dan E di WJ3: angka daftar = jumlah angka varian aktif di layar Stok outlet WJ3.
