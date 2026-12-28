import {ChangeDetectionStrategy, Component, input} from '@angular/core';

@Component({
  selector: 'app-page-header',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: '<h1>{{ heading() }}</h1><ng-content />',
  styles: [`
    :host {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
      margin: 8px 0 20px;
    }

    h1 {
      font: var(--mat-sys-headline-medium);
      font-weight: 750;
      margin: 0;
    }
  `]
})
export class PageHeaderComponent {
  readonly heading = input.required<string>();
}
