import {MobileNavComponent} from '../shared/ui/mobile-nav.component';
import {ChangeDetectionStrategy, Component, computed, HostListener, inject, signal, ViewChild} from '@angular/core';
import {toSignal} from '@angular/core/rxjs-interop';
import {RouterModule} from '@angular/router';
import {AuthService} from '../core/services/auth.service';
import {ThemeService} from '../core/services/theme.service';
import {MatButtonModule} from "@angular/material/button";
import {MatIconModule} from "@angular/material/icon";
import {MatToolbarModule} from "@angular/material/toolbar";
import {MatSidenav, MatSidenavModule} from "@angular/material/sidenav";
import {MatListModule} from "@angular/material/list";
import {GroupService} from "../core/services/group.service";
import {Group} from "../core/models/group.model";
import {of, switchMap} from "rxjs";
import {MatMenuModule} from "@angular/material/menu";
import {MatExpansionModule} from "@angular/material/expansion";

@Component({
  selector: 'app-layout',
  standalone: true,
  imports: [MobileNavComponent, RouterModule, MatButtonModule, MatIconModule, MatToolbarModule, MatSidenavModule, MatListModule, MatMenuModule, MatExpansionModule],
  template: `
    <mat-toolbar color="primary">
      <button mat-icon-button class="menu-button" aria-label="Menu" (click)="sidenav.toggle()">
        <mat-icon>menu</mat-icon>
      </button>
      <span class="app-name" routerLink="/">Komornik</span>

      <span class="spacer"></span>

      <a class="download" mat-button [href]="androidDownloadUrl">Pobierz APK</a>

      <button class="menu-button" mat-icon-button (click)="toggleTheme()" aria-label="Ciemny motyw"
              [attr.aria-pressed]="themeService.isDarkMode()">
        <mat-icon>{{ themeService.isDarkMode() ? 'light_mode' : 'dark_mode' }}</mat-icon>
      </button>
      <div class="desktop-nav">
        @if (currentUser()) {
          <a mat-button [matMenuTriggerFor]="groupsMenu" routerLinkActive="active">Grupy</a>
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
          <a mat-stroked-button routerLink="/add-expense" routerLinkActive="active">
            <mat-icon>add</mat-icon>
            Dodaj wydatek
          </a>
          <a mat-button routerLink="/profile" routerLinkActive="active">Profil ({{ userName() }})</a>
          <button mat-button (click)="logout()" (keyup.enter)="logout()">Wyloguj</button>
        } @else {
          <a mat-button routerLink="/login" routerLinkActive="active">Zaloguj</a>
          <a mat-button routerLink="/register" routerLinkActive="active">Zarejestruj</a>
        }
        @if (showInstallButton()) {
          <button mat-button (click)="installPWA()">
            <mat-icon>cloud_download</mat-icon>
            Zainstaluj
          </button>
        }

        <button mat-icon-button (click)="toggleTheme()" aria-label="Ciemny motyw"
                [attr.aria-pressed]="themeService.isDarkMode()">
          <mat-icon>{{ themeService.isDarkMode() ? 'light_mode' : 'dark_mode' }}</mat-icon>
        </button>
      </div>
    </mat-toolbar>

    <mat-sidenav-container class="sidenav-container">
      <mat-sidenav #sidenav mode="over" [fixedInViewport]="true" [fixedTopGap]="64">
        <mat-nav-list>
          <a mat-list-item [href]="androidDownloadUrl" (click)="sidenav.close()">Pobierz APK</a>
          @if (currentUser()) {
            <mat-accordion>
              <mat-expansion-panel class="mat-elevation-z0">
                <mat-expansion-panel-header>Grupy</mat-expansion-panel-header>
                <ng-template matExpansionPanelContent>
                  <mat-nav-list>
                    <a mat-list-item routerLink="/groups" routerLinkActive="active" (click)="sidenav.close()">Wszystkie
                      grupy</a>
                    @for (group of myGroups(); track group.id) {
                      <a mat-list-item [routerLink]="['/groups', group.id]"
                         (click)="sidenav.close()">{{ group.name }}</a>
                    }
                  </mat-nav-list>
                </ng-template>
              </mat-expansion-panel>
            </mat-accordion>
            <a mat-list-item routerLink="/expenses" routerLinkActive="active" (click)="sidenav.close()">Moje wydatki</a>
            <a mat-list-item routerLink="/add-expense" routerLinkActive="active" (click)="sidenav.close()">Dodaj
              wydatek</a>
            <a mat-list-item routerLink="/profile" routerLinkActive="active" (click)="sidenav.close()">Profil
              ({{ userName() }})</a>
            <button mat-list-item class="menu-action" type="button" (click)="logout(); sidenav.close()">Wyloguj</button>
          } @else {
            <a mat-list-item routerLink="/login" routerLinkActive="active" (click)="sidenav.close()">Zaloguj</a>
            <a mat-list-item routerLink="/register" routerLinkActive="active" (click)="sidenav.close()">Zarejestruj</a>
          }
          @if (showInstallButton()) {
            <button mat-list-item (click)="installPWA(); sidenav.close()" (keyup.enter)="installPWA(); sidenav.close()">
              <mat-icon>cloud_download</mat-icon>
              Zainstaluj aplikację
            </button>
          }
          <button mat-list-item class="menu-action" type="button" (click)="toggleTheme(); sidenav.close()"
                  aria-label="Ciemny motyw" [attr.aria-pressed]="themeService.isDarkMode()">
            {{ themeService.isDarkMode() ? 'Tryb jasny' : 'Tryb ciemny' }}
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

    .mat-toolbar {
      padding: 0 16px;
    }

    .app-name {
      font-size: 20px;
      font-weight: 500;
      cursor: pointer;
    }

    .desktop-nav {
      display: flex;
      gap: 8px;
      align-items: center;
    }

    .desktop-nav a {
      color: var(--mat-sys-primary);
      text-decoration: none;
    }

    .desktop-nav a.active {
      font-weight: bold;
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

    .mat-expansion-panel .mat-nav-list a[mat-list-item] {
      padding-left: 32px;
    }

    @media (max-width: 1024px) {
      .desktop-nav, .download {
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
  protected readonly androidDownloadUrl = 'https://github.com/JanisBe/KomornikGPT/releases/latest/download/komornikgpt.apk';
  deferredPrompt: { prompt: () => void; userChoice: Promise<{ outcome: string }> } | null = null;
  showInstallButton = signal(false);

  @ViewChild('sidenav') sidenav!: MatSidenav;

  public authService = inject(AuthService);
  public themeService = inject(ThemeService);
  readonly currentUser = toSignal(this.authService.user$, {initialValue: null});
  readonly userName = computed(() => this.currentUser()?.name ?? '');
  private readonly groupService = inject(GroupService);
  readonly myGroups = toSignal(
    this.authService.user$.pipe(
      switchMap(user => user ? this.groupService.getMyGroups() : of([]))
    ),
    {initialValue: [] as Group[]}
  );

  @HostListener('window:beforeinstallprompt', ['$event'])
  onbeforeinstallprompt(e: Event) {
    e.preventDefault();
    this.deferredPrompt = e as unknown as { prompt: () => void; userChoice: Promise<{ outcome: string }> };
    this.showInstallButton.set(true);
  }

  async installPWA() {
    if (!this.deferredPrompt) return;
    this.deferredPrompt.prompt();
    await this.deferredPrompt.userChoice.then((choiceResult: { outcome: string }) => {
      if (choiceResult.outcome === 'accepted') {
        console.log('User accepted the A2HS prompt');
      } else {
        console.log('User dismissed the A2HS prompt');
      }
      this.deferredPrompt = null;
      this.showInstallButton.set(false);
    });
  }

  logout(): void {
    this.authService.logout();
  }

  toggleTheme(): void {
    const nextTheme = this.themeService.isDarkMode() ? 'light-theme' : 'dark-theme';
    this.themeService.updateTheme(nextTheme);
  }
}

