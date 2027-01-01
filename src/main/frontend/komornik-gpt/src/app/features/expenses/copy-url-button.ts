import {MatMenuModule} from '@angular/material/menu';
import {MatDialog} from '@angular/material/dialog';
import {ShareQrComponent} from './share-qr.component';
import {ChangeDetectionStrategy, Component, inject, Input} from '@angular/core';
import {Clipboard, ClipboardModule} from '@angular/cdk/clipboard';
import {NotificationService} from '../../core/services/notification.service';
import {MatIconModule} from '@angular/material/icon';
import {MatButtonModule} from '@angular/material/button';

import {MatTooltipModule} from '@angular/material/tooltip';

@Component({
  selector: 'app-copy-url-button',
  standalone: true,
  imports: [
    ClipboardModule, MatMenuModule,
    MatIconModule,
    MatButtonModule,
    MatTooltipModule
  ],
  template: `
    <div class="copy-url-button">
      <button matTooltip="Wyślij link do tego rozliczenia" mat-icon-button [matMenuTriggerFor]="shareMenu"
              aria-label="Udostępnij link">
        <mat-icon class="copy-icon">share</mat-icon>
      </button>
      <button mat-icon-button [matTooltip]="copyGroupName ? 'Kopiuj nazwę grupy' : 'Kopiuj link'"
              [attr.aria-label]="copyGroupName ? 'Kopiuj nazwę grupy' : 'Kopiuj link'"
              (click)="copyGroupName ? copyName() : copyUrl()">
        <mat-icon class="copy-icon">content_copy</mat-icon>
      </button>
      <mat-menu #shareMenu="matMenu">
        @if (copyGroupName) {
          <button mat-menu-item (click)="copyUrl()">
            <mat-icon>link</mat-icon>
            Kopiuj link
          </button>
        }
        <button mat-menu-item (click)="qr()">
          <mat-icon>qr_code</mat-icon>
          Pokaż kod QR
        </button>
        <button mat-menu-item (click)="share()">
          <mat-icon>share</mat-icon>
          Wyślij link
        </button>
      </mat-menu>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .copy-url-button {
      display: flex;
      align-items: center;
      gap: 2px;
    }

    .copy-icon {
      font-size: 20px;
      line-height: 24px;
    }
  `]
})
export class CopyUrlButtonComponent {
  private readonly clipboard = inject(Clipboard);
  private readonly notificationService = inject(NotificationService);

  @Input() copyGroupName = false;
  @Input() groupId!: number;

  @Input() viewToken?: string = '';
  @Input() groupName!: string;

  private get url() {
    const url = new URL('/groups/' + this.groupId + '/expenses', window.location.origin);
    if (this.viewToken) url.searchParams.set('token', this.viewToken);
    return url.href;
  }

  private readonly dialog = inject(MatDialog);

  async qr() {
    try {
      const {default: qrcode} = await import('qrcode-generator');
      const qr = qrcode(0, 'M');
      qr.addData(this.url);
      qr.make();
      const image = qr.createDataURL(8, 32);
      this.dialog.open(ShareQrComponent, {
        width: '400px',
        data: {image, name: this.groupName, publicLink: !!this.viewToken}
      });
    } catch {
      this.notificationService.showError('Nie udało się utworzyć kodu QR');
    }
  }

  copyName(): void {
    if (this.clipboard.copy(this.groupName)) {
      this.notificationService.showInfo('Skopiowano nazwę grupy.');
    } else {
      this.notificationService.showError('Nie udało się skopiować nazwy grupy.');
    }
  }

  copyUrl(): void {
    if (this.clipboard.copy(this.url)) {
      this.notificationService.showInfo('Skopiowano link do rozliczenia.');
    } else {
      this.notificationService.showError('Nie udało się skopiować linku.');
    }
  }

  share() {
    if (navigator.share) {
      navigator.share({
        title: 'Rozliczenia grupy ' + this.groupName,
        text: 'Rozliczenia grupy ' + this.groupName,
        url: this.url
      }).catch(() => {
        //jak coś pójdzie nie tak
      });
    } else {
      this.notificationService.showInfo('Udostępnianie jest niedostępne w tej przeglądarce. Użyj przycisku „Kopiuj link”.');
    }
  }
}
