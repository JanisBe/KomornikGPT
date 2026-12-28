import {TestBed} from '@angular/core/testing';
import {Expense} from '../../core/models/expense.model';
import {BalanceSummaryComponent} from './balance-summary.component';
import {describe, expect, it} from 'vitest';

describe('BalanceSummaryComponent', () => {
  const payer = {id: 1, name: 'Janis'};
  const other = {id: 2, name: 'Janis'};
  const expense = {
    currency: 'PLN', amount: 10.11, payer, isPaid: false,
    splits: [{user: payer, amountOwed: 5.05}, {user: other, amountOwed: 5.06}]
  } as Expense;

  it('uses IDs, excludes settled expenses and keeps currencies separate', () => {
    const fixture = TestBed.createComponent(BalanceSummaryComponent);
    fixture.componentRef.setInput('userId', 1);
    fixture.componentRef.setInput('expenses', [
      expense, {...expense, isPaid: true}, {...expense, currency: 'EUR', payer: other}
    ]);
    expect(fixture.componentInstance.balances()).toEqual([
      {currency: 'PLN', cents: 506}, {currency: 'EUR', cents: -505}
    ]);
    fixture.componentRef.setInput('expenses', [{...expense, isPaid: true}]);
    expect(fixture.componentInstance.balances()).toEqual([]);
  });
});
