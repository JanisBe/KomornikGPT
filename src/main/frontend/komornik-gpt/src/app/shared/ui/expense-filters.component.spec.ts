import {describe, expect, it} from 'vitest';
import {Expense} from '../../core/models/expense.model';
import {filterExpenses, initialFilters} from './expense-filters.component';

describe('expense filters', () => {
  const first = {
    description: 'Łódź', amount: 10, currency: 'PLN', payer: {id: 1},
    date: new Date(2026, 11, 12), splits: [{user: {id: 2}, amountOwed: 5}]
  } as Expense;
  const paid = {...first, isPaid: true, amount: 30};
  it('combines search, participant, currency, inclusive dates and payment status', () => {
    const filters = {
      ...initialFilters, query: 'lodz', unpaid: true, person: 2, currency: 'PLN',
      from: '2026-12-12', to: '2026-12-12'
    };
    expect(filterExpenses([paid, first], filters)[0].expenses).toEqual([first]);
    expect(filterExpenses([first], {...filters, person: 3})).toEqual([]);
    expect(filterExpenses([first], {...filters, currency: 'EUR'})).toEqual([]);
  });
  it('orders a monthly section by amount without mutating the input', () => {
    const items = [first, paid];
    const sections = filterExpenses(items, {...initialFilters, group: 'month', sort: 'high'});
    expect(sections).toHaveLength(1);
    expect(sections[0].expenses).toEqual([paid, first]);
    expect(items[0]).toBe(first);
  });
});
