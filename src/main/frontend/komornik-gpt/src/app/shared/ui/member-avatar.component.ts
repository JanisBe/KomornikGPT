import {ChangeDetectionStrategy, Component, input} from '@angular/core';

@Component({
  selector: 'app-member-avatar',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: '<span aria-hidden="true">{{ name().trim().charAt(0).toLocaleUpperCase("pl") }}</span>',
  styles: [`
    span {
      display: grid;
      place-items: center;
      width: 36px;
      height: 36px;
      color: var(--mat-sys-on-secondary-container);
      background: var(--mat-sys-secondary-container);
      border-radius: 50%;
      font: var(--mat-sys-title-medium);
    }
  `]
})
export class MemberAvatarComponent {
  readonly name = input.required<string>();
}
