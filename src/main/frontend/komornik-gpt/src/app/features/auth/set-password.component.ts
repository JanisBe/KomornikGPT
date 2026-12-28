import {ChangeDetectionStrategy, Component, inject, OnInit, signal} from '@angular/core';

import {
  AbstractControl,
  FormBuilder,
  FormsModule,
  ReactiveFormsModule,
  ValidationErrors,
  Validators
} from '@angular/forms';
import {ActivatedRoute, Router, RouterLink} from '@angular/router';
import {MatInputModule} from '@angular/material/input';
import {MatButtonModule} from '@angular/material/button';
import {NotificationService} from '../../core/services/notification.service';
import {MatIconModule} from "@angular/material/icon";
import {PasswordService} from '../../core/services/password.service';
import {AuthService} from '../../core/services/auth.service';
import {finalize} from "rxjs";

@Component({
  selector: 'app-set-password',
  standalone: true,
  imports: [ReactiveFormsModule, MatInputModule, MatButtonModule, RouterLink, FormsModule, MatIconModule],
  template: `
    <form [formGroup]="form" (ngSubmit)="onSubmit()" class="password-form">
      <h2>Ustaw nowe hasło</h2>

      @if (this.error) {
        <div class="error">{{ this.error }}</div>
      }

      <mat-form-field appearance="outline">
        <mat-label>Nowe hasło:</mat-label>
        <input matInput [type]="hide ? 'password' : 'text'" formControlName="newPassword" required minlength="4"/>
        <button mat-icon-button matSuffix (click)="hide = !hide" type="button" [disabled]="isLoading()">
          <mat-icon>{{ hide ? 'visibility_off' : 'visibility' }}</mat-icon>
        </button>
        @if (form.get('newPassword')?.errors?.['required'] && (form.get('newPassword')?.dirty || form.get('newPassword')?.touched)) {
          <mat-error>Hasło jest wymagane</mat-error>
        }
        @if (form.get('newPassword')?.errors?.['minlength'] && (form.get('newPassword')?.dirty || form.get('newPassword')?.touched)) {
          <mat-error>Hasło musi mieć przynajmniej 4 znaki</mat-error>
        }
      </mat-form-field>
      <mat-form-field appearance="outline">
        <mat-label>Powtórz hasło:</mat-label>
        <input matInput [type]="hideConfirm ? 'password' : 'text'" formControlName="confirmPassword"
               required/>
        <button mat-icon-button matSuffix (click)="hideConfirm = !hideConfirm" type="button" [disabled]="isLoading()">
          <mat-icon>{{ hideConfirm ? 'visibility_off' : 'visibility' }}</mat-icon>
        </button>
        @if (form.get('confirmPassword')?.errors?.['incorrect']) {
          <mat-error>Hasła nie są takie same</mat-error>
        } @else if ((form.get('confirmPassword')?.dirty || form.get('confirmPassword')?.touched)) {
          <mat-error>Powtórz hasło</mat-error>
        }
      </mat-form-field>
      <button mat-flat-button color="primary" type="submit" [disabled]="form.invalid || isLoading()">
        {{ isLoading() ? 'Zapisywanie...' : 'Zapisz hasło' }}
      </button>
      <button mat-flat-button color="primary" type="button" [routerLink]="['/dashboard']" [disabled]="isLoading()">
        Pomiń tym razem
      </button>
    </form>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .password-form {
      max-width: 400px;
      margin: 0 auto;
      display: flex;
      flex-direction: column;
      gap: 12px;
    }

    .error {
      color: var(--mat-sys-error);
    }
  `]
})
export class SetPasswordComponent implements OnInit {
  private readonly authService = inject(AuthService);
  private readonly passwordService = inject(PasswordService);
  private readonly router = inject(Router);
  private readonly notificationService = inject(NotificationService);
  private readonly route = inject(ActivatedRoute);
  private readonly fb = inject(FormBuilder);
  error: string | undefined;
  hide = true;
  hideConfirm = true;

  isLoading = signal(false);
  form = this.fb.group({
    newPassword: ['', [Validators.required, Validators.minLength(4)]],
    confirmPassword: ['', Validators.required]
  }, {validators: this.passwordsMatchValidator});
  private token: string | null = null;

  ngOnInit(): void {
    this.token = this.route.snapshot.queryParamMap.get('token');
    if (!this.token && !this.authService.isAuthenticated()) {
      void this.router.navigate(['/login']);
    }
  }

  onSubmit(): void {
    if (this.form.invalid || this.isLoading()) return;
    const {newPassword} = this.form.value;

    if (newPassword != null) {
      this.error = undefined;
      this.isLoading.set(true);
      const changePassword$ = this.token
        ? this.passwordService.setPasswordWithToken(newPassword, this.token)
        : this.passwordService.setPassword(newPassword);

      changePassword$
        .pipe(finalize(() => this.isLoading.set(false)))
        .subscribe({
          next: () => {
            this.notificationService.showSuccess('Hasło zostało zaktualizowane.');
            void this.router.navigate(['/dashboard']);
          },
          error: (error) => {
            if (error.status === 404) {
              this.error = 'Token jest nieprawidłowy.'
            } else {
              this.error = 'Nie udało się ustawić hasła.'
            }
          }
        });
    }
  }

  passwordsMatchValidator(form: AbstractControl): ValidationErrors | null {
    const password = form.get('newPassword')?.value;
    const confirmPassword = form.get('confirmPassword')?.value;
    return password === confirmPassword ? null : {passwordsMismatch: true};
  }
}
