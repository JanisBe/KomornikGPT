import {MatDialog} from '@angular/material/dialog';
import {ConfirmDialogComponent} from '../../shared/ui/confirm-dialog.component';
import {DatePipe} from '@angular/common';
import {ChangeDetectionStrategy, Component, effect, inject, input, output, signal} from '@angular/core';
import {MatButtonModule} from '@angular/material/button';
import {MatIcon} from '@angular/material/icon';
import {MatInputModule} from '@angular/material/input';
import {MatFormFieldModule} from '@angular/material/form-field';
import {ExpenseNote, ExpenseToolsService} from '../../core/services/expense-tools.service';
import {NotificationService} from '../../core/services/notification.service';

@Component({
  selector: 'app-attachment-preview',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (url(); as src) {
      <button class="thumbnail" type="button" (click)="viewer.showModal()"
              [attr.aria-label]="'Powiększ ' + note().filename">
        <img [src]="src" alt="" (error)="url.set(null)"/>
      </button>
      <dialog #viewer [attr.aria-label]="note().filename">
        <button type="button" (click)="viewer.close()">Zamknij</button>
        <img [src]="src" [alt]="note().filename || 'Załącznik'"/>
      </dialog>
    } @else if (url() === null) {
      <small>Podgląd niedostępny</small>
    }
  `,
  styles: `
    .thumbnail {
      display: block;
      padding: 0;
      border: none;
      background: transparent;
      cursor: zoom-in;
    }

    .thumbnail img {
      display: block;
      width: 116px;
      height: 116px;
      border-radius: 12px;
      object-fit: cover;
    }

    dialog {
      background: #101515;
      padding: 12px;
      border: none;
      border-radius: 16px;
    }

    dialog::backdrop {
      background: #000c;
    }

    dialog button {
      display: block;
      margin-left: auto;
      padding: 12px;
      cursor: pointer;
      color: white;
      background: transparent;
      border: none;
    }

    dialog img {
      display: block;
      max-width: 90vw;
      max-height: 80dvh;
      object-fit: contain;
    }
  `
})
class AttachmentPreviewComponent {
  readonly expenseId = input.required<number>();
  readonly note = input.required<ExpenseNote>();
  readonly url = signal<string | null | undefined>(undefined);
  private readonly api = inject(ExpenseToolsService);

  constructor() {
    effect(cleanup => {
      const note = this.note();
      this.url.set(undefined);
      let src: string | undefined;
      const request = this.api.download(this.expenseId(), note.id).subscribe({
        next: blob => {
          const type = note.filename?.endsWith('.png') ? 'image/png' : 'image/jpeg';
          src = URL.createObjectURL(blob.slice(0, blob.size, type));
          this.url.set(src);
        },
        error: () => this.url.set(null)
      });
      cleanup(() => {
        request.unsubscribe();
        if (src) URL.revokeObjectURL(src);
      });
    });
  }
}

@Component({
  selector: 'app-expense-notes',
  standalone: true,
  imports: [AttachmentPreviewComponent, DatePipe, MatButtonModule, MatIcon, MatFormFieldModule, MatInputModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <details (toggle)="opened($event)">
      <summary>Komentarze i załączniki</summary>
      <p>Widoczne dla członków grupy. JPG, PNG lub PDF do 8 MB.</p>
      @if (failed()) {
        <button mat-button type="button" (click)="load()">Ponów pobieranie</button>
      }
      @for (note of notes(); track note.id) {
        <article>
          <strong>{{ note.author }}</strong> {{ note.postedAt | date:'dd.MM.yyyy, HH:mm' }}
          @if (note.mine) {
            <button type="button" mat-icon-button aria-label="Usuń wpis" [disabled]="busy()" (click)="remove(note)">
              <mat-icon>delete</mat-icon>
            </button>
          }
          <p>{{ note.body }}</p>
          @if (note.filename) {
            @if (note.filename.endsWith('.jpeg') || note.filename.endsWith('.jpg') || note.filename.endsWith('.png')) {
              <app-attachment-preview [expenseId]="expenseId()!" [note]="note"/>
            }
            <button mat-button type="button" (click)="download(note)">
              <mat-icon>download</mat-icon>
              {{ note.filename }}
            </button>
          }
        </article>
      }
      <mat-form-field appearance="outline" subscriptSizing="dynamic">
        <mat-label>Komentarz</mat-label>
        <textarea matInput rows="2" maxlength="2000" [disabled]="busy()" [value]="body()"
                  (input)="body.set($any($event.target).value); modified.emit()"></textarea>
      </mat-form-field>
      <div>
        <input type="file" #picker hidden accept="image/jpeg,image/png,application/pdf" (change)="choose(picker)"/>
        <button mat-stroked-button type="button" [disabled]="busy()" (click)="picker.click()">
          <mat-icon>attach_file</mat-icon>
          Dodaj plik
        </button>
        @if (file(); as selected) {
          <span>{{ selected.name }}</span>
          <button type="button" mat-icon-button aria-label="Odłącz plik" (click)="file.set(undefined)">
            <mat-icon>close</mat-icon>
          </button>
        }
        @if (expenseId()) {
          <button mat-flat-button type="button" [disabled]="busy() || !value()" (click)="send()">Opublikuj</button>
        } @else if (value()) {
          <span>Wpis zostanie dodany przy zapisie wydatku. Szkic nie zawiera pliku.</span>
        }
      </div>
      @if (busy()) {
        <p role="status">Przetwarzanie…</p>
      }
    </details>
  `,
  styles: [`
    details { margin: 12px 0; overflow-wrap:anywhere; }
    summary { cursor:pointer; padding:12px 0; font:var(--mat-sys-title-medium); }
    summary:focus-visible { outline:3px solid var(--app-focus); }
    article { border-top:1px solid var(--mat-sys-outline-variant); padding:12px 0; }
    mat-form-field { width:100%; }
    div { display:flex; flex-wrap:wrap; gap:8px; align-items:center; margin:12px 0; }
    button { max-width:100%; height:auto; min-height:40px; }
    p { white-space:pre-wrap; }
  `]
})
export class ExpenseNotesComponent {
  readonly expenseId = input<number>();
  readonly modified = output<void>();
  readonly body = signal('');
  readonly file = signal<File | undefined>(undefined);
  readonly notes = signal<ExpenseNote[]>([]);
  readonly busy = signal(false);
  readonly failed = signal(false);
  private readonly dialog = inject(MatDialog);
  private readonly api = inject(ExpenseToolsService);
  private readonly notifications = inject(NotificationService);

  value() {
    const body = this.body().trim();
    const file = this.file();
    return body || file ? {body, file} : undefined;
  }

  reset() {
    this.body.set('');
    this.file.set(undefined);
  }

  choose(input: HTMLInputElement) {
    const file = input.files?.[0];
    input.value = '';
    if (!file) return;
    if (!['image/jpeg', 'image/png', 'application/pdf'].includes(file.type) || !file.size || file.size > 8388608) {
      this.notifications.showError('Wybierz JPG, PNG lub PDF do 8 MB');
    } else this.file.set(file);
  }

  opened(event: Event) {
    if ((event.target as HTMLDetailsElement).open && this.expenseId()) this.load();
  }

  load() {
    this.busy.set(true);
    this.api.notes(this.expenseId()!).subscribe({
      next: rows => {
        this.notes.set(rows);
        this.failed.set(false);
        this.busy.set(false);
      },
      error: () => {
        this.failed.set(true);
        this.error();
      }
    });
  }

  send() {
    this.busy.set(true);
    this.api.add(this.expenseId()!, this.body(), this.file()).subscribe({
      next: () => {
        this.reset();
        this.load();
      },
      error: () => this.error()
    });
  }

  remove(note: ExpenseNote) {
    ConfirmDialogComponent.ask(this.dialog, {
      title: 'Usuń wpis',
      message: note.filename ? 'Usunąć wpis wraz z załącznikiem?' : 'Usunąć ten komentarz?',
      action: 'Usuń', destructive: true
    }).subscribe(confirmed => {
      if (!confirmed) return;
      this.busy.set(true);
      this.api.remove(this.expenseId()!, note.id).subscribe({next: () => this.load(), error: () => this.error()});
    });
  }

  download(note: ExpenseNote) {
    this.api.download(this.expenseId()!, note.id).subscribe({
      next: data => {
        const link = document.createElement('a');
        link.href = URL.createObjectURL(data);
        link.download = note.filename!;
        link.click();
        setTimeout(() => URL.revokeObjectURL(link.href), 30000);
      },
      error: () => this.error()
    });
  }

  private error() {
    this.busy.set(false);
    this.notifications.showError('Operacja nie powiodła się. Sprawdź dostęp i limit 10 załączników.');
  }
}
