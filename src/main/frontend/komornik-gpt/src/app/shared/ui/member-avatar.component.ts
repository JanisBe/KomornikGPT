import {ChangeDetectionStrategy, Component, computed, input, signal} from '@angular/core';
import {CdkConnectedOverlay, CdkOverlayOrigin} from '@angular/cdk/overlay';
import type {User} from '../../core/models/user.model';

@Component({
  selector: 'app-member-avatar',
  standalone: true,
  imports: [CdkOverlayOrigin, CdkConnectedOverlay],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <button type="button" cdkOverlayOrigin #origin="cdkOverlayOrigin"
            [attr.aria-label]="label()" [attr.aria-expanded]="open()"
            [style.background-color]="color()" (click)="open.set(!open())">
      {{ initials() }}
    </button>
    <ng-template cdkConnectedOverlay [cdkConnectedOverlayOrigin]="origin"
                 [cdkConnectedOverlayOpen]="open()" [cdkConnectedOverlayViewportMargin]="8"
                 (overlayOutsideClick)="open.set(false)" (detach)="open.set(false)">
      <div class="contact" role="status">
        <strong>{{ label() }}</strong>
        <span>{{ member().email?.trim() || 'Brak adresu e-mail' }}</span>
      </div>
    </ng-template>
  `,
  styles: [`
    button {
      cursor: pointer;
      border: 0;
      padding: 0;
      display: grid;
      place-items: center;
      width: 40px;
      height: 40px;
      color: #101b1b;
      border-radius: 50%;
      font: var(--mat-sys-label-large);
      font-weight: 700;
    }
    button:hover, button:focus-visible, button[aria-expanded="true"] {
      outline: 2px solid var(--mat-sys-primary);
      outline-offset: 1px;
    }

    .contact {
      display: grid;
      gap: 2px;
      margin-block: 6px;
      padding: 12px 16px;
      max-width: min(320px, calc(100vw - 56px));
      overflow-wrap: anywhere;
      background: var(--mat-sys-surface-container-lowest);
      color: var(--mat-sys-on-surface);
      border: 1px solid var(--mat-sys-outline-variant);
      border-radius: var(--app-radius-small);
      box-shadow: var(--mat-sys-level2);
      font: var(--mat-sys-body-medium);
    }

    .contact span {
      color: var(--mat-sys-on-surface-variant);
    }
  `]
})
export class MemberAvatarComponent {
  readonly open = signal(false);
  readonly member = input.required<Pick<User, 'id' | 'name' | 'surname' | 'username' | 'email'>>();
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
