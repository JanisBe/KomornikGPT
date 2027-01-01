import {distinctUntilChanged, filter, map, startWith, Subscription} from 'rxjs';
import {ExpenseFiltersComponent} from '../../shared/ui/expense-filters.component';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {EmptyStateComponent} from '../../shared/ui/empty-state.component';
import {MemberAvatarComponent} from '../../shared/ui/member-avatar.component';
import {responsiveDialog} from '../../shared/ui/responsive-dialog';
import {BalanceSummaryComponent} from '../../shared/ui/balance-summary.component';
import {ExpenseCardComponent} from '../../shared/ui/expense-card.component';
import {ChangeDetectionStrategy, Component, DestroyRef, inject, signal} from '@angular/core';
import {ActivatedRoute, NavigationEnd, Router, RouterModule} from '@angular/router';
import {GroupService} from '../../core/services/group.service';
import {Group} from '../../core/models/group.model';
import {MatCardModule} from '@angular/material/card';
import {MatIconModule} from '@angular/material/icon';
import {MatButtonModule} from '@angular/material/button';
import {AuthService} from '../../core/services/auth.service';
import {MatProgressSpinner} from '@angular/material/progress-spinner';
import {MatTooltipModule} from '@angular/material/tooltip';
import {MatDialog} from '@angular/material/dialog';
import {MatMenuModule} from '@angular/material/menu';
import {SettleExpensesDialogComponent} from '../expenses/settle-expenses-dialog';
import {ExpenseDialogService} from '../expenses/expense-dialog.service';
import {AddExpenseDialogComponent} from '../expenses/add-expense-dialog/add-expense-dialog.component';
import {HttpErrorResponse} from '@angular/common/http';
import {ExpenseService} from '../../core/services/expense.service';
import {User} from '../../core/models/user.model';
import {EditGroupDialogComponent} from './edit-group-dialog/edit-group-dialog.component';
import {DeleteGroupDialogComponent} from './delete-group-dialog/delete-group-dialog.component';
import {Expense} from '../../core/models/expense.model';
import {CommonModule} from '@angular/common';
import {CopyUrlButtonComponent} from '../expenses/copy-url-button';
import {ExcelExportService} from '../../core/services/excel-export.service';
import {NotificationService} from '../../core/services/notification.service';

@Component({
  selector: 'app-group-details',
  standalone: true,
  imports: [ExpenseFiltersComponent, EmptyStateComponent, MemberAvatarComponent, BalanceSummaryComponent, ExpenseCardComponent, RouterModule, MatCardModule, MatIconModule, MatButtonModule, MatProgressSpinner, MatTooltipModule, MatMenuModule, CommonModule, CopyUrlButtonComponent],
  template: `
    @if (group; as g) {
      <div class="container">
        <!-- Header Card -->
        <mat-card class="header-card">
          <div class="header-content">
            <div class="title-section">
              <h1>{{ g.name }}</h1>
              @if (g.description) {
                <p class="description">{{ g.description }}</p>
              }
              <div class="members" role="group" aria-label="Członkowie grupy">
                @for (member of g.members.slice(0, expandedMembers() ? g.members.length : memberLimit); track member.id) {
                  <app-member-avatar [member]="member" [pill]="true"/>
                }
                @if (g.members.length > memberLimit) {
                  <button mat-button [attr.aria-expanded]="expandedMembers()"
                          (click)="expandedMembers.set(!expandedMembers())">
                    {{ expandedMembers() ? 'Zwiń' : '+' + (g.members.length - memberLimit) + ' więcej' }}
                  </button>
                }
              </div>
              @if (!g.isPublic && !currentUser) {
                <div class="warning-message">
                  <mat-icon>warning</mat-icon>
                  <p>Ta grupa jest prywatna. Zaloguj się, aby do niej wejść</p>
                </div>
              }
            </div>
            <div class="action-section">
              <div class="action-buttons">
                <button mat-flat-button color="primary" (click)="addExpense(group)" matTooltip="Dodaj wydatek">
                  <mat-icon>add</mat-icon>
                  Dodaj wydatek
                </button>
                <button mat-stroked-button (click)="settleExpenses(group)"
                        matTooltip="Rozlicz wydatki">
                  <mat-icon>payments</mat-icon>
                  Rozlicz
                </button>
                <button mat-stroked-button (click)="exportToExcel()"
                        [disabled]="expensesLoading() || expenses.length === 0"
                        matTooltip="Eksportuj wydatki do Excel (.xlsx)">
                  <mat-icon>table_chart</mat-icon>
                  Excel
                </button>
              </div>
              <div class="menu-section">
                <app-copy-url-button [groupId]="g.id" [viewToken]="g.viewToken"
                                     [groupName]="g.name" [copyGroupName]="true"/>
                <button mat-icon-button [matMenuTriggerFor]="cardMenu" matTooltip="Więcej opcji" aria-label="Więcej opcji grupy">
                  <mat-icon>more_vert</mat-icon>
                </button>
                <mat-menu #cardMenu="matMenu" xPosition="before">
                  @if (currentUser && isMember) {
                    <a mat-menu-item routerLink="/activity" [queryParams]="{group: g.id}">
                      <mat-icon>history</mat-icon>Historia
                    </a>
                    <a mat-menu-item routerLink="/analytics" [queryParams]="{group: g.id}">
                      <mat-icon>bar_chart</mat-icon>Analizy
                    </a>
                  }
                  <button mat-menu-item (click)="editGroup(group)" [disabled]="!canEditGroup(group)">
                    <mat-icon>edit</mat-icon>
                    <span>Edytuj grupę</span>
                  </button>
                  <button mat-menu-item (click)="deleteGroup(group)" [disabled]="!canDeleteGroup(group)">
                    <mat-icon>delete</mat-icon>
                    <span>Usuń grupę</span>
                  </button>
                </mat-menu>
              </div>
            </div>
          </div>
          @if (currentUser && isMember && !expensesLoading() && !expensesFailed()) {
            <app-balance-summary [expenses]="expenses" [userId]="currentUser.id"/>
          }
        </mat-card>

        <mat-card class="content-card" role="region" aria-label="Wydatki">
          @if (expensesLoading()) {
            <div class="loading-container">
              <mat-spinner></mat-spinner>
              <p>Ładowanie wydatków...</p>
            </div>
          } @else if (expensesFailed()) {
            <div class="empty-state">
              <p role="alert">Nie udało się pobrać wydatków.</p>
              <button mat-stroked-button (click)="loadExpenses()">Spróbuj ponownie</button>
            </div>
          } @else if (expenses.length === 0) {
            <app-empty-state icon="receipt_long" heading="Brak wydatków">
              <button mat-stroked-button (click)="addExpense(group)">Dodaj pierwszy wydatek</button>
            </app-empty-state>
          } @else {
            <app-expense-filters #filters [items]="expenses"/>
            <div class="expenses-content">
              @for (expenseGroup of filters.sections(); track expenseGroup.label) {
                <div>
                  <div class="date-header">
                    {{ expenseGroup.label }}
                  </div>
                  <div class="expenses-list">
                    @for (expense of expenseGroup.expenses; track expense.id) {
                      <app-expense-card [expense]="expense" [editable]="!!currentUser?.authenticated"
                                        (edit)="editExpense(expense)"/>
                    }
                  </div>
                </div>
              }
            </div>
          }
        </mat-card>
      </div>
    }

    @if (loading()) {
      <div class="loading-container">
        <mat-spinner></mat-spinner>
        <p>Ładowanie grupy...</p>
      </div>
    }

    @if (error) {
      <div class="error-container">
        <mat-icon>error</mat-icon>
        <p>{{ error }}</p>
      </div>
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .container {
      max-width: var(--app-max-width);
      margin: 0 auto;
      padding: 0;
      display: flex;
      flex-direction: column;
      gap: 20px;
    }

    .header-card, .content-card {
      margin: 0;
      color: var(--mat-sys-on-surface);
      border-radius: var(--app-radius);
      overflow: hidden;
    }

    .header-content {
      display: grid;
      grid-template-columns: minmax(0, 1fr) auto;
      align-items: center;
      padding: 20px 24px;
      gap: 20px;
    }

    .title-section {
      min-width: 0;
      overflow-wrap: anywhere;
    }

    .action-section {
      display: flex;
      align-self: start;
      align-items: center;
      gap: 20px;
    }

    @media (min-width: 961px) {
      .title-section h1 {
        display: flex;
        align-items: center;
        min-height: 44px;
      }
    }

    .title-section h1 {
      line-height: 1.2;
      margin: 0;
      font-size: 28px;
      font-weight: 750;
    }

    .description {
      margin: 0;
      color: var(--mat-sys-on-surface-variant);
      font-size: 16px;
    }

    .action-buttons {
      display: flex;
      flex-wrap: wrap;
      gap: 10px;
    }

    .action-buttons button[mat-stroked-button]:enabled {
      color: var(--mat-sys-on-surface);
      border-color: var(--mat-sys-outline-variant);
    }

    .members {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px;
      margin-top: 12px;
    }

    .members app-member-avatar {
      min-width: 0;
      max-width: 100%;
    }

    .warning-message {
      display: flex;
      align-items: center;
      gap: 12px;
      padding: 16px;
      background: var(--mat-sys-warning-container, #fff3cd);
      border: 1px solid var(--mat-sys-warning, #ffeaa7);
      border-radius: 8px;
      color: var(--mat-sys-on-warning-container, #856404);
    }

    .loading-container, .empty-state, .error-container {
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      padding: 60px 20px;
      text-align: center;
    }

    app-expense-filters {
      padding: 16px 16px 0;
    }

    .expenses-content {
      display: flex;
      flex-direction: column;
      gap: 20px;
      padding: 24px;
    }

    .menu-section {
      display: flex;
      align-items: center;
      border-inline-start: 1px solid var(--mat-sys-outline-variant);
      padding-inline-start: 16px;
    }

    .date-header {
      background: var(--mat-sys-surface-container-low);
      color: var(--mat-sys-primary);
      padding: 10px 12px;
      font-size: 16px;
      font-weight: 500;
      border-radius: var(--app-radius-small) var(--app-radius-small) 0 0;
      border-bottom: 1px solid var(--mat-sys-outline-variant, #e0e0e0);
      font-variant-numeric: tabular-nums;
    }

    .expenses-list {
      background: var(--mat-sys-surface-container-lowest);
      border-radius: 0 0 var(--app-radius-small) var(--app-radius-small);
      overflow: hidden;
    }

    /* Mobile Responsive */
    @media (max-width: 768px) {
      .container {
        padding: 0;
        gap: 12px;
      }

      .header-content {
        padding: 16px;
      }

      .title-section h1 {
        font-size: 24px;
      }

      .expenses-content {
        padding: 8px;
      }
    }

    @media (max-width: 960px) {
      .header-content {
        gap: 4px 8px;
      }

      .title-section, .action-section {
        display: contents;
      }

      .title-section h1 {
        grid-area: 1 / 1;
        overflow-wrap: anywhere;
      }

      .menu-section {
        grid-area: 1 / 2;
        border: 0;
        padding: 0;
      }

      .description, .members, .warning-message, .action-buttons {
        grid-column: 1 / -1;
      }

      .members { margin-top: 6px; }
      .action-buttons { margin-top: 12px; gap: 6px; }
      .action-buttons button { flex: 1 0 auto; min-height: 44px; }
    }

    @media (max-width: 520px) {
      .action-buttons button { padding-inline: 8px; }
      .action-buttons button:not(:first-child) mat-icon { display: none; }
    }

    @media (max-width: 380px) {
      .action-buttons button:first-child { flex-basis: 100%; }
    }
  `]
})
export class GroupDetailsComponent {
  group: Group | null = null;
  loading = signal(true);
  error: string | null = null;
  readonly expensesFailed = signal(false);
  private readonly viewer = signal<User | null>(null);

  get currentUser(): User | null {
    return this.viewer();
  }

  get isMember(): boolean {
    return !!this.group?.members.some(member => member.id === this.currentUser?.id);
  }

  expenses: Expense[] = [];
  expensesLoading = signal(false);
  readonly expandedMembers = signal(false);
  readonly memberLimit = 5;
  viewToken: string | null = null;

  private readonly route = inject(ActivatedRoute);
  private readonly groupService = inject(GroupService);
  private readonly authService = inject(AuthService);
  private readonly dialog = inject(MatDialog);
  private readonly expenseDialog = inject(ExpenseDialogService);
  private readonly expenseService = inject(ExpenseService);
  private readonly notificationService = inject(NotificationService);
  private readonly router = inject(Router);
  private readonly excelExportService = inject(ExcelExportService);

  private readonly destroyRef = inject(DestroyRef);
  private groupRequest?: Subscription;
  private expensesRequest?: Subscription;

  constructor() {
    this.expenseService.addedAnother.pipe(takeUntilDestroyed()).subscribe(() => this.loadExpenses());
    this.expenseService.restored$.pipe(takeUntilDestroyed()).subscribe(() => this.loadExpenses());

    this.authService.getCurrentUserOrNull().pipe(takeUntilDestroyed()).subscribe(user => {
      this.viewer.set(user?.authenticated ? user : null);
    });

    this.router.events.pipe(
      filter(event => event instanceof NavigationEnd),
      startWith(null),
      map(() => ({
        id: this.route.snapshot.paramMap.get('id'),
        token: this.route.snapshot.queryParamMap.get('token')
      })),
      distinctUntilChanged((a, b) => a.id === b.id && a.token === b.token),
      takeUntilDestroyed()
    ).subscribe(({id, token}) => this.loadGroup(id, token));
  }

  loadExpenses(): void {
    if (!this.group) return;

    this.expensesLoading.set(true);
    this.expensesFailed.set(false);
    this.expensesRequest?.unsubscribe();
    this.expensesRequest = this.expenseService.getExpensesByGroup(this.group.id, this.viewToken)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (expenses) => {
        this.expenses = this.expenseService.normalizeExpenseCategories(expenses);
        this.expensesLoading.set(false);
      },
      error: (error) => {
        this.expensesFailed.set(true);
        console.error(error);
        this.notificationService.showError('Błąd podczas ładowania wydatków');
        this.expensesLoading.set(false);
      }
    });
  }

  editGroup(group: Group): void {
    if (!this.canEditGroup(group)) {
      this.notificationService.showError('Możesz tylko edytować swoje grupy');
      return;
    }

    const dialogConfig = {
      data: {group, currentUser: this.currentUser},
      ...responsiveDialog
    };

    const dialogRef = this.dialog.open(EditGroupDialogComponent, dialogConfig);

    dialogRef.afterClosed().subscribe(result => {
      if (result) {
        this.groupService.updateGroup(group.id, result).subscribe({
          next: (updatedGroup) => {
            if (this.group?.id === updatedGroup.id) this.group = updatedGroup;
            this.notificationService.showSuccess('Grupa została zaktualizowana');
          },
          error: (error) => {
            console.error(error);
            this.notificationService.showError('Błąd podczas aktualizacji grupy');
          }
        });
      }
    });
  }

  editExpense(expense: Expense): void {
    if (!this.group || !this.currentUser) return;
    this.expenseDialog.editExpense(this.group, expense)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.loadExpenses());
  }

  canEditGroup(group: Group): boolean {
    return this.canDeleteGroup(group);
  }

  canDeleteGroup(group: Group): boolean {
    if (!this.currentUser || !group?.members) return false;

    const isGroupMember = group.members.some(member => member.id === this.currentUser?.id);
    if (!isGroupMember) return false;

    return group.createdBy?.id === this.currentUser.id;
  }

  settleExpenses(group: Group): void {
    const dialogRef = this.dialog.open(SettleExpensesDialogComponent, {
      width: '600px',
      data: {group}
    });
    dialogRef.afterClosed().subscribe(result => {
      if (result) {
        this.notificationService.showSuccess('Wydatki zostały rozliczone!');
        this.loadExpenses(); // Refresh expenses after settlement
      }
    });
  }

  addExpense(group: Group): void {
    const dialogConfig = {
      data: {group, currentUser: this.currentUser},
      ...responsiveDialog
    };

    const dialogRef = this.dialog.open(AddExpenseDialogComponent, dialogConfig);

    dialogRef.afterClosed().subscribe(result => {
      if (result) {
        this.expenseService.createExpense(result).subscribe({
          next: () => {
            this.notificationService.showSuccess('Wydatek został dodany');
            this.loadExpenses(); // Refresh expenses after adding
          },
          error: (error: HttpErrorResponse) => {
            console.error(error);
            this.notificationService.showError('Błąd podczas dodawania wydatku');
          }
        });
      }
    });
  }

  private loadGroup(id: string | null, token: string | null): void {
    this.groupRequest?.unsubscribe();
    this.expensesRequest?.unsubscribe();
    this.group = null;
    this.viewToken = token;
    this.expandedMembers.set(false);
    this.expenses = [];
    this.expensesLoading.set(false);
    this.expensesFailed.set(false);
    this.error = null;
    this.loading.set(true);

    if (!id) {
      this.error = 'Nieprawidłowy identyfikator grupy';
      this.loading.set(false);
      return;
    }

    this.groupRequest = this.groupService.getGroup(+id, token).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (group) => {
        this.group = group;
        this.loading.set(false);
        // Load expenses automatically
        this.loadExpenses();
      },
      error: () => {
        this.error = 'Nie znaleziono grupy lub nie masz dostępu do niej';
        this.loading.set(false);
      }
    });
  }

  deleteGroup(group: Group): void {
    if (!this.canDeleteGroup(group)) {
      this.notificationService.showError('Możesz tylko usuwać swoje grupy');
      return;
    }

    const dialogRef = this.dialog.open(DeleteGroupDialogComponent, {
      width: '400px',
      data: group
    });

    dialogRef.afterClosed().subscribe(result => {
      if (result) {
        this.groupService.deleteGroup(group.id).subscribe({
          next: () => {
            void this.router.navigate(['/groups']);
            this.notificationService.showSuccess('Grupa została usunięta');
          },
          error: (error: HttpErrorResponse) => {
            console.error(error);
            this.notificationService.showError('Błąd podczas usuwania grupy');
          }
        });
      }
    });
  }

  exportToExcel(): void {
    if (!this.group || this.expenses.length === 0) {
      this.notificationService.showInfo('Brak wydatków do eksportu');
      return;
    }
    void this.excelExportService.exportExpensesToExcel(this.expenses, this.group.name);
  }

}
