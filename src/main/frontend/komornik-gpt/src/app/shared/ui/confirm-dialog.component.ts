import {ChangeDetectionStrategy, Component, inject} from '@angular/core';
import {MAT_DIALOG_DATA, MatDialog, MatDialogModule} from '@angular/material/dialog';
import {MatButtonModule} from '@angular/material/button';

interface Confirmation {
  title: string;
  message: string;
  action: string;
  destructive?: boolean;
}

@Component({
  selector: 'app-confirm-dialog',
  standalone: true,
  imports: [MatDialogModule, MatButtonModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>{{ data.title }}</h2>
    <mat-dialog-content>{{ data.message }}</mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button [mat-dialog-close]="false">Anuluj</button>
      @if (data.destructive) {
        <button mat-raised-button color="warn" [mat-dialog-close]="true">{{ data.action }}</button>
      } @else {
        <button mat-flat-button [mat-dialog-close]="true">{{ data.action }}</button>
      }
    </mat-dialog-actions>
  `
})
export class ConfirmDialogComponent {
  readonly data = inject<Confirmation>(MAT_DIALOG_DATA);

  static ask(dialog: MatDialog, data: Confirmation) {
    return dialog.open<ConfirmDialogComponent, Confirmation, boolean>(ConfirmDialogComponent, {
      data, width: '420px', maxWidth: '92vw'
    }).afterClosed();
  }
}
