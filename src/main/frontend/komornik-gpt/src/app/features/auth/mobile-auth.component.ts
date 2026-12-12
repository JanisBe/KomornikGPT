import {ChangeDetectionStrategy, Component, inject, OnInit, signal} from '@angular/core';
import {ActivatedRoute} from '@angular/router';
import {MatButtonModule} from '@angular/material/button';
import {firstValueFrom} from 'rxjs';
import {environment} from '../../../environments/environment';
import {AuthService} from '../../core/services/auth.service';
import {MobileAuthFlow, saveMobileFlow, validMobileFlow} from '../../core/services/mobile-auth-flow';
import {WebAuthnService} from '../../core/services/webauthn.service';

@Component({
  selector: 'app-mobile-auth',
  standalone: true,
  imports: [MatButtonModule],
  template: `
    <main>
      <h1>KomornikGPT na Androida</h1>
      @if (error()) {
        <p role="alert">{{ error() }}</p>
      }
      @if (link()) {
        <a mat-flat-button [href]="link()">Otwórz APK</a>
        <a mat-button [href]="intentLink()">Otwórz w aplikacji Android</a>
      } @else if (canContinue()) {
        <p>{{ prompt() }}</p>
        <button mat-flat-button (click)="authenticate()" [disabled]="busy()">
          {{ busy() ? 'Proszę czekać…' : 'Kontynuuj' }}
        </button>
      }
    </main>
  `,
  styles: [`main {
    max-width: 32rem;
    margin: auto;
    padding: 2rem 1rem;
  }

  a {
    margin: 0 .5rem .5rem 0;
  }`],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MobileAuthComponent implements OnInit {
  protected readonly error = signal('');
  protected readonly busy = signal(false);
  protected readonly link = signal('');
  protected readonly intentLink = signal('');
  protected readonly prompt = signal('');
  protected readonly canContinue = signal(false);

  private readonly route = inject(ActivatedRoute);
  private readonly auth = inject(AuthService);
  private readonly webauthn = inject(WebAuthnService);
  private flow?: MobileAuthFlow;
  private mode = '';
  private expectedUser = 0;

  ngOnInit(): void {
    const params = this.route.snapshot.queryParamMap;
    const resumed: MobileAuthFlow | undefined = window.history.state?.mobile;
    this.mode = resumed ? 'resume' : params.get('mode') ?? '';
    const flow = resumed ?? {
      state: params.get('state') ?? '',
      challenge: params.get('challenge') ?? '',
      packageName: params.get('package') ?? '',
      expiresAt: Date.now() + 5 * 60_000,
    };
    if (!validMobileFlow(flow) || !['resume', 'google', 'github', 'facebook', 'passkey', 'enroll'].includes(this.mode)) {
      this.error.set('Wróć do APK i rozpocznij logowanie ponownie.');
      return;
    }
    this.flow = flow;
    this.expectedUser = Number(params.get('userId'));
    this.prompt.set(this.mode === 'enroll' ? 'Dodaj klucz dostępu do swojego konta.' :
      this.mode === 'resume' ? 'Potwierdź zalogowanie bieżącego konta w APK.' : 'Zaloguj się do APK w przeglądarce.');
    this.canContinue.set(true);
  }

  protected async authenticate(): Promise<void> {
    const flow = this.flow;
    if (!flow || this.busy()) return;
    if (!validMobileFlow(flow)) {
      this.error.set('Upłynął czas logowania. Rozpocznij je ponownie w APK.');
      return;
    }
    this.busy.set(true);
    this.error.set('');
    try {
      if (['google', 'github', 'facebook'].includes(this.mode)) {
        saveMobileFlow(flow);
        window.location.assign(`${environment.oAuth}/${this.mode}`);
        return;
      }
      if (this.mode === 'passkey') await this.webauthn.loginWithPasskey();
      const current = await firstValueFrom(this.auth.getCurrentUserOrNull());
      if (!current?.authenticated || (this.mode === 'enroll' && current.id !== this.expectedUser)) {
        this.error.set('Zaloguj się na to samo konto w przeglądarce i wróć do tej karty.');
        return;
      }
      if (this.mode === 'enroll') {
        await this.webauthn.registerCurrentDevice();
        this.setReturnLink(flow, {enrolled: 'true'});
      } else {
        const {code} = await firstValueFrom(this.auth.issueMobileCode(flow.challenge));
        this.setReturnLink(flow, {code});
      }
    } catch {
      this.error.set('Nie udało się dokończyć operacji. Spróbuj ponownie.');
    } finally {
      this.busy.set(false);
    }
  }

  private setReturnLink(flow: MobileAuthFlow, values: Record<string, string>): void {
    const query = new URLSearchParams({state: flow.state, ...values});
    const url = new URL(`/mobile-auth/complete?${query}`, window.location.origin);
    this.link.set(url.toString());
    this.intentLink.set(`intent://${url.host}${url.pathname}${url.search}#Intent;scheme=${url.protocol.slice(0, -1)};package=${flow.packageName};end`);
  }
}
