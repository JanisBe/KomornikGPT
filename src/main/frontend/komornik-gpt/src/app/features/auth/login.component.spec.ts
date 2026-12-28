import {TestBed} from '@angular/core/testing';
import {provideRouter, Router} from '@angular/router';
import {of} from 'rxjs';
import {expect, it, vi} from 'vitest';
import {AuthService} from '../../core/services/auth.service';
import {NotificationService} from '../../core/services/notification.service';
import {SocialAuthService} from '../../core/services/social-auth.service';
import {WebAuthnService} from '../../core/services/webauthn.service';
import {LoginComponent} from './login.component';

it('opens the dashboard after a successful password login', () => {
  TestBed.configureTestingModule({
    providers: [
      provideRouter([]),
      {provide: AuthService, useValue: {login: () => of({user: {id: 1}})}},
      {provide: NotificationService, useValue: {}},
      {provide: SocialAuthService, useValue: {}},
      {
        provide: WebAuthnService,
        useValue: {isPlatformAuthenticatorAvailable: async () => false, isSupported: () => false}
      }
    ]
  });
  const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  const fixture = TestBed.createComponent(LoginComponent);
  fixture.detectChanges();
  fixture.componentInstance.loginForm.setValue({email: 'test@example.org', password: 'sample'});
  fixture.componentInstance.onSubmit();
  expect(navigate).toHaveBeenCalledWith(['/dashboard']);
});
