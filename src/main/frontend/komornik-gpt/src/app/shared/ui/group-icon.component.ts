import {ChangeDetectionStrategy, Component, computed, input} from '@angular/core';
import {groupIcons} from './group-icons';

@Component({
  selector: 'app-group-icon',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {'aria-hidden': 'true', '[attr.data-group-color]': 'color()'},
  template: `
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"
         stroke-linecap="round" stroke-linejoin="round" focusable="false">
      <path [attr.d]="path()"/>
    </svg>
  `,
  styles: [`
    :host { display: inline-flex; vertical-align: middle; flex: none; }
    svg { width: 24px; height: 24px; }
  `]
})
export class GroupIconComponent {
  readonly icon = input.required<string>();
  readonly color = input.required<string>();
  readonly path = computed(() => (groupIcons.find(item => item.id === this.icon()) ?? groupIcons[0]).path);
}
