# Contract: `stock_summary` pada baris `GET /api/v1/products?tab=`

**Klasifikasi**: INTERNAL
**Feature**: 096 | Perubahan **aditif**; tidak ada parameter, status, atau bidang lama yang berubah.

## Permintaan

Tidak berubah. `GET /api/v1/products?tab=menu|retail&outlet_id[]=…&q=…&status[]=…&page=…`, dikirim TANPA header `X-Outlet-Id` (web `skipOutletHeader`, aplikasi `@NoOutletHeader`).

Cakupan outlet stok = `outlet_id[]` ∩ outlet yang boleh dilihat pengguna; tanpa `outlet_id[]` = semua outlet yang boleh dilihat. Per produk, outlet yang tidak membawa produk itu tidak dihitung. Daftar mode lama (tanpa `tab`) tidak membawa bidang ini.

## Respons (per baris di `data[]`)

```json
{
  "id": 12,
  "name": "Kopi Susu",
  "…": "bidang lama tidak berubah",
  "stock_summary": {
    "kind": "mixed",
    "units": 12,
    "portions": 15,
    "portions_unbounded": false,
    "partially_untracked": false,
    "sold_out": false
  }
}
```

| Bidang | Tipe | Arti |
|---|---|---|
| `kind` | string | `units` · `portions` · `mixed` (unit + porsi) · `modifier` · `untracked` · `none` (tak ada varian aktif) |
| `units` | int \| null | Jumlah stok tersedia (fisik − ditahan) varian aktif berstok unit, atas outlet dalam cakupan. Boleh minus. `null` bila tak ada varian unit |
| `portions` | int \| null | Jumlah atas outlet dari porsi varian beresep TERTINGGI di tiap outlet. `null` bila tak ada varian beresep, atau semuanya tanpa bahan pembatas |
| `portions_unbounded` | bool | true bila ada varian beresep aktif tetapi tak satu pun punya bahan pembatas aktif |
| `partially_untracked` | bool | true bila ada angka (`units`/`portions`) DAN sebagian varian aktif tidak dilacak atau tidak dibatasi |
| `sold_out` | bool | true bila setiap angka yang ada ≤ 0. Selalu false untuk `modifier`, `untracked`, `none` |

### Aturan `kind`

Varian aktif diklasifikasi (urutan tetap): beresep → porsi; produk `stock_source = modifier` → modifier; `track_stock` mati → tidak dilacak; sisanya → unit.

| Varian aktif yang ada | `kind` |
|---|---|
| tidak ada | `none` |
| hanya unit (± tidak dilacak) | `units` |
| hanya beresep (± tidak dilacak) | `portions` (bila semua tanpa pembatas: `untracked` dengan `portions_unbounded = true`) |
| unit dan beresep | `mixed` |
| produk bersumber modifier (tanpa beresep) | `modifier` |
| hanya tidak dilacak | `untracked` |

## Tampilan klien (acuan, bukan bagian respons)

| `kind` | Teks (id) |
|---|---|
| `units` | `12` (habis: `0 · Habis`) |
| `portions` | `s/d 15 porsi` |
| `mixed` | `12 unit · s/d 15 porsi` |
| `modifier` | `Stok dari modifier` |
| `untracked` | `Tidak dilacak` |
| `none` / bidang tidak ada | `—` |

`partially_untracked` menambah catatan "sebagian tidak dilacak".

## Kompatibilitas

- Web lama mengabaikan bidang yang tidak dibaca. Android memakai `ignoreUnknownKeys = true`.
- `docs/openapi-pos-mvp.yaml` (`/products`, deskripsi baris katalog) diperbarui di commit yang sama (Konstitusi, PRD §9.5).
