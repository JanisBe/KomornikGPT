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
import {MatListModule} from '@angular/material/list';
import {AuthService} from '../../core/services/auth.service';
import {MatProgressSpinner} from '@angular/material/progress-spinner';
import {MatTooltipModule} from '@angular/material/tooltip';
import {MatDialog} from '@angular/material/dialog';
import {MatMenuModule} from '@angular/material/menu';
import {SettleExpensesDialogComponent} from '../expenses/settle-expenses-dialog';
import {AddExpenseDialogComponent} from '../expenses/add-expense-dialog/add-expense-dialog.component';
import {HttpErrorResponse} from '@angular/common/http';
import {ExpenseService} from '../../core/services/expense.service';
import {User} from '../../core/models/user.model';
import {EditGroupDialogComponent} from './edit-group-dialog/edit-group-dialog.component';
import {DeleteGroupDialogComponent} from './delete-group-dialog/delete-group-dialog.component';
import {Expense} from '../../core/models/expense.model';
import {MatTabsModule} from '@angular/material/tabs';
import {CommonModule} from '@angular/common';
import {CopyUrlButtonComponent} from '../expenses/copy-url-button';
import {ExcelExportService} from '../../core/services/excel-export.service';
import {NotificationService} from '../../core/services/notification.service';

@Component({
  selector: 'app-group-details',
  standalone: true,
  imports: [ExpenseFiltersComponent, EmptyStateComponent, MemberAvatarComponent, BalanceSummaryComponent, ExpenseCardComponent, RouterModule, MatCardModule, MatIconModule, MatButtonModule, MatListModule, MatProgressSpinner, MatTooltipModule, MatMenuModule, MatTabsModule, CommonModule, CopyUrlButtonComponent],
  template: `
    @if (group; as g) {
      <div class="container">
        <!-- Header Card -->
        <mat-card class="header-card">
          <div class="header-content">
            <div class="title-section">
              <div class="title-with-copy">
                <h1>{{ g.name }}</h1>
                <app-copy-url-button [groupId]="g.id" [viewToken]="g.viewToken"
                                     [groupName]="g.name"></app-copy-url-button>
              </div>
              @if (g.description) {
                <p class="description">{{ g.description }}</p>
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
                <button mat-icon-button [matMenuTriggerFor]="cardMenu" matTooltip="Więcej opcji">
                  <mat-icon>more_vert</mat-icon>
                </button>
                <mat-menu #cardMenu="matMenu" xPosition="before">
                  @if (currentUser && isMember) {
                    <a mat-menu-item routerLink="/activity" [queryParams]="{group: g.id}">
                      <mat-icon>history</mat-icon>Historia zmian
                    </a>
                    <a mat-menu-item routerLink="/analytics" [queryParams]="{group: g.id}">
                      <mat-icon>bar_chart</mat-icon>Statystyki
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

        <!-- Content Tabs -->
        <mat-card class="content-card">
          <mat-tab-group [(selectedIndex)]="selectedTabIndex" class="group-tabs">
            <mat-tab label="Wydatki">
              <div class="tab-content expenses-tab">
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
                      <div class="date-group">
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
              </div>
            </mat-tab>

            <mat-tab label="Członkowie">
              <div class="tab-content">
                <div class="members-grid">
                  @for (member of g.members; track member.id) {
                    <div class="member-card">
                      <app-member-avatar [name]="member.name"/>
                      <div class="member-info">
                        <div class="member-name">{{ member.name }}</div>
                        <div class="member-email">{{ member.email }}</div>
                      </div>
                    </div>
                  }
                </div>
                @if (!g.isPublic && !currentUser) {
                  <div class="warning-message">
                    <mat-icon>warning</mat-icon>
                    <p>Ta grupa jest prywatna. Zaloguj się, aby do niej wejść</p>
                  </div>
                }
              </div>
            </mat-tab>
          </mat-tab-group>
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
      display: flex;
      align-items: center;
      justify-content: space-between;
      flex-wrap: wrap;
      padding: 20px 64px 20px 24px;
      gap: 16px;
    }

    .title-section {
      min-width: 0;
      overflow-wrap: anywhere;
    }

    .title-with-copy {
      justify-content: space-between;
      display: flex;
      align-items: center;
      gap: 8px;
    }

    .title-with-copy app-copy-url-button {
      flex-shrink: 0;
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

    .tab-content {
      padding: 24px;
    }

    /* Members Tab Styles */
    .members-grid {
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
      gap: 16px;
      margin-bottom: 24px;
    }

    .member-card {
      display: flex;
      align-items: center;
      gap: 12px;
      padding: 16px;
      border: 1px solid var(--mat-sys-outline-variant, #e0e0e0);
      border-radius: var(--app-radius-small);
      background: var(--mat-sys-surface-container-lowest);
      overflow-wrap: anywhere;
    }

    .member-card:hover {
      background: var(--app-row-hover);
    }

    .member-info {
      min-width: 0;
      overflow-wrap: anywhere;
    }

    .member-name {
      font-weight: 500;
      font-size: 16px;
    }

    .member-email {
      color: var(--mat-sys-on-surface-variant, #666);
      font-size: 14px;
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

    /* Expenses Tab Styles */
    .tab-content.expenses-tab {
      padding: 0;
    }

    .loading-container, .empty-state, .error-container {
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      padding: 60px 20px;
      text-align: center;
    }

    .expenses-content {
      padding: 24px;
    }

    .date-group + .date-group {
      margin-top: 20px;
    }

    .menu-section {
      display: flex;
      position: absolute;
      top: 8px;
      right: 8px;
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

      .header-content, .tab-content {
        padding: 16px;
      }

      .title-section {
        width: 100%;
        box-sizing: border-box;
        padding-right: 32px;
      }

      .title-section h1 {
        font-size: 24px;
      }

      .members-grid {
        grid-template-columns: 1fr;
      }

      .expenses-content {
        padding: 8px;
      }
    }

    @media (max-width: 480px) {
      .action-buttons button {
        min-height: 44px;
      }
      .container {
        padding: 0;
      }

      .action-section {
        width: 100%;
      }

      .action-buttons {
        display: grid;
        grid-template-columns: repeat(2, 1fr);
        gap: 8px;
      }

      .action-buttons button:first-child {
        grid-column: 1 / -1;
      }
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
  selectedTabIndex = 0;
  viewToken: string | null = null;

  private readonly route = inject(ActivatedRoute);
  private readonly groupService = inject(GroupService);
  private readonly authService = inject(AuthService);
  private readonly dialog = inject(MatDialog);
  private readonly expenseService = inject(ExpenseService);
  private readonly notificationService = inject(NotificationService);
  private readonly router = inject(Router);
  private readonly excelExportService = inject(ExcelExportService);

  private readonly destroyRef = inject(DestroyRef);
  private groupRequest?: Subscription;
  private expensesRequest?: Subscription;

  constructor() {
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

  private readonly addSubscription = this.expenseService.addedAnother.pipe(takeUntilDestroyed())
    .subscribe(() => this.loadExpenses());

  private readonly restoreSubscription = this.expenseService.restored$.pipe(takeUntilDestroyed())
    .subscribe(() => this.loadExpenses());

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
    const dialogConfig = {
      data: {
        group: this.group,
        expense: expense,
        isEdit: true,
        currentUser: this.currentUser
      },
      ...responsiveDialog
    };

    const dialogRef = this.dialog.open(AddExpenseDialogComponent, dialogConfig);

    dialogRef.afterClosed().subscribe(result => {
      if (result) {
        if (result.deleted) {
          this.loadExpenses();
        } else {
          this.expenseService.updateExpense(expense.id, result).subscribe({
            next: () => {
              this.notificationService.showSuccess('Wydatek został zaktualizowany');
              this.loadExpenses();
            },
            error: (error) => {
              console.error(error);
              this.notificationService.showError('Błąd podczas aktualizacji wydatku');
            }
          });
        }
      }
    });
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
    this.selectedTabIndex = 0;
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
