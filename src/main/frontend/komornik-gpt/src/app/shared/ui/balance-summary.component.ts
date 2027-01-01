import {AmountDisplayComponent} from './amount-display.component';
import {ChangeDetectionStrategy, Component, computed, input} from '@angular/core';
import {Expense} from '../../core/models/expense.model';

@Component({
  selector: 'app-balance-summary',
  standalone: true,
  imports: [AmountDisplayComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section aria-label="Twoje saldo">
      <span>Twoje saldo</span>
      <div class="balances">
        @for (balance of balances(); track balance.currency) {
          <div>
            <strong>
              <app-amount-display [value]="balance.cents / 100" [currency]="balance.currency" [signed]="true"/>
            </strong>
            {{ balance.cents > 0 ? 'do odbioru' : 'do oddania' }}
          </div>
        } @empty {
          <strong>Saldo zerowe</strong>
        }
      </div>
    </section>
  `,
  styles: [`
    section {
      display: flex;
      align-items: center;
      flex-wrap: wrap;
      gap: 8px 24px;
      padding: 24px var(--app-gutter);
      background: var(--mat-sys-primary-container);
      color: var(--mat-sys-on-primary-container);
      font: var(--mat-sys-label-large);
    }

    section > span {
      font-size: clamp(18px, 2vw, 22px);
      line-height: 1.3;
      font-weight: 700;
    }

    .balances {
      min-width: 0;
      margin-left: auto;
      display: grid;
      gap: 6px;
    }

    .balances div {
      display: grid;
      grid-template-columns: minmax(0, 1fr) 7em;
      align-items: center;
      gap: 8px;
    }

    strong {
      text-align: right;
      overflow-wrap: anywhere;
    }

    @media (max-width: 480px) {
      section {
        display: grid;
        grid-template-columns: minmax(0, 1fr);
        gap: 8px;
      }

      .balances {
        margin: 0;
      }

      .balances strong {
        text-align: left;
      }
    }

    strong {
      font: var(--mat-sys-headline-medium);
      font-size: clamp(22px, 4vw, 36px);
      font-weight: 800;
      font-variant-numeric: tabular-nums;
      margin-right: 4px;
    }
  `]
})
export class BalanceSummaryComponent {
  readonly expenses = input.required<Expense[]>();
  readonly userId = input.required<number>();
  readonly balances = computed(() => {
    const totals = new Map<string, number>();
    const id = this.userId();
    // Match the server's per-currency settlement before any optional PLN conversion.
    for (const expense of this.expenses()) {
      if (expense.isPaid) continue;
      let cents = expense.payer.id === id ? Math.round(expense.amount * 100) : 0;
      for (const split of expense.splits) {
        if (split.user.id === id) cents -= Math.round(split.amountOwed * 100);
      }
      totals.set(expense.currency, (totals.get(expense.currency) ?? 0) + cents);
    }
    return Array.from(totals, ([currency, cents]) => ({currency, cents})).filter(row => row.cents !== 0);
  });
}
