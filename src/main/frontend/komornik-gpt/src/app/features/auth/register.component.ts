import {ChangeDetectionStrategy, Component, inject, OnInit, signal} from '@angular/core';
import {
  AbstractControl,
  AsyncValidatorFn,
  FormBuilder,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  Validators
} from '@angular/forms';
import {Router, RouterModule} from '@angular/router';

import {NotificationService} from '../../core/services/notification.service';
import {UserService} from '../../core/services/user.service';
import {MatIconModule} from "@angular/material/icon";
import {MatButtonModule} from "@angular/material/button";
import {MatCardModule} from "@angular/material/card";
import {MatFormFieldModule} from "@angular/material/form-field";
import {MatInputModule} from "@angular/material/input";
import {MatProgressBarModule} from "@angular/material/progress-bar";
import {finalize, map, Observable} from "rxjs";

@Component({
  selector: 'app-register',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    RouterModule,
    MatIconModule,
    MatButtonModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule
  ],
  template: `
    <div class="register-container">
      <mat-card class="register-card">
        <mat-card-header>
          <mat-card-title role="heading" aria-level="1">Zarejestruj się</mat-card-title>
        </mat-card-header>

        @if (isLoading()) {
          <mat-progress-bar mode="indeterminate"></mat-progress-bar>
        }

        <mat-card-content>
          <form [formGroup]="registerForm" (ngSubmit)="onSubmit()">
            <mat-form-field appearance="outline">
              <mat-label>Nazwa użytkownika</mat-label>
              <input matInput formControlName="username" autocomplete="username" required>
              @if (registerForm.get('username')?.errors?.['usernameExists']) {
                <mat-error>Nazwa użytkownika jest już zajęta.</mat-error>
              }
            </mat-form-field>

            <mat-form-field appearance="outline">
              <mat-label>Email</mat-label>
              <input matInput formControlName="email" autocomplete="email" required>
              @if (registerForm.get('email')?.errors?.['emailExists']) {
                <mat-error>Email jest już zajęty.</mat-error>
              } @else if (registerForm.get('email')?.errors?.['email'] && (registerForm.get('email')?.dirty || registerForm.get('email')?.touched)) {
                <mat-error>Email niepoprawny</mat-error>
              }
            </mat-form-field>

            <mat-form-field appearance="outline">
              <mat-label>Imię</mat-label>
              <input matInput formControlName="name" autocomplete="given-name" required>
            </mat-form-field>

            <mat-form-field appearance="outline">
              <mat-label>Nazwisko</mat-label>
              <input matInput formControlName="surname" autocomplete="family-name" required>
            </mat-form-field>

            <mat-form-field appearance="outline">
              <mat-label>Hasło</mat-label>
              <input matInput [type]="hide ? 'password' : 'text'" formControlName="password" autocomplete="new-password" required minlength="4">
              <button mat-icon-button matSuffix [attr.aria-label]="hide ? 'Pokaż hasło' : 'Ukryj hasło'"
                      (click)="hide = !hide" type="button" [disabled]="isLoading()">
                <mat-icon>{{ hide ? 'visibility_off' : 'visibility' }}</mat-icon>
              </button>
              @if (registerForm.get('password')?.errors?.['required'] && registerForm.get('password')?.touched) {
                <mat-error>Hasło jest wymagane.</mat-error>
              }
              @if (registerForm.get('password')?.errors?.['minlength'] && registerForm.get('password')?.touched) {
                <mat-error>Hasło musi mieć przynajmniej 4 znaki.</mat-error>
              }
            </mat-form-field>

            <button mat-flat-button color="primary" type="submit" class="w-100"
                    [disabled]="registerForm.invalid || isLoading()">
              {{ isLoading() ? 'Rejestrowanie...' : 'Zarejestruj się' }}
            </button>
          </form>
          <div class="text-center mt-3">
            <p>Masz już konto? <a mat-button color="primary" routerLink="/login" class="login-link">Zaloguj się</a></p>
          </div>
        </mat-card-content>
      </mat-card>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .register-container {
      display: flex;
      justify-content: center;
      align-items: start;
      min-height: calc(100dvh - 116px);
      box-sizing: border-box;
      padding: 0;
    }

    .register-card {
      width: 100%;
      max-width: 448px;
      padding: clamp(0px, 2vw, 16px);
      box-sizing: border-box;
    }

    mat-card-title {
      font-weight: 750;
      line-height: 1.3;
      font-size: 26px;
    }

    mat-card-header {
      justify-content: center;
      margin-bottom: 20px;
    }

    mat-form-field {
      width: 100%;
      display: block;
      margin-bottom: 8px;
    }

    .w-100 {
      width: 100%;
      min-height: 44px;
    }

    .text-center {
      text-align: center;
    }

    .login-link {
      font-weight: 500;
      color: var(--mat-sys-primary);
    }
  `]
})
export class RegisterComponent implements OnInit {
  registerForm!: FormGroup;
  hide = true;
  isLoading = signal(false);

  private readonly fb = inject(FormBuilder);
  private readonly router = inject(Router);
  private readonly notificationService = inject(NotificationService);
  private readonly userService = inject(UserService);

  ngOnInit(): void {
    this.registerForm = this.fb.group({
      username: ['', [Validators.required], [this.existingUsernameValidator()]],
      email: ['', [Validators.required, Validators.email], [this.existingEmailValidator()]],
      name: ['', Validators.required],
      surname: ['', Validators.required],
      password: ['', [Validators.required, Validators.minLength(4)]]
    }, {updateOn: 'blur'});
  }

  existingUsernameValidator(): AsyncValidatorFn {
    return (control: AbstractControl): Observable<ValidationErrors | null> => {
      return this.userService.checkUsernameExists(control.value).pipe(
        map(exists => (exists ? {usernameExists: true} : null))
      );
    };
  }

  existingEmailValidator(): AsyncValidatorFn {
    return (control: AbstractControl): Observable<ValidationErrors | null> => {
      return this.userService.checkEmailExists(control.value).pipe(
        map(exists => (exists ? {emailExists: true} : null))
      );
    };
  }

  onSubmit(): void {
    if (this.registerForm.invalid) {
      return;
    }

    this.isLoading.set(true);

    this.userService.registerUser(this.registerForm.value)
      .pipe(finalize(() => this.isLoading.set(false)))
      .subscribe({
        next: () => {
          this.notificationService.showInfo('Sprawdź podanego maila i kliknij w link aktywacyjny');
          void this.router.navigate(['/login']);
        },
        error: (error) => {
          console.error(error);
          this.notificationService.showError('Registration failed. Please try again.');
        }
      });
  }
}


