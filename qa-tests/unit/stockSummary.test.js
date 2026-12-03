import { describe, it, expect } from 'vitest';
import { stockSummaryView } from '../../resources/js/utils/stockSummary';

// 096 — pemetaan `stock_summary` (dihitung server) ke bagian tampilan. Klien TIDAK menghitung: hanya memetakan bidang.
const summary = (over) => ({ kind: 'units', units: 0, portions: null, portions_unbounded: false, partially_untracked: false, sold_out: false, ...over });

describe('stockSummaryView', () => {
  it('shows the unit total as a bare number', () => {
    expect(stockSummaryView(summary({ units: 12 }))).toEqual({ parts: [{ key: 'count', n: 12 }], soldOut: false, partial: false });
  });

  it('keeps zero as a number and marks it sold out from the server flag', () => {
    expect(stockSummaryView(summary({ units: 0, sold_out: true }))).toEqual({ parts: [{ key: 'count', n: 0 }], soldOut: true, partial: false });
  });

  it('has no parts for an item without active variants', () => {
    expect(stockSummaryView(summary({ kind: 'none', units: null }))).toEqual({ parts: [], soldOut: false, partial: false });
  });

  // US3 — jenis tanpa stok unit biasa: label, tidak pernah 0 palsu.
  it('shows a recipe menu as "up to N portions"', () => {
    expect(stockSummaryView(summary({ kind: 'portions', units: null, portions: 15 }))).toEqual({ parts: [{ key: 'portions_upto', n: 15 }], soldOut: false, partial: false });
  });

  it('shows units and portions side by side for a mixed item, never added', () => {
    expect(stockSummaryView(summary({ kind: 'mixed', units: 12, portions: 8 })).parts).toEqual([{ key: 'units', n: 12 }, { key: 'portions_upto', n: 8 }]);
  });

  it('labels modifier-sourced and untracked items instead of a number', () => {
    expect(stockSummaryView(summary({ kind: 'modifier', units: null })).parts).toEqual([{ key: 'from_modifier' }]);
    expect(stockSummaryView(summary({ kind: 'untracked', units: null })).parts).toEqual([{ key: 'untracked' }]);
    expect(stockSummaryView(summary({ kind: 'untracked', units: null, portions_unbounded: true })).parts).toEqual([{ key: 'untracked' }]);
  });

  it('flags partly untracked items and keeps the server sold-out flag for portions', () => {
    expect(stockSummaryView(summary({ units: 5, partially_untracked: true })).partial).toBe(true);
    expect(stockSummaryView(summary({ kind: 'portions', units: null, portions: 0, sold_out: true })).soldOut).toBe(true);
  });

  it('does not throw and has no parts when an older server sends no summary', () => {
    expect(stockSummaryView(undefined)).toEqual({ parts: [], soldOut: false, partial: false });
    expect(stockSummaryView(null)).toEqual({ parts: [], soldOut: false, partial: false });
  });
});
