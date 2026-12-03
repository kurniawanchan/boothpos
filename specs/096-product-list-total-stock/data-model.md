# Data Model: Total Stok Tersedia di Daftar Produk

**Klasifikasi**: INTERNAL
**Feature**: 096 | Tanpa migrasi, tanpa tabel atau kolom baru. Semua nilai TURUNAN per permintaan.

## Sumber (sudah ada)

| Sumber | Dipakai untuk |
|---|---|
| `product_variants` (`is_active`, `track_stock`) | memilih varian aktif dan klasifikasinya |
| `products.stock_source` | produk bersumber modifier (087) |
| `variant_outlet_stock` (`variant_id`, `outlet_id`, `current_stock`) | saldo fisik varian per outlet |
| baris tab terbuka (via `MenuStockService::heldVariantsBy`) | tahanan varian produk-bahan (093) |
| resep aktif + saldo bahan (via `MenuStockService::forVariants`) | porsi menu beresep (092) |
| `outlet_item_settings.is_carried = false` | outlet yang tidak membawa produk |
| `RecipeDrivenVariants`, `IngredientVariants` | himpunan varian beresep / bahan resep, per permintaan |

## Ringkasan stok produk (turunan, `stock_summary`)

| Atribut | Tipe | Aturan |
|---|---|---|
| `kind` | enum | lihat contract |
| `units` | int? | Σ outlet∈cakupan(produk) Σ varian unit `availableFrom(saldo, tahanan)` |
| `portions` | int? | Σ outlet∈cakupan(produk) max varian beresep berangka `portions` |
| `portions_unbounded` | bool | ada varian beresep, semua `portions = null` |
| `partially_untracked` | bool | ada angka dan ada varian aktif tidak dilacak / tak dibatasi |
| `sold_out` | bool | ada angka dan setiap angka ≤ 0 |

Invarian:
- Varian nonaktif tidak pernah ikut.
- Porsi antarvarian tidak pernah dijumlahkan dalam satu outlet; unit dan porsi tidak pernah dijumlahkan.
- Varian "unit" ⇔ `ProductVariant::tracksOwnStock() === true` (dijaga tes).
- Satu outlet di cakupan: `units` = jumlah `outlet_stock` varian unit di payload POS outlet itu (SC-002).

## Cakupan outlet

`cakupan = requestedOutletIds(f) ?? OutletContext::effectiveIds()`; `cakupan(produk) = cakupan − {outlet dengan is_carried = false untuk produk}`. Cakupan kosong → `units`/`portions` dihitung atas himpunan kosong (0 / null sesuai jenis).
