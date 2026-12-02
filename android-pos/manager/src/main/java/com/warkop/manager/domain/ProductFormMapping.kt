package com.warkop.manager.domain

import com.warkop.core.domain.ApiError
import com.warkop.manager.data.dto.ProductDetailDto
import com.warkop.manager.data.dto.ProductVariantDto

/** 094 / T065, T070 — pengisian formulir dari detail server dan pemetaan galat tiap langkah simpan ke kolom/bagian. */
object ProductFormMapping {
    /**
     * Isi formulir ubah dari `GET /products/{id}`. `outlet_ids` tidak ada di respons: diambil dari `outlets[].carried`
     * (hanya bila multi; satu outlet → outlet itu). Segmen tidak dikirim server dan tidak bisa diubah.
     * Stok asal = `outlet_on_hand`: saldo FISIK di outlet terpilih (detail dimuat dengan `stock_outlet`, 095).
     * BUG YANG DITEMUKAN & DIPERBAIKI (095): dulu dibaca dari `outlet_stock`, yang di detail SELALU null (detail tidak
     * memasang outlet stok), sehingga kolom stok kosong dan mengetik saldo sebenarnya menggandakan stok. `outlet_stock`
     * juga bukan dasar yang benar: itu saldo TERSEDIA (fisik − ditahan tab terbuka).
     */
    fun fromDetail(d: ProductDetailDto, selectedOutletId: Long): ProductForm = ProductForm(
        id = d.id,
        outletIds = d.outlets?.filter { it.carried }?.map { it.id }?.toSet() ?: setOf(selectedOutletId),
        homeOutletId = d.homeOutletId,
        categoryId = d.categoryId,
        name = d.name,
        description = d.description.orEmpty(),
        shortName = d.shortName.orEmpty(),
        taxCategory = d.taxCategory,
        prepMinutes = d.prepMinutes?.toString().orEmpty(),
        isRetail = d.isRetail,
        stockSource = d.stockSource,
        useAsIngredient = d.useAsIngredient,
        ingredientUnit = d.ingredientUnit.orEmpty(),
        isActive = d.isActive,
        stationId = d.stationId,
        variants = d.variants.map { v ->
            stockFrom(v, VariantRow(
                id = v.id, name = v.variantName, sellPrice = ProductForm.moneyInput(v.sellPrice), costPrice = ProductForm.moneyInput(v.costPrice) .ifEmpty { "0" },
                lowStockAlert = v.lowStockAlert?.toString().orEmpty(), trackStock = v.trackStock, isActive = v.isActive,
                bomComplete = v.bomComplete,
            ))
        },
    )

    /** Bidang stok satu baris dari varian server; angka awal = angka yang diketik (belum ada perubahan). */
    private fun stockFrom(v: ProductVariantDto, row: VariantRow): VariantRow {
        val onHand = v.outletOnHand?.toString().orEmpty()
        return row.copy(
            originalStock = onHand, currentStock = onHand, stockKnown = v.outletOnHand != null,
            stockBasis = v.stockBasis, stockTracked = v.stockTracked, heldStock = v.outletHeld ?: 0,
            recipePortions = if (v.stockBasis == "recipe") v.outletStock?.toString().orEmpty() else "",
        )
    }

    /**
     * 095 D5 — formulir Ubah yang DIPULIHKAN (SavedForm) memperbarui ANGKA STOK saja dari detail segar; isian lain tetap
     * milik pengguna. Baris dicocokkan lewat `id`; baris baru (tanpa id) dan varian yang tidak ada di detail tidak disentuh.
     */
    fun refreshStock(form: ProductForm, d: ProductDetailDto): ProductForm {
        val fresh = d.variants.associateBy { it.id }
        return form.copy(variants = form.variants.map { row -> row.id?.let(fresh::get)?.let { rebase(row, it) } ?: row })
    }

    /**
     * Satu baris lama + saldo segar → baris baru. Penentu arti angka yang SUDAH diketik pengguna sebelum aplikasi ditutup.
     *
     * Angka yang diketik = TARGET absolut ("hasil hitung fisik 10"), bukan selisih: dasar diganti saldo segar dan target
     * dipertahankan, sehingga koreksi membawa saldo ke angka yang diketik walau stok bergerak selama aplikasi tertutup.
     * Baris yang belum diubah ikut saldo segar. Saldo yang kini tak dikirim server = tidak diketahui (koreksi diblokir).
     */
    internal fun rebase(row: VariantRow, v: ProductVariantDto): VariantRow {
        val fresh = stockFrom(v, row)
        val untouched = row.currentStock == row.originalStock
        return if (untouched || !fresh.stockKnown) fresh else fresh.copy(currentStock = row.currentStock)
    }

    /**
     * Galat per langkah → [FormStatus]. 422 langkah produk memakai kunci server apa adanya (sama dengan payload);
     * 422 langkah varian ke-i dipindah ke `variants.i.<kolom>`; 422 langkah stok ke `stock_adjustment_reason` bila
     * menyangkut alasan; sisanya pesan umum berlabel langkahnya.
     */
    fun status(failures: List<StepFailure>): FormStatus {
        val fields = mutableMapOf<String, String>()
        val messages = mutableListOf<String>()
        failures.forEach { f ->
            val e = f.error
            if (e is ApiError.Validation && e.fields.isNotEmpty()) {
                e.fields.forEach { (key, msgs) ->
                    val mapped = when (f.step) {
                        SaveStep.VARIANT -> "variants.${f.variantIndex}.$key"
                        SaveStep.VARIANT_PHOTO -> "variants.${f.variantIndex}.image"
                        SaveStep.PRODUCT_PHOTO -> "image"
                        SaveStep.STOCK -> if (key == "reason") "stock_adjustment_reason" else "stock.$key"
                        SaveStep.PRODUCT -> key
                    }
                    fields[mapped] = FormStatus.readable(mapped, msgs.firstOrNull())
                }
            } else {
                val where = f.variantIndex?.let { "${f.step.label} baris ${it + 1}" } ?: f.step.label
                messages += "$where: ${e.message}"
            }
        }
        val stockOther = fields.keys.filter { it.startsWith("stock.") }
        if (stockOther.isNotEmpty()) messages += "Stok: " + stockOther.joinToString("; ") { fields.getValue(it) }
        return FormStatus(fieldErrors = fields - stockOther.toSet(), message = messages.joinToString("\n").ifEmpty { null })
    }
}
