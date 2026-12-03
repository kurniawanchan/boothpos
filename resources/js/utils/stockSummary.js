/**
 * 096 — `stock_summary` baris daftar Produk → bagian tampilan. Angka dan penanda habis DIHITUNG SERVER
 * (`ProductStockSummary`); fungsi ini hanya memetakan bidang, tidak pernah menjumlahkan atau menyimpulkan.
 *
 * Bentuk hasil: `{ parts: [{ key, n? }], soldOut, partial }`. `parts` kosong = tampil "—" (tanpa varian aktif, atau
 * server lama yang belum mengirim bidang ini). Kunci bagian dipetakan ke teks oleh `StockSummaryCell`.
 */
const EMPTY = Object.freeze({ parts: [], soldOut: false, partial: false });

export function stockSummaryView(summary) {
  if (!summary || typeof summary !== 'object') return { ...EMPTY, parts: [] };

  const has = (n) => n !== null && n !== undefined;
  const parts = [];
  switch (summary.kind) {
    case 'units':
      if (has(summary.units)) parts.push({ key: 'count', n: summary.units });
      break;
    case 'portions':
      if (has(summary.portions)) parts.push({ key: 'portions_upto', n: summary.portions });
      break;
    case 'mixed':
      // Unit dan porsi berdampingan, TIDAK pernah dijumlahkan (keduanya satuan berbeda).
      if (has(summary.units)) parts.push({ key: 'units', n: summary.units });
      if (has(summary.portions)) parts.push({ key: 'portions_upto', n: summary.portions });
      break;
    case 'modifier':
      parts.push({ key: 'from_modifier' });
      break;
    case 'untracked':
      parts.push({ key: 'untracked' });
      break;
    default:
      break;   // `none` atau jenis yang belum dikenal klien ini: "—", tidak pernah 0
  }

  return { parts, soldOut: Boolean(summary.sold_out), partial: Boolean(summary.partially_untracked) };
}
