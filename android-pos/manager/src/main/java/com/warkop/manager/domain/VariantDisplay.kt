package com.warkop.manager.domain

/** Baris satu varian di bagian "Stok di outlet terpilih" (095). */
sealed interface StockRow {
    /** Angka bisa dikoreksi; [base] = saldo fisik saat dimuat, [held] = ditahan tab terbuka (keterangan saja). */
    data class Editable(val base: String, val held: Int) : StockRow

    /** Saldo tidak dikirim server: tidak boleh dikoreksi (dasar 0 akan menggandakan stok), tawarkan muat ulang. */
    data object Unavailable : StockRow

    /** Varian beresep (092): porsi dari bahan, baca-saja. Kosong = tanpa bahan pembatas. */
    data class RecipeReadOnly(val portions: String) : StockRow
}

data class VariantView(val key: String, val index: Int, val title: String, val showDetail: Boolean, val stockRow: StockRow?)

/**
 * 095 D6 — SATU aturan tampil untuk formulir Ubah Produk: bagian "Varian & harga" dan "Stok" membaca daftar yang sama,
 * jadi keduanya tidak bisa berbeda pendapat tentang varian mana yang tampil. Modul ini hanya punya tes JUnit, jadi aturan
 * sengaja di luar `@Composable`.
 *
 * Varian tersimpan yang nonaktif tampil sebagai baris ringkas (judul + "nonaktif" + Aktifkan) dan tidak masuk bagian
 * Stok. Pengecualian: baris yang punya galat simpan tetap terbuka, supaya pesan galatnya terlihat (FR-016).
 */
object VariantDisplay {
    fun of(form: ProductForm, status: FormStatus): List<VariantView> = form.variants.mapIndexed { i, r ->
        val showDetail = r.isActive || r.id == null || status.errorUnder("variants.$i") != null
        VariantView(
            key = r.key,
            index = i,
            title = r.name.ifBlank { "Varian ${i + 1}" },
            showDetail = showDetail,
            stockRow = if (r.isActive) stockRow(form.stockSource, r) else null,
        )
    }

    fun hasStockRows(form: ProductForm, status: FormStatus): Boolean = of(form, status).any { it.stockRow != null }

    private fun stockRow(stockSource: String, r: VariantRow): StockRow? = when {
        stockSource == "modifier" -> null
        // Sebelum `trackStock`: hidangan beresep sering `track_stock` mentah = false (made-to-order, 028), tetapi porsinya
        // tetap dihitung server dari bahan (092).
        r.stockBasis == "recipe" -> StockRow.RecipeReadOnly(r.recipePortions)
        !r.trackStock || !r.stockTracked -> null
        !r.stockKnown -> StockRow.Unavailable
        else -> StockRow.Editable(base = r.originalStock, held = r.heldStock)
    }
}
