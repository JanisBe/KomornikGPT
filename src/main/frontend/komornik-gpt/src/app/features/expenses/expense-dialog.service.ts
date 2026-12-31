import {inject, Injectable} from '@angular/core';
import {MatDialog} from '@angular/material/dialog';
import {catchError, EMPTY, map, Observable, of, switchMap} from 'rxjs';
import {CreateExpenseDto, Expense} from '../../core/models/expense.model';
import {Group} from '../../core/models/group.model';
import {ExpenseService} from '../../core/services/expense.service';
import {NotificationService} from '../../core/services/notification.service';
import {responsiveDialog} from '../../shared/ui/responsive-dialog';
import {AddExpenseDialogComponent} from './add-expense-dialog/add-expense-dialog.component';

interface EditData {
  group: Group;
  expense: Expense;
  isEdit: true;
}

type EditResult = CreateExpenseDto | { deleted: true };

@Injectable({providedIn: 'root'})
export class ExpenseDialogService {
  private readonly dialog = inject(MatDialog);
  private readonly expenses = inject(ExpenseService);
  private readonly notifications = inject(NotificationService);

  /** Emits once after a successful update or a deletion completed by the dialog. */
  editExpense(group: Group, expense: Expense): Observable<void> {
    return this.dialog.open<AddExpenseDialogComponent, EditData, EditResult>(AddExpenseDialogComponent, {
      ...responsiveDialog,
      data: {group, expense, isEdit: true}
    }).afterClosed().pipe(
      switchMap(result => {
        if (!result) return EMPTY;
        if ('deleted' in result) return of(undefined);
        return this.expenses.updateExpense(expense.id, result).pipe(
          map(() => undefined),
          catchError(() => {
            this.notifications.showError('Nie udało się zaktualizować wydatku');
            return EMPTY;
          })
        );
      })
    );
  }
}
