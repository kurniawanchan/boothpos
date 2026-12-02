# Quickstart: memverifikasi 095

**Klasifikasi**: INTERNAL · **Tanggal**: 2026-12-02

## 1. Tes otomatis

```bash
# Server — WAJIB dengan -e override (lihat CLAUDE.md; tanpa ini DB dev terhapus)
docker compose exec -e APP_ENV=testing -e DB_DATABASE=warkop_wjm_test app \
  php artisan test -e CACHE_STORE=array -e SESSION_DRIVER=array --filter=ProductDetailStockOutletTest

# Aplikasi Manajemen (JUnit)
cd android-pos && ./gradlew :manager:testDebugUnitTest
```

Jangan menjalankan tes filter selagi suite penuh berjalan di DB tes yang sama.

## 2. Periksa API (DB dev, peran owner)

Data contoh: varian A bersaldo 12 di outlet WJM3, 0 di WJM2.

```bash
# Tanpa parameter: outlet_on_hand tidak ada, outlet_stock null (tidak berubah)
curl -s -H "Authorization: Bearer $TOKEN" -H "X-Outlet-Id: <wjm3>" localhost:8010/api/v1/products/<id> | jq '.variants[] | {id, outlet_stock, outlet_on_hand}'

# Dengan stock_outlet: outlet_on_hand = 12
curl -s -H "Authorization: Bearer $TOKEN" -H "X-Outlet-Id: <wjm3>" "localhost:8010/api/v1/products/<id>?stock_outlet=<wjm3>" | jq '.variants[] | {id, outlet_stock, outlet_on_hand, outlet_held}'
```

`$TOKEN` diambil dari login lokal; jangan menempelkan token ke dokumen atau tiket.

## 3. Perangkat (HP uji MIUI, lihat memori proyek: pasang lewat USB, `adb reverse tcp:8010 tcp:8010`, pengembang yang mengetuk UI)

| # | Langkah | Hasil yang diharapkan |
|---|---|---|
| 1 | Login outlet WJM3, buka Produk → produk berstok → detail | baris varian menampilkan "stok 12" |
| 2 | Ubah | kolom Stok = 12 (sama dengan layar Stok) |
| 3 | Ketik 12 lagi, Simpan | tidak ada koreksi stok; layar Stok tetap 12 |
| 4 | Ubah ke 10, isi alasan, Simpan | layar Stok = 10 (koreksi −2) |
| 5 | Produk dengan varian nonaktif → Ubah | varian nonaktif satu baris: nama · nonaktif · Aktifkan; tidak ada di bagian Stok |
| 6 | Tekan Aktifkan | detail tampil dengan nilai tersimpan; varian muncul di bagian Stok dengan saldonya |
| 7 | Tekan × pada varian aktif tersimpan | langsung jadi baris ringkas dan keluar dari bagian Stok |
| 8 | Keluar tanpa Simpan, buka lagi | status varian tidak berubah |
| 9 | Login WJM2 untuk produk yang sama | kolom Stok = 0 (bukan 12, bukan kosong) |
| 10 | Varian beresep | baris baca-saja "N porsi · dihitung dari bahan resep" |

Catat hasil per baris di `evidence.md`; yang belum dicoba di perangkat ditandai "belum diverifikasi".
