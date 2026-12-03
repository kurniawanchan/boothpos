<script setup>
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';
import { stockSummaryView } from '../../utils/stockSummary';

/**
 * 096 — stok tersedia satu produk di daftar Produk (kolom Stok tabel dan baris kartu). Angka dari server
 * (`stock_summary`), tidak dihitung di sini. Habis = teks "Habis" + warna bahaya, tidak pernah warna saja.
 */
const props = defineProps({
  summary: { type: Object, default: null },
  compact: { type: Boolean, default: false },
});
const { t } = useI18n();

const view = computed(() => stockSummaryView(props.summary));
const PART = {
  units: 'products.stock_units',
  portions_upto: 'products.stock_portions_upto',
  from_modifier: 'products.stock_from_modifier',
  untracked: 'products.stock_untracked',
};
const partText = (p) => (p.key === 'count' ? String(p.n) : t(PART[p.key], { n: p.n }));
const text = computed(() => {
  if (!view.value.parts.length) return '—';
  return view.value.parts.map(partText).join(' · ');
});
</script>

<template>
  <span class="inline-flex flex-col" :class="compact ? 'items-start' : 'items-end'">
    <span class="inline-flex items-center gap-1.5">
      <span v-if="compact" class="text-muted">{{ t('products.col_stock') }}</span>
      <span data-testid="stock-summary" class="font-semibold tabular-nums" :class="view.soldOut ? 'text-danger-text' : 'text-muted-5'">{{ text }}</span>
      <span v-if="view.soldOut" data-testid="stock-sold-out" class="whitespace-nowrap rounded-full bg-danger-bg px-2 py-0.5 text-[11px] font-bold text-danger-text">
        {{ t('products.stock_sold_out') }}
      </span>
    </span>
    <span v-if="view.partial" data-testid="stock-partial" class="text-[11px] text-muted">{{ t('products.stock_partial') }}</span>
  </span>
</template>
