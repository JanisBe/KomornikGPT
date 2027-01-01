import {
  afterNextRender,
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  DOCUMENT,
  inject,
  Injector,
  OnInit,
  signal
} from '@angular/core';
import {GroupStyle, GroupStyleService} from '../../core/services/group-style.service';
import {GroupStyleDialogComponent} from './group-style-dialog.component';
import {GroupCardComponent} from '../../shared/ui/group-card.component';
import {EmptyStateComponent} from '../../shared/ui/empty-state.component';
import {PageHeaderComponent} from '../../shared/ui/page-header.component';
import {responsiveDialog} from '../../shared/ui/responsive-dialog';

import {takeUntilDestroyed} from '@angular/core/rxjs-interop';

import {MatIconModule} from '@angular/material/icon';
import {MatButtonModule} from '@angular/material/button';
import {MatDialog, MatDialogModule} from '@angular/material/dialog';
import {Router, RouterModule} from '@angular/router';
import {Group} from '../../core/models/group.model';
import {GroupService} from '../../core/services/group.service';
import {DeleteGroupDialogComponent} from './delete-group-dialog/delete-group-dialog.component';
import {EditGroupDialogComponent} from './edit-group-dialog/edit-group-dialog.component';
import {CreateGroupDialogComponent} from './create-group-dialog/create-group-dialog.component';
import {AuthService} from '../../core/services/auth.service';
import {MatProgressSpinnerModule} from '@angular/material/progress-spinner';
import {User} from '../../core/models/user.model';
import {catchError, EMPTY, filter, startWith, Subject, switchMap} from 'rxjs';
import {AddExpenseDialogComponent} from '../expenses/add-expense-dialog/add-expense-dialog.component';
import {ExpenseService} from '../../core/services/expense.service';
import {HttpErrorResponse} from '@angular/common/http';
import {MatDatepickerModule} from '@angular/material/datepicker';
import {MatNativeDateModule} from '@angular/material/core';
import {DATE_PROVIDERS} from '../../core/config/date.config';
import {SettleExpensesDialogComponent} from '../expenses/settle-expenses-dialog';
import {NotificationService} from '../../core/services/notification.service';

@Component({
  selector: 'app-groups',
  standalone: true,
  imports: [
    GroupCardComponent, EmptyStateComponent, PageHeaderComponent,
    MatIconModule,
    MatButtonModule,
    MatDialogModule,
    RouterModule,
    MatDatepickerModule,
    MatNativeDateModule,
    MatProgressSpinnerModule
  ],
  providers: [
    MatDatepickerModule,
    MatNativeDateModule,
    ...DATE_PROVIDERS
  ],
  template: `
    <div class="container">
      <app-page-header heading="Grupy">
        <button mat-flat-button (click)="openCreateGroupDialog()">
          <mat-icon>add</mat-icon>
          Nowa grupa
        </button>
      </app-page-header>
      @if (groups().length) {
        <div class="group-tabs">
          <button mat-button [attr.aria-pressed]="!archive()" (click)="archive.set(false)">Aktywne</button>
          <button mat-button [attr.aria-pressed]="archive()" (click)="archive.set(true)">
            <mat-icon>archive</mat-icon>
            Archiwum ({{ styles.ordered(groups(), true).length }})
          </button>
        </div>
      }
      <div class="groups-grid">
        @if (loadError()) {
          <div class="empty-state">
            <p role="alert">Nie udało się załadować grup.</p>
            <button mat-stroked-button (click)="retryLoad()">Spróbuj ponownie</button>
          </div>
        } @else if (isLoading()) {
          <div class="loading-state">
            <mat-spinner diameter="50" class="mx-auto"></mat-spinner>
            <p class="mt-3" role="status">Ładowanie grup...</p>
          </div>
        } @else {
          @for (group of visible(); track group.id) {
            @if ($first && pinnedCount()) {
              <h2><mat-icon>push_pin</mat-icon>Przypięte</h2>
            } @else if (!$first && $index === pinnedCount()) {
              <h2>Pozostałe grupy</h2>
            }
            <app-group-card [group]="group" [styleSettings]="styles.get(group.id)"
                            (preference)="saveStyle($event)" (customize)="customize(group.id)"
                            [canManage]="canEditGroup(group)"
                            (edit)="editGroup(group)" (remove)="deleteGroup(group)"
                            (add)="addExpense(group)" (settle)="settleExpenses(group)" (view)="viewExpenses(group)"/>
          } @empty {
            @if (archive()) {
              <app-empty-state heading="Archiwum jest puste" icon="archive"/>
            } @else if (groups().length) {
              <app-empty-state heading="Wszystkie grupy są w archiwum" icon="archive"/>
            } @else {
            <app-empty-state heading="Nie masz jeszcze grup" icon="groups">
              <button mat-stroked-button (click)="openCreateGroupDialog()">Utwórz pierwszą grupę</button>
            </app-empty-state>
            }
          }
        }
      </div>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .container {
      max-width: var(--app-max-width);
      margin: auto;
    }

    .group-tabs {
      display: flex;
      gap: 8px;
      margin-bottom: 16px;
    }

    .group-tabs [aria-pressed=true] {
      background: var(--mat-sys-primary-container);
      color: var(--mat-sys-on-primary-container);
    }
    .groups-grid {
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(min(100%, 340px), 1fr));
      gap: var(--app-gutter);
    }

    .groups-grid h2 {
      grid-column: 1 / -1;
      display: flex;
      align-items: center;
      gap: 8px;
      margin: 0;
      font: var(--mat-sys-title-medium);
    }

    .groups-grid h2:first-child {
      color: var(--mat-sys-primary);
    }

    .loading-state, .empty-state, app-empty-state {
      text-align: center;
      grid-column: 1 / -1;
    }

    mat-spinner {
      margin: auto;
    }
  `]
})
export class GroupsComponent implements OnInit {
  groups = signal<Group[]>([]);
  readonly styles = inject(GroupStyleService);
  readonly archive = signal(false);
  readonly visible = computed(() => this.styles.ordered(this.groups(), this.archive()));
  readonly pinnedCount = computed(() => this.visible().filter(group => this.styles.get(group.id).pinned).length);
  private readonly document = inject(DOCUMENT);
  private readonly injector = inject(Injector);

  customize(id: number) {
    this.dialog.open(GroupStyleDialogComponent, {data: this.styles.get(id), width: '420px'})
      .afterClosed().subscribe(style => {
      if (style) this.saveStyle(style);
    });
  }

  saveStyle(value: GroupStyle) {
    this.groupService.savePreference(value).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: saved => {
        const focused = this.document.activeElement;
        // Moving a card in the DOM can drop keyboard focus.
        if (focused instanceof HTMLButtonElement && focused.dataset['pinGroup'] === String(saved.groupId)) {
          afterNextRender(() => {
            if (focused.isConnected && this.document.activeElement === this.document.body) focused.focus();
          }, {injector: this.injector});
        }
        this.styles.update(saved);
        this.notificationService.showSuccess('Zapisano ustawienia grupy');
      },
      error: () => this.notificationService.showError('Nie udało się zapisać ustawień grupy')
    });
  }

  currentUser: User | null = null;
  readonly isLoading = signal(true);
  readonly loadError = signal(false);
  private readonly reloadGroups = new Subject<void>();

  private readonly groupService = inject(GroupService);
  private readonly dialog = inject(MatDialog);
  private readonly authService = inject(AuthService);
  private readonly notificationService = inject(NotificationService);
  private readonly expenseService = inject(ExpenseService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.authService.user$.pipe(
      filter(user => !!user),
      switchMap(user => {
        this.currentUser = user;
        return this.reloadGroups.pipe(
          startWith(undefined),
          switchMap(() => {
            this.isLoading.set(true);
            this.loadError.set(false);
            return this.groupService.getMyGroups(true).pipe(
              catchError(() => {
                this.loadError.set(true);
                this.isLoading.set(false);
                return EMPTY;
              })
            );
          })
        );
      }),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(groups => {
      this.groups.set(groups);
      this.isLoading.set(false);
    });
  }

  retryLoad(): void {
    this.reloadGroups.next();
  }

  openCreateGroupDialog(): void {
    this.createGroup();
  }

  createGroup(): void {
    const dialogRef = this.dialog.open(CreateGroupDialogComponent, responsiveDialog);

    dialogRef.afterClosed().subscribe(result => {
      if (result) {
        this.groupService.createGroup(result).subscribe({
          next: (newGroup) => {
            this.archive.set(false);
            this.groups.update(groups => [...groups, newGroup]);
            this.notificationService.showSuccess('Grupa została utworzona');
          },
          error: (error) => {
            console.error(error);
            this.notificationService.showError('Nie udało się utworzyć grupy');
          }
        });
      }
    });
  }

  canEditGroup(group: Group): boolean {
    return this.canDeleteGroup(group);
  }

  canDeleteGroup(group: Group): boolean {
    if (!this.currentUser || !group?.members) return false;

    // Check if the current user is part of the group
    const isGroupMember = group.members.some(member => member.id === this.currentUser?.id);
    if (!isGroupMember) return false;

    // Check if the current user is the creator of the group
    return group.createdBy?.id === this.currentUser.id;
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
            this.groups.update(groups => {
              const index = groups.findIndex(g => g.id === updatedGroup.id);
              if (index !== -1) {
                const newGroups = [...groups];
                newGroups[index] = updatedGroup;
                return newGroups;
              }
              return groups;
            });
            this.notificationService.showSuccess('Grupa została zaktualizowana');
          },
          error: (error) => {
            console.error(error);
            this.notificationService.showError('Bład podczas aktualizacji grupy');
          }
        });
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
            this.groups.update(groups => groups.filter(g => g.id !== group.id));
            this.notificationService.showSuccess('Grupa została usunieta');
          },
          error: (error: HttpErrorResponse) => {
            console.error(error);
            this.notificationService.showError('Bład podczas usuwania grupy');
          }
        });
      }
    });
  }

  viewExpenses(group: Group): void {
    void this.router.navigate(['/groups', group.id, 'expenses']);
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
          },
          error: (error: HttpErrorResponse) => {
            console.error(error);
            this.notificationService.showError('Bład podczas dodawania wydatku');
          }
        });
      }
    });
  }
}
