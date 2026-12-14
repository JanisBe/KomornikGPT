const moneyTerm = String.raw`(?:[0-9]{1,17}(?:[.,][0-9]{0,2})?|[.,][0-9]{1,2})`;
const splitPattern = new RegExp(`^${moneyTerm}$`);
const expressionPattern = new RegExp(`^[+-]?${moneyTerm}(?:[+-]${moneyTerm})*$`);
const signedTerm = new RegExp(`[+-]?${moneyTerm}`, 'g');

export function expenseAmountInCents(value: unknown): number | null {
  const text = String(value ?? '');
  if (!expressionPattern.test(text)) return null;

  const cents = text.match(signedTerm)!.reduce((sum, term) => sum + termInCents(term), 0n);
  const total = Number(cents);
  return total > 0 && Number.isSafeInteger(total) ? total : null;
}

export function splitAmountInCents(value: unknown): number | null {
  const text = String(value ?? '');
  if (!splitPattern.test(text)) return null;

  const cents = Number(termInCents(text));
  return Number.isSafeInteger(cents) ? cents : null;
}

function termInCents(term: string): bigint {
  const [whole, fraction = ''] = term.replace(/^[+-]/, '').split(/[.,]/);
  const cents = BigInt(whole || '0') * 100n + BigInt(fraction.padEnd(2, '0'));
  return term.startsWith('-') ? -cents : cents;
}
