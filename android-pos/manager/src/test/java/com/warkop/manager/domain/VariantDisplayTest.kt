package com.warkop.manager.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 095 D6 — satu aturan tampil untuk bagian "Varian & harga" dan "Stok di outlet terpilih". */
class VariantDisplayTest {
    private val active = VariantRow(key = "a", id = 1, name = "Panas", sellPrice = "18000", originalStock = "12", currentStock = "12", heldStock = 2)
    private val inactive = VariantRow(key = "b", id = 2, name = "Dingin", sellPrice = "20000", isActive = false, originalStock = "5", currentStock = "5")
    private fun form(vararg rows: VariantRow, stockSource: String = "variant") =
        ProductForm(id = 9, homeOutletId = 1, categoryId = 1, name = "Kopi", stockSource = stockSource, variants = rows.toList())

    // --- US2: varian nonaktif ringkas ---

    @Test fun `varian tersimpan nonaktif - baris ringkas tanpa detail dan tanpa baris stok`() {
        val v = VariantDisplay.of(form(active, inactive), FormStatus())[1]
        assertFalse(v.showDetail)
        assertNull(v.stockRow)
        assertEquals("Dingin", v.title)
    }

    @Test fun `varian aktif - detail tampil dan baris stok bisa disunting dengan saldo dan tahanan`() {
        val v = VariantDisplay.of(form(active), FormStatus())[0]
        assertTrue(v.showDetail)
        assertEquals(StockRow.Editable(base = "12", held = 2), v.stockRow)
    }

    @Test fun `baris baru tanpa id selalu terbuka`() {
        assertTrue(VariantDisplay.of(form(VariantRow(key = "n", isActive = false)), FormStatus())[0].showDetail)
    }

    @Test fun `varian nonaktif yang galat simpan dibuka supaya galatnya terlihat`() {
        val s = FormStatus(fieldErrors = mapOf("variants.1.sell_price" to "Harga wajib."))
        assertTrue(VariantDisplay.of(form(active, inactive), s)[1].showDetail)
        assertFalse("galat varian lain tidak membuka", VariantDisplay.of(form(active, inactive), FormStatus(fieldErrors = mapOf("variants.0.sell_price" to "x")))[1].showDetail)
    }

    @Test fun `judul kosong jatuh ke nomor baris`() {
        assertEquals("Varian 2", VariantDisplay.of(form(active, inactive.copy(name = " ")), FormStatus())[1].title)
    }

    @Test fun `semua varian pelacak stok nonaktif - bagian stok tanpa baris`() {
        assertFalse(VariantDisplay.hasStockRows(form(inactive), FormStatus()))
        assertTrue(VariantDisplay.hasStockRows(form(active, inactive), FormStatus()))
    }

    @Test fun `sumber stok modifier dan varian tak melacak - tanpa baris stok`() {
        assertNull(VariantDisplay.of(form(active, stockSource = "modifier"), FormStatus())[0].stockRow)
        assertNull(VariantDisplay.of(form(active.copy(trackStock = false)), FormStatus())[0].stockRow)
        assertNull(VariantDisplay.of(form(active.copy(stockTracked = false)), FormStatus())[0].stockRow)
    }

    @Test fun `stok gagal dimuat dan varian beresep punya baris khusus`() {
        assertEquals(StockRow.Unavailable, VariantDisplay.of(form(active.copy(stockKnown = false)), FormStatus())[0].stockRow)
        assertEquals(StockRow.RecipeReadOnly("7"), VariantDisplay.of(form(active.copy(stockBasis = "recipe", stockTracked = false, recipePortions = "7")), FormStatus())[0].stockRow)
    }

    // --- US3: Aktifkan / nonaktifkan ---

    @Test fun `Aktifkan - detail dengan nilai tersimpan dan saldo siap di bagian stok`() {
        val before = form(active, inactive)
        val after = before.copy(variants = before.variants.map { if (it.key == "b") it.copy(isActive = true) else it })
        val v = VariantDisplay.of(after, FormStatus())[1]
        assertTrue(v.showDetail)
        assertEquals(StockRow.Editable(base = "5", held = 0), v.stockRow)
        assertEquals(inactive.copy(isActive = true), after.variants[1]) // tidak ada nilai yang dikosongkan
    }

    @Test fun `nonaktifkan varian tersimpan - langsung ringkas dan keluar dari bagian stok`() {
        val after = form(active.copy(isActive = false))
        val v = VariantDisplay.of(after, FormStatus())[0]
        assertFalse(v.showDetail)
        assertNull(v.stockRow)
    }

    @Test fun `Aktifkan lalu ubah stok - alasan wajib seperti varian aktif lain`() {
        val f = form(active, inactive.copy(isActive = true, currentStock = "8"))
        assertTrue(f.stockChanged)
        assertTrue("stock_adjustment_reason" in f.localErrors())
    }
}
