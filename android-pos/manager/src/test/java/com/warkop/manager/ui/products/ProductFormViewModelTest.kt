package com.warkop.manager.ui.products

import com.warkop.core.domain.ApiError
import com.warkop.manager.data.dto.CarriedOutletDto
import com.warkop.manager.data.dto.ProductDetailDto
import com.warkop.manager.data.dto.ProductVariantDto
import com.warkop.manager.domain.ProductForm
import com.warkop.manager.domain.ProductFormMapping
import com.warkop.manager.domain.SaveStep
import com.warkop.manager.domain.StepFailure
import com.warkop.manager.domain.VariantRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 094 / T070 — 422 tiap langkah ke kolom yang benar; alasan stok hanya saat stok berubah dan sumber stok varian. */
class ProductFormViewModelTest {
    private fun v422(vararg pairs: Pair<String, String>) = ApiError.Validation("x", pairs.associate { it.first to listOf(it.second) })

    @Test fun `422 produk memakai kunci server apa adanya`() {
        val s = ProductFormMapping.status(listOf(StepFailure(SaveStep.PRODUCT, v422("name" to "Nama terlalu panjang.", "variants.1.sell_price" to "Harga wajib."))))
        assertEquals("Nama terlalu panjang.", s.error("name"))
        assertEquals("Harga wajib.", s.error("variants.1.sell_price"))
        assertNull(s.message)
    }

    @Test fun `422 langkah varian dipindah ke baris varian itu`() {
        val s = ProductFormMapping.status(listOf(StepFailure(SaveStep.VARIANT, v422("variant_name" to "Wajib diisi."), variantIndex = 2)))
        assertEquals("Wajib diisi.", s.error("variants.2.variant_name"))
        assertEquals("Wajib diisi.", s.errorUnder("variants.2"))
    }

    @Test fun `422 stok - alasan ke kolom alasan, lainnya pesan umum`() {
        val s = ProductFormMapping.status(listOf(StepFailure(SaveStep.STOCK, v422("reason" to "Wajib diisi.", "items.0.qty_change" to "Tidak boleh nol."))))
        assertEquals("Wajib diisi.", s.error("stock_adjustment_reason"))
        assertTrue(s.message!!.contains("Tidak boleh nol."))
        assertFalse(s.fieldErrors.keys.any { it.startsWith("stock.") })
    }

    @Test fun `galat non-422 diberi label langkah dan baris`() {
        val s = ProductFormMapping.status(listOf(StepFailure(SaveStep.VARIANT_PHOTO, ApiError.Network("Tidak tersambung."), variantIndex = 0)))
        assertEquals("Foto varian baris 1: Tidak tersambung.", s.message)
    }

    @Test fun `alasan stok wajib hanya bila stok berubah, sumber varian, dan mode ubah`() {
        val base = ProductForm(id = 1, homeOutletId = 1, categoryId = 1, name = "A", variants = listOf(VariantRow(id = 5, sellPrice = "1", originalStock = "3", currentStock = "3")))
        assertFalse("stock_adjustment_reason" in base.localErrors())
        val changed = base.copy(variants = listOf(base.variants[0].copy(currentStock = "4")))
        assertTrue("stock_adjustment_reason" in changed.localErrors())
        assertFalse("stock_adjustment_reason" in changed.copy(stockSource = "modifier").localErrors())
        assertFalse("stock_adjustment_reason" in changed.copy(stockReason = "opname").localErrors())
        assertFalse("stock_adjustment_reason" in changed.copy(id = null).localErrors())
    }

    @Test fun `nama varian wajib hanya bila lebih dari satu varian, outlet wajib saat buat`() {
        val one = ProductForm(homeOutletId = 1, categoryId = 1, name = "A", outletIds = setOf(1), variants = listOf(VariantRow(sellPrice = "1")))
        assertTrue(one.localErrors().isEmpty())
        val two = one.copy(variants = one.variants + VariantRow(sellPrice = "2"))
        assertEquals(setOf("variants.0.variant_name", "variants.1.variant_name"), two.localErrors().keys)
        assertTrue("outlet_ids" in one.copy(outletIds = emptySet()).localErrors())
    }

    @Test fun `isi dari detail - outlet dari carried, uang jadi angka ketik, stok asal dari outlet_on_hand`() {
        val d = ProductDetailDto(
            id = 9, homeOutletId = 1, categoryId = 2, name = "Kopi", prepMinutes = 5,
            outlets = listOf(CarriedOutletDto(1, name = "WJM3", carried = true), CarriedOutletDto(2, name = "WJM2", carried = false)),
            variants = listOf(ProductVariantDto(11, variantName = "Panas", sellPrice = "18000.00", costPrice = null, outletStock = 5, outletOnHand = 7, bomComplete = true)),
        )
        val f = ProductFormMapping.fromDetail(d, selectedOutletId = 1)
        assertEquals(setOf(1L), f.outletIds)
        assertEquals("18000", f.variants[0].sellPrice)
        assertEquals("0", f.variants[0].costPrice)
        assertEquals("7", f.variants[0].originalStock)
        assertEquals("5", f.prepMinutes)
        assertTrue(f.variants[0].bomComplete)
        assertEquals(setOf(3L), ProductFormMapping.fromDetail(d.copy(outlets = null), selectedOutletId = 3).outletIds)
    }

    // --- 095 US1: stok terkini ------------------------------------------------------------------------------------

    private fun detail(vararg v: ProductVariantDto) = ProductDetailDto(id = 9, homeOutletId = 1, categoryId = 2, name = "Kopi", variants = v.toList())

    @Test fun `095 - dasar koreksi = saldo FISIK, bukan saldo tersedia, dan tahanan ikut`() {
        val r = ProductFormMapping.fromDetail(detail(ProductVariantDto(11, outletStock = 10, outletOnHand = 12, outletHeld = 2)), 1).variants[0]
        assertEquals("12", r.originalStock)
        assertEquals("12", r.currentStock)
        assertEquals(2, r.heldStock)
        assertTrue(r.stockKnown)
    }

    @Test fun `095 - saldo tidak dikirim (server lama) = tidak diketahui, bukan 0`() {
        val r = ProductFormMapping.fromDetail(detail(ProductVariantDto(11, outletStock = null, outletOnHand = null)), 1).variants[0]
        assertFalse(r.stockKnown)
        assertEquals("", r.originalStock)
    }

    @Test fun `095 - varian beresep membawa porsi untuk dibaca saja`() {
        val f = ProductFormMapping.fromDetail(detail(
            ProductVariantDto(11, outletStock = 7, outletOnHand = 0, stockBasis = "recipe", stockTracked = false),
            ProductVariantDto(12, outletStock = null, outletOnHand = 0, stockBasis = "recipe", stockTracked = false),
        ), 1)
        assertEquals("recipe", f.variants[0].stockBasis)
        assertEquals("7", f.variants[0].recipePortions)
        assertEquals("", f.variants[1].recipePortions)
        assertFalse(f.variants[0].stockTracked)
    }

    private fun editForm(vararg rows: VariantRow) = ProductForm(id = 9, homeOutletId = 1, categoryId = 1, name = "K", variants = rows.toList())

    @Test fun `095 - mengetik saldo yang sama tidak menghasilkan koreksi, 12 ke 10 = minus 2, minus 3 ke 0 = plus 3`() {
        assertTrue(editForm(VariantRow(id = 1, sellPrice = "1", originalStock = "12", currentStock = "12")).stockDeltas().isEmpty())
        assertEquals(listOf(-2), editForm(VariantRow(id = 1, sellPrice = "1", originalStock = "12", currentStock = "10")).stockDeltas().map { it.second })
        assertEquals(listOf(3), editForm(VariantRow(id = 1, sellPrice = "1", originalStock = "-3", currentStock = "0")).stockDeltas().map { it.second })
    }

    @Test fun `095 - baris tak diketahui, beresep, tak melacak, atau nonaktif tidak pernah dikoreksi`() {
        val changed = VariantRow(id = 1, sellPrice = "1", originalStock = "5", currentStock = "9")
        for (row in listOf(
            changed.copy(stockKnown = false),
            changed.copy(stockBasis = "recipe"),
            changed.copy(stockTracked = false),
            changed.copy(trackStock = false),
            changed.copy(isActive = false),
        )) {
            val f = editForm(row)
            assertTrue("$row", f.stockDeltas().isEmpty())
            assertFalse("$row", f.stockChanged)
        }
        assertEquals(listOf(4), editForm(changed).stockDeltas().map { it.second })
    }

    @Test fun `095 D5 - pulihkan formulir - baris belum diubah ikut saldo baru, yang sudah diketik tetap jadi target`() {
        val restored = editForm(
            VariantRow(key = "a", id = 1, name = "Panas", sellPrice = "18000", originalStock = "12", currentStock = "12"),
            VariantRow(key = "b", id = 2, name = "Dingin", sellPrice = "20000", originalStock = "12", currentStock = "10"),
            VariantRow(key = "c", name = "Baru", sellPrice = "1", originalStock = "0", currentStock = "3"),
        )
        val fresh = detail(
            ProductVariantDto(1, variantName = "SERVER", sellPrice = "1.00", outletOnHand = 15, outletHeld = 1),
            ProductVariantDto(2, outletOnHand = 15),
        )
        val out = ProductFormMapping.refreshStock(restored, fresh)
        assertEquals("15" to "15", out.variants[0].originalStock to out.variants[0].currentStock)
        assertEquals("15" to "10", out.variants[1].originalStock to out.variants[1].currentStock)
        assertEquals(1, out.variants[0].heldStock)
        assertEquals("Panas", out.variants[0].name) // field non-stok tetap isian pengguna
        assertEquals("18000", out.variants[0].sellPrice)
        assertEquals(restored.variants[2], out.variants[2]) // baris baru tidak disentuh
    }

    @Test fun `095 D5 - saldo tetap tak tersedia saat dipulihkan = baris ditandai tidak diketahui`() {
        val restored = editForm(VariantRow(key = "a", id = 1, sellPrice = "1", originalStock = "12", currentStock = "12"))
        val out = ProductFormMapping.refreshStock(restored, detail(ProductVariantDto(1, outletOnHand = null)))
        assertFalse(out.variants[0].stockKnown)
    }

    @Test fun `uang dikirim dua desimal seperti toMoneyString web`() {
        assertEquals("15000.00", ProductForm.money("15000"))
        assertEquals("0.00", ProductForm.money("abc"))
        assertEquals("ABC", ProductForm.cleanSegment("a1bcd"))
    }
}
