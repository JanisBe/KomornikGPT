import {provideHttpClient} from '@angular/common/http';
import {HttpTestingController, provideHttpClientTesting} from '@angular/common/http/testing';
import {TestBed} from '@angular/core/testing';
import {MatDialog} from '@angular/material/dialog';
import {of} from 'rxjs';
import {afterEach, expect, it, vi} from 'vitest';
import {environment} from '../../../environments/environment';
import {Expense} from '../../core/models/expense.model';
import {Group} from '../../core/models/group.model';
import {AuthService} from '../../core/services/auth.service';
import {ExpenseToolsService} from '../../core/services/expense-tools.service';
import {NotificationService} from '../../core/services/notification.service';
import {responsiveDialog} from '../../shared/ui/responsive-dialog';
import {AddExpenseDialogComponent} from './add-expense-dialog/add-expense-dialog.component';
import {ExpenseDialogService} from './expense-dialog.service';

const group = {id: 3} as Group;
const expense = {id: 7, group} as Expense;
const update = {description: 'Biedronka', amount: 100};
const request = {method: 'PUT', url: `${environment.apiUrl}/expenses/7`};

function edit(result: unknown) {
  const open = vi.fn(() => ({afterClosed: () => of(result)}));
  const notify = vi.fn();
  const refresh = vi.fn();
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(), provideHttpClientTesting(),
      {provide: MatDialog, useValue: {open}},
      {provide: AuthService, useValue: {}},
      {provide: ExpenseToolsService, useValue: {rememberCategory: vi.fn()}},
      {provide: NotificationService, useValue: {showSuccess: notify, showInfo: notify, showError: notify}}
    ]
  });
  TestBed.inject(ExpenseDialogService).editExpense(group, expense).subscribe(refresh);
  expect(open).toHaveBeenCalledWith(AddExpenseDialogComponent, {
    ...responsiveDialog, data: {group, expense, isEdit: true}
  });
  return {http: TestBed.inject(HttpTestingController), notify, refresh};
}

afterEach(() => TestBed.inject(HttpTestingController).verify());

it('notifies and refreshes once after the update succeeds', () => {
  const {http, notify, refresh} = edit(update);
  const put = http.expectOne(request);
  expect(put.request.body).toEqual(update);
  expect(refresh).not.toHaveBeenCalled();
  put.flush({...expense, ...update});
  expect(notify).toHaveBeenCalledExactlyOnceWith('Wydatek został zaktualizowany');
  expect(refresh).toHaveBeenCalledTimes(1);
});

it('reports a failed update once without refreshing', () => {
  const {http, notify, refresh} = edit(update);
  http.expectOne(request).flush(null, {status: 409, statusText: 'Conflict'});
  expect(notify).toHaveBeenCalledExactlyOnceWith('Nie udało się zaktualizować wydatku');
  expect(refresh).not.toHaveBeenCalled();
});

it('only refreshes after deletion in the dialog', () => {
  const {notify, refresh} = edit({deleted: true});
  expect(refresh).toHaveBeenCalledTimes(1);
  expect(notify).not.toHaveBeenCalled();
});

it('does nothing on cancellation', () => {
  const {notify, refresh} = edit(undefined);
  expect(refresh).not.toHaveBeenCalled();
  expect(notify).not.toHaveBeenCalled();
});
