import {GroupStyleService} from '../../core/services/group-style.service';
import {ChangeDetectionStrategy, Component, DestroyRef, inject, signal} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {MatButtonModule} from '@angular/material/button';
import {Router, RouterLink} from '@angular/router';
import {CreateExpenseDto} from '../../core/models/expense.model';
import {Group} from '../../core/models/group.model';
import {ExpenseService} from '../../core/services/expense.service';
import {GroupService} from '../../core/services/group.service';
import {NotificationService} from '../../core/services/notification.service';
import {EmptyStateComponent} from '../../shared/ui/empty-state.component';
import {PageHeaderComponent} from '../../shared/ui/page-header.component';
import {AddExpenseDialogComponent} from './add-expense-dialog/add-expense-dialog.component';

@Component({
  selector: 'app-add-expense',
  standalone: true,
  imports: [AddExpenseDialogComponent, PageHeaderComponent, EmptyStateComponent, MatButtonModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-page-header heading="Dodaj wydatek"/>
    @if (loading()) {
      <p role="status">Ładowanie grup…</p>
    } @else if (loadError()) {
      <p role="alert">Nie udało się załadować grup.</p>
      <button mat-stroked-button (click)="loadGroups()">Spróbuj ponownie</button>
    } @else if (groups().length) {
      <app-add-expense-dialog class="page" [groups]="groups()" [saving]="saving()"
                              (submitted)="save($event)" (cancelled)="cancel()"/>
    } @else {
      <app-empty-state heading="Nie masz jeszcze grup" icon="groups">
        <p>Utwórz grupę, żeby dodać pierwszy wydatek.</p>
        <a mat-flat-button routerLink="/groups">Przejdź do grup</a>
      </app-empty-state>
    }
  `,
  styles: [`
    :host {
      display: block;
      max-width: 720px;
      margin: 0 auto;
      padding: clamp(12px, 3vw, 24px);
      border-radius: 20px;
      background: var(--mat-sys-surface);
    }
  `]
})
export class AddExpenseComponent {
  readonly groups = signal<Group[]>([]);
  readonly loading = signal(false);
  readonly loadError = signal(false);
  readonly saving = signal(false);
  private readonly styles = inject(GroupStyleService);
  private readonly groupService = inject(GroupService);
  private readonly expenses = inject(ExpenseService);
  private readonly notifications = inject(NotificationService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  constructor() {
    this.loadGroups();
  }

  loadGroups() {
    this.loading.set(true);
    this.loadError.set(false);
    this.groupService.getMyGroups().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: groups => {
        this.groups.set([...this.styles.ordered(groups), ...this.styles.ordered(groups, true)]);
        this.loading.set(false);
      },
      error: () => {
        this.loadError.set(true);
        this.loading.set(false);
      }
    });
  }

  save(expense: CreateExpenseDto) {
    if (this.saving()) return;
    this.saving.set(true);
    this.expenses.createExpense(expense).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.notifications.showSuccess('Wydatek został dodany');
        void this.router.navigate(['/groups', expense.groupId, 'expenses'], {replaceUrl: true});
      },
      error: () => {
        this.saving.set(false);
        this.notifications.showError('Nie udało się dodać wydatku. Spróbuj ponownie.');
      }
    });
  }

  cancel() {
    void this.router.navigate(['/expenses']);
  }
}
