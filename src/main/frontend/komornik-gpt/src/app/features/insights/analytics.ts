import {Analytics, Entry} from '../../core/models/insights.model';

const cents = (value: number) => Math.round(value * 100);
const sum = (rows: Entry[], field: 'myShare' | 'amount') => rows.reduce((s, e) => s + cents(e[field]), 0);

function breakdown(rows: Entry[], key: (entry: Entry) => string | number, label: (entry: Entry) => string,
                   field: 'myShare' | 'amount' | 'count') {
  const values = new Map<string | number, { label: string; value: number }>();
  for (const e of rows) {
    const id = key(e);
    const value = (values.get(id)?.value ?? 0) + (field === 'count' ? 1 : cents(e[field]));
    values.set(id, {label: label(e), value});
  }
  return [...values.values()].filter(x => x.value !== 0).sort((a, b) => b.value - a.value);
}

export function summarize(data: Analytics, user: number, group: number, currency: string, month: string) {
  const all = data.entries.filter(e => (!group || e.groupId === group) && e.currency === currency);
  const rows = all.filter(e => e.date.startsWith(month));
  const total = sum(rows, 'amount');
  const personal = sum(rows, 'myShare');
  const dates = rows.map(e => e.date.slice(0, 10)).sort((a, b) => a.localeCompare(b));
  const days = dates.length ? 1 + (Date.parse(dates[dates.length - 1]) - Date.parse(dates[0])) / 86400000 : 0;
  const count = new Set(rows.flatMap(e => e.participants)).size;
  const months = breakdown(all, e => e.date.slice(0, 7), e => e.date.slice(0, 7), 'myShare')
    .sort((a, b) => b.label.localeCompare(a.label));
  const byMonth = new Map<string, number>();
  for (const m of data.movements) {
    if ((!group || m.groupId === group) && m.currency === currency) {
      byMonth.set(m.month, (byMonth.get(m.month) ?? 0) + cents(m.change));
    }
  }
  const unpaid = all.filter(e => !e.paid);
  let balance = sum(unpaid.filter(e => e.payerId === user), 'amount') - sum(unpaid, 'myShare');
  const history = [...byMonth.keys()].sort((a, b) => a.localeCompare(b)).reverse().map(label => {
    const value = balance;
    balance -= byMonth.get(label) ?? 0;
    return {label, value};
  });
  const own = breakdown(rows, e => e.category, e => e.category, 'myShare');
  const categories = breakdown(rows, e => e.category, e => e.category, 'amount');
  const payers = breakdown(rows, e => e.payerId, e => e.payer, 'amount');
  const frequency = breakdown(rows.filter(e => e.myShare > 0), e => e.category, e => e.category, 'count');
  const sections = [
    {heading: 'Moje koszty według kategorii', items: own, scale: personal},
    {heading: 'Wszystkie wydatki według kategorii', items: categories, scale: total},
    {heading: 'Udział płatników', items: payers, scale: total},
    {
      heading: 'Największe wydatki', items: [...rows].sort((a, b) => b.amount - a.amount).slice(0, 5)
        .map(e => ({label: e.title, value: cents(e.amount)})), scale: total
    },
    {heading: 'Moje najczęstsze kategorie', items: frequency, scale: frequency[0]?.value || 1, frequency: true}
  ];
  return {
    total, personal, paid: sum(rows.filter(e => e.payerId === user), 'amount'),
    average: count ? Math.round(total / count) : 0, daily: days ? Math.round(total / days) : 0,
    days, count, sections, months, history, size: rows.length
  };
}
