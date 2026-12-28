import {ExpenseFiltersComponent} from '../../../shared/ui/expense-filters.component';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {compactLayout} from '../../../shared/ui/compact-layout';
import {responsiveDialog} from '../../../shared/ui/responsive-dialog';
import {ExpenseCardComponent} from '../../../shared/ui/expense-card.component';
import {Component, inject, OnInit} from '@angular/core';
import {CommonModule} from '@angular/common';
import {MAT_DIALOG_DATA, MatDialog, MatDialogModule} from '@angular/material/dialog';
import {MatButtonModule} from '@angular/material/button';
import {MatIconModule} from '@angular/material/icon';
import {MatTooltipModule} from '@angular/material/tooltip';
import {Group} from '../../../core/models/group.model';
import {Expense} from '../../../core/models/expense.model';
import {ExpenseService} from '../../../core/services/expense.service';
import {AddExpenseDialogComponent} from '../add-expense-dialog/add-expense-dialog.component';
import {ConfirmDeleteDialogComponent} from './confirm-delete-dialog.component';
import {SettleExpensesDialogComponent} from '../settle-expenses-dialog';
import {CopyUrlButtonComponent} from '../copy-url-button';
import {NotificationService} from '../../../core/services/notification.service';


@Component({
  selector: 'app-view-expenses-dialog',
  standalone: true,
  imports: [ExpenseFiltersComponent, ExpenseCardComponent,
    CommonModule,
    MatDialogModule,
    MatButtonModule,
    MatIconModule,
    MatTooltipModule,
    CopyUrlButtonComponent
  ],
  template: `
    <div class="dialog-container">
      <div class="dialog-header">
        <app-copy-url-button [groupId]="data.group.id" [viewToken]="data.group.viewToken"
                             [groupName]="data.group.name"></app-copy-url-button>
        <h2 mat-dialog-title>Wydatki dla {{ data.group.name }}</h2>
        <button mat-icon-button aria-label="Rozlicz wydatki" (click)="settleExpenses(data.group)">
          <mat-icon>payments</mat-icon>
        </button>
        <button mat-icon-button mat-dialog-close class="close-button">
          <mat-icon>close</mat-icon>
        </button>
      </div>

      <mat-dialog-content>
        <app-expense-filters #filters [items]="expenses"/>
        @for (group of filters.sections(); track group.label) {
          <div class="date-group">
            <div class="date-header">
              {{ group.label }}
            </div>
            @if (compact()) {
              <div class="mobile-list">
                @for (expense of group.expenses; track expense.id) {
                  <app-expense-card [expense]="expense" [editable]="true" [deletable]="true"
                                    (edit)="editExpense(expense)" (remove)="deleteExpense(expense)"/>
                }
              </div>
            } @else {
              <div class="table-wrapper">
                <table class="expense-grid">
                  <thead>
                  <tr>
                    <th>Opis</th>
                    <th>Kategoria</th>
                    <th>Kwota</th>
                    <th>Płacił</th>
                    <th>Kto</th>
                    <th>Akcje</th>
                  </tr>
                  </thead>
                  <tbody>
                    @for (expense of group.expenses; track expense.id) {
                      <tr>
                        <td>
                          <span [matTooltip]="expense.date | date:'medium':'':'pl'" matTooltipPosition="above">
                            {{ expense.description | slice:0:30 }}
                          </span>
                          @if (expense.isPaid) {
                            <mat-icon matTooltip="Uregulowane" class="paid-icon green-icon">check_circle</mat-icon>
                          } @else {
                            <mat-icon matTooltip="Nieuregulowane" color="warn" class="paid-icon">cancel</mat-icon>
                          }
                        </td>
                        <td>
                          <div class="category-cell">
                            <mat-icon
                              [matTooltip]="(expense.category?.mainCategory || 'Bez Kategorii') + ' - ' + (expense.category?.subCategory || 'Ogólne')">
                              {{ expense.category?.icon || 'category' }}
                            </mat-icon>
                            <span class="category-name">{{ expense.category?.subCategory || 'Ogólne' }}</span>
                          </div>
                        </td>
                        <td>{{ expense.amount | number:'1.2-2' }} {{ expense.currency }}</td>
                        <td><span matTooltip="{{expense.payer.email}}">{{ expense.payer.name }}</span></td>
                        <td>
                          <div class="splits-container">
                            @for (split of expense.splits; track split.id) {
                              <div class="split-item" [class.paid]="split.isPaid">
                                <span
                                  matTooltip="{{split.user.email}}">{{ split.user.name }}</span>: {{ split.amountOwed | number:'1.2-2' }}
                              </div>
                            }
                          </div>
                        </td>
                        <td class="actions">
                          <button mat-icon-button color="primary"
                                  (click)="editExpense(expense)"
                                  matTooltip="Edytuj wydatek">
                            <mat-icon>edit</mat-icon>
                          </button>
                          <button mat-icon-button color="warn"
                                  (click)="deleteExpense(expense)"
                                  matTooltip="Skasuj wydatek">
                            <mat-icon>delete</mat-icon>
                          </button>
                        </td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>
            }
          </div>
        }
      </mat-dialog-content>
    </div>
  `,
  styles: [`
    :host {
      display: block;
    }

    .dialog-container {
      display: flex;
      flex-direction: column;
      max-height: 90dvh;
      box-sizing: border-box;
    }

    .row {
      display: flex;
      justify-content: space-between;
      align-items: center;
      cursor: pointer;
    }
    .dialog-header {
      display: flex;
      justify-content: space-between;
      align-items: baseline;
      margin-bottom: 24px;
      background: var(--mat-sys-surface);
      position: sticky;
      top: 0;
      z-index: 3;
    }

    h2 {
      margin: 0;
      font-size: 20px;
      font-weight: 500;
    }

    mat-dialog-content {
      max-height: none;
      overflow: auto;
    }

    @media (max-width: 768px) {
      .dialog-container {
        max-height: 100dvh;
      }

      .dialog-header {
        flex-wrap: wrap;
        align-items: center;
      }

      .dialog-header h2 {
        order: 1;
        width: 100%;
        overflow-wrap: anywhere;
      }

      mat-dialog-content {
        padding: 0 8px;
      }
    }
    .table-wrapper {
      position: relative;
      margin: 0;
      padding: 0;
    }

    table {
      width: 100%;
      border-collapse: collapse;
      margin-bottom: 24px;
    }

    thead {
      position: sticky;
      top: 48px; /* Height of date header */
      z-index: 2;
    }

    th {
      background: var(--mat-sys-surface);
      padding: 12px;
      text-align: left;
      font-weight: 500;
      color: var(--mat-sys-on-surface);
      border-bottom: 1px solid var(--mat-sys-outline-variant);
      white-space: nowrap;
    }

    td {
      padding: 12px;
      border-bottom: 1px solid var(--mat-sys-outline-variant);
      color: var(--mat-sys-on-surface);
    }

    .date-group {
      margin-bottom: 32px;
    }

    .date-header {
      background: var(--mat-sys-surface-container-low);
      color: var(--mat-sys-primary);
      padding: 12px 16px;
      font-size: 16px;
      font-weight: 500;
      border-radius: var(--app-radius-small) var(--app-radius-small) 0 0;
      position: sticky;
      top: 0;
      z-index: 2;
    }

    .splits-container {
      display: flex;
      flex-direction: column;
      gap: 4px;
    }

    .split-item {
      display: flex;
      align-items: center;
      gap: 4px;
      font-size: 0.9em;
      color: var(--mat-sys-on-surface-variant);
    }

    .split-item.paid {
      color: var(--app-success);
    }

    .paid-icon {
      font-size: 16px;
      height: 16px;
      width: 16px;
    }

    .green-icon {
      color: var(--app-success);
    }

    .category-cell {
      display: flex;
      align-items: center;
      gap: 8px;
    }

    .category-name {
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
      max-width: 80px;
      font-size: 0.9em;
    }



    .actions {
      white-space: nowrap;
      text-align: right;
    }
  `]
})
export class ViewExpensesDialogComponent implements OnInit {
  readonly compact = compactLayout();
  expenses: Expense[] = [];

  public data = inject<{ group: Group }>(MAT_DIALOG_DATA);
  private readonly expenseService = inject(ExpenseService);
  private readonly notificationService = inject(NotificationService);
  private readonly dialog = inject(MatDialog);


  ngOnInit() {
    this.loadExpenses();
  }

  private readonly restoreSubscription = this.expenseService.restored$.pipe(takeUntilDestroyed())
    .subscribe(() => this.loadExpenses());

  loadExpenses() {
    this.expenseService.getExpensesByGroup(this.data.group.id).subscribe({
      next: (expenses) => {
        this.expenses = this.expenseService.normalizeExpenseCategories(expenses);
      },
      error: (error) => {
        console.error(error);
        this.notificationService.showError('Error loading expenses');
      }
    });
  }

  deleteExpense(expense: Expense) {
    const dialogRef = this.dialog.open(ConfirmDeleteDialogComponent, {
      data: expense,
      width: '400px'
    });

    dialogRef.afterClosed().subscribe(result => {
      if (result) {
        this.expenseService.deleteExpense(expense.id).subscribe({
          next: () => {
            this.expenses = this.expenses.filter(e => e.id !== expense.id);
          },
          error: (error) => {
            console.error(error);
            this.notificationService.showError('Nie udało się usunąć wydatku');
          }
        });
      }
    });
  }

  editExpense(expense: Expense) {
    const dialogConfig = {
      data: {
        group: this.data.group,
        expense,
        isEdit: true
      },
      ...responsiveDialog
    };

    const dialogRef = this.dialog.open(AddExpenseDialogComponent, dialogConfig);

    dialogRef.afterClosed().subscribe(result => {
      if (result?.deleted) {
        this.loadExpenses();
      } else if (result) {
        this.expenseService.updateExpense(expense.id, result).subscribe({
          next: () => {
            this.notificationService.showSuccess('Zaktualizowano wydatek');
            this.loadExpenses();
          },
          error: (error) => {
            console.error(error);
            this.notificationService.showError('Nie udało się zaktualizować wydatku');
          }
        });
      }
    });
  }

  settleExpenses(group: Group): void {
    const dialogRef = this.dialog.open(SettleExpensesDialogComponent, {
      width: '600px',
      data: {group}
    });
    dialogRef.afterClosed().subscribe(result => {
      if (result) {
        this.notificationService.showSuccess('Wydatki zostały rozliczone!');
      }
    });
  }
}
