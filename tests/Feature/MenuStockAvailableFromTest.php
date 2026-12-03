<?php

namespace Tests\Feature;

use App\Services\MenuStockService;
use Tests\TestCase;

/**
 * 096 (research D3) — SATU aturan "stok tersedia" (fisik − ditahan) yang dipakai payload POS
 * (`availableStockForRequest`) dan daftar Produk (`ProductStockSummary`). Regresi pembaca POS dijaga tes 093 yang sudah
 * ada (`IngredientPayloadTest`, `IngredientHoldTest`).
 */
class MenuStockAvailableFromTest extends TestCase
{
    public function test_without_a_hold_the_balance_is_returned_as_is(): void
    {
        $this->assertSame(10, app(MenuStockService::class)->availableFrom(10, 0));
        $this->assertSame(0, app(MenuStockService::class)->availableFrom(0, 0));
    }

    public function test_a_hold_is_subtracted_and_never_goes_below_zero(): void
    {
        $this->assertSame(7, app(MenuStockService::class)->availableFrom(10, 3));
        $this->assertSame(0, app(MenuStockService::class)->availableFrom(2, 5));
    }
}
