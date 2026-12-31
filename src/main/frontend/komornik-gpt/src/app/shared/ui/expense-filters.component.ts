import {CategoryIconComponent} from './category-icon.component';
import {ChangeDetectionStrategy, Component, computed, input, linkedSignal, signal} from '@angular/core';
import {MatButtonModule} from '@angular/material/button';
import {MatCheckboxModule} from '@angular/material/checkbox';
import {MatFormFieldModule} from '@angular/material/form-field';
import {MatInputModule} from '@angular/material/input';
import {MatSelectModule} from '@angular/material/select';
import {MatIcon} from '@angular/material/icon';
import {DATE_PROVIDERS} from '../../core/config/date.config';
import {MatDatepickerModule} from '@angular/material/datepicker';
import {compactLayout} from './compact-layout';
import {Expense} from '../../core/models/expense.model';

export const initialFilters = {
  query: '', person: 0, category: '', currency: '', from: '', to: '', unpaid: false,
  sort: 'newest', group: 'day'
};

const category = (e: Expense) => e.category ? e.category.mainCategory + ' / ' + e.category.subCategory : 'Ogólne';
const localDay = new Intl.DateTimeFormat('sv-SE', {year: 'numeric', month: '2-digit', day: '2-digit'});
const month = new Intl.DateTimeFormat('pl-PL', {year: 'numeric', month: 'long'});
const normalize = (s: string) => s.toLocaleLowerCase('pl').normalize('NFD').replace(/\p{M}/gu, '').replaceAll('ł', 'l');

export function filterExpenses(expenses: Expense[], f: typeof initialFilters) {
  const query = normalize(f.query.trim());
  const filtered = expenses.filter(e => {
    const day = localDay.format(new Date(e.date));
    return normalize(e.description).includes(query) && (!f.unpaid || !e.isPaid)
      && (!f.person || e.payer.id === f.person || e.splits.some(s => s.user.id === f.person && s.amountOwed > 0))
      && (!f.category || category(e) === f.category) && (!f.currency || e.currency === f.currency)
      && (!f.from || day >= f.from) && (!f.to || day <= f.to);
  });
  filtered.sort((a, b) => {
    if (f.sort === 'high') return b.amount - a.amount;
    if (f.sort === 'low') return a.amount - b.amount;
    const diff = +new Date(b.date) - +new Date(a.date);
    return f.sort === 'oldest' ? -diff : diff;
  });
  const result = new Map<string, Expense[]>();
  for (const e of filtered) {
    const date = new Date(e.date);
    const key = f.group === 'group' ? String(e.group.id) : f.group === 'day' ? date.toLocaleDateString('pl-PL') : f.group === 'month' ? month.format(date) :
      f.group === 'category' ? category(e) : 'Wszystkie wydatki';
    if (!result.has(key)) result.set(key, []);
    result.get(key)!.push(e);
  }
  return Array.from(result, ([label, expenses]) => ({
    label: f.group === 'group' ? expenses[0].group.name : label,
    expenses
  }));
}

@Component({
  selector: 'app-expense-filters',
  standalone: true,
  imports: [
    CategoryIconComponent, MatButtonModule, MatCheckboxModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatIcon,
    MatDatepickerModule],
  providers: DATE_PROVIDERS,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (items().length) {
      @let f = filters();
      <div class="toolbar">
        <mat-form-field appearance="outline" subscriptSizing="dynamic">
          <mat-label>Szukaj wydatku</mat-label>
          <mat-icon matPrefix>search</mat-icon>
          <input matInput type="search" [value]="f.query" (input)="change({query: $any($event.target).value})"/>
        </mat-form-field>
        <button mat-stroked-button [attr.aria-expanded]="expanded()" (click)="expanded.set(!expanded())">
          <mat-icon>tune</mat-icon>
          Filtry
        </button>
        @if (active()) {
          <button mat-button (click)="filters.set(defaults)">Wyczyść</button>
        }
      </div>
      @if (expanded()) {
        <div class="options">
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label>Osoba</mat-label>
            <mat-select [value]="f.person" (selectionChange)="change({person: $event.value})">
              <mat-option [value]="0">Wszyscy</mat-option>
              @for (person of people(); track person.id) {
                <mat-option [value]="person.id">{{ person.name }} {{ person.surname }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label>Kategoria</mat-label>
            <mat-select [value]="f.category" (selectionChange)="change({category: $event.value})">
              <mat-option value="">Wszystkie</mat-option>
              @for (entry of categories(); track entry.label) {
                <mat-option [value]="entry.label">
                  <app-category-icon class="inline" [category]="entry.item"/>
                  {{ entry.label }}
                </mat-option>
              }
            </mat-select>
          </mat-form-field>
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label>Waluta</mat-label>
            <mat-select [value]="f.currency" (selectionChange)="change({currency: $event.value})">
              <mat-option value="">Wszystkie</mat-option>
              @for (code of currencies(); track code) {
                <mat-option [value]="code">{{ code }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label>Od</mat-label>
            <input matInput [matDatepicker]="fromPicker" [value]="f.from ? f.from + 'T00:00:00' : null"
                   (dateChange)="changeDate('from', $event.value)"/>
            <mat-datepicker-toggle matIconSuffix [for]="fromPicker"/>
            <mat-datepicker #fromPicker [touchUi]="compact()"/>
          </mat-form-field>
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label>Do</mat-label>
            <input matInput [matDatepicker]="toPicker" [value]="f.to ? f.to + 'T00:00:00' : null"
                   (dateChange)="changeDate('to', $event.value)"/>
            <mat-datepicker-toggle matIconSuffix [for]="toPicker"/>
            <mat-datepicker #toPicker [touchUi]="compact()"/>
          </mat-form-field>
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label>Sortowanie</mat-label>
            <mat-select [value]="f.sort" (selectionChange)="sort($event.value)">
              <mat-option value="newest">Najnowsze</mat-option>
              <mat-option value="oldest">Najstarsze</mat-option>
              <mat-option value="high">Kwota malejąco</mat-option>
              <mat-option value="low">Kwota rosnąco</mat-option>
            </mat-select>
          </mat-form-field>
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label>Grupowanie</mat-label>
            <mat-select [value]="f.group" (selectionChange)="change({group: $event.value})">
              @if (byGroup()) {
                <mat-option value="group">Grupy</mat-option>
              }
              <mat-option value="day">Dni</mat-option>
              <mat-option value="month">Miesiące</mat-option>
              <mat-option value="category">Kategorie</mat-option>
              <mat-option value="none">Bez grupowania</mat-option>
            </mat-select>
          </mat-form-field>
          <mat-checkbox [checked]="f.unpaid" (change)="change({unpaid: $event.checked})">Tylko nierozliczone
          </mat-checkbox>
        </div>
      }
      @if (f.from && f.to && f.from > f.to) {
        <p role="alert">Data końcowa jest wcześniejsza od początkowej.</p>
      } @else if (active()) {
        <p role="status">Wyniki: {{ count() }} z {{ items().length }}</p>
      }
    }
  `,
  styles: [`
    :host {
      display: block;
      margin-bottom: 16px;
    }

    .toolbar {
      display: flex;
      align-items: center;
      flex-wrap: wrap;
      gap: 8px;
    }

    mat-form-field {
      min-width: 0;
      flex: 1 1 152px;
    }

    .options {
      display: grid;
      grid-template-columns:repeat(auto-fit, minmax(min(100%, 180px), 1fr));
      gap: 12px;
      align-items: center;
      margin-top: 16px;
    }

    p {
      margin: 8px 0;
      font: var(--mat-sys-body-medium);
    }
  `]
})
export class ExpenseFiltersComponent {
  readonly compact = compactLayout();

  changeDate(field: 'from' | 'to', date: Date | null) {
    this.change({[field]: date ? localDay.format(date) : ''});
  }

  readonly items = input.required<Expense[]>();
  readonly byGroup = input(false);
  readonly expanded = signal(false);
  readonly filters = linkedSignal(() => this.defaults);
  readonly active = computed(() => Object.keys(initialFilters).some(k =>
    this.filters()[k as keyof typeof initialFilters] !== this.defaults[k as keyof typeof initialFilters]));
  readonly sections = computed(() => filterExpenses(this.items(), this.filters()));
  readonly count = computed(() => this.sections().reduce((n, s) => n + s.expenses.length, 0));
  readonly currencies = computed(() => [...new Set(this.items().map(e => e.currency))].sort((a, b) => a.localeCompare(b)));
  readonly categories = computed(() => {
    const items = new Map(this.items().map(expense => [category(expense), expense.category]));
    return [...items].map(([label, item]) => ({label, item})).sort((a, b) => a.label.localeCompare(b.label));
  });
  readonly people = computed(() => [...new Map(this.items().flatMap(e =>
    [e.payer, ...e.splits.map(s => s.user)]).map(user => [user.id, user])).values()]);

  get defaults() {
    return {...initialFilters, group: this.byGroup() ? 'group' : 'day'};
  }

  change(value: Partial<typeof initialFilters>) {
    this.filters.update(current => ({...current, ...value}));
  }

  sort(sort: string) {
    this.change(sort === 'high' || sort === 'low' ? {sort, group: 'none'} : {sort});
  }
}
