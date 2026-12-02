<?php

namespace Tests\Feature;

use App\Models\User;
use App\Services\StockService;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Tests\Support\IngredientFixtures;
use Tests\Support\ModifierMaterialFixtures;
use Tests\Support\OutletFixtures;
use Tests\Support\OverrideFixtures;
use Tests\Support\RestaurantFixtures;
use Tests\TestCase;

/**
 * 095 (contracts/product-detail-stock-outlet.md) — `GET /products/{id}?stock_outlet=` membawa saldo outlet itu.
 *
 * Formulir Ubah Produk Aplikasi Manajemen dulu membaca `outlet_stock` dari detail ini, padahal detail tidak pernah
 * memasang outlet stok: angkanya selalu null, kolom stok kosong, dan koreksi (selisih terhadap dasar 0) menggandakan
 * stok. `outlet_on_hand` = saldo FISIK (dasar koreksi), `outlet_held` = tahanan tab terbuka (093). Tanpa parameter,
 * respons tidak berubah sedikit pun (web dan aplikasi kasir).
 */
class ProductDetailStockOutletTest extends TestCase
{
    use IngredientFixtures, ModifierMaterialFixtures, OutletFixtures, OverrideFixtures, RefreshDatabase, RestaurantFixtures {
        ModifierMaterialFixtures::checkout insteadof RestaurantFixtures;
    }

    private User $owner;

    protected function setUp(): void
    {
        parent::setUp();
        $this->buildModifierMaterialWorld();
        $this->buildIngredientWorld(['mie' => 100, 'telur' => 50]);
        $this->ingredientRecipe($this->nasiGoreng, ['mie' => 1, 'telur' => 1]);
        $this->owner = User::factory()->create(['role' => 'owner']);
    }

    /** @return array<string, mixed> varian dari detail produk */
    private function detailVariant(int $variantId, int $productId, ?int $stockOutlet = null): array
    {
        $url = "/api/v1/products/{$productId}".($stockOutlet ? "?stock_outlet={$stockOutlet}" : '');
        $variant = collect($this->getJson($url)->assertOk()->json('variants'))->firstWhere('id', $variantId);
        $this->assertNotNull($variant, "varian {$variantId} tidak ada di detail");

        return $variant;
    }

    private function holdFive(): void
    {
        $tab = $this->apiOpenTab($this->session->id)->assertCreated()->json();
        $this->apiAddLine($tab['id'] ?? $tab['data']['id'], $this->nasiGoreng->id, 5)->assertSuccessful();
    }

    public function test_without_stock_outlet_the_response_is_unchanged(): void
    {
        $this->actingAs($this->owner, 'sanctum');
        $v = $this->detailVariant($this->ing['telur']->id, $this->ing['telur']->product_id);

        $this->assertArrayNotHasKey('outlet_on_hand', $v);
        $this->assertArrayNotHasKey('outlet_held', $v);
        $this->assertNull($v['outlet_stock'], 'detail tanpa outlet stok tetap seperti sebelum 095');
    }

    public function test_stock_outlet_gives_that_outlets_balance_not_the_total(): void
    {
        $gula = $this->makeIngredient('Gula', 12, ['use_as_ingredient' => false]);
        app(StockService::class)->applyMovement($gula, $this->outletB->id, 'adjustment', 7);
        $this->actingAs($this->owner, 'sanctum');

        $a = $this->detailVariant($gula->id, $gula->product_id, $this->outletA->id);
        $this->assertSame(12, $a['outlet_on_hand']);
        $this->assertSame(12, $a['outlet_stock']);
        $this->assertSame(0, $a['outlet_held']);

        $this->assertSame(7, $this->detailVariant($gula->id, $gula->product_id, $this->outletB->id)['outlet_on_hand']);
    }

    public function test_a_variant_without_a_balance_row_at_that_outlet_is_zero_not_null(): void
    {
        $this->actingAs($this->owner, 'sanctum');

        // Telur hanya punya saldo di outlet A.
        $v = $this->detailVariant($this->ing['telur']->id, $this->ing['telur']->product_id, $this->outletB->id);

        $this->assertSame(0, $v['outlet_on_hand']);
    }

    public function test_an_outlet_the_user_may_not_see_is_ignored(): void
    {
        $inventory = $this->assignUser(User::factory()->create(['role' => 'inventory']), [$this->outletA]);
        $this->actingAs($inventory, 'sanctum');

        $v = $this->detailVariant($this->ing['telur']->id, $this->ing['telur']->product_id, $this->outletB->id);

        $this->assertArrayNotHasKey('outlet_on_hand', $v, 'outlet di luar penugasan tidak boleh membocorkan saldonya');
        $this->assertArrayNotHasKey('outlet_held', $v);
    }

    public function test_an_inactive_variant_still_carries_its_balance(): void
    {
        $telur = $this->ing['telur'];
        $telur->forceFill(['is_active' => false])->save();
        $this->actingAs($this->owner, 'sanctum');

        $v = $this->detailVariant($telur->id, $telur->product_id, $this->outletA->id);

        $this->assertFalse($v['is_active']);
        $this->assertSame(50, $v['outlet_on_hand'], 'saldo siap ditampilkan saat varian diaktifkan kembali');
    }

    public function test_a_recipe_driven_variant_carries_portions_from_its_ingredients(): void
    {
        $this->actingAs($this->owner, 'sanctum');

        $v = $this->detailVariant($this->nasiGoreng->id, $this->nasiGoreng->product_id, $this->outletA->id);

        $this->assertSame('recipe', $v['stock_basis']);
        $this->assertSame(50, $v['outlet_stock'], 'porsi = bahan pembatas (telur 50)');
        $this->assertArrayHasKey('outlet_on_hand', $v);
    }

    public function test_held_ingredient_stock_is_reported_separately_from_the_physical_balance(): void
    {
        $this->holdFive();
        $this->actingAs($this->owner, 'sanctum');

        $v = $this->detailVariant($this->ing['telur']->id, $this->ing['telur']->product_id, $this->outletA->id);

        $this->assertSame(50, $v['outlet_on_hand'], 'dasar koreksi = saldo fisik');
        $this->assertSame(5, $v['outlet_held']);
        $this->assertSame(45, $v['outlet_stock'], 'tersedia = fisik − ditahan, sama dengan layar Stok');
    }
}
