import {TestBed} from '@angular/core/testing';
import {SwUpdate} from '@angular/service-worker';
import {Subject} from 'rxjs';
import {expect, it, vi} from 'vitest';
import {PwaUpdateService} from './pwa-update.service';

function setup(isEnabled = true) {
  const versionUpdates = new Subject<{ type: string }>();
  const unrecoverable = new Subject<void>();
  const checkForUpdate = vi.fn().mockResolvedValue(false);
  TestBed.configureTestingModule({
    providers: [
      {provide: SwUpdate, useValue: {isEnabled, versionUpdates, unrecoverable, checkForUpdate}}
    ]
  });
  return {service: TestBed.inject(PwaUpdateService), versionUpdates, unrecoverable, checkForUpdate};
}

it('ignores update events when the service worker is disabled', () => {
  const {checkForUpdate, service, versionUpdates} = setup(false);
  window.dispatchEvent(new Event('online'));
  versionUpdates.next({type: 'VERSION_READY'});
  expect(checkForUpdate).not.toHaveBeenCalled();
  expect(service.message()).toBe('');
});

it('checks on resume and reconnect without starting concurrent downloads', async () => {
  const {checkForUpdate} = setup();
  let finish!: (result: boolean) => void;
  checkForUpdate.mockReturnValueOnce(new Promise<boolean>(resolve => finish = resolve));
  document.dispatchEvent(new Event('visibilitychange'));
  window.dispatchEvent(new Event('online'));
  expect(checkForUpdate).toHaveBeenCalledTimes(1);
  finish(false);
  await new Promise(resolve => setTimeout(resolve, 0));
  window.dispatchEvent(new Event('online'));
  expect(checkForUpdate).toHaveBeenCalledTimes(2);
});

it('offers a reload only when the new version is installed', () => {
  const {service, versionUpdates} = setup();
  versionUpdates.next({type: 'VERSION_DETECTED'});
  expect(service.message()).toBe('');
  versionUpdates.next({type: 'VERSION_READY'});
  expect(service.message()).toContain('gotowa');
});

it('offers recovery when cached files are missing', () => {
  const {service, unrecoverable} = setup();
  unrecoverable.next();
  expect(service.message()).toContain('Odśwież');
});
