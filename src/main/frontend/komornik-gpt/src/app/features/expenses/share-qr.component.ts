import {ChangeDetectionStrategy, Component, inject} from '@angular/core';
import {MAT_DIALOG_DATA, MatDialogModule} from '@angular/material/dialog';
import {MatButtonModule} from '@angular/material/button';

@Component({
  selector: 'app-share-qr',
  standalone: true,
  imports: [MatDialogModule, MatButtonModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>{{ data.name }}</h2>
    <mat-dialog-content>
      <img [src]="data.image" alt="Kod QR do rozliczenia grupy"/>
      <p>{{
          data.publicLink ? 'Każdy, kto zeskanuje kod, może zobaczyć wydatki grupy.' :
            'Do otwarcia rozliczenia wymagane jest konto z dostępem do grupy.'
        }}</p>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Zamknij</button>
    </mat-dialog-actions>
  `,
  styles: ['img { display:block; width:100%; max-width:320px; margin:auto; }']
})
export class ShareQrComponent {
  readonly data = inject<{ image: string; name: string; publicLink: boolean }>(MAT_DIALOG_DATA);
}
