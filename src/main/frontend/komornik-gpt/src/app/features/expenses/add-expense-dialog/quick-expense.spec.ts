import {describe, expect, it} from 'vitest';
import {Currency} from '../../../core/models/currency.model';
import {Group} from '../../../core/models/group.model';
import {User} from '../../../core/models/user.model';
import {GroupStyleService} from '../../../core/services/group-style.service';
import {parseQuickExpense, previewQuickGroup} from './quick-expense';

const members = ['Jan', 'Ania', 'Marek'].map((name, i) => ({id: i + 1, name, username: name + 'x'} as User));
const home: Group = {id: 1, name: 'Dom', members, currencies: [Currency.PLN], defaultCurrency: Currency.PLN};
const trip: Group = {
  ...home,
  id: 2,
  name: 'Dom w Łodzi',
  currencies: [Currency.EUR, Currency.USD],
  defaultCurrency: Currency.EUR
};
const now = new Date(2026, 0, 1, 13);
it('uses only an unambiguous active default and respects an explicit group', () => {
  const styles = new GroupStyleService();
  const groups = [home, trip];
  const read = (text = 'biedronka 100') =>
    parseQuickExpense(text, styles.ordered(groups), styles.quickDefault(groups), 1, now);
  expect(read()).toHaveProperty('error');
  styles.update({...styles.get(2), pinned: true});
  expect(previewQuickGroup('Dom biedronka 100', groups, trip)).toBe(home);
  expect(previewQuickGroup('#Inna biedronka 100', groups, trip)).toBeNull();
  expect(read()).toMatchObject({group: trip, cents: 10000, currency: Currency.EUR});
  expect(read('Dom biedronka 100')).toMatchObject({group: home, currency: Currency.PLN});
  styles.update({...styles.get(1), pinned: true});
  expect(read()).toHaveProperty('error');
  styles.update({...styles.get(2), archived: true});
  expect(read()).toMatchObject({group: home});
  styles.update({...styles.get(1), pinned: false});
  expect(read()).toMatchObject({group: home});
  styles.update({...styles.get(1), archived: true});
  expect(read()).toHaveProperty('error');
});

const parse = (input: string) => parseQuickExpense(input, [home, trip], home, 1, now);

describe('Polish quick entry', () => {
  it('selects the longest group name before parsing the amount and description', () => {
    expect(parse('dom w lodzi 49,99 Netflix')).toMatchObject({
      group: trip, cents: 4999, currency: 'EUR', description: 'Netflix', participants: members
    });
    expect(parse('Dom w Łodzi: 350 USD hotel')).toMatchObject({currency: 'USD', description: 'hotel'});
    expect(parse('Dom w Łodzi $49,99 Netflix')).toMatchObject({currency: 'USD', cents: 4999});
    expect(parse('Dom w Łodzi Hotel 350€')).toMatchObject({currency: 'EUR', description: 'Hotel'});
  });

  it('understands the payer and inflected names in a full sentence', () => {
    expect(parse('Wczoraj zapłaciłem 150 zł w Biedronce za siebie i Anię')).toMatchObject({
      date: new Date(2025, 11, 31, 13), description: 'Biedronka', cents: 15000,
      payerId: 1, participants: members.slice(0, 2)
    });
    expect(parse('Ania zapłaciła 80 zł za kino')).toMatchObject({description: 'kino', payerId: 2, cents: 8000});
    expect(parse('Pizza 120 zł na wszystkich')).toMatchObject({description: 'Pizza', participants: members});
    expect(parse('Ania zapłaciła 80 zł za kino dla siebie i Marka.')).toMatchObject({
      description: 'kino', payerId: 2, participants: members.slice(1)
    });
    expect(parse('Bilety na koncert 50 zł')).toMatchObject({description: 'Bilety na koncert'});
    expect(parse('Pizza 10 za Jana , Anię i Marka')).toMatchObject({participants: members});
    expect(parse('Pizza 10 dla Ania i Marka')).toMatchObject({participants: members.slice(1)});
  });

  it('computes in cents and resolves local dates', () => {
    expect(parse('Zakupy 120 + 35 + 18')).toMatchObject({cents: 17300});
    expect(parse('W środę, kino 20 zł')).toMatchObject({description: 'kino', date: new Date(2025, 11, 31, 13)});
    expect(parse('Kino 20 w srode')).toMatchObject({date: new Date(2025, 11, 31, 13)});
    expect(parse('W piątek paliwo 250 zł')).toMatchObject({date: new Date(2025, 11, 26, 13)});
    expect(parse('Przedwczoraj paliwo 250')).toMatchObject({date: new Date(2025, 11, 30, 13)});
    expect(parse('Obiad 20,30-0,10 29.02.2024')).toMatchObject({date: new Date(2024, 1, 29, 13), cents: 2020});
  });

  it.each(['Dom 10', 'Sam opis', 'Kino 15 20', 'Pizza 0', 'Pizza -10', 'Pizza 4.123',
    'Pizza 2+3*4', 'Pizza 15 EUR', 'Pizza 10 dla Zosi', 'Pizza 10 za Zosię', 'Zosia zapłaciła 10 za kino',
    'Dom 15 obiad 31.02.2026', '#Nieznana 30 Zakupy', 'Obiad 20 wczoraj dziś'])('rejects %s', text => {
    expect(parse(text)).toHaveProperty('error');
  });

  it('does not guess between duplicate groups or payers', () => {
    expect(parseQuickExpense('Dom 20 Kino', [home, {...home, id: 3}], home, 1)).toHaveProperty('error');
    const duplicate = {...home, members: [...members, {...members[1], id: 5}]};
    expect(parseQuickExpense('Ania zapłaciła 20 za kino', [duplicate], duplicate, 1)).toHaveProperty('error');
  });
});
