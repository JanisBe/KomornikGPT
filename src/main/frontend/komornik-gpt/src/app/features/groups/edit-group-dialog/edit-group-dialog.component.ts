import {ChangeDetectionStrategy, Component, inject, ViewChild} from '@angular/core';
import {MAT_DIALOG_DATA, MatDialogModule, MatDialogRef} from '@angular/material/dialog';
import {MatButtonModule} from '@angular/material/button';
import {GroupFormComponent} from '../group-form/group-form.component';
import {Group} from '../../../core/models/group.model';
import {User} from '../../../core/models/user.model';

@Component({
  selector: 'app-edit-group-dialog',
  standalone: true,
  imports: [
    MatDialogModule,
    MatButtonModule,
    GroupFormComponent
  ],
  template: `
    <div class="dialog-container">
      <h2 mat-dialog-title>Edytuj grupę</h2>
      <mat-dialog-content>
        <app-group-form #groupFormRef [group]="data.group" (formSubmitted)="dialogRef.close($event)"/>
      </mat-dialog-content>
      <mat-dialog-actions>
        <button mat-button mat-dialog-close>Anuluj</button>
        <button mat-flat-button color="primary" type="submit" (click)="groupFormRef.onSubmit()">Zapisz</button>
      </mat-dialog-actions>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    :host {
      display: flex;
      flex-direction: column;
      height: 100%;
    }

    .dialog-container {
      display: flex;
      flex-direction: column;
      height: 100%;
      padding: 0;
      box-sizing: border-box;
    }

    mat-dialog-content {
      max-height: none;
      flex: 1;
      overflow-y: auto;
    }

    mat-dialog-actions {
      display: flex;
      justify-content: space-between;
      padding: 12px 16px calc(12px + env(safe-area-inset-bottom));
      border-top: 1px solid var(--mat-sys-outline-variant);
    }

    mat-dialog-actions button {
      margin-left: 8px;
    }
  `]
})
export class EditGroupDialogComponent {
  @ViewChild('groupFormRef') groupFormRef!: GroupFormComponent;

  dialogRef = inject(MatDialogRef<EditGroupDialogComponent>);
  data = inject(MAT_DIALOG_DATA) as { group: Group; currentUser: User };
}
