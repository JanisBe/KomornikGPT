import {AmountDisplayComponent} from './amount-display.component';
import {GroupIconComponent} from './group-icon.component';
import {GroupStyle} from '../../core/services/group-style.service';
import {ChangeDetectionStrategy, Component, input, output} from '@angular/core';
import {RouterLink} from '@angular/router';
import {MatButtonModule} from '@angular/material/button';
import {MatCard} from '@angular/material/card';
import {MatIcon} from '@angular/material/icon';
import {MatMenuModule} from '@angular/material/menu';
import {Group} from '../../core/models/group.model';
import {CopyUrlButtonComponent} from '../../features/expenses/copy-url-button';
import {MemberAvatarComponent} from './member-avatar.component';

@Component({
  selector: 'app-group-card',
  standalone: true,
  imports: [AmountDisplayComponent, GroupIconComponent, RouterLink, MatButtonModule, MatCard, MatIcon, MatMenuModule, CopyUrlButtonComponent, MemberAvatarComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let item = group();
    @let prefs = styleSettings();
    <mat-card>
      <header>
        <a [routerLink]="['/groups', item.id]">
          <small>
            <mat-icon>{{ item.isPublic ? 'public' : 'lock' }}</mat-icon>
            {{ item.isPublic ? 'Grupa publiczna' : 'Grupa prywatna' }}
          </small>
          <app-group-icon [color]="prefs.color" [icon]="prefs.icon"/>
          {{ item.name }}
        </a>
        <button mat-icon-button (click)="toggle('pinned')"
                [attr.data-pin-group]="item.id"
                [attr.aria-pressed]="prefs.pinned" [attr.aria-label]="'Przypnij grupę ' + item.name"
                [title]="prefs.pinned ? 'Odepnij' : 'Przypnij'">
          <mat-icon>push_pin</mat-icon>
        </button>
        <button mat-icon-button [matMenuTriggerFor]="menu" [attr.aria-label]="'Opcje grupy ' + item.name">
          <mat-icon>more_vert</mat-icon>
        </button>
        <mat-menu #menu="matMenu">
          <button mat-menu-item (click)="add.emit()"><mat-icon>add</mat-icon>Dodaj wydatek</button>
          <button mat-menu-item (click)="settle.emit()"><mat-icon>swap_horiz</mat-icon>Rozlicz</button>
          <button mat-menu-item (click)="customize.emit()">
            <mat-icon>palette</mat-icon>
            Kolor i ikona
          </button>
          <button mat-menu-item (click)="toggle('archived')">
            <mat-icon>{{ prefs.archived ? 'unarchive' : 'archive' }}</mat-icon>
            {{ prefs.archived ? 'Przywróć z archiwum' : 'Archiwizuj u mnie' }}
          </button>
          <button mat-menu-item (click)="view.emit()">
            <mat-icon>receipt_long</mat-icon>
            Wszystkie wydatki
          </button>
          <button mat-menu-item [disabled]="!canManage()" (click)="edit.emit()">
            <mat-icon>edit</mat-icon>
            Edytuj grupę
          </button>
          <button mat-menu-item [disabled]="!canManage()" (click)="remove.emit()">
            <mat-icon>delete</mat-icon>
            Usuń grupę
          </button>
        </mat-menu>
      </header>
      <div class="members">
        <div class="avatars" role="group" aria-label="Członkowie grupy">
          @for (member of item.members; track member.id) {
            <app-member-avatar [member]="member"/>
          }
        </div>
        <div class="balances">
          @for (balance of item.balances; track balance.currency) {
            <app-amount-display [currency]="balance.currency" [signed]="true" [value]="balance.amount"/>
          }
          @if (item.balances?.length === 0) { <small>Rozliczono</small> }
        </div>
        <app-copy-url-button [groupId]="item.id" [viewToken]="item.viewToken" [groupName]="item.name"/>
      </div>
      <footer>
        <button mat-flat-button (click)="add.emit()">
          <mat-icon>add</mat-icon>
          Dodaj wydatek
        </button>
        <button mat-stroked-button (click)="settle.emit()">Rozlicz</button>
      </footer>
    </mat-card>
  `,
  styles: [`
    mat-card {
      padding: clamp(14px, 2vw, 20px);
      box-sizing: border-box;
      height: 100%;
      gap: 16px;
    }

    header, .members, footer, .avatars, small {
      display: flex;
      align-items: center;
      gap: 8px;
    }

    header, .members {
      justify-content: space-between;
    }

    header {
      align-items: flex-start;
      gap: 0;
    }

    [data-pin-group][aria-pressed="false"] mat-icon {
      transform: rotate(35deg);
    }

    [data-pin-group][aria-pressed="true"] {
      color: var(--mat-sys-on-primary-container);
      background: var(--mat-sys-primary-container);
    }

    a {
      font: var(--mat-sys-title-large);
      font-weight: 750;
      color: inherit;
      text-decoration: none;
      overflow-wrap: anywhere;
      flex: 1;
    }


    a:hover {
      color: var(--mat-sys-primary);
    }

    small {
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-body-small);
      margin-bottom: 8px;
    }

    small mat-icon {
      width: 16px;
      height: 16px;
      font-size: 16px;
    }

    .avatars {
      flex: 1 1 100px;
      flex-wrap: wrap;
      gap: 4px;
    }

    .members, footer {
      flex-wrap: wrap;
    }

    footer {
      margin-top: auto;
    }

    footer button {
      flex: auto;
      min-height: 44px;
    }
    .balances { display: grid; text-align: end; margin-inline-start: auto; font-weight: 700; }
    .members { flex-wrap: wrap; }
    @media (max-width: 768px) {
      :host mat-card {
        border: 0;
        border-bottom: 1px solid var(--mat-sys-outline-variant);
        border-radius: 0;
        padding: 8px 0;
        background: transparent;
        gap: 4px;
        box-shadow: none;
      }
      :host header a { font-size: 18px; }
      :host footer { display: none; }
      .avatars { max-width: 40%; flex-wrap: wrap; }
    }
  `]
})
export class GroupCardComponent {
  readonly group = input.required<Group>();
  readonly styleSettings = input.required<GroupStyle>();
  readonly preference = output<GroupStyle>();
  readonly customize = output<void>();

  toggle(field: 'pinned' | 'archived') {
    const current = this.styleSettings();
    this.preference.emit({...current, [field]: !current[field]});
  }
  readonly canManage = input.required<boolean>();
  readonly add = output<void>();
  readonly settle = output<void>();
  readonly edit = output<void>();
  readonly remove = output<void>();
  readonly view = output<void>();
}
