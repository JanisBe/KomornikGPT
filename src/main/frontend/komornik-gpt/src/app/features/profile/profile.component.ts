import {ThemeService} from '../../core/services/theme.service';
import {MemberAvatarComponent} from '../../shared/ui/member-avatar.component';
import {authErrorMessage} from '../../core/services/auth-error';
import {ChangeDetectionStrategy, Component, inject, OnInit, signal} from '@angular/core';

import {
  AbstractControl,
  FormBuilder,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  Validators
} from '@angular/forms';
import {MatCardModule} from '@angular/material/card';
import {MatFormFieldModule} from '@angular/material/form-field';
import {MatInputModule} from '@angular/material/input';
import {MatButtonModule} from '@angular/material/button';
import {MatExpansionModule} from '@angular/material/expansion';
import {MatDividerModule} from '@angular/material/divider';
import {MatListModule} from '@angular/material/list';
import {RouterModule} from '@angular/router';
import {Group} from '../../core/models/group.model';
import {UpdateUserRequest, User} from '../../core/models/user.model';
import {AuthService} from '../../core/services/auth.service';
import {GroupService} from '../../core/services/group.service';
import {NotificationService} from '../../core/services/notification.service';
import {HttpErrorResponse} from '@angular/common/http';
import {DatePipe} from '@angular/common';
import {MatIconModule} from '@angular/material/icon';
import {WebAuthnService} from '../../core/services/webauthn.service';
import {WebAuthnCredentialDto} from '../../core/models/webauthn.model';

import {CategoryPreferencesComponent} from './category-preferences.component';

declare const WEB_VERSION: string | undefined;

@Component({
  selector: 'app-profile',
  standalone: true,
  imports: [MemberAvatarComponent,
    CategoryPreferencesComponent,
    ReactiveFormsModule,
    DatePipe,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatExpansionModule,
    MatDividerModule,
    MatListModule,
    RouterModule,
    MatIconModule
  ],
  template: `
    <div class="profile-container">
      <mat-card class="profile-card">
        <mat-card-header>
          @if (account(); as user) {
            <app-member-avatar [member]="user"/>
          }
          <mat-card-title>Moje konto</mat-card-title>
        </mat-card-header>

        <mat-card-content>
          <form [formGroup]="profileForm" (ngSubmit)="onSubmit()">
            <div class="form-field">
              <mat-form-field appearance="outline">
                <mat-label>Imię</mat-label>
                <input matInput formControlName="name" required>
                @if (profileForm.get('name')?.errors?.['required'] && profileForm.get('name')?.touched) {
                  <mat-error>Imię jest wymagane</mat-error>
                }
              </mat-form-field>
            </div>

            <div class="form-field">
              <mat-form-field appearance="outline">
                <mat-label>Nazwisko</mat-label>
                <input matInput formControlName="surname" required>
                @if (profileForm.get('surname')?.errors?.['required'] && profileForm.get('surname')?.touched) {
                  <mat-error> Nazwisko jest wymagane</mat-error>
                }
              </mat-form-field>
            </div>

            <div class="form-field">
              <mat-form-field appearance="outline">
                <mat-label>Email</mat-label>
                <input matInput formControlName="email" type="email" required>
                @if (profileForm.get('email')?.errors?.['required'] && profileForm.get('email')?.touched) {
                  <mat-error>Email jest wymagany</mat-error>
                }
                @if (profileForm.get('email')?.errors?.['email'] && profileForm.get('email')?.touched) {
                  <mat-error>Wprowadź poprawny adres email</mat-error>
                }
              </mat-form-field>
            </div>

            <button mat-flat-button type="submit" [disabled]="isLoading() || !accountValid">Zapisz profil</button>
          </form>
          <h2>Bezpieczeństwo</h2>
          <form [formGroup]="profileForm" (ngSubmit)="onSubmit(true)">
            <mat-expansion-panel #passwordPanel>
              <mat-expansion-panel-header>
                <mat-panel-title>
                  Zmień hasło
                </mat-panel-title>
              </mat-expansion-panel-header>
              @if (passwordPanel.expanded) {

                <div class="form-field">
                  <mat-form-field appearance="outline">
                    <mat-label>Obecne hasło</mat-label>
                    <input matInput [type]="hideCurrent ? 'password' : 'text'" formControlName="currentPassword">
                    <button mat-icon-button matSuffix [attr.aria-label]="hideCurrent ? 'Pokaż obecne hasło' : 'Ukryj obecne hasło'"
                            (click)="hideCurrent = !hideCurrent" type="button">
                      <mat-icon>{{ hideCurrent ? 'visibility_off' : 'visibility' }}</mat-icon>
                    </button>
                    @if (profileForm.get('currentPassword')?.errors?.['required'] && profileForm.get('currentPassword')?.touched) {
                      <mat-error>Obecne hasło jest wymagane</mat-error>
                    }
                  </mat-form-field>
                </div>

                <div class="form-field">
                  <mat-form-field appearance="outline">
                    <mat-label>Nowe hasło</mat-label>
                    <input matInput [type]="hideNew ? 'password' : 'text'" formControlName="newPassword">
                    <button mat-icon-button matSuffix [attr.aria-label]="hideNew ? 'Pokaż nowe hasło' : 'Ukryj nowe hasło'"
                            (click)="hideNew = !hideNew" type="button">
                      <mat-icon>{{ hideNew ? 'visibility_off' : 'visibility' }}</mat-icon>
                    </button>
                    @if (profileForm.get('newPassword')?.errors?.['minlength'] && profileForm.get('newPassword')?.touched) {
                      <mat-error>Nowe hasło musi mieć co najmniej 4 znaki</mat-error>
                    }
                  </mat-form-field>
                </div>

                <div class="form-field">
                  <mat-form-field appearance="outline">
                    <mat-label>Potwierdź nowe hasło</mat-label>
                    <input matInput [type]="hideConfirm ? 'password' : 'text'" formControlName="confirmNewPassword">
                    <button mat-icon-button matSuffix [attr.aria-label]="hideConfirm ? 'Pokaż powtórzone hasło' : 'Ukryj powtórzone hasło'"
                            (click)="hideConfirm = !hideConfirm" type="button">
                      <mat-icon>{{ hideConfirm ? 'visibility_off' : 'visibility' }}</mat-icon>
                    </button>
                    @if (profileForm.get('confirmNewPassword')?.errors?.['required'] && profileForm.get('confirmNewPassword')?.touched) {
                      <mat-error>Potwierdzenie hasła jest wymagane</mat-error>
                    }
                    @if (profileForm.errors?.['passwordsMismatch'] && profileForm.get('confirmNewPassword')?.touched) {
                      <mat-error>Hasła nie są identyczne</mat-error>
                    }
                  </mat-form-field>
                </div>
                <button mat-flat-button type="submit"
                        [disabled]="isLoading() || !profileForm.value.newPassword || !profileForm.value.currentPassword || profileForm.invalid">
                  Zmień hasło
                </button>
              }
            </mat-expansion-panel>

            <mat-expansion-panel class="passkey-panel" #passkeyPanel>
              <mat-expansion-panel-header>
                <mat-panel-title>
                  <mat-icon class="panel-icon">fingerprint</mat-icon>
                  Klucze dostępu
                </mat-panel-title>
              </mat-expansion-panel-header>

              @if (passkeyPanel.expanded) {
                <div class="passkey-content">
                  <p class="passkey-description">
                    Możesz logować się do aplikacji bez hasła za pomocą czytnika linii papilarnych, Face ID lub klucza
                    bezpieczeństwa na tym urządzeniu.
                  </p>

                  @if (isBiometricsSupported()) {
                    <div class="passkey-add-action">
                      <button mat-stroked-button color="primary" type="button"
                              (click)="registerPasskey()"
                              [disabled]="isPasskeyLoading()">
                        <mat-icon>add</mat-icon>
                        {{ isPasskeyLoading() ? 'Rejestrowanie...' : 'Dodaj to urządzenie' }}
                      </button>
                    </div>
                  } @else {
                    <div class="unsupported-hint">
                      <mat-icon>info</mat-icon>
                      <span>Ta przeglądarka lub urządzenie nie wspiera rejestracji WebAuthn.</span>
                    </div>
                  }

                  <div class="registered-devices-section">
                    <h4>Zarejestrowane urządzenia</h4>
                    @if (devicesState() === 'loading') {
                      <p role="status">Ładowanie urządzeń…</p>
                    } @else if (devicesState() === 'error') {
                      <p role="alert">Nie udało się pobrać listy urządzeń.</p>
                      <button type="button" mat-stroked-button (click)="loadPasskeys()">Spróbuj ponownie</button>
                    } @else {
                      <mat-list>
                        @for (cred of credentials(); track cred.id) {
                          <mat-list-item class="device-item">
                            <mat-icon matListItemIcon>devices</mat-icon>
                            <div matListItemTitle>{{ cred.label }}</div>
                            <div matListItemLine class="device-meta">
                              Dodano: {{ cred.created | date:'shortDate' }}
                            </div>
                            <button mat-icon-button matListItemMeta color="warn" type="button"
                                    (click)="deletePasskey(cred.id)"
                                    [attr.aria-label]="'Usuń urządzenie ' + cred.label" title="Usuń to urządzenie">
                              <mat-icon>delete</mat-icon>
                            </button>
                          </mat-list-item>
                        } @empty {
                          <mat-list-item>
                            <span class="no-devices-text">Brak zarejestrowanych urządzeń.</span>
                          </mat-list-item>
                        }
                      </mat-list>
                    }
                  </div>
                </div>
              }
            </mat-expansion-panel>

          </form>

          <h2>Preferencje</h2>
          <button mat-button [attr.aria-pressed]="theme.isDarkMode()"
                  (click)="theme.updateTheme(theme.isDarkMode() ? 'light-theme' : 'dark-theme')">Ciemny
            motyw {{ theme.isDarkMode() ? 'włączony' : 'wyłączony' }}
          </button>
          <app-category-preferences/>

          <mat-divider class="my-4"></mat-divider>

          <h3>Moje grupy</h3>
          <mat-list>
            @for (group of userGroups; track group.id) {
              <mat-list-item class="group-item">
                <a [routerLink]="['/groups', group.id]" class="group-link">
                  {{ group.name }}
                </a>
              </mat-list-item>
            }
            @if (userGroups.length === 0) {
              <mat-list-item>
                Nie należysz do żadnej grupy.
              </mat-list-item>
            }
          </mat-list>
          <h2>Aplikacja</h2>
          <p>Komornik Web {{ webVersion }}</p>
          <p>Aktualizacje aplikacji webowej są sprawdzane automatycznie po instalacji PWA.</p>
          <p><a href="https://github.com/JanisBe/KomornikGPT/releases/latest">Wydania Androida</a></p>
        </mat-card-content>
      </mat-card>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    .profile-container {
      display: flex;
      justify-content: center;
      padding: 0;
    }

    .profile-card {
      width: 100%;
      max-width: 640px;
      padding: clamp(0px, 2vw, 16px);
      box-sizing: border-box;
      min-width: 0;
      overflow-wrap: anywhere;
    }

    @media (max-width: 768px) {
      .form-actions button {
        width: 100%;
      }
    }

    .form-field {
      width: 100%;
      margin-bottom: 16px;
    }

    mat-form-field {
      width: 100%;
    }

    .form-actions {
      margin-top: 24px;
      display: flex;
      justify-content: flex-end;
    }

    .passkey-panel {
      margin-top: 16px;
    }

    .panel-icon {
      margin-right: 8px;
      vertical-align: middle;
    }

    .passkey-content {
      padding: 8px 0;
    }

    .passkey-description {
      margin-bottom: 16px;
      font-size: 0.9rem;
      color: var(--mat-sys-on-surface-variant);
    }

    .passkey-add-action {
      margin-bottom: 16px;
    }

    .unsupported-hint {
      display: flex;
      align-items: center;
      gap: 8px;
      padding: 8px 12px;
      margin-bottom: 16px;
      background: var(--mat-sys-surface-container);
      border-radius: 4px;
      font-size: 0.85rem;
    }

    .registered-devices-section h4 {
      margin: 16px 0 8px 0;
      font-size: 0.95rem;
      font-weight: 600;
    }

    .device-meta {
      font-size: 0.8rem;
      color: var(--mat-sys-on-surface-variant);
    }

    .no-devices-text {
      font-size: 0.85rem;
      color: var(--mat-sys-on-surface-variant);
    }

    mat-card-header {
      align-items: center;
      gap: 12px;
      margin-bottom: 24px;
    }

    .my-4 {
      margin: 24px 0;
    }

    h3 {
      margin: 0 0 16px 0;
      font-weight: 500;
    }

    .group-item {
      cursor: pointer;
    }

    .group-item:hover, .group-item:focus-within {
      background-color: var(--app-row-hover);
    }

    .group-link {
      text-decoration: none;
      color: inherit;
      display: block;
      width: 100%;
      box-sizing: border-box;
      padding: 16px;
    }

    .group-link:hover {
      color: var(--mat-sys-primary);
    }
  `]
})
export class ProfileComponent implements OnInit {
  readonly webVersion = typeof WEB_VERSION === 'string' ? WEB_VERSION : '(wersja lokalna)';
  readonly account = signal<User | null>(null);
  readonly theme = inject(ThemeService);

  get accountValid() {
    return !!this.account() && ['name', 'surname', 'email'].every(key => this.profileForm.get(key)?.valid);
  }
  profileForm: FormGroup;
  isLoading = signal(false);
  userGroups: Group[] = [];
  hideCurrent = true;
  hideNew = true;
  hideConfirm = true;

  private readonly fb = inject(FormBuilder);
  private readonly authService = inject(AuthService);
  private readonly groupService = inject(GroupService);
  private readonly notificationService = inject(NotificationService);
  readonly devicesState = signal<'loading' | 'ready' | 'error'>('loading');
  readonly credentials = signal<WebAuthnCredentialDto[]>([]);
  readonly isPasskeyLoading = signal(false);
  readonly isBiometricsSupported = signal(false);
  private readonly webAuthnService = inject(WebAuthnService);

  constructor() {
    this.profileForm = this.fb.group({
      name: ['', Validators.required],
      surname: ['', Validators.required],
      email: ['', [Validators.required, Validators.email]],
      currentPassword: [''],
      newPassword: ['', Validators.minLength(4)],
      confirmNewPassword: ['']
    }, {validators: this.passwordsMatchValidator});
  }

  passwordsMatchValidator(form: AbstractControl): ValidationErrors | null {
    const newPassword = form.get('newPassword')?.value;
    const confirmNewPassword = form.get('confirmNewPassword')?.value;
    return newPassword === confirmNewPassword ? null : {passwordsMismatch: true};
  }

  ngOnInit(): void {
    // Check WebAuthn support
    void this.webAuthnService.isPlatformAuthenticatorAvailable().then(avail => {
      this.isBiometricsSupported.set(avail || this.webAuthnService.isSupported());
    });
    this.loadPasskeys();

    // Load user data
    this.authService.getCurrentUser().subscribe({
      next: (user: User) => {
        this.account.set(user);
        this.profileForm.patchValue({
          name: user.name,
          surname: user.surname,
          email: user.email
        });
      },
      error: (error) => {
        console.error(error);
        this.notificationService.showError('Nie załadowano danych');
      }
    });

    // Load user's groups
    this.groupService.getMyGroups().subscribe({
      next: (groups: Group[]) => {
        this.userGroups = groups;
      },
      error: (error) => {
        console.error(error);
        this.notificationService.showError('Nie załadowano grup');
      }
    });
  }

  loadPasskeys(): void {
    this.devicesState.set('loading');
    this.webAuthnService.getCredentials().subscribe({
      next: creds => {
        this.credentials.set(creds);
        this.devicesState.set('ready');
      },
      error: () => this.devicesState.set('error')
    });
  }

  async registerPasskey(): Promise<void> {
    try {
      this.isPasskeyLoading.set(true);
      await this.webAuthnService.registerCurrentDevice();
      this.notificationService.showSuccess('Urządzenie zostało pomyślnie dodane!');
      this.loadPasskeys();
    } catch (error) {
      if (error instanceof Error && error.name === 'NotAllowedError') {
        return;
      }
      const msg = authErrorMessage(error, 'Nie udało się zarejestrować urządzenia.');
      this.notificationService.showError(msg);
    } finally {
      this.isPasskeyLoading.set(false);
    }
  }

  deletePasskey(id: number): void {
    this.webAuthnService.deleteCredential(id).subscribe({
      next: () => {
        this.notificationService.showSuccess('Urządzenie zostało usunięte');
        this.loadPasskeys();
      },
      error: (error) => {
        const msg = error?.error?.message || 'Błąd podczas usuwania urządzenia';
        this.notificationService.showError(msg);
      }
    });
  }

  onSubmit(passwordOnly = false): void {
    const saved = this.account();
    if (!saved || this.isLoading()) return;
    if (passwordOnly ? this.profileForm.valid && this.profileForm.value.newPassword : this.accountValid) {
      this.isLoading.set(true);

      // Validate password fields
      const newPassword = passwordOnly && this.profileForm.value.newPassword;
      if (newPassword && !this.profileForm.get('currentPassword')?.value) {
        this.notificationService.showError('Wpisz aktualne hasło');
        this.isLoading.set(false);
        return;
      }

      const updateRequest: UpdateUserRequest = passwordOnly ? {
        name: saved.name,
        surname: saved.surname,
        email: saved.email
      } : {
        name: this.profileForm.get('name')?.value,
        surname: this.profileForm.get('surname')?.value,
        email: this.profileForm.get('email')?.value
      };

      if (newPassword) {
        updateRequest.currentPassword = this.profileForm.get('currentPassword')?.value;
        updateRequest.newPassword = newPassword;
      }

      this.authService.updateProfile(updateRequest).subscribe({
        next: () => {
          this.isLoading.set(false);
          this.notificationService.showSuccess('Profil zaktualizowany poprawnie');
          if (!passwordOnly) {
            this.account.set({...saved, ...updateRequest});
            return;
          }
          this.profileForm.patchValue({
            currentPassword: '',
            newPassword: '',
            confirmNewPassword: ''
          });
        },
        error: (error: HttpErrorResponse) => {
          let message = 'Nie udało się zaktualizować profilu.';
          if (error.status === 401) {
            message = 'Nie jesteś zalogowany. Zaloguj się ponownie.';
          }
          this.isLoading.set(false);
          this.notificationService.showError(message);
          console.error(error);
        }
      });
    }
  }
}
