import {expect, it} from 'vitest';
import {Analytics, Entry} from '../../core/models/insights.model';
import {summarize} from './analytics';

const entry: Entry = {
  id: 1, title: 'Nocleg', groupId: 1, category: 'Hotel', currency: 'PLN', amount: 100.15,
  date: '2026-01-30', payer: 'Anna', payerId: 1, myShare: 30.05, paid: false, participants: [1, 2]
};
const data: Analytics = {
  entries: [entry, {...entry, id: 2, date: '2026-02-01', payerId: 2, myShare: 20.10, paid: true},
    {...entry, id: 3, currency: 'EUR'}, {...entry, id: 4, groupId: 2}],
  movements: [
    {groupId: 1, currency: 'PLN', month: '2026-02', change: 20.10},
    {groupId: 1, currency: 'PLN', month: '2026-01', change: 50},
    {groupId: 2, currency: 'PLN', month: '2026-02', change: 70.10}
  ]
};

it('separates personal shares, paid amounts, group membership and currencies', () => {
  const report = summarize(data, 1, 1, 'PLN', '');
  expect(report).toMatchObject({total: 20030, paid: 10015, personal: 5015, average: 10015, days: 3, count: 2});
  expect(report.history.map(row => row.value)).toEqual([7010, 5000]);
  expect(report.months.map(row => row.value)).toEqual([2010, 3005]);
  expect(report.sections[2].items).toHaveLength(2);
});

it('filters by expense date without confusing settled costs with open debt', () => {
  const report = summarize(data, 1, 1, 'PLN', '2026-02');
  expect(report).toMatchObject({total: 10015, paid: 0, personal: 2010, days: 1});
  expect(summarize(data, 1, 1, 'USD', '')).toMatchObject({size: 0, daily: 0, average: 0});
});
