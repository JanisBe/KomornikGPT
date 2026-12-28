import {ChangeDetectionStrategy, Component, input} from '@angular/core';
import {MatIcon} from '@angular/material/icon';

@Component({
  selector: 'app-empty-state',
  standalone: true,
  imports: [MatIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: '<mat-icon>{{ icon() }}</mat-icon><h2>{{ heading() }}</h2><ng-content />',
  styles: [`
    :host {
      display: grid;
      justify-items: center;
      gap: 12px;
      padding: 40px 16px;
      text-align: center;
      grid-column: 1 / -1;
    }

    h2 {
      font: var(--mat-sys-title-large);
      margin: 0;
    }

    mat-icon {
      color: var(--mat-sys-primary);
      background: var(--mat-sys-primary-container);
      padding: 16px;
      border-radius: 20px;
      box-sizing: content-box;
    }
  `]
})
export class EmptyStateComponent {
  readonly icon = input.required<string>();
  readonly heading = input.required<string>();
}
