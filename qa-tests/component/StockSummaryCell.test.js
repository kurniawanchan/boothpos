import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/vue';
import StockSummaryCell from '../../resources/js/components/product/StockSummaryCell.vue';

// 096 — sel stok daftar Produk (tabel dan kartu). Angka dari server; habis = teks + warna bahaya (tidak warna saja).
const summary = (over) => ({ kind: 'units', units: 0, portions: null, portions_unbounded: false, partially_untracked: false, sold_out: false, ...over });

describe('StockSummaryCell', () => {
  it('shows the unit total', () => {
    render(StockSummaryCell, { props: { summary: summary({ units: 12 }) } });
    expect(screen.getByTestId('stock-summary')).toHaveTextContent(/^12$/);
    expect(screen.queryByTestId('stock-sold-out')).toBeNull();
  });

  it('shows zero with a sold-out label in danger tokens', () => {
    render(StockSummaryCell, { props: { summary: summary({ units: 0, sold_out: true }) } });
    expect(screen.getByTestId('stock-summary')).toHaveTextContent('0');
    const badge = screen.getByTestId('stock-sold-out');
    expect(badge).toHaveTextContent('Habis');
    expect(badge).toHaveClass('text-danger-text');
  });

  it('renders recipe, mixed, modifier and untracked items as text, never as 0 (US3)', () => {
    const cases = [
      [summary({ kind: 'portions', units: null, portions: 15 }), 's/d 15 porsi'],
      [summary({ kind: 'mixed', units: 12, portions: 8 }), '12 unit · s/d 8 porsi'],
      [summary({ kind: 'modifier', units: null }), 'Dari modifier'],
      [summary({ kind: 'untracked', units: null, portions_unbounded: true }), 'Tidak dilacak'],
    ];
    for (const [s, text] of cases) {
      const { unmount } = render(StockSummaryCell, { props: { summary: s } });
      expect(screen.getByTestId('stock-summary')).toHaveTextContent(new RegExp(`^${text}$`));
      unmount();
    }
  });

  it('adds a "partly untracked" note', () => {
    render(StockSummaryCell, { props: { summary: summary({ units: 5, partially_untracked: true }) } });
    expect(screen.getByTestId('stock-partial')).toHaveTextContent('sebagian tidak dilacak');
  });

  it('shows a dash for an item without active variants and for a missing summary', () => {
    const { unmount } = render(StockSummaryCell, { props: { summary: summary({ kind: 'none', units: null }) } });
    expect(screen.getByTestId('stock-summary')).toHaveTextContent(/^—$/);
    unmount();
    render(StockSummaryCell, { props: { summary: undefined } });
    expect(screen.getByTestId('stock-summary')).toHaveTextContent(/^—$/);
  });
});
