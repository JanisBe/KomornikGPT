import {ChangeDetectionStrategy, Component} from '@angular/core';
import {RouterLink, RouterLinkActive} from '@angular/router';
import {MatIcon} from '@angular/material/icon';

@Component({
  selector: 'app-mobile-nav',
  standalone: true,
  imports: [RouterLink, RouterLinkActive, MatIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <nav aria-label="Nawigacja główna">
      @for (item of links; track item.path) {
        <a [routerLink]="item.path" routerLinkActive="active" ariaCurrentWhenActive="page">
          <mat-icon>{{ item.icon }}</mat-icon>
          {{ item.label }}
        </a>
      }
    </nav>
  `,
  styles: [`
    :host {
      display: none;
    }

    @media (max-width: 768px) {
      :host {
        display: block;
      }
    }

    nav {
      display: flex;
      background: var(--mat-sys-surface-container);
      padding: 6px 0 calc(6px + env(safe-area-inset-bottom));
      border-top: 1px solid var(--mat-sys-outline-variant);
    }

    a {
      flex: 1;
      display: grid;
      justify-items: center;
      gap: 3px;
      text-decoration: none;
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-label-medium);
    }

    mat-icon {
      padding: 4px 12px;
      border-radius: 24px;
      box-sizing: content-box;
    }

    a:nth-child(3) mat-icon {
      background: var(--mat-sys-primary);
      color: var(--mat-sys-on-primary);
      border-radius: 50%;
      padding: 6px;
    }
    .active {
      color: var(--mat-sys-primary);
    }

    .active mat-icon {
      background: var(--mat-sys-primary-container);
      color: var(--mat-sys-on-primary-container);
    }
  `]
})
export class MobileNavComponent {
  readonly links = [
    {path: '/dashboard', icon: 'space_dashboard', label: 'Pulpit'},
    {path: '/groups', icon: 'groups', label: 'Grupy'},
    {path: '/add-expense', icon: 'add', label: 'Dodaj'},
    {path: '/analytics', icon: 'bar_chart', label: 'Analizy'},
    {path: '/profile', icon: 'person', label: 'Profil'}
  ];
}
