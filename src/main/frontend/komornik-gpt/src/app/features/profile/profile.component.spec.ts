import {TestBed} from '@angular/core/testing';
import {TestbedHarnessEnvironment} from '@angular/cdk/testing/testbed';
import {MatExpansionPanelHarness} from '@angular/material/expansion/testing';
import {MatButtonHarness} from '@angular/material/button/testing';
import {of, Subject} from 'rxjs';
import {expect, it, vi} from 'vitest';
import {AuthService} from '../../core/services/auth.service';
import {GroupService} from '../../core/services/group.service';
import {NotificationService} from '../../core/services/notification.service';
import {WebAuthnService} from '../../core/services/webauthn.service';
import {ProfileComponent} from './profile.component';

it('shows an empty device list only after a successful retry', async () => {
  const request = new Subject<never[]>();
  const getCredentials = vi.fn().mockReturnValueOnce(request).mockReturnValue(of([]));
  TestBed.configureTestingModule({
    providers: [
      {provide: AuthService, useValue: {getCurrentUser: () => of({})}},
      {provide: GroupService, useValue: {getMyGroups: () => of([])}},
      {provide: NotificationService, useValue: {}},
      {provide: WebAuthnService, useValue: {getCredentials, isPlatformAuthenticatorAvailable: async () => true}}
    ]
  });
  const fixture = TestBed.createComponent(ProfileComponent);
  const loader = TestbedHarnessEnvironment.loader(fixture);
  const panel = await loader.getHarness(MatExpansionPanelHarness.with({selector: '.passkey-panel'}));
  await panel.expand();
  const content = () => fixture.nativeElement.querySelector('.registered-devices-section').textContent;
  expect(content()).toContain('Ładowanie urządzeń');
  request.error(new Error('offline'));
  fixture.detectChanges();
  expect(content()).toContain('Nie udało się pobrać');
  expect(content()).not.toContain('Brak zarejestrowanych urządzeń');
  const retry = await loader.getHarness(MatButtonHarness.with({text: 'Spróbuj ponownie'}));
  await retry.click();
  expect(getCredentials).toHaveBeenCalledTimes(2);
  expect(content()).toContain('Brak zarejestrowanych urządzeń');
});
