import {ChangeDetectionStrategy, Component, computed, input} from '@angular/core';
import {categoryToEnumValue, ExpenseCategory} from '../../core/models/expense-category.model';
import {categoryPaths} from './category-paths';

@Component({
  selector: 'app-category-icon',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {'aria-hidden': 'true'},
  template: `
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"
         stroke-linecap="round" stroke-linejoin="round" focusable="false">
      <path [attr.d]="path()"/>
    </svg>
  `,
  styles: [`
    :host {
      display: inline-flex;
      width: 24px;
      height: 24px;
      flex: none;
      vertical-align: middle;
    }

    svg { width: 100%; height: 100%; }
    :host(.inline) { width: 20px; height: 20px; margin-inline-end: 8px; }
  `]
})
export class CategoryIconComponent {
  readonly category = input<ExpenseCategory | null>();
  readonly main = input(false);
  readonly path = computed(() => {
    const category = this.category();
    const code = category ? categoryToEnumValue(category) : 'NO_CATEGORY_GENERAL';
    const key = this.main() ? code.split('_')[0] : code;
    return categoryPaths[key] ?? categoryPaths['NO_CATEGORY_GENERAL'];
  });
}
