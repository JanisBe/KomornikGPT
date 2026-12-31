import {ApplicationRef, DOCUMENT, inject, Injectable, signal} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {SwUpdate} from '@angular/service-worker';
import {exhaustMap, filter, fromEvent, interval, merge, switchMap, take} from 'rxjs';

@Injectable({providedIn: 'root'})
export class PwaUpdateService {
  readonly message = signal('');
  private readonly updates = inject(SwUpdate);
  private readonly document = inject(DOCUMENT);

  constructor() {
    const window = this.document.defaultView;
    if (!this.updates.isEnabled || !window) return;

    this.updates.versionUpdates.pipe(takeUntilDestroyed()).subscribe(event => {
      if (event.type === 'VERSION_READY') {
        this.message.set('Nowa wersja aplikacji jest gotowa.');
      } else if (event.type === 'VERSION_INSTALLATION_FAILED') {
        console.warn('Nie udało się zainstalować aktualizacji PWA', event.error);
      }
    });
    this.updates.unrecoverable.pipe(takeUntilDestroyed()).subscribe(() => {
      this.message.set('Odśwież aplikację, aby przywrócić brakujące pliki.');
    });

    // Angular checks on navigation. A phone can resume the same page for days.
    const periodic = inject(ApplicationRef).isStable.pipe(
      filter(Boolean), take(1), switchMap(() => interval(60 * 60 * 1000))
    );
    merge(periodic, fromEvent(this.document, 'visibilitychange'), fromEvent(window, 'online')).pipe(
      filter(() => !this.document.hidden && window.navigator.onLine && !this.message()),
      exhaustMap(() => this.updates.checkForUpdate().catch(error => {
        console.warn('Nie udało się sprawdzić aktualizacji PWA', error);
        return false;
      })),
      takeUntilDestroyed()
    ).subscribe();
  }

  reload() {
    this.document.location.reload();
  }
}
