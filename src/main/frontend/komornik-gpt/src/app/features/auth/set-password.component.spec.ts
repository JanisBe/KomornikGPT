import {TestBed} from '@angular/core/testing';
import {ActivatedRoute, convertToParamMap, provideRouter, Router} from '@angular/router';
import {of} from 'rxjs';
import {describe, expect, it, vi} from 'vitest';
import {AuthService} from '../../core/services/auth.service';
import {NotificationService} from '../../core/services/notification.service';
import {PasswordService} from '../../core/services/password.service';
import {SetPasswordComponent} from './set-password.component';

describe('SetPasswordComponent', () => {
  it.each([null, 'invitation-token'])('saves the password with invitation token %s', (token) => {
    const setPassword = vi.fn(() => of(undefined));
    const setPasswordWithToken = vi.fn(() => of(undefined));
    TestBed.configureTestingModule({
      providers: [
        {provide: AuthService, useValue: {isAuthenticated: () => token === null}},
        {provide: NotificationService, useValue: {showSuccess: vi.fn()}},
        {provide: PasswordService, useValue: {setPassword, setPasswordWithToken}},
        provideRouter([]),
      ],
    });
    vi.spyOn(TestBed.inject(ActivatedRoute).snapshot, 'queryParamMap', 'get')
      .mockReturnValue(convertToParamMap(token ? {token} : {}));
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    const fixture = TestBed.createComponent(SetPasswordComponent);
    fixture.componentInstance.form.setValue({newPassword: 'test-password', confirmPassword: 'test-password'});
    fixture.detectChanges();
    fixture.nativeElement.querySelector('button[type="submit"]').click();

    if (token) {
      expect(setPasswordWithToken).toHaveBeenCalledWith('test-password', token);
      expect(setPassword).not.toHaveBeenCalled();
    } else {
      expect(setPassword).toHaveBeenCalledWith('test-password');
      expect(setPasswordWithToken).not.toHaveBeenCalled();
    }
    expect(navigate).toHaveBeenCalledWith(['/dashboard']);
  });
});
