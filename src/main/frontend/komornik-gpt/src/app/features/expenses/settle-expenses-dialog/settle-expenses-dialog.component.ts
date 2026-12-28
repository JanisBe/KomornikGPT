import {AmountDisplayComponent} from '../../../shared/ui/amount-display.component';
import {compactLayout} from '../../../shared/ui/compact-layout';
import {ChangeDetectionStrategy, Component, inject, OnInit, signal} from '@angular/core';
import {MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef} from '@angular/material/dialog';
import {NotificationService} from '../../../core/services/notification.service';
import {MatTableModule} from '@angular/material/table';
import {MatButtonModule} from '@angular/material/button';
import {MatProgressSpinnerModule} from '@angular/material/progress-spinner';
import {NgTemplateOutlet} from '@angular/common';
import {MatCheckbox, MatCheckboxChange} from '@angular/material/checkbox';
import {Group} from '../../../core/models/group.model';
import {SettlementDto} from '../../../core/models/expense.model';
import {ExpenseService} from '../../../core/services/expense.service';

@Component({
  selector: 'app-settle-expenses-dialog',
  standalone: true,
  imports: [AmountDisplayComponent, MatDialogModule, MatTableModule, MatButtonModule, MatProgressSpinnerModule, NgTemplateOutlet, MatCheckbox],
  template: `
    <h1 mat-dialog-title>Rozliczenie grupy</h1>
    @if (!loading()) {
      <div mat-dialog-content>
        @if (hasMoreCurrencies()) {
          <span>
            <mat-checkbox [checked]="this.checkboxState"
                          (change)="recalculate($event)">Przelicz wszystkie wydatki na PLN
            </mat-checkbox>
          </span>
        }
        @if (settlements.length > 0) {
          @if (compact()) {
            <div class="mobile-list">
              @for (transfer of settlements; track $index) {
                <div class="transfer">
                  <span>{{ transfer.from }} → {{ transfer.to }}</span>
                  <strong>
                    <app-amount-display [value]="transfer.amount" [currency]="transfer.currency"/>
                  </strong>
                </div>
              }
            </div>
          } @else {
            <table mat-table [dataSource]="settlements" style="width:100%">
              <ng-container matColumnDef="from">
                <th mat-header-cell *matHeaderCellDef>Od</th>
                <td mat-cell *matCellDef="let s ">{{ s.from }}</td>
              </ng-container>

              <ng-container matColumnDef="to">
                <th mat-header-cell *matHeaderCellDef>Do</th>
                <td mat-cell *matCellDef="let s">{{ s.to }}</td>
              </ng-container>

              <ng-container matColumnDef="amount">
                <th mat-header-cell *matHeaderCellDef>Kwota</th>
                <td mat-cell *matCellDef="let s">
                  <app-amount-display [value]="s.amount" [currency]="s.currency"/>
                </td>
              </ng-container>

              <tr mat-header-row *matHeaderRowDef="displayedColumns"></tr>
              <tr mat-row *matRowDef="let row; columns: displayedColumns;"></tr>
            </table>
          }
        } @else {
          <p>Brak rozliczeń do wykonania.</p>
        }
      </div>
    } @else {
      <ng-template [ngTemplateOutlet]="loadingTpl"></ng-template>
    }

    <ng-template #loadingTpl>
      <div class="d-flex justify-content-center p-4">
        <mat-spinner></mat-spinner>
      </div>
    </ng-template>
    <div mat-dialog-actions align="end">
      <button mat-button (click)="onCancel()">Anuluj</button>
      <button mat-flat-button color="primary" (click)="onSettle()"
              [disabled]="settlements.length === 0 || settling()">
        Rozlicz
      </button>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .mat-column-amount, .transfer strong {
      text-align: right;
      font-weight: 750;
      color: var(--mat-sys-primary);
    }

    .transfer {
      display: flex;
      flex-wrap: wrap;
      justify-content: space-between;
      gap: 12px;
      align-items: baseline;
      padding: 16px;
      background: var(--mat-sys-surface);
      overflow-wrap: anywhere;
    }

    .transfer + .transfer {
      border-top: 1px solid var(--mat-sys-outline-variant);
    }
    table {
      margin-bottom: 16px;
    }

    th, td {
      overflow-wrap: anywhere;
      padding: 12px;
    }
  `]
})
export class SettleExpensesDialogComponent implements OnInit {
  readonly compact = compactLayout();
  settlements: SettlementDto[] = [];
  originalSettlements: SettlementDto[] = [];
  recalculatedSettlements: SettlementDto[] = [];
  displayedColumns = ['from', 'to', 'amount'];
  loading = signal(true);
  settling = signal(false);
  checkboxState = false;
  recalculated = false;

  data = inject<{ group: Group }>(MAT_DIALOG_DATA);
  private readonly dialogRef = inject(MatDialogRef<SettleExpensesDialogComponent>);
  private readonly notificationService = inject(NotificationService);
  private readonly dialog = inject(MatDialog);
  private readonly expenseService = inject(ExpenseService);

  ngOnInit(): void {
    this.expenseService.calculateExpense(this.data.group.id).subscribe({
      next: settlements => {
        this.originalSettlements = settlements;
        this.settlements = settlements;
        this.loading.set(false);
      },
      error: () => {
        this.notificationService.showError('Błąd ładowania rozliczeń');
        this.loading.set(false);
      }
    });
  }

  onSettle(): void {
    const confirmRef = this.dialog.open(ConfirmSettleDialog);
    confirmRef.afterClosed().subscribe(confirmed => {
      if (confirmed === true) {
        this.settling.set(true);
        this.expenseService.settleExpense(this.data.group.id).subscribe({
          next: () => {
            this.notificationService.showSuccess('Rozliczono wszystkie wydatki!');
            this.dialogRef.close(true);
          },
          error: () => {
            this.notificationService.showError('Błąd podczas rozliczania');
            this.settling.set(false);
          }
        });
      }
    });
  }

  onCancel(): void {
    this.dialogRef.close(false);
  }

  hasMoreCurrencies() {
    const currencies = new Set(this.originalSettlements.map(s => s.currency));
    return currencies.size > 1;
  }

  recalculate(event: MatCheckboxChange) {
    this.checkboxState = event.checked;
    if (event.checked) {

      this.loading.set(true);
      if (this.recalculated) {
        this.notificationService.showInfo('Rozliczenia zostały już przeliczone');
        this.settlements = this.recalculatedSettlements;
        this.loading.set(false);
        return;
      }
      this.expenseService.recalculateExpense(this.data.group.id).subscribe({
        next: recalculatedSettlements => {
          this.settlements = recalculatedSettlements;
          this.recalculatedSettlements = recalculatedSettlements;
          this.loading.set(false);
          this.recalculated = true;
        },
        error: () => {
          this.notificationService.showError('Błąd podczas przeliczania rozliczeń');
          this.loading.set(false);
          this.recalculated = false;
        }
      });
    } else {
      this.settlements = this.originalSettlements;
    }
  }
}

@Component({
  standalone: true,
  imports: [MatDialogModule, MatButtonModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>Potwierdź rozliczenie</h2>
    <mat-dialog-content>
      <p>Czy na pewno chcesz rozliczyć wszystkie wydatki w tej grupie? Tej operacji nie można cofnąć.</p>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button [mat-dialog-close]="false">Anuluj</button>
      <button mat-raised-button color="warn" [mat-dialog-close]="true">Rozlicz</button>
    </mat-dialog-actions>
  `
})
export class ConfirmSettleDialog {
}
