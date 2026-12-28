import {ChangeDetectionStrategy, Component, inject, OnInit, signal} from '@angular/core';
import {ActivatedRoute, Router} from '@angular/router';
import {PasswordService} from '../../core/services/password.service';
import {MatProgressSpinnerModule} from '@angular/material/progress-spinner';
import {finalize} from "rxjs";

@Component({
  selector: 'app-confirm-email',
  standalone: true,
  imports: [MatProgressSpinnerModule],
  template: `
    <div class="container">
      @if (isLoading()) {
        <mat-spinner diameter="40"></mat-spinner>
      }
      <p>{{ message() }}</p>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .container {
      display: flex;
      flex-direction: column;
      justify-content: center;
      align-items: center;
      min-height: calc(100dvh - 116px);
      box-sizing: border-box;
      font-size: 24px;
      gap: 20px;
    }
  `]
})
export class ConfirmEmailComponent implements OnInit {
  message = signal('Weryfikowanie adresu e-mail...');
  isLoading = signal(true);

  private readonly route = inject(ActivatedRoute);
  private readonly passwordService = inject(PasswordService);
  private readonly router = inject(Router);

  ngOnInit(): void {
    const token = this.route.snapshot.queryParamMap.get('token');
    if (token) {
      this.passwordService.confirmEmail(token)
        .pipe(finalize(() => this.isLoading.set(false)))
        .subscribe({
          next: () => {
            this.message.set('Adres e-mail został pomyślnie zweryfikowany. Zostaniesz przekierowany na stronę główną.');
            setTimeout(() => {
              void this.router.navigate(['/dashboard']);
            }, 3000);
          },
          error: (error) => {
            console.error(error);
            this.message.set('Wystąpił błąd podczas weryfikacji adresu e-mail. Spróbuj ponownie.');
          }
        });
    } else {
      this.isLoading.set(false);
      this.message.set('Brak tokenu weryfikacyjnego.');
    }
  }
}
