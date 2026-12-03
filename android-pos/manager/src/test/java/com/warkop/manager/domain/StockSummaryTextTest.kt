package com.warkop.manager.domain

import com.warkop.manager.data.dto.StockSummaryDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 096 D9 — satu aturan teks stok baris daftar Produk. Angka dari server; aplikasi tidak menghitung. */
class StockSummaryTextTest {
    private fun s(kind: String = "units", units: Int? = null, portions: Int? = null, unbounded: Boolean = false, partial: Boolean = false, soldOut: Boolean = false) =
        StockSummaryDto(kind = kind, units = units, portions = portions, portionsUnbounded = unbounded, partiallyUntracked = partial, soldOut = soldOut)

    @Test fun `unit - angka total`() {
        assertEquals(StockSummaryText.Line("Stok 12", soldOut = false, note = null), StockSummaryText.of(s(units = 12)))
    }

    @Test fun `unit nol - tetap angka dan ditandai habis dari server`() {
        assertEquals(StockSummaryText.Line("Stok 0", soldOut = true, note = null), StockSummaryText.of(s(units = 0, soldOut = true)))
    }

    @Test fun `tanpa varian aktif - tanda pisah, tidak pernah 0`() {
        assertEquals(StockSummaryText.Line("Stok —", soldOut = false, note = null), StockSummaryText.of(s(kind = "none")))
    }

    // --- US3: jenis tanpa stok unit biasa ---

    @Test fun `menu beresep - s_d N porsi dari porsi varian tertinggi yang dikirim server`() {
        assertEquals("Stok s/d 15 porsi", StockSummaryText.of(s(kind = "portions", portions = 15))?.text)
        assertEquals(true, StockSummaryText.of(s(kind = "portions", portions = 0, soldOut = true))?.soldOut)
    }

    @Test fun `campuran - unit dan porsi berdampingan, tidak dijumlahkan`() {
        assertEquals("Stok 12 unit · s/d 8 porsi", StockSummaryText.of(s(kind = "mixed", units = 12, portions = 8))?.text)
    }

    @Test fun `modifier dan tidak dilacak - label, bukan 0`() {
        assertEquals("Stok dari modifier", StockSummaryText.of(s(kind = "modifier"))?.text)
        assertEquals("Tidak dilacak", StockSummaryText.of(s(kind = "untracked"))?.text)
        assertEquals("Tidak dilacak", StockSummaryText.of(s(kind = "untracked", unbounded = true))?.text)
    }

    @Test fun `sebagian tidak dilacak - catatan`() {
        assertEquals("sebagian tidak dilacak", StockSummaryText.of(s(units = 5, partial = true))?.note)
    }

    @Test fun `server lama tanpa ringkasan - tidak menampilkan apa pun`() {
        assertNull(StockSummaryText.of(null))
    }
}
