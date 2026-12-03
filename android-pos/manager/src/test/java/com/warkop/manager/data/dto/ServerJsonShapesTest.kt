package com.warkop.manager.data.dto

import com.warkop.core.network.ApiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 094 — bentuk JSON NYATA dari server dev (bukan contoh rekaan). Larik PHP kosong dikodekan `[]`, jadi kolom objek
 * yang bisa kosong harus diterima sebagai array juga.
 */
class ServerJsonShapesTest {
    @Test fun `attention - query kosong berupa array tidak menggagalkan respons (bug 2026-11-25)`() {
        // Keluaran AttentionService::items di DB dev, 2026-11-25 (disingkat, kunci tetap).
        val json = """{"computed_at":"2026-11-25T21:42:25+07:00","business_date":"2026-11-25","count":0,"items":[
            {"kind":"payments_pending","severity":"ok","count":0,"amount":"0.00","meta":{"by_method":[]},"link":{"route":"sales","query":{"pstate":"pending"}}},
            {"kind":"void_after_fire","severity":"ok","count":0,"amount":"0.00","meta":{"share_of_gross_pct":null},"link":{"route":"activity-log","query":{"action":"item_cancelled","date":"2026-11-25"}},"amount_unknown_count":0},
            {"kind":"cash_difference","severity":"ok","count":0,"amount":"0.00","meta":{"tolerance":"5000.00","session_id":null},"link":{"route":"session","query":[]}},
            {"kind":"low_stock","severity":"ok","count":0,"amount":null,"meta":[],"link":{"route":"stock","query":{"low":1}}}]}"""
        val dto = ApiClient.json.decodeFromString(AttentionDto.serializer(), json)
        assertEquals(4, dto.items.size)
        assertEquals("session", dto.items[2].link?.route)
        assertNull(dto.items[3].amount)
    }

    @Test fun `angka tanpa cast diterima sebagai angka atau string`() {
        val v = ApiClient.json.decodeFromString(ProductVariantDto.serializer(), """{"id":1,"low_stock_alert":"5","outlet_stock":2.5}""")
        assertEquals(5, v.lowStockAlert)
        assertEquals(2, v.outletStock)
        val d = ApiClient.json.decodeFromString(ProductDetailDto.serializer(), """{"id":1,"name":"A","prep_minutes":null}""")
        assertNull(d.prepMinutes)
    }

    @Test fun `095 - detail ber-stock_outlet membawa saldo fisik, tahanan, dasar stok`() {
        val v = ApiClient.json.decodeFromString(
            ProductVariantDto.serializer(),
            """{"id":1,"outlet_stock":45,"outlet_on_hand":50,"outlet_held":5,"stock_basis":"recipe","stock_tracked":false}""",
        )
        assertEquals(50, v.outletOnHand)
        assertEquals(5, v.outletHeld)
        assertEquals("recipe", v.stockBasis)
        assertEquals(false, v.stockTracked)
    }

    @Test fun `095 - server lama tanpa bidang baru tetap terbaca dengan bawaan aman`() {
        val v = ApiClient.json.decodeFromString(ProductVariantDto.serializer(), """{"id":1,"outlet_stock":null}""")
        assertNull(v.outletOnHand)
        assertEquals(0, v.outletHeld)
        assertEquals("variant", v.stockBasis)
        assertEquals(true, v.stockTracked)
    }

    @Test fun `096 - baris daftar membawa stock_summary dari server`() {
        // Keluaran ProductCatalogQuery di DB dev (LIVE, 2026-12-03), disingkat; `stock_summary` persis.
        val json = """{"data":[
            {"id":676,"code":"KOP0001","name":"Kopi Susu","status":"active","base_price":"18000.00","variants_summary":"Panas / Es","variant_count":2,
             "availability":[{"outlet_id":9,"outlet_code":"WJM3","outlet_name":"WJM3","state":"available","reason":null}],"quality":[],
             "stock_summary":{"kind":"units","units":100,"portions":null,"portions_unbounded":false,"partially_untracked":false,"sold_out":false}},
            {"id":682,"name":"Nasi Goreng","status":"active",
             "stock_summary":{"kind":"portions","units":null,"portions":0,"portions_unbounded":false,"partially_untracked":false,"sold_out":true}}],
            "meta":{"current_page":1,"per_page":15,"total":2,"last_page":1},"counts":{"menu":2,"retail":0}}"""
        val page = ApiClient.json.decodeFromString(ProductPage.serializer(), json)
        assertEquals(100, page.data[0].stockSummary?.units)
        assertEquals("units", page.data[0].stockSummary?.kind)
        assertNull(page.data[1].stockSummary?.units)
        assertEquals(0, page.data[1].stockSummary?.portions)
        assertEquals(true, page.data[1].stockSummary?.soldOut)
    }

    @Test fun `096 - server lama tanpa stock_summary tetap terbaca`() {
        val row = ApiClient.json.decodeFromString(ProductRowDto.serializer(), """{"id":1,"name":"A"}""")
        assertNull(row.stockSummary)
    }

    @Test fun `095 - saldo fisik negatif atau berupa string tetap terbaca`() {
        assertEquals(-3, ApiClient.json.decodeFromString(ProductVariantDto.serializer(), """{"id":1,"outlet_on_hand":-3}""").outletOnHand)
        assertEquals(12, ApiClient.json.decodeFromString(ProductVariantDto.serializer(), """{"id":1,"outlet_on_hand":"12"}""").outletOnHand)
    }
}
