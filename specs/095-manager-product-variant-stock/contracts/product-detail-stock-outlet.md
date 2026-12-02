# Kontrak: `GET /api/v1/products/{id}?stock_outlet={outlet_id}`

**Klasifikasi**: INTERNAL · **Tanggal**: 2026-12-02 · Perubahan aditif; `docs/openapi-pos-mvp.yaml` diperbarui di commit yang sama.

## Permintaan

| Parameter | Lokasi | Wajib | Aturan |
|---|---|---|---|
| `stock_outlet` | query | tidak | id outlet. Dipakai hanya bila `OutletContext::isPermitted(id)`; selain itu diabaikan tanpa galat (aturan yang sama dengan `GET /variants/lookup`) |

Otorisasi tidak berubah: `ProductPolicy::view`. Header `X-Outlet-Id` tetap dikirim aplikasi seperti biasa.

## Respons 200 — perubahan per elemen `variants[]`

Tanpa `stock_outlet` sah: **tidak berubah** (`outlet_stock` tetap `null` untuk varian non-resep; `outlet_on_hand`/`outlet_held` tidak ada).

Dengan `stock_outlet` sah:

```json
{
  "id": 41,
  "variant_name": "Botol 600ml",
  "is_active": true,
  "track_stock": true,
  "stock_tracked": true,
  "stock_basis": "variant",
  "outlet_stock": 10,
  "outlet_on_hand": 12,
  "outlet_held": 2
}
```

Varian beresep (092):

```json
{ "id": 52, "stock_basis": "recipe", "stock_tracked": false, "outlet_stock": 7, "outlet_on_hand": 0, "outlet_held": 0 }
```

| Bidang | Aturan |
|---|---|
| `outlet_on_hand` | integer ≥ 0 atau negatif bila saldo memang minus; 0 bila varian belum punya baris di outlet itu. Tidak pernah total semua outlet |
| `outlet_held` | integer ≥ 0; 0 untuk varian yang bukan bahan resep (093) |
| `outlet_stock` | makna tidak berubah: tersedia = max(0, on_hand − held) untuk varian biasa; porsi (atau `null` = tanpa batas bahan) untuk varian beresep |

Varian nonaktif tetap dikirim dengan bidang yang sama (aplikasi yang menyembunyikannya).

## Galat

Tidak ada kode galat baru. 403/404 tetap dari `ProductPolicy::view` dan scope outlet.

## Klien

| Klien | Mengirim `stock_outlet`? | Dampak |
|---|---|---|
| Aplikasi Manajemen (095) | ya, outlet terpilih sesi | formulir Ubah + layar detail Produk |
| Web back-office | tidak | tidak berubah |
| Aplikasi Kasir | tidak memanggil endpoint ini untuk stok | tidak berubah |
| APK manajer lama | tidak | tetap kosong (perilaku lama) |
