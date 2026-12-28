import {ChangeDetectionStrategy, Component, inject, OnInit, signal} from '@angular/core';
import {
  AbstractControl,
  FormBuilder,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  Validators
} from '@angular/forms';
import {ActivatedRoute, Router, RouterModule} from '@angular/router';
import {NotificationService} from '../../core/services/notification.service';

import {MatCardModule} from '@angular/material/card';
import {MatFormFieldModule} from '@angular/material/form-field';
import {MatInputModule} from '@angular/material/input';
import {MatIconModule} from '@angular/material/icon';
import {MatButtonModule} from '@angular/material/button';
import {MatProgressBarModule} from '@angular/material/progress-bar';
import {PasswordService} from '../../core/services/password.service';

@Component({
  selector: 'app-reset-password',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    RouterModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatProgressBarModule,
    MatIconModule
  ],
  template: `
    <div class="reset-password-container">
      <mat-card class="reset-password-card">
        <mat-card-header>
          <mat-card-title>Ustaw nowe hasło</mat-card-title>
        </mat-card-header>

        @if (isLoading()) {
          <mat-progress-bar mode="indeterminate"></mat-progress-bar>
        }

        <mat-card-content>
          <form [formGroup]="resetPasswordForm" (ngSubmit)="onSubmit()">
            <mat-form-field appearance="outline">
              <mat-label>Nowe hasło</mat-label>
              <input matInput [type]="hide ? 'password' : 'text'" formControlName="password" required>
              <button mat-icon-button matSuffix (click)="hide = !hide" type="button">
                <mat-icon>{{ hide ? 'visibility_off' : 'visibility' }}</mat-icon>
              </button>
              @if (resetPasswordForm.get('password')?.errors?.['required'] && resetPasswordForm.get('password')?.touched) {
                <mat-error>Hasło jest wymagane</mat-error>
              }
              @if (resetPasswordForm.get('password')?.errors?.['minlength'] && resetPasswordForm.get('password')?.touched) {
                <mat-error>Hasło musi mieć przynajmniej 4 znaki</mat-error>
              }
            </mat-form-field>

            <mat-form-field appearance="outline">
              <mat-label>Potwierdź hasło</mat-label>
              <input matInput [type]="hideConfirm ? 'password' : 'text'" formControlName="confirmPassword" required>
              <button mat-icon-button matSuffix (click)="hideConfirm = !hideConfirm" type="button">
                <mat-icon>{{ hideConfirm ? 'visibility_off' : 'visibility' }}</mat-icon>
              </button>
              @if (resetPasswordForm.get('confirmPassword')?.errors?.['required'] && resetPasswordForm.get('confirmPassword')?.touched) {
                <mat-error>Potwierdzenie hasła jest wymagane</mat-error>
              }
              @if (resetPasswordForm.errors?.['passwordsMismatch'] && resetPasswordForm.get('confirmPassword')?.touched) {
                <mat-error>Hasła nie są identyczne</mat-error>
              }
              @if (resetPasswordForm.get('passwordsMismatch')?.errors?.['minlength'] && resetPasswordForm.get('passwordsMismatch')?.touched) {
                <mat-error>Hasło musi mieć przynajmniej 4 znaki</mat-error>
              }
            </mat-form-field>

            @if (errorMessage) {
              <div class="error-message">{{ errorMessage }}</div>
            }

            <div class="form-actions">
              <button mat-flat-button color="primary" type="submit"
                      [disabled]="resetPasswordForm.invalid || isLoading() || !this.token">
                Ustaw hasło
              </button>
            </div>
          </form>
        </mat-card-content>
      </mat-card>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .reset-password-container {
      display: flex;
      justify-content: center;
      align-items: start;
      min-height: calc(100dvh - 116px);
      box-sizing: border-box;
      padding: 20px;
      background-color: var(--mat-sys-surface);
    }

    .reset-password-card {
      width: 100%;
      max-width: 400px;
    }

    mat-card-header {
      justify-content: center;
      margin-bottom: 20px;
    }

    mat-form-field {
      width: 100%;
      display: block;
      margin-bottom: 16px;
    }

    .form-actions {
      display: flex;
      justify-content: center;
      margin-top: 24px;
    }

    .error-message {
      color: var(--mat-sys-error);
      text-align: center;
      margin-bottom: 1rem;
    }
  `]
})
export class ResetPasswordComponent implements OnInit {
  resetPasswordForm!: FormGroup;
  isLoading = signal(false);
  errorMessage = '';
  hide = true;
  hideConfirm = true;
  token = '';
  private readonly fb = inject(FormBuilder);
  private readonly passwordService = inject(PasswordService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly notificationService = inject(NotificationService);

  ngOnInit(): void {
    this.resetPasswordForm = this.fb.group({
      password: ['', [Validators.required, Validators.minLength(4)]],
      confirmPassword: ['', Validators.required]
    }, {validators: this.passwordsMatchValidator});

    this.route.queryParams.subscribe(params => {
      this.token = params['token'];
      if (!this.token) {
        this.errorMessage = 'Brak tokenu resetującego hasło.';
      }
    });
  }

  passwordsMatchValidator(form: AbstractControl): ValidationErrors | null {
    const password = form.get('password')?.value;
    const confirmPassword = form.get('confirmPassword')?.value;
    return password === confirmPassword ? null : {passwordsMismatch: true};
  }

  onSubmit(): void {
    if (this.resetPasswordForm.valid && this.token) {
      this.isLoading.set(true);
      this.errorMessage = '';
      const password = this.resetPasswordForm.get('password')?.value;

      this.passwordService.resetPassword(this.token, password).subscribe({
        next: () => {
          this.isLoading.set(false);
          this.notificationService.showSuccess('Hasło zostało zresetowane pomyślnie.');
          void this.router.navigate(['/login']);
        },
        error: (err) => {
          if (err.status === 404) {
            this.errorMessage = 'Twój token jest nieprawidłowy lub przedawniony. Spróbuj ponownie.';
          } else {
            this.errorMessage = 'Wystąpił błąd podczas resetowania hasła. Spróbuj ponownie.';
          }
          this.isLoading.set(false);
          console.error(err);
        }
      });
    }
  }
}
