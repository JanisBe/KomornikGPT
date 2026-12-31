import {ChangeDetectionStrategy, Component, computed, input} from '@angular/core';
import type {User} from '../../core/models/user.model';

@Component({
  selector: 'app-member-avatar',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <span role="img" [attr.aria-label]="label()" [title]="label()" [style.background-color]="color()">
      {{ initials() }}
    </span>
  `,
  styles: [`
    span {
      display: grid;
      place-items: center;
      width: 40px;
      height: 40px;
      color: #101b1b;
      border-radius: 50%;
      font: var(--mat-sys-label-large);
      font-weight: 700;
    }
  `]
})
export class MemberAvatarComponent {
  readonly member = input.required<Pick<User, 'id' | 'name' | 'surname' | 'username'>>();
  readonly color = computed(() => ['#d9eee9', '#ffdeb6', '#d8dbff', '#ffd6dc'][this.member().id % 4]);
  readonly label = computed(() => {
    const {name, surname, username} = this.member();
    return [name, surname].filter(Boolean).join(' ').trim() || username?.trim() || '?';
  });
  readonly initials = computed(() => {
    const words = this.label().split(/\s+/);
    const letters = words.length > 1 ? [Array.from(words[0])[0], Array.from(words.at(-1)!)[0]]
      : Array.from(words[0]).slice(0, 2);
    return letters.join('').toLocaleUpperCase('pl');
  });
}
