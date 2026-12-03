package com.warkop.manager.domain

import com.warkop.manager.data.dto.StockSummaryDto

/**
 * 096 D9 — SATU aturan teks stok untuk baris daftar Produk. Angka dan penanda habis datang dari server
 * (`stock_summary`, ProductStockSummary); di sini hanya dipetakan ke teks, tidak pernah dijumlahkan.
 * `null` = server lama tanpa ringkasan: baris tidak menampilkan stok.
 */
object StockSummaryText {
    data class Line(val text: String, val soldOut: Boolean, val note: String?)

    fun of(s: StockSummaryDto?): Line? {
        s ?: return null
        val note = if (s.partiallyUntracked) "sebagian tidak dilacak" else null
        val text = when (s.kind) {
            "units" -> "Stok ${s.units ?: "—"}"
            "portions" -> s.portions?.let { "Stok s/d $it porsi" } ?: "Stok —"
            // Unit dan porsi berdampingan, TIDAK pernah dijumlahkan.
            "mixed" -> "Stok " + listOfNotNull(s.units?.let { "$it unit" }, s.portions?.let { "s/d $it porsi" }).joinToString(" · ")
            "modifier" -> "Stok dari modifier"
            "untracked" -> "Tidak dilacak"
            else -> "Stok —"   // `none` atau jenis yang belum dikenal: tidak pernah 0
        }
        return Line(text, soldOut = s.soldOut, note = note)
    }
}
