import {ChangeDetectionStrategy, Component, inject} from '@angular/core';
import {MAT_DIALOG_DATA, MatDialogModule} from '@angular/material/dialog';
import {MatButtonModule} from '@angular/material/button';
import {MatIcon} from '@angular/material/icon';
import {GroupStyle} from '../../core/services/group-style.service';

@Component({
  selector: 'app-group-style-dialog',
  standalone: true,
  imports: [MatDialogModule, MatButtonModule, MatIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>Wygląd grupy</h2>
    <mat-dialog-content>
      <p>Ikona i kolor będą widoczne tylko na Twoim koncie.</p>
      <h3>Ikona</h3>
      <div>
        @for (option of icons; track option[0]) {
          <button mat-icon-button [attr.aria-label]="option[1]" [title]="option[1]"
                  [attr.aria-pressed]="style.icon === option[0]" (click)="style.icon = option[0]">
            <mat-icon [attr.data-group-color]="style.color">{{ option[0] }}</mat-icon>
          </button>
        }
      </div>
      <h3>Kolor</h3>
      <div>
        @for (option of colors; track option[0]) {
          <button mat-icon-button [attr.aria-label]="option[1]" [title]="option[1]"
                  [attr.aria-pressed]="style.color === option[0]" (click)="style.color = option[0]">
            <mat-icon [attr.data-group-color]="option[0]">circle</mat-icon>
          </button>
        }
      </div>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Anuluj</button>
      <button mat-flat-button [mat-dialog-close]="style">Zapisz</button>
    </mat-dialog-actions>
  `,
  styles: [`
    div { display:flex; flex-wrap:wrap; gap:8px; }
    button[aria-pressed=true] { outline:2px solid var(--mat-sys-primary); }
  `]
})
export class GroupStyleDialogComponent {
  readonly style = {...inject<GroupStyle>(MAT_DIALOG_DATA)};
  readonly icons = [['groups', 'Grupa'], ['home', 'Dom'], ['flight', 'Podróż'], ['restaurant', 'Jedzenie'],
    ['directions_car', 'Samochód'], ['pets', 'Zwierzęta'], ['sports_soccer', 'Sport'],
    ['celebration', 'Impreza'], ['work', 'Praca'], ['favorite', 'Serce']];
  readonly colors = [['teal', 'Morski'], ['blue', 'Niebieski'], ['orange', 'Pomarańczowy'],
    ['rose', 'Różowy'], ['violet', 'Fioletowy'], ['green', 'Zielony']];
}
