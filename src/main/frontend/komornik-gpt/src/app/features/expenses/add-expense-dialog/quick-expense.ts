import {Currency} from '../../../core/models/currency.model';
import {Group} from '../../../core/models/group.model';
import {User} from '../../../core/models/user.model';
import {expenseAmountInCents} from './expense-amount';

export interface QuickExpense {
  group: Group;
  description: string;
  cents: number;
  currency: Currency;
  date: Date;
  payerId: number;
  participants: User[];
}

class ParseError extends Error {
}

function fold(value: string) {
  return value.toLowerCase().replaceAll('ł', 'l').normalize('NFD').replace(/\p{M}/gu, '');
}

function clean(value: string) {
  return value.trim().replace(/\s+/g, ' ');
}

function groupPrefix(text: string, groups: Group[], current: Group | null) {
  const explicit = /^(?:grupa\s*:\s*|w grupie\s+|#)/i.test(text);
  const rest = text.replace(/^(?:grupa\s*:\s*|w grupie\s+|#)/i, '');
  const key = fold(rest);
  const matches = groups.filter(group => {
    const name = fold(clean(group.name));
    return name && key.startsWith(name) && /[\s,:;–-]/.test(key.charAt(name.length));
  }).sort((a, b) => clean(b.name).length - clean(a.name).length);
  if (!matches.length) {
    if (explicit || /^[^:]+:/.test(text)) throw new ParseError('Nie rozpoznano grupy. Wybierz ją poniżej i pomiń nazwę we wpisie.');
    return {group: current, rest: text};
  }
  const group = matches[0];
  if (matches[1] && fold(clean(matches[1].name)) === fold(clean(group.name))) {
    throw new ParseError('Kilka grup ma tę nazwę. Wybierz grupę poniżej i pomiń jej nazwę we wpisie.');
  }
  return {group, rest: rest.slice(clean(group.name).length).replace(/^\s*(?:[:,;]|[–-](?=\s))?\s*/, '')};
}

const weekdays = ['niedziele', 'poniedzialek', 'wtorek', 'srode', 'czwartek', 'piatek', 'sobote'];
const datePatterns = [
  /(?<!\S)(?:dzisiaj|dzis|wczoraj|przedwczoraj)(?=[\s,]|$)/g,
  new RegExp(String.raw`(?<!\S)we? (?:${weekdays.join('|')})(?=[\s,]|$)`, 'g'),
  /(?<!\S)(?:\d{1,2}[./]\d{1,2}[./]\d{4}|\d{4}-\d{2}-\d{2})(?=[\s,]|$)/g
];

function extractDate(text: string, now: Date) {
  const normalized = fold(text);
  const matches = datePatterns.flatMap(pattern => [...normalized.matchAll(pattern)]);
  if (matches.length > 1) throw new ParseError('Podaj jedną datę wydatku.');
  const date = new Date(now);
  const match = matches[0];
  if (!match) return {date, rest: text};
  const token = match[0];
  if (/^\d/.test(token)) {
    const parts = token.split(/[./-]/).map(Number);
    if (token.includes('-')) parts.reverse();
    const [day, month, year] = parts;
    date.setFullYear(year, month - 1, day);
    if (year < 1 || date.getMonth() !== month - 1 || date.getDate() !== day) throw new ParseError('Nieprawidłowa data wydatku.');
  } else {
    const weekday = weekdays.indexOf(token.split(' ').at(-1) ?? '');
    const days = weekday >= 0 ? (date.getDay() - weekday + 7) % 7 :
      token === 'wczoraj' ? 1 : token === 'przedwczoraj' ? 2 : 0;
    date.setDate(date.getDate() - days);
  }
  return {
    date,
    rest: clean(text.slice(0, match.index) + ' ' + text.slice(match.index + token.length).replace(/^,/, ''))
  };
}

function matchesPerson(person: User, name: string) {
  const first = fold(person.name ?? '');
  const forms = [first, fold(person.username ?? ''), fold(clean((person.name ?? '') + ' ' + (person.surname ?? '')))];
  if (first.endsWith('a')) forms.push(first.slice(0, -1) + 'e');
  else if (first) forms.push(first + 'a', first.replace(/ek$/, 'ka'));
  return !!name && forms.includes(name);
}

function member(group: Group, value: string, self: number, payer: number) {
  const name = fold(clean(value));
  const id = name === 'siebie' ? payer : ['mnie', 'ja'].includes(name) ? self : null;
  const matches = group.members.filter(person => id !== null ? person.id === id : matchesPerson(person, name));
  if (matches.length !== 1) throw new ParseError('Nie udało się jednoznacznie dopasować osoby „' + value + '”. Podaj login lub imię i nazwisko.');
  return matches[0];
}

const aliases: Record<string, Currency> = {
  zl: Currency.PLN, zlotych: Currency.PLN, zlote: Currency.PLN, zloty: Currency.PLN,
  euro: Currency.EUR, '€': Currency.EUR, '$': Currency.USD, '£': Currency.GBP,
  dolarow: Currency.USD, dolary: Currency.USD, funtow: Currency.GBP
};
const units = new Map([...Object.values(Currency).map(code => [code.toLowerCase(), code] as const), ...Object.entries(aliases)]);
const unit = Array.from(units.keys()).sort((a, b) => b.length - a.length).join('|').replace('$', String.raw`\$`);
const prefixUnit = new RegExp(String.raw`(?:^|\s)(${unit})\s*$`, 'u');
const suffixUnit = new RegExp(String.raw`^\s*(${unit})(?=[\s,;.]|$)`, 'u');

const decimal = String.raw`\d+(?:[.,]\d+)?`;
// clean() collapses whitespace before tokenization.
const amountPattern = new RegExp(String.raw`(?<![\p{L}\d.,+*/-])${decimal}(?: ?[+-] ?${decimal})*(?![\d+*/-])`, 'gu');

function money(text: string, group: Group) {
  const amounts = [...text.matchAll(amountPattern)];
  if (amounts.length !== 1) throw new ParseError('Podaj jedną kwotę lub działanie, np. 120+35+18.');
  const amount = amounts[0];
  const cents = expenseAmountInCents(amount[0].replace(/\s/g, ''));
  if (!cents) throw new ParseError('Kwota musi być dodatnia i mieć najwyżej dwa miejsca po przecinku.');
  let before = text.slice(0, amount.index);
  let after = text.slice(amount.index + amount[0].length);
  const prefix = prefixUnit.exec(fold(before));
  const suffix = suffixUnit.exec(fold(after));
  if (/^[.,]\d/.test(after)) throw new ParseError('Sprawdź separator dziesiętny kwoty.');
  if (prefix && suffix) throw new ParseError('Podaj walutę tylko raz.');
  if (prefix) before = before.slice(0, prefix.index);
  if (suffix) after = after.slice(suffix[0].length);
  if (/[+*/-]\s*$/.test(before) || /^\s*[+*/-]/.test(after) || (!suffix && /^\p{L}/u.test(after))) {
    throw new ParseError('Sprawdź kwotę i walutę, np. 49,99 zł.');
  }
  const code = units.get(suffix?.[1] ?? prefix?.[1] ?? '') ?? group.defaultCurrency ?? group.currencies?.[0] ?? Currency.PLN;
  if (group.currencies?.length && !group.currencies.includes(code) && group.defaultCurrency !== code) {
    throw new ParseError('Grupa „' + group.name + '” nie obsługuje waluty ' + code + '.');
  }
  return {cents, currency: code, before: clean(before), after: clean(after.replace(/^[,;]/, ''))};
}

function resolveEntry(input: string, groups: Group[], current: Group | null, now: Date) {
  const text = clean(input.normalize('NFC')).replace(/[.!?]$/, '');
  const first = groupPrefix(text, groups, current);
  const dated = extractDate(first.rest, now);
  const target = first.rest === text ? groupPrefix(dated.rest, groups, current) : {
    group: first.group,
    rest: dated.rest
  };
  return {...target, date: dated.date, named: first.rest !== text || target.rest !== dated.rest};
}

export function previewQuickGroup(input: string, groups: Group[], current: Group | null) {
  try {
    return resolveEntry(input, groups, current, new Date()).group;
  } catch (error) {
    if (error instanceof ParseError) return null;
    throw error;
  }
}

export function parseQuickExpense(input: string, groups: Group[], current: Group | null, self: number, now = new Date()):
  QuickExpense | { error: string } {
  try {
    const {group, rest, date, named} = resolveEntry(input, groups, current, now);
    if (!group) return {error: 'Wpisz nazwę grupy na początku lub wybierz grupę poniżej.'};
    const amount = money(rest, group);
    const paid = /^(?:(.+?) )?(zaplacilem|zaplacilam|zaplacil|zaplacila|placilem|placilam)(?: (.*))?$/.exec(fold(amount.before));
    if (!paid && amount.before && amount.after && !named &&
      !/^(?:na|dla|za|po|w|we)\s/i.test(amount.after)) {
      return {error: 'Nie rozpoznano grupy przed kwotą. Wybierz ją poniżej albo wpisz sam opis i kwotę.'};
    }
    let payerId = self;
    let before = amount.before;
    if (paid) {
      if (paid[1]) payerId = member(group, before.slice(0, paid[1].length), self, self).id;
      else if (!paid[2].endsWith('m')) return {error: 'Podaj imię osoby, która zapłaciła.'};
      before = paid[3] ? before.slice(-paid[3].length) : '';
    }
    if (!group.members.some(m => m.id === payerId)) return {error: 'Wybierz płatnika z tej grupy.'};
    let description = clean(before.replace(/(?:^|\s)za$/i, '') + ' ' + amount.after)
      .replace(/(?:^| )(?:na wszystkich|dla wszystkich|po równo)$/i, '').trim();
    // The final clause can name participants even when the description contains a preposition.
    const marker = [...fold(description).matchAll(/(?:^| )(dla|za|na) /g)].at(-1);
    let participants = group.members;
    if (marker) {
      const tail = description.slice(marker.index + marker[0].length);
      const names = tail.split(/,| (?:i|oraz) /i).map(name => name.trim());
      const explicit = marker[1] === 'dla' || /^(siebie|mnie|ja)\b/.test(fold(tail)) ||
        (marker.index > 0 && (/^(za|na)\s/i.test(amount.after) || /^\p{Lu}/u.test(tail) ||
          group.members.some(m => matchesPerson(m, fold(names[0])))));
      if (explicit) {
        participants = [...new Set(names.map(name => member(group, name, self, payerId)))];
        description = description.slice(0, marker.index).trim();
      }
    }
    description = description.replace(/^(?:w|we|za)\s+/i, '').replace(/^[,:;]\s*|[.,;:]$/g, '').trim();
    if (fold(description) === 'biedronce') description = 'Biedronka';
    if (!description) return {error: 'Dodaj opis wydatku, np. Biedronka.'};
    return {
      group,
      description,
      cents: amount.cents,
      currency: amount.currency,
      date,
      payerId,
      participants
    };
  } catch (e) {
    if (e instanceof ParseError) return {error: e.message};
    throw e;
  }
}
