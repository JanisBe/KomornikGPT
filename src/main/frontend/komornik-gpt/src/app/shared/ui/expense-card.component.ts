import {CategoryIconComponent} from './category-icon.component';
import {AmountDisplayComponent} from './amount-display.component';
import {ChangeDetectionStrategy, Component, input, output} from '@angular/core';
import {DatePipe, DecimalPipe} from '@angular/common';
import {MatButtonModule} from '@angular/material/button';
import {MatMenuModule} from '@angular/material/menu';
import {MatIcon} from '@angular/material/icon';
import {Expense} from '../../core/models/expense.model';

@Component({
  selector: 'app-expense-card',
  standalone: true,
  imports: [
    CategoryIconComponent, AmountDisplayComponent, DatePipe, DecimalPipe, MatButtonModule, MatMenuModule, MatIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let item = expense();
    <article>
      <button class="details" [disabled]="!editable()" (click)="edit.emit()">
        <app-category-icon class="category" [category]="item.category"/>
        <span class="summary">
          <strong>{{ item.description }}</strong>
          <strong class="amount"><app-amount-display [value]="item.amount" [currency]="item.currency"/></strong>
          <span class="meta">
            <span>{{ item.category?.subCategory || 'Ogólne' }}</span>
            <span>Płacił: {{ item.payer.name }}</span>
            @if (showDate()) {
              <span>{{ item.date | date:'shortDate':'':'pl' }}</span>
            }
          </span>
          <span class="state" [class.paid]="item.isPaid">{{ item.isPaid ? 'Rozliczono' : 'Do rozliczenia' }}</span>
        </span>
      </button>
      @if (deletable()) {
        <button mat-icon-button [matMenuTriggerFor]="actions" [attr.aria-label]="'Opcje wydatku ' + item.description">
          <mat-icon>more_vert</mat-icon>
        </button>
        <mat-menu #actions="matMenu">
          <button mat-menu-item (click)="edit.emit()">
            <mat-icon>edit</mat-icon>
            Edytuj
          </button>
          <button mat-menu-item (click)="remove.emit()">
            <mat-icon>delete</mat-icon>
            Usuń
          </button>
        </mat-menu>
      }
      @if (!showDate()) {
        <div class="splits">
          @for (split of item.splits; track split.id) {
            <span [class.owner]="split.user.id === item.payer.id" [class.paid]="split.isPaid">
              {{ split.user.name }} {{ split.amountOwed | number:'1.2-2':'pl' }}
            </span>
          }
        </div>
      }
    </article>
  `,
  styles: [`
    :host {
      display: block;
      background: var(--mat-sys-surface-container-lowest);
    }

    :host + :host {
      border-top: 1px solid var(--mat-sys-outline-variant);
    }

    article {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      padding: 12px;
      gap: 8px;
    }

    .details {
      display: flex;
      flex: 1;
      min-width: 0;
      gap: 12px;
      padding: 0;
      background: transparent;
      color: inherit;
      text-align: left;
      border: none;
      font: var(--mat-sys-body-medium);
      overflow-wrap: anywhere;
    }

    .details:enabled {
      cursor: pointer;
    }

    article:has(.details:enabled:hover), article:focus-within {
      background: var(--app-row-hover);
    }

    .category {
      padding: 10px;
      border-radius: 16px;
      background: var(--mat-sys-secondary-container);
      color: var(--mat-sys-on-secondary-container);
      flex: none;
      box-sizing: content-box;
    }

    .splits {
      display: flex;
      flex-wrap: wrap;
      gap: 4px 10px;
    }

    .summary {
      display: grid;
      grid-template-columns: minmax(0, 1fr) fit-content(55%);
      gap: 2px 8px;
      flex: 1;
      min-width: 0;
      align-items: baseline;
    }

    strong {
      font: var(--mat-sys-title-medium);
    }

    .amount {
      font-size: 16px;
      font-weight: 750;
      text-align: right;
      font-variant-numeric: tabular-nums;
    }

    .meta, .state {
      grid-column: 1 / -1;
    }

    .meta {
      display: flex;
      flex-wrap: wrap;
      gap: 2px 12px;
      color: var(--mat-sys-on-surface-variant);
    }

    .splits {
      width: 100%;
      overflow-wrap: anywhere;
    }

    .state, .splits {
      font: var(--mat-sys-label-medium);
    }

    .splits span {
      background: var(--mat-sys-surface-container);
      border-radius: 12px;
      padding: 4px 10px;
    }

    .splits .owner {
      background: var(--mat-sys-primary-container);
      color: var(--mat-sys-on-primary-container);
    }

    .paid {
      color: var(--app-success);
    }

    .splits .paid {
      background: var(--app-success-container);
      color: var(--app-on-success-container);
    }

    @media (min-width: 769px) {
      .state {
        grid-column: 2;
        grid-row: 2;
        text-align: right;
      }

      .meta {
        grid-column: 1;
      }

      .splits {
        padding-left: 56px;
      }
    }

    @media (max-width: 400px) {
      .category {
        padding: 6px;
      }

      .details {
        gap: 8px;
      }

      strong {
        font: var(--mat-sys-label-large);
      }
    }
  `]
})
export class ExpenseCardComponent {
  readonly expense = input.required<Expense>();
  readonly showDate = input(false);
  readonly editable = input(true);
  readonly deletable = input(false);
  readonly edit = output<void>();
  readonly remove = output<void>();
}
