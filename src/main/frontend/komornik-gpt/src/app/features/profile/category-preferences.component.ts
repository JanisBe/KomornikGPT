import {CategoryIconComponent} from '../../shared/ui/category-icon.component';
import {ChangeDetectionStrategy, Component, computed, inject, signal, viewChild} from '@angular/core';
import {MatButtonModule} from '@angular/material/button';
import {MatCheckboxModule} from '@angular/material/checkbox';
import {MatDialog} from '@angular/material/dialog';
import {MatExpansionModule} from '@angular/material/expansion';
import {MatFormFieldModule} from '@angular/material/form-field';
import {MatIcon} from '@angular/material/icon';
import {MatInputModule} from '@angular/material/input';
import {MatSelect, MatSelectModule} from '@angular/material/select';
import {Observable} from 'rxjs';
import {
  CategoryEntry,
  categoryKey,
  CategoryPreferencesService,
  CategorySettings,
  CategoryUpdate
} from '../../core/services/category-preferences.service';
import {NotificationService} from '../../core/services/notification.service';
import {categoryToEnumValue, enumValueToCategory, EXPENSE_CATEGORIES} from '../../core/models/expense-category.model';
import {ConfirmDialogComponent} from '../../shared/ui/confirm-dialog.component';

@Component({
  selector: 'app-category-preferences',
  standalone: true,
  imports: [
    CategoryIconComponent, MatButtonModule, MatCheckboxModule, MatExpansionModule, MatFormFieldModule, MatIcon, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <mat-expansion-panel (opened)="load()">
      <mat-expansion-panel-header>
        <mat-panel-title>Kategorie wydatków</mat-panel-title>
      </mat-expansion-panel-header>
      @if (settings(); as data) {
        <mat-checkbox [checked]="data.automatic" [disabled]="busy()" (change)="save({automatic: $event.checked})">
          Automatycznie wybieraj kategorię
        </mat-checkbox>
        <p>Własne reguły działają od razu. Dla innych nazw potrzeba co najmniej 3 zapisów i 90% zgodności.
          Po wyłączeniu nadal zobaczysz podpowiedzi.</p>
        <h3>{{ editing() ? 'Zmień kategorię' : 'Nowa reguła' }}</h3>
        <div class="editor">
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label>Nazwa wydatku</mat-label>
            <input matInput maxlength="255" placeholder="np. Biedronka" [readOnly]="editing()" [disabled]="busy()"
                   [value]="name()" (input)="name.set($any($event.target).value)"/>
          </mat-form-field>
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label>Kategoria</mat-label>
            <mat-select [value]="category()" [disabled]="busy()" (selectionChange)="category.set($event.value)">
              @for (item of categories; track item) {
                <mat-option [value]="code(item)">
                  <app-category-icon class="inline" [category]="item"/>
                  {{ item.mainCategory }} · {{ item.subCategory }}
                </mat-option>
              }
            </mat-select>
          </mat-form-field>
        </div>
        <div class="actions">
          @if (editing()) {
            <button mat-button [disabled]="busy()" (click)="reset()">Anuluj</button>
          }
          <button mat-flat-button [disabled]="busy() || key().length < 2 || !category()"
                  (click)="save({name: name(), category: category()})">Zapisz regułę</button>
        </div>
        <h3>Reguły i historia</h3>
        @if (data.entries.length > 6) {
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label>Szukaj nazwy</mat-label>
            <input matInput type="search" [value]="query()" (input)="query.set($any($event.target).value)"/>
          </mat-form-field>
        }
        @for (entry of visible(); track entry.name) {
          @let top = label(entry.choices[0].category);
          <div class="entry">
            <app-category-icon [category]="top"/>
            <div class="description">
              <strong>{{ entry.name }}</strong>
              <span>{{ top.mainCategory }} · {{ top.subCategory }}</span>
              <small>{{ entry.rule ? 'Własna reguła' : 'Historia · ' + entry.choices[0].percent + '%' }}</small>
            </div>
            <button mat-icon-button [disabled]="busy()" [attr.aria-label]="'Zmień kategorię dla ' + entry.name"
                    (click)="edit(entry)"><mat-icon>edit</mat-icon></button>
            <button mat-icon-button [disabled]="busy()" [attr.aria-label]="'Zapomnij ' + entry.name"
                    (click)="forget(entry)"><mat-icon>delete_outline</mat-icon></button>
          </div>
        } @empty {
          <p>{{ data.entries.length ? 'Brak pasujących nazw.' : 'Tu pojawią się Twoje reguły i zapamiętane wybory.' }}</p>
        }
        @if (visible().length < filtered().length) {
          <button mat-button (click)="limit.set(limit() + 10)">Pokaż więcej</button>
        }
      } @else if (!busy()) {
        <button mat-button (click)="load()">Spróbuj ponownie</button>
      }
      @if (busy()) { <p role="status">Przetwarzanie…</p> }
    </mat-expansion-panel>
  `,
  styles: [`
    :host { display: block; margin-top: 20px; }
    mat-expansion-panel { background: var(--mat-sys-surface); border: 1px solid var(--mat-sys-outline-variant); box-shadow: none; }
    h3 { font: var(--mat-sys-title-medium); margin: 20px 0 12px; }
    p, span, small { color: var(--mat-sys-on-surface-variant); font: var(--mat-sys-body-medium); }
    small { color: var(--mat-sys-primary); font: var(--mat-sys-label-medium); }
    .editor { display: grid; gap: 12px; grid-template-columns: repeat(auto-fit,minmax(min(100%,210px),1fr)); }
    mat-form-field { width: 100%; min-width: 0; }
    .actions, .entry { display: flex; align-items: center; gap: 4px; padding-block: 12px; }
    .actions { justify-content: flex-end; flex-wrap: wrap; }
    .entry + .entry { border-top: 1px solid var(--mat-sys-outline-variant); }
    .description { display: grid; flex: 1; min-width: 0; overflow-wrap: anywhere; }
    .entry > app-category-icon { margin-right: 8px; color: var(--mat-sys-primary); }
    strong::first-letter { text-transform: uppercase; }
    @media (max-width: 480px) { .entry > app-category-icon { display: none; } }
  `]
})
export class CategoryPreferencesComponent {
  readonly categories = EXPENSE_CATEGORIES.slice(1);
  readonly code = categoryToEnumValue;
  readonly label = enumValueToCategory;
  readonly busy = signal(false);
  readonly editing = signal(false);
  readonly settings = signal<CategorySettings | null>(null);
  readonly name = signal('');
  readonly key = computed(() => categoryKey(this.name()));
  readonly category = signal('');
  readonly limit = signal(10);
  readonly query = signal('');
  readonly filtered = computed(() => {
    const entries = this.settings()?.entries ?? [];
    const query = entries.length > 6 ? categoryKey(this.query()) : '';
    return entries.filter(e => e.name.includes(query)).sort((a, b) => Number(b.rule) - Number(a.rule));
  });
  readonly visible = computed(() => this.filtered().slice(0, this.limit()));
  private readonly api = inject(CategoryPreferencesService);
  private readonly notification = inject(NotificationService);
  private readonly dialog = inject(MatDialog);
  private readonly editor = viewChild(MatSelect);

  load() {
    if (!this.settings() && !this.busy()) this.request(this.api.load(), false);
  }

  edit(entry: CategoryEntry) {
    this.name.set(entry.name);
    this.category.set(entry.choices[0].category);
    this.editing.set(true);
    this.editor()?.focus();
  }

  reset() {
    this.name.set('');
    this.category.set('');
    this.editing.set(false);
  }

  forget(entry: CategoryEntry) {
    ConfirmDialogComponent.ask(this.dialog, {
      title: 'Zapomnij nazwę „' + entry.name + '”',
      message: 'Usuniemy regułę i pominiemy dotychczasowe wybory dla tej nazwy. Wydatki pozostaną bez zmian.',
      action: 'Zapomnij', destructive: true
    }).subscribe(ok => {
      if (ok) this.save({name: entry.name, forget: true});
    });
  }

  save(change: CategoryUpdate) {
    this.request(this.api.update(change), true, !('automatic' in change));
  }

  private request(request: Observable<CategorySettings>, saving: boolean, clearEditor = false) {
    this.busy.set(true);
    request.subscribe({
      next: settings => {
        this.settings.set(settings);
        this.busy.set(false);
        if (saving) {
          if (clearEditor) this.reset();
          this.notification.showSuccess('Zapisano preferencje kategorii.');
        }
      },
      error: () => {
        this.busy.set(false);
        this.notification.showError('Nie udało się ' + (saving ? 'zapisać' : 'pobrać') + ' preferencji kategorii.');
      }
    });
  }
}
