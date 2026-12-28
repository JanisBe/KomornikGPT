import {inject, Injectable} from '@angular/core';
import {HttpClient} from '@angular/common/http';
import {environment} from '../../../environments/environment';
import {CreateExpenseDto, Expense} from '../models/expense.model';
import {AuthService} from './auth.service';
import {enumValueToCategory, EXPENSE_CATEGORIES} from '../models/expense-category.model';

export interface ExpenseNote {
  id: number;
  author: string;
  body: string;
  postedAt: string;
  filename: string | null;
  mine: boolean;
}

export interface Draft {
  groupId: number;
  description: string;
  currency: string;
  payerId: number;
  date: string;
  amount: string;
  splits: Record<string, string>;
  category: string;
  comment: string;
}

export function guessCategory(name: string) {
  const lower = name.toLocaleLowerCase('pl');
  const patterns: [RegExp, string][] = [
    [/pizza|restauracj|obiad|kolacj|śniadani|kebab|burger|kawiarn/, 'restaurant'],
    [/spożyw|biedr|biedronk|lidl|żabka|auchan|carrefour|zakupy/, 'shopping_basket'],
    [/czynsz|wynajem|komorne/, 'home'], [/netflix|kino|film/, 'movie'],
    [/spotify|koncert|muzyk/, 'music_note'], [/apteka|lekarz|szpital|leki/, 'medical_services'],
    [/ubezpieczen/, 'security'], [/prezent/, 'card_giftcard'], [/piwo|wino|alkohol/, 'liquor'],
    [/karma|weterynarz/, 'pets'], [/siłowni|basen|sport/, 'sports_soccer']
  ];
  const icon = patterns.find(([pattern]) => pattern.test(lower))?.[1];
  return EXPENSE_CATEGORIES.find(c => c.icon === icon) ??
    EXPENSE_CATEGORIES.find(c => c.subCategory !== 'Inne' && lower.includes(c.subCategory.toLocaleLowerCase('pl')));
}

@Injectable({providedIn: 'root'})
export class ExpenseToolsService {
  private readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  private readonly endpoint = environment.apiUrl + '/v1/expenses';
  private copy?: { owner: number; expense: Expense; groupId: number };

  draft(groupId: number) {
    return this.read<Draft | null>('draft:' + groupId, null);
  }

  saveDraft(value: Draft) {
    const saved = this.write('draft:' + value.groupId, value);
    if (saved) this.write('draft-group', value.groupId);
    return saved;
  }

  draftGroup() {
    return this.read<number | null>('draft-group', null);
  }

  clearDraft(groupId: number) {
    this.write('draft:' + groupId, null);
    if (this.draftGroup() === groupId) this.write('draft-group', null);
  }

  rememberCategory(value?: string) {
    if (!value) return;
    this.write('categories', [...new Set([value, ...this.read<string[]>('categories', [])])].slice(0, 4));
  }

  recent() {
    return this.read<string[]>('categories', []).map(enumValueToCategory);
  }

  duplicate(expense: Expense, groupId: number) {
    const owner = this.auth.getLoggedUser()?.id;
    if (owner) this.copy = {owner, expense, groupId};
  }

  takeCopy() {
    const item = this.copy;
    this.copy = undefined;
    return item?.owner === this.auth.getLoggedUser()?.id ? item : undefined;
  }

  similar(dto: CreateExpenseDto) {
    const expense = {...dto};
    delete expense.note;
    return this.http.post<boolean>(this.endpoint + '/similar', expense);
  }

  form(body: string, file?: File) {
    const data = new FormData();
    data.append('body', body);
    if (file) data.append('file', file);
    return data;
  }

  create(dto: CreateExpenseDto) {
    const {note, ...expense} = dto;
    if (!note) return this.http.post<Expense>(environment.apiUrl + '/expenses', expense);
    const data = this.form(note.body, note.file);
    data.append('expense', new Blob([JSON.stringify(expense)], {type: 'application/json'}));
    return this.http.post<Expense>(this.endpoint + '/with-note', data);
  }

  notes(id: number) {
    return this.http.get<ExpenseNote[]>(this.notesUrl(id));
  }

  add(id: number, body: string, file?: File) {
    return this.http.post<void>(this.notesUrl(id), this.form(body, file));
  }

  remove(id: number, note: number) {
    return this.http.delete<void>(this.notesUrl(id) + '/' + note);
  }

  download(id: number, note: number) {
    return this.http.get(this.notesUrl(id) + '/' + note + '/file', {responseType: 'blob'});
  }

  private key(name: string) {
    const id = this.auth.getLoggedUser()?.id;
    return id ? 'komornik:' + id + ':' + name : null;
  }

  private read<T>(name: string, fallback: T): T {
    const key = this.key(name);
    try {
      return (key && JSON.parse(localStorage.getItem(key) ?? 'null')) ?? fallback;
    } catch {
      return fallback;
    }
  }

  private write(name: string, data: unknown) {
    const key = this.key(name);
    if (!key) return false;
    try {
      if (data === null) localStorage.removeItem(key);
      else localStorage.setItem(key, JSON.stringify(data));
      return true;
    } catch {
      return false;
    }
  }

  private notesUrl(id: number) {
    return this.endpoint + '/' + id + '/notes';
  }
}
