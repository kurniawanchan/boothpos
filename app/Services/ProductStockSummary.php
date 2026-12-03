<?php

namespace App\Services;

use App\Models\Product;
use App\Models\ProductVariant;
use App\Models\VariantOutletStock;
use App\Support\IngredientVariants;
use App\Support\RecipeDrivenVariants;
use Illuminate\Support\Collection;

/**
 * 096 — SATU-SATUNYA penghitung ringkasan stok per baris daftar Produk (`stock_summary` di `GET /products?tab=`; lihat
 * specs/096-product-list-total-stock/contracts/api-products-stock-summary.md). Klien web dan Aplikasi Manajemen hanya
 * menampilkannya, tidak menghitung (FR-005).
 *
 * Aturan (research D2–D6):
 *  - hanya varian AKTIF; tiap varian satu kelas (`classify`): beresep → porsi, produk bersumber modifier → modifier,
 *    `track_stock` mati → tidak dilacak, sisanya → unit (setara `ProductVariant::tracksOwnStock()`, dijaga tes);
 *  - cakupan = outlet daftar dikurangi outlet yang TIDAK membawa produk; satu angka gabungan atas outlet;
 *  - unit = Σ outlet Σ varian `MenuStockService::availableFrom(saldo, tahanan)` — aturan yang sama dengan POS;
 *  - porsi = Σ outlet dari porsi varian beresep TERTINGGI di outlet itu. Porsi antarvarian TIDAK dijumlahkan karena
 *    bahannya bisa sama (keputusan pemilik 2026-12-03); unit dan porsi tidak pernah dijumlahkan.
 *
 * Jumlah kueri tetap terhadap banyaknya baris (Konstitusi V, D7): satu kueri saldo varian untuk seluruh halaman, lalu
 * per outlet hanya bila perlu — tahanan (ada varian bahan resep) dan porsi (ada varian beresep, sudah batch).
 */
class ProductStockSummary
{
    public const UNITS = 'units';

    public const PORTIONS = 'portions';

    public const MIXED = 'mixed';

    public const MODIFIER = 'modifier';

    public const UNTRACKED = 'untracked';

    public const NONE = 'none';

    public function __construct(private MenuStockService $menuStock) {}

    /**
     * Kelas stok SATU varian: `units` | `portions` | `modifier` | `untracked`.
     *
     * @param  array<int, true>|null  $driven  himpunan varian beresep yang sudah dibaca pemanggil (lihat forProducts)
     */
    public function classify(ProductVariant $variant, ?array $driven = null): string
    {
        $driven ??= app(RecipeDrivenVariants::class)->ids();
        if (isset($driven[(int) $variant->id])) {
            return self::PORTIONS;
        }
        if (($variant->product?->stock_source ?? Product::STOCK_VARIANT) !== Product::STOCK_VARIANT) {
            return self::MODIFIER;
        }

        return $variant->track_stock ? self::UNITS : self::UNTRACKED;
    }

    /**
     * @param  Collection<int, Product>  $products  dengan `variants` (+ `track_stock`) dan `outletItemSettings` (is_carried = false) termuat
     * @param  list<int>  $outletIds  cakupan outlet daftar (sudah dipotong dengan outlet yang boleh dilihat)
     * @return array<int, array<string, mixed>> product_id => ringkasan
     */
    public function forProducts(Collection $products, array $outletIds): array
    {
        // Himpunan dibaca SEKALI per halaman lalu dicek dengan isset: `has()` menghitung ulang kunci memo (hari bisnis +
        // mode) di tiap panggilan, ±0,9 ms masing-masing di dev — 60 varian = ±53 ms (diukur 2026-12-03, evidence T039).
        $driven = app(RecipeDrivenVariants::class)->ids();
        $classes = [];
        $scope = [];
        $unitIds = [];
        $drivenIds = [];
        foreach ($products as $p) {
            $notCarried = $p->outletItemSettings->pluck('outlet_id')->map(fn ($id) => (int) $id)->all();
            $scope[$p->id] = array_values(array_diff($outletIds, $notCarried));
            $classes[$p->id] = [];
            foreach ($p->variants->where('is_active', true) as $v) {
                $v->setRelation('product', $p);   // classify() membaca stock_source tanpa kueri per varian
                $class = $this->classify($v, $driven);
                $classes[$p->id][(int) $v->id] = $class;
                if ($class === self::UNITS) {
                    $unitIds[] = (int) $v->id;
                } elseif ($class === self::PORTIONS) {
                    $drivenIds[] = (int) $v->id;
                }
            }
        }

        $outlets = array_values(array_unique(array_merge([], ...array_values($scope))));
        [$balance, $held, $portions] = $this->load($unitIds, $drivenIds, $outlets);

        $out = [];
        foreach ($products as $p) {
            $out[$p->id] = $this->summarise($classes[$p->id], $scope[$p->id], $balance, $held, $portions);
        }

        return $out;
    }

    /**
     * @param  list<int>  $unitIds
     * @param  list<int>  $drivenIds
     * @param  list<int>  $outlets
     *                              Hasil: [saldo, tahanan, porsi], masing-masing berkunci [outlet][varian].
     * @return array{0: array<int, array<int, int>>, 1: array<int, array<int, int>>, 2: array<int, array<int, array{portions: int|null}>>}
     */
    private function load(array $unitIds, array $drivenIds, array $outlets): array
    {
        $balance = [];
        if ($unitIds !== [] && $outlets !== []) {
            VariantOutletStock::query()->whereIn('variant_id', $unitIds)->whereIn('outlet_id', $outlets)
                ->get(['variant_id', 'outlet_id', 'current_stock'])
                ->each(function (VariantOutletStock $row) use (&$balance) {
                    $balance[(int) $row->outlet_id][(int) $row->variant_id] = (int) $row->current_stock;
                });
        }

        $ingredients = app(IngredientVariants::class)->ids();
        $needsHeld = collect($unitIds)->contains(fn (int $id) => isset($ingredients[$id]));
        $held = [];
        $portions = [];
        foreach ($outlets as $outletId) {
            if ($needsHeld) {
                $held[$outletId] = $this->menuStock->heldVariantsBy($outletId, null);
            }
            if ($drivenIds !== []) {
                $portions[$outletId] = $this->menuStock->forVariants($drivenIds, $outletId);
            }
        }

        return [$balance, $held, $portions];
    }

    /**
     * @param  array<int, string>  $classes  variant_id => kelas (varian aktif produk ini)
     * @param  list<int>  $scope  outlet yang dihitung untuk produk ini
     */
    private function summarise(array $classes, array $scope, array $balance, array $held, array $portions): array
    {
        $byClass = [];
        foreach ($classes as $variantId => $class) {
            $byClass[$class][] = $variantId;
        }

        $units = null;
        if (isset($byClass[self::UNITS])) {
            $units = 0;
            foreach ($scope as $o) {
                foreach ($byClass[self::UNITS] as $v) {
                    $units += $this->menuStock->availableFrom($balance[$o][$v] ?? 0, (int) ($held[$o][$v] ?? 0));
                }
            }
        }

        $portionTotal = null;
        $unbounded = false;
        $someDrivenUnbounded = false;
        if (isset($byClass[self::PORTIONS])) {
            $numbered = [];
            $sum = 0;
            foreach ($scope as $o) {
                $best = null;
                foreach ($byClass[self::PORTIONS] as $v) {
                    $n = $portions[$o][$v]['portions'] ?? null;
                    if ($n !== null) {
                        $numbered[$v] = true;
                        $best = $best === null ? (int) $n : max($best, (int) $n);
                    }
                }
                $sum += $best ?? 0;
            }
            if ($numbered !== []) {
                $portionTotal = $sum;
            } elseif ($scope !== []) {
                $unbounded = true;   // ada resep aktif, tetapi tanpa bahan pembatas: tidak dibatasi, bukan 0
            } else {
                $portionTotal = 0;   // tak satu outlet pun dalam cakupan menjual produk ini
            }
            $someDrivenUnbounded = $numbered !== [] && count($numbered) < count($byClass[self::PORTIONS]);
        }

        $hasNumber = $units !== null || $portionTotal !== null;
        $kind = match (true) {
            $classes === [] => self::NONE,
            $units !== null && $portionTotal !== null => self::MIXED,
            $units !== null => self::UNITS,
            $portionTotal !== null => self::PORTIONS,
            isset($byClass[self::MODIFIER]) => self::MODIFIER,
            default => self::UNTRACKED,
        };

        return [
            'kind' => $kind,
            'units' => $units,
            'portions' => $portionTotal,
            'portions_unbounded' => $unbounded,
            'partially_untracked' => $hasNumber && (isset($byClass[self::UNTRACKED]) || isset($byClass[self::MODIFIER]) || $someDrivenUnbounded || ($unbounded && $units !== null)),
            'sold_out' => $hasNumber && ($units === null || $units <= 0) && ($portionTotal === null || $portionTotal <= 0),
        ];
    }
}
