import {ChangeDetectionStrategy, Component, inject} from '@angular/core';

import {Expense} from '../../../core/models/expense.model';
import {MAT_DIALOG_DATA, MatDialogModule} from '@angular/material/dialog';
import {MatButtonModule} from '@angular/material/button';

@Component({
  selector: 'app-confirm-delete-dialog',
  standalone: true,
  imports: [
    MatDialogModule,
    MatButtonModule
  ],
  template: `
    <div class="dialog-container">
      <h2 mat-dialog-title>Usuń wydatek</h2>
      <mat-dialog-content>
        @if (hasUnpaidSplits) {
          <p class="warning">Ten wydatek ma nierozliczone udziały.</p>
        }
        Czy na pewno chcesz usunąć „{{ data.description }}”?
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button mat-dialog-close>Anuluj</button>
        <button mat-raised-button color="warn" [mat-dialog-close]="true">Usuń</button>
      </mat-dialog-actions>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    mat-dialog-content {
      overflow-wrap: anywhere;
    }

    .warning {
      color: var(--mat-sys-error);
    }
  `]
})
export class ConfirmDeleteDialogComponent {
  readonly data = inject<Expense>(MAT_DIALOG_DATA);
  readonly hasUnpaidSplits = this.data.splits.some(split => !split.isPaid);
}
