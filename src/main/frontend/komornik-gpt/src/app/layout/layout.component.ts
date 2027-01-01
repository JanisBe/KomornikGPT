import {MatDialog, MatDialogModule} from '@angular/material/dialog';
import {GroupStyleService} from '../core/services/group-style.service';
import {PwaUpdateService} from '../core/services/pwa-update.service';
import {takeUntilDestroyed, toSignal} from '@angular/core/rxjs-interop';
import {catchError, of, switchMap} from 'rxjs';
import {MobileNavComponent} from '../shared/ui/mobile-nav.component';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  HostListener,
  inject,
  signal,
  TemplateRef,
  viewChild,
  ViewChild
} from '@angular/core';
import {RouterModule} from '@angular/router';
import {AuthService} from '../core/services/auth.service';
import {ThemeService} from '../core/services/theme.service';
import {MatButtonModule} from "@angular/material/button";
import {MatIconModule} from "@angular/material/icon";
import {MatToolbarModule} from "@angular/material/toolbar";
import {MatSidenav, MatSidenavModule} from "@angular/material/sidenav";
import {MatListModule} from "@angular/material/list";
import {GroupService} from "../core/services/group.service";
import {Group, GROUP_MEMBERSHIPS} from "../core/models/group.model";

import {MatMenuModule} from "@angular/material/menu";
import {MatExpansionModule} from "@angular/material/expansion";

@Component({
  selector: 'app-layout',
  providers: [{provide: GROUP_MEMBERSHIPS, useFactory: () => inject(LayoutComponent).myGroups}],
  standalone: true,
  imports: [MatDialogModule, MobileNavComponent, RouterModule, MatButtonModule, MatIconModule, MatToolbarModule, MatSidenavModule, MatListModule, MatMenuModule, MatExpansionModule],
  template: `
    <ng-template #installHelp>
      <h2 mat-dialog-title>Jak zainstalować Komornika jako PWA?</h2>
      <mat-dialog-content>
        <p>Przeglądarka nie udostępnia teraz okna instalacji.</p>
        <p><strong>Chrome lub Edge</strong> — otwórz menu przeglądarki i poszukaj opcji
          „Zainstaluj aplikację” lub „Zainstaluj stronę jako aplikację”.</p>
        <p><strong>iPhone lub iPad</strong> — w Safari wybierz „Udostępnij”, a następnie „Do ekranu początkowego”.</p>
        <p>Jeśli nie widzisz tej opcji, sprawdź, czy Komornik jest już zainstalowany, lub użyj innej przeglądarki.</p>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button mat-dialog-close>Zamknij</button>
      </mat-dialog-actions>
    </ng-template>

    <mat-toolbar color="primary">
      @if (!currentUser()) {
        <button mat-icon-button class="menu-button" aria-label="Pobierz aplikację" [matMenuTriggerFor]="downloadMenu">
          <mat-icon>download</mat-icon>
        </button>
      } @else {
      <button mat-icon-button class="menu-button" aria-label="Menu" (click)="sidenav.toggle()">
        <mat-icon>menu</mat-icon>
      </button>
      }
      <a class="app-name" routerLink="/">
        <mat-icon>account_balance_wallet</mat-icon>
        Komornik</a>

      <span class="spacer"></span>


      <button class="menu-button" mat-icon-button (click)="toggleTheme()" aria-label="Ciemny motyw"
              [attr.aria-pressed]="themeService.isDarkMode()">
        <mat-icon>{{ themeService.isDarkMode() ? 'light_mode' : 'dark_mode' }}</mat-icon>
      </button>
      <div class="desktop-nav">
        @if (currentUser()) {
          <a mat-button routerLink="/dashboard" routerLinkActive="active" ariaCurrentWhenActive="page">Pulpit</a>
          <a mat-button routerLink="/analytics" routerLinkActive="active">Analizy</a>
          <a mat-button routerLink="/activity" routerLinkActive="active">Historia</a>
          <button mat-button [matMenuTriggerFor]="groupsMenu">Grupy</button>
          <mat-menu #groupsMenu="matMenu">
            <a mat-menu-item routerLink="/groups">Wszystkie grupy</a>
            @if (myGroups().length) {
              <hr>
              @for (group of myGroups(); track group.id) {
                <a mat-menu-item [routerLink]="['/groups', group.id]">{{ group.name }}</a>
              }
            }
          </mat-menu>
          <a mat-button routerLink="/expenses" routerLinkActive="active">Moje wydatki</a>
          <a mat-flat-button routerLink="/add-expense" routerLinkActive="active">
            <mat-icon>add</mat-icon>
            Dodaj wydatek
          </a>
          <a mat-button routerLink="/profile" routerLinkActive="active">Profil ({{ userName() }})</a>
          <button mat-button (click)="logout()">Wyloguj</button>
        } @else {
          <a mat-button routerLink="/login" routerLinkActive="active">Zaloguj</a>
          <a mat-button routerLink="/register" routerLinkActive="active">Zarejestruj</a>
        }
        <button mat-icon-button [matMenuTriggerFor]="downloadMenu" aria-label="Pobierz lub zainstaluj aplikację">
          <mat-icon>download</mat-icon>
        </button>
        <mat-menu #downloadMenu="matMenu">
          <a mat-menu-item [href]="androidDownloadUrl" (click)="sidenav.close()">Pobierz APK</a>
          @if (showInstallButton()) {
            <button mat-menu-item (click)="installPWA(); sidenav.close()">Zainstaluj jako PWA</button>
          }
        </mat-menu>

        <button mat-icon-button (click)="toggleTheme()" aria-label="Ciemny motyw"
                [attr.aria-pressed]="themeService.isDarkMode()">
          <mat-icon>{{ themeService.isDarkMode() ? 'light_mode' : 'dark_mode' }}</mat-icon>
        </button>
      </div>
    </mat-toolbar>

    @if (updates.message(); as message) {
      <div class="update" role="status">
        <span>{{ message }}</span>
        <button mat-button (click)="updates.reload()">Odśwież</button>
      </div>
    }

    <mat-sidenav-container class="sidenav-container">
      <mat-sidenav #sidenav mode="over" [fixedInViewport]="true" [fixedTopGap]="64">
        <mat-nav-list>
          @if (currentUser()) {
            <a mat-list-item routerLink="/dashboard" routerLinkActive="active" (click)="sidenav.close()">
              <mat-icon matListItemIcon>dashboard</mat-icon>
              Pulpit
            </a>
            <a mat-list-item routerLink="/analytics" routerLinkActive="active" (click)="sidenav.close()">
              <mat-icon matListItemIcon>bar_chart</mat-icon>
              Analizy
            </a>
            <a mat-list-item routerLink="/activity" routerLinkActive="active" (click)="sidenav.close()">
              <mat-icon matListItemIcon>history</mat-icon>
              Historia
            </a>
            <mat-accordion>
              <mat-expansion-panel class="mat-elevation-z0">
                <mat-expansion-panel-header>
                  <mat-icon>groups</mat-icon>
                  Grupy
                </mat-expansion-panel-header>
                <ng-template matExpansionPanelContent>
                  <mat-nav-list>
                    <a mat-list-item routerLink="/groups" [routerLinkActiveOptions]="{exact: true}"
                       routerLinkActive="active" (click)="sidenav.close()">
                      <mat-icon matListItemIcon>format_list_bulleted</mat-icon>
                      Wszystkie grupy
                    </a>
                    @for (group of myGroups(); track group.id) {
                      <a mat-list-item routerLinkActive="active" [routerLink]="['/groups', group.id]"
                         (click)="sidenav.close()">
                        <mat-icon matListItemIcon>group</mat-icon>
                        {{ group.name }}
                      </a>
                    }
                  </mat-nav-list>
                </ng-template>
              </mat-expansion-panel>
            </mat-accordion>
            <a mat-list-item routerLink="/expenses" routerLinkActive="active" (click)="sidenav.close()">
              <mat-icon matListItemIcon>receipt_long</mat-icon>
              Moje wydatki
            </a>
            <a mat-list-item routerLink="/add-expense" routerLinkActive="active" (click)="sidenav.close()">
              <mat-icon matListItemIcon>add_circle</mat-icon>
              Dodaj wydatek
            </a>
            <a mat-list-item routerLink="/profile" routerLinkActive="active" (click)="sidenav.close()">
              <mat-icon matListItemIcon>person</mat-icon>
              Profil ({{ userName() }})
            </a>
            <button mat-list-item class="menu-action" type="button" (click)="logout(); sidenav.close()">
              <mat-icon matListItemIcon>logout</mat-icon>
              Wyloguj
            </button>
          } @else {
            <a mat-list-item routerLink="/login" routerLinkActive="active" (click)="sidenav.close()">
              <mat-icon matListItemIcon>login</mat-icon>
              Zaloguj
            </a>
            <a mat-list-item routerLink="/register" routerLinkActive="active" (click)="sidenav.close()">
              <mat-icon matListItemIcon>person_add</mat-icon>
              Zarejestruj
            </a>
          }
          <button mat-list-item class="menu-action" type="button" [matMenuTriggerFor]="downloadMenu">
            <mat-icon matListItemIcon>download</mat-icon>
            Pobierz aplikację
          </button>
        </mat-nav-list>
      </mat-sidenav>

      <mat-sidenav-content>
        <div class="content-container">
          <router-outlet></router-outlet>
        </div>
      </mat-sidenav-content>
    </mat-sidenav-container>
    @if (currentUser()) {
      <app-mobile-nav/>
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    :host {
      display: flex;
      flex-direction: column;
      height: 100dvh;
    }

    mat-toolbar {
      flex: none;
      height: 64px;
      background: var(--mat-sys-surface);
    }
    .spacer {
      flex: 1 1 auto;
    }

    .sidenav-container {
      flex: 1;
      min-height: 0;
      background: var(--app-background);
    }

    .update {
      display: flex;
      align-items: center;
      justify-content: center;
      gap: 8px;
      padding: 4px var(--app-gutter);
      background: var(--mat-sys-primary-container);
      color: var(--mat-sys-on-primary-container);
      font: var(--mat-sys-body-medium);
    }

    .mat-toolbar {
      padding-inline: max(var(--app-gutter), (100% - var(--app-max-width)) / 2);
      border-bottom: 1px solid var(--mat-sys-outline-variant);
    }

    .app-name {
      display: inline-flex;
      align-items: center;
      min-height: 44px;
      gap: 8px;
      text-decoration: none;
      color: var(--mat-sys-primary);
      font-size: 20px;
      font-weight: 800;
      cursor: pointer;
    }

    .desktop-nav {
      display: flex;
      gap: 8px;
      align-items: center;
    }

    .desktop-nav a[mat-button] {
      color: var(--mat-sys-primary);
      text-decoration: none;
    }

    .desktop-nav a[routerLink="/profile"] {
      max-width: 180px;
      overflow: hidden;
    }

    .desktop-nav a.active {
      background: var(--mat-sys-primary-container);
      color: var(--mat-sys-on-primary-container);
    }

    .mat-sidenav-content {
      padding: var(--app-gutter);
      box-sizing: border-box;
    }

    .mat-toolbar .menu-button {
      display: none;
    }

    .menu-action {
      border: 0;
      background: transparent;
      text-align: start;
    }

    .mat-expansion-panel-header {
      padding: 0 16px;
      font-family: inherit;
      font-size: var(--mdc-list-list-item-label-text-size);
      font-weight: var(--mdc-list-list-item-label-text-weight);
    }

    .mat-expansion-panel-header mat-icon {
      margin-inline-end: 16px;
      color: var(--mat-sys-on-surface-variant);
    }

    .mat-expansion-panel .mat-nav-list a[mat-list-item] {
      padding-left: 32px;
    }

    @media (max-width: 1120px) {
      .desktop-nav {
        display: none;
      }

      .mat-toolbar .menu-button {
        display: inline-flex;
      }

      .mat-sidenav-content {
        padding: 10px;
      }
    }
  `]
})
export class LayoutComponent {
  protected readonly updates = inject(PwaUpdateService);
  protected readonly androidDownloadUrl = 'https://github.com/JanisBe/KomornikGPT/releases/latest/download/komornikgpt.apk';
  deferredPrompt: { prompt: () => Promise<void>; userChoice: Promise<{ outcome: string }> } | null = null;
  protected readonly showInstallButton = signal(
    !window.matchMedia?.('(display-mode: standalone)').matches &&
    !(navigator as Navigator & { standalone?: boolean }).standalone
  );
  private readonly dialog = inject(MatDialog);
  private readonly installHelp = viewChild.required<TemplateRef<unknown>>('installHelp');

  @ViewChild('sidenav') sidenav!: MatSidenav;

  public authService = inject(AuthService);
  public themeService = inject(ThemeService);
  readonly currentUser = toSignal(this.authService.user$, {initialValue: null});
  readonly userName = computed(() => this.currentUser()?.name ?? '');
  private readonly groupService = inject(GroupService);
  private readonly styles = inject(GroupStyleService);
  private readonly preferenceSync = this.authService.user$.pipe(
    switchMap(user => user ? this.groupService.preferences().pipe(catchError(() => of([]))) : of([])),
    takeUntilDestroyed()
  ).subscribe(items => this.styles.replace(items));
  private readonly memberships = toSignal(
    this.authService.user$.pipe(
      switchMap(user => user ? this.groupService.getMyGroups() : of([]))
    ),
    {initialValue: [] as Group[]}
  );
  readonly myGroups = computed(() => this.styles.ordered(this.memberships()));

  @HostListener('window:beforeinstallprompt', ['$event'])
  onbeforeinstallprompt(e: Event) {
    e.preventDefault();
    this.deferredPrompt = e as unknown as { prompt: () => Promise<void>; userChoice: Promise<{ outcome: string }> };
    this.showInstallButton.set(true);
  }

  @HostListener('window:appinstalled')
  onInstalled() {
    this.deferredPrompt = null;
    this.showInstallButton.set(false);
  }

  async installPWA() {
    const prompt = this.deferredPrompt;
    this.deferredPrompt = null;
    if (prompt) {
      try {
        await prompt.prompt();
        if ((await prompt.userChoice).outcome === 'accepted') this.onInstalled();
        return;
      } catch {
        // The browser may have invalidated the saved prompt.
      }
    }
    this.dialog.open(this.installHelp(), {width: '480px'});
  }

  logout(): void {
    this.authService.logout();
  }

  toggleTheme(): void {
    const nextTheme = this.themeService.isDarkMode() ? 'light-theme' : 'dark-theme';
    this.themeService.updateTheme(nextTheme);
  }
}
