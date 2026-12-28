import {ExpenseToolsService} from '../../core/services/expense-tools.service';
import {ChangeDetectionStrategy, Component, computed, inject, signal} from '@angular/core';
import {MAT_BOTTOM_SHEET_DATA, MatBottomSheetRef} from '@angular/material/bottom-sheet';
import {MatButtonModule} from '@angular/material/button';
import {MatIcon} from '@angular/material/icon';
import {
  ENTERTAINMENT,
  EXPENSE_CATEGORIES,
  ExpenseCategory,
  FOOD_DRINKS,
  HOME,
  LIFE
} from '../../core/models/expense-category.model';

@Component({
  selector: 'app-category-picker',
  standalone: true,
  imports: [MatButtonModule, MatIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header>
      @if (group()) {
        <button mat-icon-button aria-label="Wróć do kategorii" (click)="group.set(null)">
          <mat-icon>arrow_back</mat-icon>
        </button>
      }
      <h2 aria-live="polite">{{ group() ?? 'Kategoria wydatku' }}</h2>
      <button mat-icon-button aria-label="Zamknij" (click)="sheet.dismiss()">
        <mat-icon>close</mat-icon>
      </button>
    </header>
    <div class="choices">
      @if (!group() && recent.length) {
        <h3>Ostatnio używane</h3>
        @for (item of recent; track $index) {
          <button type="button" (click)="sheet.dismiss(item)">
            <mat-icon>{{ item.icon }}</mat-icon>{{ item.subCategory }}
          </button>
        }
        <h3>Wszystkie kategorie</h3>
      }
      @for (item of choices(); track item) {
        <button type="button" (click)="choose(item)" [class.selected]="isSelected(item)">
          <mat-icon>{{ group() ? item.icon : icons[item.mainCategory] || 'category' }}</mat-icon>
          {{ group() ? item.subCategory : item.mainCategory }}
          @if (isSelected(item)) {
            <mat-icon aria-label="Wybrano" aria-hidden="false">check</mat-icon>
          }
        </button>
      }
    </div>
  `,
  styles: [`
    :host {
      display: block;
      min-width: min(440px, 80vw);
    }

    header, button {
      display: flex;
      align-items: center;
      gap: 12px;
    }

    h2 {
      font: var(--mat-sys-title-large);
      flex: 1;
      margin: 12px 0;
    }

    .choices {
      max-height: 60dvh;
      overflow-y: auto;
      padding-bottom: env(safe-area-inset-bottom);
    }

    h3 { font:var(--mat-sys-label-large); margin:12px 16px 4px; color:var(--mat-sys-primary); }
    .choices button {
      background: transparent;
      color: inherit;
      border: none;
      width: 100%;
      padding: 16px;
      border-radius: 16px;
      cursor: pointer;
      font: var(--mat-sys-body-large);
    }

    .choices button:hover, .choices .selected {
      background: var(--mat-sys-primary-container);
      color: var(--mat-sys-on-primary-container);
    }

    mat-icon:last-child:not(:first-child) {
      margin-left: auto;
    }
  `]
})
export class CategoryPickerComponent {
  readonly recent = inject(ExpenseToolsService).recent();
  readonly sheet = inject(MatBottomSheetRef<CategoryPickerComponent, ExpenseCategory>);
  readonly selected = inject<ExpenseCategory>(MAT_BOTTOM_SHEET_DATA);
  readonly group = signal<string | null>(null);
  readonly icons: Record<string, string> = {
    [HOME]: 'home', [ENTERTAINMENT]: 'movie', [LIFE]: 'favorite', [FOOD_DRINKS]: 'restaurant'
  };
  private readonly groups = [...new Map(EXPENSE_CATEGORIES.map(item => [item.mainCategory, item])).values()];
  readonly choices = computed(() => this.group()
    ? EXPENSE_CATEGORIES.filter(item => item.mainCategory === this.group())
    : this.groups);

  isSelected(item: ExpenseCategory): boolean {
    return item.mainCategory === this.selected.mainCategory && (!this.group() || item.subCategory === this.selected.subCategory);
  }

  choose(item: ExpenseCategory): void {
    if (this.group() || !item.parentCategory) {
      this.sheet.dismiss(item);
    } else {
      this.group.set(item.mainCategory);
    }
  }
}
