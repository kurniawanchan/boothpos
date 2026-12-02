# Data Model: 095 — Varian Nonaktif Ringkas & Stok Terkini

**Klasifikasi**: INTERNAL · **Tanggal**: 2026-12-02

Tidak ada tabel, kolom, atau migrasi baru. Yang berubah hanya bentuk respons (aditif) dan model formulir di aplikasi.

## Server — varian di `GET /products/{id}?stock_outlet={id}`

Dibaca dari tabel yang sudah ada: `variant_outlet_stock` (saldo per outlet) dan baris tab terbuka (tahanan 093). Tidak ada tulis.

| Bidang | Tipe | Ada bila | Sumber tunggal | Makna |
|---|---|---|---|---|
| `outlet_stock` | int \| null | sudah ada; kini terisi bila `stock_outlet` sah | `MenuStockService::forRequest` (beresep) / `availableStockForRequest` | Saldo tersedia (fisik − ditahan) atau porsi menu beresep. Untuk TAMPILAN |
| `outlet_on_hand` | int | BARU; hanya bila `stock_outlet` sah | `OutletPriceBook::orderingStockOrNull` | Saldo fisik di outlet itu; 0 bila belum ada baris. DASAR KOREKSI |
| `outlet_held` | int | BARU; hanya bila `stock_outlet` sah | `MenuStockService::ingredientHeldForRequest` | Jumlah ditahan tab terbuka; 0 untuk varian bukan bahan |
| `stock_basis` | `"variant"` \| `"recipe"` | sudah ada | `RecipeService::recipeDrivenVariantIds` | `recipe` = stok dari bahan resep, baca-saja |
| `stock_tracked` | bool | sudah ada | `ProductVariant::tracksOwnStock` | false = varian tidak mencatat stok sendiri |

Tanpa `stock_outlet` (web, aplikasi kasir, APK manajer lama): respons persis seperti sekarang.

## Aplikasi — `ProductVariantDto` (`data/dto/ProductDtos.kt`)

Tambah (semua opsional dengan bawaan aman, supaya server lama tetap terbaca):

- `outletOnHand: Int? = null` (`outlet_on_hand`, `FlexIntSerializer`)
- `outletHeld: Int = 0` (`outlet_held`)
- `stockBasis: String = "variant"` (`stock_basis`)
- `stockTracked: Boolean = true` (`stock_tracked`)

## Aplikasi — `VariantRow` (`domain/ProductForm.kt`)

Bidang baru (semua punya bawaan, jadi isian SavedForm lama tetap bisa dipulihkan):

| Bidang | Tipe | Bawaan | Isi |
|---|---|---|---|
| `stockKnown` | Boolean | `true` | false bila detail tidak membawa `outlet_on_hand` (D4) |
| `stockBasis` | String | `"variant"` | dari `stock_basis` |
| `stockTracked` | Boolean | `true` | dari `stock_tracked` |
| `heldStock` | Int | `0` | dari `outlet_held` (hanya teks keterangan) |
| `recipePortions` | String | `""` | dari `outlet_stock` bila `stockBasis = recipe` (teks baca-saja) |

Perubahan aturan:
- `originalStock`/`currentStock` diisi dari `outlet_on_hand` (bukan `outlet_stock`).
- `stockDeltas()` hanya menghitung baris dengan `stockKnown && stockBasis == "variant" && stockTracked && trackStock`.

## Aplikasi — aturan tampil (`domain/VariantDisplay`, BARU, fungsi murni)

Masukan: `ProductForm`, `FormStatus`. Keluaran per baris:

```
VariantView(
  key, title,               // nama varian atau "Varian N"
  showDetail: Boolean,      // isActive || id == null || ada galat "variants.{i}.*"
  stockRow: StockRow?,      // null = tidak ada baris di bagian Stok
)
StockRow = Editable(base, held)   // stockKnown, basis variant, tracked, trackStock, isActive
         | Unavailable               // !stockKnown (tombol muat ulang)
         | RecipeReadOnly(portions)  // basis recipe, isActive
```

`StockSection` menampilkan "Tidak ada varian aktif yang melacak stok." bila tak ada `stockRow` dan sumber stok bukan modifier.

## Transisi status varian di formulir

```
aktif (detail tampil, ada di Stok)
   │  × (varian tersimpan)              ▲  Aktifkan
   ▼                                    │
nonaktif (baris ringkas, tidak di Stok) ┘
```

Hanya status di formulir; server berubah saat Simpan (tidak berubah dari 094). Baris baru (`id == null`) yang ditekan × dihapus, tidak menjadi baris ringkas.
