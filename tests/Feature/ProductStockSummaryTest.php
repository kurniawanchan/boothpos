<?php

namespace Tests\Feature;

use App\Models\Category;
use App\Models\Outlet;
use App\Models\Product;
use App\Models\ProductVariant;
use App\Models\Role;
use App\Models\User;
use App\Services\ProductStockSummary;
use App\Support\ModeGate;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Tests\Support\IngredientFixtures;
use Tests\Support\ModifierMaterialFixtures;
use Tests\Support\OutletFixtures;
use Tests\Support\RestaurantFixtures;
use Tests\TestCase;

/**
 * 096 — `stock_summary` pada baris `GET /products?tab=` (contracts/api-products-stock-summary.md).
 *
 * Saldo diisi HANYA lewat StockService/MaterialStockService (fixture `stockAt`/`setStock`), karena angka daftar dibaca dari
 * saldo per outlet (`variant_outlet_stock`), bukan dari `product_variants.current_stock`.
 *
 * Tidak ada kasus "stok unit minus": `variant_outlet_stock` punya CHECK `current_stock >= 0`, jadi saldo varian tidak
 * pernah negatif; yang bisa minus hanya saldo bahan, dan porsi sudah dibatasi ≥ 0 oleh MenuStockService.
 */
class ProductStockSummaryTest extends TestCase
{
    use IngredientFixtures, ModifierMaterialFixtures, OutletFixtures, RefreshDatabase, RestaurantFixtures {
        ModifierMaterialFixtures::checkout insteadof RestaurantFixtures;
    }

    private User $owner;

    private int $seq = 0;

    protected function setUp(): void
    {
        parent::setUp();
        $this->buildModifierMaterialWorld();   // outlet A/B, kasir + shift di A, bahan baku (telur/soto 100 di A dan B)
        $this->owner = User::factory()->create(['role' => 'owner']);
    }

    // --- pembantu -------------------------------------------------------------------------------

    /** @param array<string, array{0:int|null, 1?:array<string,mixed>}> $variants nama => [stok di A|null, atribut tambahan] */
    private function product(string $name, array $variants, array $product = []): Product
    {
        $p = Product::factory()->create(array_merge(['name' => $name, 'home_outlet_id' => $this->outletA->id, 'category_id' => Category::factory()->create()->id], $product));
        foreach ($variants as $variantName => $spec) {
            $v = $p->variants()->create(['sku' => 'SS'.++$this->seq.strtoupper(substr(md5($name.$variantName), 0, 5)), 'variant_name' => $variantName, 'sell_price' => 10000, 'cost_price' => 4000, 'current_stock' => 0]);
            if (($spec[0] ?? null) !== null) {
                $this->stockAt($v, $this->outletA, $spec[0]);
            }
            if (! empty($spec[1])) {
                $v->forceFill($spec[1])->save();
            }
        }

        return $p->fresh('variants');
    }

    private function variant(Product $p, string $name): ProductVariant
    {
        return $p->variants->firstWhere('variant_name', $name);
    }

    /** Baris daftar untuk produk bernama $name (sebagai owner, tanpa header X-Outlet-Id). */
    private function summary(string $name, string $query = '', ?User $as = null): array
    {
        $this->actingAs($as ?? $this->owner, 'sanctum');
        $rows = $this->getJson('/api/v1/products?tab=menu&per_page=100'.$query)->assertOk()->json('data');
        $row = collect($rows)->firstWhere('name', $name);
        $this->assertNotNull($row, "baris {$name} harus ada");
        $this->assertArrayHasKey('stock_summary', $row);

        return $row['stock_summary'];
    }

    private function at(Outlet ...$outlets): string
    {
        return collect($outlets)->map(fn (Outlet $o) => '&outlet_id[]='.$o->id)->implode('');
    }

    /** Menu beresep "Kopi" dengan varian Panas (2 telur) dan Dingin (2 telur + 1 soto): bahan telur DIPAKAI BERSAMA. */
    private function sharedRecipeMenu(): Product
    {
        $p = $this->product('Kopi', ['Panas' => [null], 'Dingin' => [null]]);
        $this->ingredientRecipe($this->variant($p, 'Panas'), ['m:telur' => 2], name: 'Panas');
        $this->ingredientRecipe($this->variant($p, 'Dingin'), ['m:telur' => 2, 'm:soto' => 1], name: 'Dingin');

        return $p;
    }

    // --- unit (T002) ----------------------------------------------------------------------------

    public function test_units_add_up_the_active_variants_at_the_filtered_outlet(): void
    {
        $this->product('Teh Botol', ['Kecil' => [5], 'Besar' => [7], 'Lama' => [4, ['is_active' => false]]]);

        $s = $this->summary('Teh Botol', $this->at($this->outletA));

        $this->assertSame('units', $s['kind']);
        $this->assertSame(12, $s['units'], 'varian nonaktif (4) tidak ikut');
        $this->assertNull($s['portions']);
        $this->assertFalse($s['sold_out']);
        $this->assertFalse($s['partially_untracked']);
    }

    public function test_units_are_what_is_available_after_open_tabs_hold_their_recipe_need(): void
    {
        $this->buildIngredientWorld(['mie' => 0, 'telur' => 10]);
        $this->ingredientRecipe($this->nasiGoreng, ['telur' => 1]);
        $this->actingAs($this->cashier, 'sanctum');
        $tab = $this->apiOpenTab($this->session->id)->assertCreated()->json();
        $this->apiAddLine($tab['id'] ?? $tab['data']['id'], $this->nasiGoreng->id, 3)->assertSuccessful();   // menahan 3 telur

        $s = $this->summary('Telur', $this->at($this->outletA));

        $this->assertSame('units', $s['kind']);
        $this->assertSame(7, $s['units'], 'tersedia = fisik 10 − ditahan 3, sama dengan POS');
    }

    public function test_two_outlets_in_the_filter_give_one_combined_number(): void
    {
        $p = $this->product('Teh Botol', ['Kecil' => [5], 'Besar' => [7]]);
        $this->stockAt($this->variant($p, 'Kecil'), $this->outletB, 3);

        $this->assertSame(12, $this->summary('Teh Botol', $this->at($this->outletA))['units']);
        $this->assertSame(3, $this->summary('Teh Botol', $this->at($this->outletB))['units']);
        $this->assertSame(15, $this->summary('Teh Botol', $this->at($this->outletA, $this->outletB))['units']);
    }

    public function test_an_outlet_that_does_not_carry_the_item_is_not_counted(): void
    {
        $p = $this->product('Teh Botol', ['Kecil' => [5]]);
        $this->stockAt($this->variant($p, 'Kecil'), $this->outletB, 9);   // sisa saldo lama di outlet yang tidak menjual
        $this->carry($p, [$this->outletA]);

        $this->assertSame(5, $this->summary('Teh Botol', $this->at($this->outletA, $this->outletB))['units']);
    }

    public function test_outlets_outside_the_users_assignment_are_ignored(): void
    {
        $p = $this->product('Teh Botol', ['Kecil' => [5]]);
        $this->stockAt($this->variant($p, 'Kecil'), $this->outletB, 9);
        $user = $this->assignUser(User::factory()->create(['role' => 'inventory']), [$this->outletA]);

        $s = $this->summary('Teh Botol', $this->at($this->outletA, $this->outletB), $user);

        $this->assertSame(5, $s['units'], 'outlet B tidak boleh dilihat pengguna ini (Konstitusi IV)');
    }

    public function test_without_an_outlet_filter_every_visible_outlet_counts(): void
    {
        $p = $this->product('Teh Botol', ['Kecil' => [5]]);
        $this->stockAt($this->variant($p, 'Kecil'), $this->outletB, 9);

        $this->assertSame(14, $this->summary('Teh Botol')['units']);
    }

    public function test_zero_stock_is_sold_out(): void
    {
        $this->product('Teh Botol', ['Kecil' => [0], 'Besar' => [0]]);

        $s = $this->summary('Teh Botol', $this->at($this->outletA));

        $this->assertSame(0, $s['units']);
        $this->assertTrue($s['sold_out']);
    }

    public function test_an_item_without_active_variants_has_no_figure(): void
    {
        $this->product('Teh Botol', ['Kecil' => [5, ['is_active' => false]]]);

        $s = $this->summary('Teh Botol', $this->at($this->outletA));

        $this->assertSame('none', $s['kind']);
        $this->assertNull($s['units']);
        $this->assertNull($s['portions']);
        $this->assertFalse($s['sold_out']);
    }

    // --- jenis lain (T003) ----------------------------------------------------------------------

    public function test_a_recipe_menu_shows_the_highest_variant_portions_not_the_sum(): void
    {
        $this->setStock('telur', $this->outletA, 30);   // Panas: 30 ÷ 2 = 15
        $this->setStock('soto', $this->outletA, 8);     // Dingin: min(15, 8) = 8
        $this->sharedRecipeMenu();

        $s = $this->summary('Kopi', $this->at($this->outletA));

        $this->assertSame('portions', $s['kind']);
        $this->assertSame(15, $s['portions'], 'porsi varian tertinggi, bukan 15 + 8 (bahan telur dipakai bersama)');
        $this->assertNull($s['units']);
        $this->assertFalse($s['portions_unbounded']);
        $this->assertFalse($s['sold_out']);
    }

    public function test_recipe_portions_add_up_across_outlets(): void
    {
        $this->setStock('telur', $this->outletA, 30);   // maks A = 15
        $this->setStock('telur', $this->outletB, 8);    // maks B = 4 (Panas 4, Dingin min(4, 100) = 4)
        $this->sharedRecipeMenu();

        $this->assertSame(19, $this->summary('Kopi', $this->at($this->outletA, $this->outletB))['portions']);
    }

    public function test_a_recipe_menu_whose_ingredients_ran_out_is_sold_out(): void
    {
        $this->setStock('telur', $this->outletA, 1);   // kurang dari 2 per porsi
        $this->sharedRecipeMenu();

        $s = $this->summary('Kopi', $this->at($this->outletA));

        $this->assertSame(0, $s['portions']);
        $this->assertTrue($s['sold_out']);
    }

    public function test_a_recipe_without_a_limiting_ingredient_is_unbounded_not_zero(): void
    {
        $p = $this->product('Air Putih', ['Standard' => [null]]);
        $this->ingredientRecipe($this->variant($p, 'Standard'), []);

        $s = $this->summary('Air Putih', $this->at($this->outletA));

        $this->assertSame('untracked', $s['kind']);
        $this->assertTrue($s['portions_unbounded']);
        $this->assertNull($s['portions']);
        $this->assertFalse($s['sold_out']);
    }

    public function test_a_modifier_sourced_product_has_no_variant_figure(): void
    {
        $p = $this->product('Indomie Rasa', ['Standard' => [6]]);
        $p->forceFill(['stock_source' => Product::STOCK_MODIFIER])->save();

        $s = $this->summary('Indomie Rasa', $this->at($this->outletA));

        $this->assertSame('modifier', $s['kind']);
        $this->assertNull($s['units']);
        $this->assertFalse($s['sold_out']);
    }

    public function test_untracked_variants_are_labelled_and_partly_untracked_items_count_only_the_tracked(): void
    {
        $this->product('Es Batu', ['Standard' => [3, ['track_stock' => false]]]);
        $this->product('Gorengan', ['Tahu' => [5], 'Bakwan' => [9, ['track_stock' => false]]]);

        $none = $this->summary('Es Batu', $this->at($this->outletA));
        $this->assertSame('untracked', $none['kind']);
        $this->assertNull($none['units']);

        $partial = $this->summary('Gorengan', $this->at($this->outletA));
        $this->assertSame('units', $partial['kind']);
        $this->assertSame(5, $partial['units']);
        $this->assertTrue($partial['partially_untracked']);
    }

    public function test_units_and_portions_in_one_item_are_shown_side_by_side_never_added(): void
    {
        $this->setStock('soto', $this->outletA, 8);
        $p = $this->product('Paket', ['Botol' => [12], 'Racik' => [null]]);
        $this->ingredientRecipe($this->variant($p, 'Racik'), ['m:soto' => 1]);

        $s = $this->summary('Paket', $this->at($this->outletA));

        $this->assertSame('mixed', $s['kind']);
        $this->assertSame(12, $s['units']);
        $this->assertSame(8, $s['portions']);
        $this->assertFalse($s['sold_out']);
    }

    public function test_the_unit_class_is_exactly_tracks_own_stock(): void
    {
        $this->sharedRecipeMenu();
        $this->product('Teh Botol', ['Kecil' => [5]]);
        $this->product('Es Batu', ['Standard' => [3, ['track_stock' => false]]]);
        $mod = $this->product('Indomie Rasa', ['Standard' => [6]]);
        $mod->forceFill(['stock_source' => Product::STOCK_MODIFIER])->save();

        $service = app(ProductStockSummary::class);
        foreach (ProductVariant::query()->with('product')->get() as $v) {
            $this->assertSame($v->tracksOwnStock(), $service->classify($v) === ProductStockSummary::UNITS, "varian {$v->id} ({$v->variant_name})");
        }
    }

    // --- kinerja, mode, peran, bentuk lama (T004) ----------------------------------------------

    public function test_the_number_of_queries_does_not_grow_with_the_rows(): void
    {
        $this->buildIngredientWorld(['mie' => 50, 'telur' => 50]);
        $this->ingredientRecipe($this->nasiGoreng, ['telur' => 1]);
        $this->sharedRecipeMenu();
        $make = function (int $from, int $to) {
            for ($i = $from; $i < $to; $i++) {
                $this->product("Barang {$i}", ['A' => [$i + 1], 'B' => [1]]);
            }
        };
        $make(0, 3);
        $this->actingAs($this->owner, 'sanctum');
        $query = '/api/v1/products?tab=menu&per_page=100'.$this->at($this->outletA, $this->outletB);
        $this->getJson($query)->assertOk();   // pemanasan

        DB::flushQueryLog();
        DB::enableQueryLog();
        $this->getJson($query)->assertOk();
        $few = count(DB::getQueryLog());

        $make(3, 12);
        DB::flushQueryLog();
        $this->getJson($query)->assertOk();

        $this->assertSame($few, count(DB::getQueryLog()), 'jumlah kueri harus tetap saat baris bertambah (Konstitusi V)');
    }

    public function test_demo_and_live_never_mix(): void
    {
        $this->product('Teh Botol', ['Kecil' => [5]]);

        $this->actingAs($this->owner, 'sanctum');
        ModeGate::runAs(ModeGate::DEMO, fn () => $this->assertSame([], $this->getJson('/api/v1/products?tab=menu')->assertOk()->json('data')));
        $this->assertSame(5, $this->summary('Teh Botol', $this->at($this->outletA))['units']);
    }

    public function test_anyone_who_may_open_the_list_sees_the_figure(): void
    {
        $this->product('Teh Botol', ['Kecil' => [5]]);
        $cashier = $this->assignUser(User::factory()->create(['role_id' => Role::factory()->create(['menu_keys' => ['pos']])->id]), [$this->outletA]);

        $this->assertSame(5, $this->summary('Teh Botol', $this->at($this->outletA), $cashier)['units']);
    }

    public function test_the_legacy_list_without_a_tab_does_not_carry_the_summary(): void
    {
        $this->product('Teh Botol', ['Kecil' => [5]]);
        $this->actingAs($this->owner, 'sanctum');

        $row = collect($this->getJson('/api/v1/products?with_variants=1')->assertOk()->json('data'))->firstWhere('name', 'Teh Botol');

        $this->assertArrayNotHasKey('stock_summary', $row);
    }
}
