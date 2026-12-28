import {ExpenseToolsService} from './expense-tools.service';
import {AuthService} from './auth.service';
import {inject, Injectable} from '@angular/core';
import {HttpClient} from '@angular/common/http';
import {map, Observable, Subject, switchMap} from 'rxjs';
import {InsightsService} from './insights.service';
import {environment} from '../../../environments/environment';
import {CreateExpenseDto, Expense, GroupedExpenses, SettlementDto} from '../models/expense.model';
import {tap} from 'rxjs/operators';
import {NotificationService} from './notification.service';
import {GroupExpenses} from '../models/group.model';
import {DEFAULT_CATEGORY, enumValueToCategory, type ExpenseCategory} from '../models/expense-category.model';

@Injectable({
  providedIn: 'root'
})
export class ExpenseService {
  private readonly apiUrl = `${environment.apiUrl}/expenses`;
  private readonly auth = inject(AuthService);
  readonly addedAnother = new Subject<void>();
  private readonly tools = inject(ExpenseToolsService);
  private readonly insights = inject(InsightsService);
  private readonly restored = new Subject<void>();
  readonly restored$ = this.restored.asObservable();
  private readonly http = inject(HttpClient);
  private readonly notificationService = inject(NotificationService);

  getExpensesByGroup(groupId: number, viewToken?: string | null): Observable<Expense[]> {
    let url = `${this.apiUrl}/group/${groupId}`;
    if (viewToken) {
      url += '?viewToken=' + viewToken;
    }
    return this.http.get<Expense[]>(url);
  }

  hasUnpaidExpenses(groupId: number): Observable<boolean> {
    return this.http.get<boolean>(`${this.apiUrl}/group/${groupId}/has-unpaid`);
  }

  private get lastGroupKey(): string | null {
    const id = this.auth.getLoggedUser()?.id;
    return id == null ? null : 'lastExpenseGroup:' + id;
  }

  getLastExpenseGroupId(): number | null {
    const key = this.lastGroupKey;
    try {
      const value = key && localStorage.getItem(key);
      return value ? Number(value) : null;
    } catch {
      return null;
    }
  }

  createExpense(expense: CreateExpenseDto): Observable<Expense> {
    const key = this.lastGroupKey;
    return this.tools.create(expense).pipe(
      tap((response: Expense & { message?: string }) => {
        this.tools.rememberCategory(expense.category);
        this.tools.clearDraft(expense.groupId);
        try {
          if (key) localStorage.setItem(key, String(expense.groupId));
        } catch {
          // Browser storage may be disabled even after a successful save.
        }
        if (response.message) {
          this.notificationService.showInfo(response.message);
        }
      })
    );
  }

  recalculateExpense(groupId: number): Observable<SettlementDto[]> {
    return this.http.get<SettlementDto[]>(
      `${environment.apiUrl}/expenses/groups/${groupId}/settlement`,
      {
        params: {
          recalculate: true,
        }
      }
    )
  }

  calculateExpense(groupId: number): Observable<SettlementDto[]> {
    return this.http.get<SettlementDto[]>(
      `${environment.apiUrl}/expenses/groups/${groupId}/settlement`
    )
  }

  settleExpense(groupId: number): Observable<void> {
    return this.http.post<void>(`${this.apiUrl}/groups/${groupId}/settle`, {});
  }

  updateExpense(id: number, expense: CreateExpenseDto): Observable<Expense> {
    return this.http.put<Expense>(`${this.apiUrl}/${id}`, expense).pipe(
      tap(() => {
        this.tools.rememberCategory(expense.category);
        this.notificationService.showInfo('Wydatek został zaktualizowany');
      })
    );
  }

  deleteExpense(id: number): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`, {observe: 'response'}).pipe(
      map(response => {
        const event = Number(response.headers.get('X-Undo-Activity'));
        if (!event) {
          this.notificationService.showSuccess('Usunięto wydatek');
          return;
        }
        this.notificationService.offerUndo('Usunięto wydatek').pipe(
          switchMap(() => this.insights.undo(event))
        ).subscribe({
          next: () => {
            this.restored.next();
            this.notificationService.showSuccess('Przywrócono wydatek');
          },
          error: () => this.notificationService.showError('Nie można cofnąć usunięcia. Sprawdź historię zmian.')
        });
      })
    );
  }

  getExpenseForUser(userId: number): Observable<GroupExpenses[]> {
    return this.http.get<GroupExpenses[]>(`${this.apiUrl}/user/${userId}`);
  }

  canUserBeDeletedFromGroup(groupId: number, userId: number): Observable<boolean> {
    return this.http.get<boolean>(`${this.apiUrl}/groups/${groupId}/user/${userId}/can-be-deleted`);
  }

  groupExpensesByDay(expenses: Expense[]): GroupedExpenses[] {
    const groups = new Map<string, Expense[]>();

    expenses.forEach(expense => {
      const date = new Date(expense.date);
      const dateKey = new Date(date.getFullYear(), date.getMonth(), date.getDate()).toISOString();

      if (!groups.has(dateKey)) {
        groups.set(dateKey, []);
      }
      groups.get(dateKey)?.push(expense);
    });

    const days = Array.from(groups, ([dateKey, dailyExpenses]) => {
      dailyExpenses.sort((a, b) => new Date(b.date).getTime() - new Date(a.date).getTime());
      return {date: new Date(dateKey), expenses: dailyExpenses};
    });
    days.sort((a, b) => b.date.getTime() - a.date.getTime());
    return days;
  }

  normalizeExpenseCategories(expenses: (Omit<Expense, 'category'> & {
    category?: ExpenseCategory | string
  })[]): Expense[] {
    return expenses.map(expense => {
      const category = typeof expense.category === 'string'
        ? enumValueToCategory(expense.category)
        : expense.category || DEFAULT_CATEGORY;

      return {
        ...expense,
        category: category
      };
    });
  }
}
