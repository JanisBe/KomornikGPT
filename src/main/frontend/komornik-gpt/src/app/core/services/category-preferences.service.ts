import {HttpClient} from '@angular/common/http';
import {inject, Injectable} from '@angular/core';
import {catchError, of, tap, throwError} from 'rxjs';
import {environment} from '../../../environments/environment';
import {AuthService} from './auth.service';
import {guessCategory} from './expense-tools.service';
import {enumValueToCategory, ExpenseCategory} from '../models/expense-category.model';

export interface CategoryEntry {
  name: string;
  rule: boolean;
  count: number;
  choices: { category: string; percent: number }[];
}

export interface CategorySettings {
  automatic: boolean;
  entries: CategoryEntry[];
}

export type CategoryUpdate = { automatic: boolean } | { name: string; category: string } | {
  name: string;
  forget: true
};

export interface CategoryHint {
  categories: ExpenseCategory[];
  source: string;
  automatic: boolean;
}

export function categoryKey(text: string) {
  return text.toLowerCase().replaceAll('ł', 'l').normalize('NFD')
    .replace(/\p{M}/gu, '').replace(/[^\p{L}]+/gu, ' ').trim();
}

// Bounded Levenshtein distance for long names only.
function similar(a: string, b: string) {
  if (Math.min(a.length, b.length) < 5 || Math.max(a.length, b.length) > 64) return false;
  const limit = Math.min(a.length, b.length) >= 8 ? 2 : 1;
  if (Math.abs(a.length - b.length) > limit) return false;
  let previous = Array.from({length: b.length + 1}, (_, i) => i);
  for (let i = 1; i <= a.length; i++) {
    const row = [i];
    for (let j = 1; j <= b.length; j++) {
      row.push(Math.min(row[j - 1] + 1, previous[j] + 1, previous[j - 1] + Number(a[i - 1] !== b[j - 1])));
    }
    if (Math.min(...row) > limit) return false;
    previous = row;
  }
  return previous[b.length] <= limit;
}

export function suggestCategory(text: string, settings: CategorySettings): CategoryHint | undefined {
  const name = categoryKey(text);
  if (name.length < 2) return;
  const entries = settings.entries;
  const phrase = entries.filter(e => e.name === name ||
    (e.name.length >= 3 && (' ' + name + ' ').includes(' ' + e.name + ' ')))
    .sort((a, b) => Number(b.rule) - Number(a.rule) || b.name.length - a.name.length)[0];
  const entry = phrase ?? entries.find(e => similar(name, e.name));
  if (!entry) {
    const category = guessCategory(text);
    return category ? {categories: [category], source: 'Na podstawie nazwy', automatic: false} : undefined;
  }
  const best = entry.choices[0];
  if (!best || best.percent < 30) return;
  const categories = entry.choices.slice(0, best.percent >= 60 ? 1 : 3).map(c => enumValueToCategory(c.category));
  const automatic = settings.automatic && !!phrase && (entry.rule || (entry.count >= 3 && best.percent >= 90));
  const source = !phrase ? 'Podobna nazwa · ' + entry.name :
    entry.rule ? 'Twoja reguła' : 'Z historii wydatków · ' + best.percent + '%';
  return {categories, source, automatic};
}

@Injectable({providedIn: 'root'})
export class CategoryPreferencesService {
  private readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  private readonly url = environment.apiUrl + '/v1/category-preferences';

  load() {
    const key = this.key();
    return this.http.get<CategorySettings>(this.url).pipe(tap(data => this.cache(key, data)));
  }

  suggestions() {
    const key = this.key();
    return this.load().pipe(catchError(error => {
      if (error.status === 0 && key && key === this.key()) {
        try {
          const value = JSON.parse(localStorage.getItem(key) ?? 'null');
          if (Array.isArray(value?.settings?.entries) && Date.now() - value.time < 86400000) {
            return of<CategorySettings>({...value.settings, automatic: false});
          }
        } catch { /* Fall back to the dictionary. */
        }
      }
      return of<CategorySettings>({automatic: false, entries: []});
    }));
  }

  update(change: CategoryUpdate) {
    const key = this.key();
    if (!key) return throwError(() => new Error('Brak sesji'));
    return this.http.put<CategorySettings>(this.url, change).pipe(tap(data => this.cache(key, data)));
  }

  private key() {
    const id = this.auth.getLoggedUser()?.id;
    return id ? 'komornik:' + id + ':suggestions:v1' : null;
  }

  private cache(key: string | null, settings: CategorySettings) {
    if (!key || key !== this.key()) return;
    try {
      localStorage.setItem(key, JSON.stringify({settings, time: Date.now()}));
    } catch { /* Storage is optional. */
    }
  }
}
