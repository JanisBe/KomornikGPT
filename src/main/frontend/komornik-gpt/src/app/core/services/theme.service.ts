import {DOCUMENT} from '@angular/common';
import {DestroyRef, inject, Injectable, signal} from '@angular/core';

type Theme = 'light-theme' | 'dark-theme';

@Injectable({
  providedIn: 'root'
})
export class ThemeService {
  private readonly document = inject(DOCUMENT);
  private readonly theme = signal<Theme>('light-theme');
  private readonly systemTheme = this.document.defaultView?.matchMedia('(prefers-color-scheme: dark)');
  private preference?: Theme;

  constructor() {
    try {
      const saved = this.document.defaultView?.localStorage.getItem('user-theme');
      if (saved === 'light-theme' || saved === 'dark-theme') {
        this.preference = saved;
      }
    } catch {
      // Storage can be blocked by browser settings.
    }

    const applyPreference = () => this.applyTheme(
      this.preference ?? (this.systemTheme?.matches ? 'dark-theme' : 'light-theme')
    );
    applyPreference();
    this.systemTheme?.addEventListener('change', applyPreference);
    inject(DestroyRef).onDestroy(() => this.systemTheme?.removeEventListener('change', applyPreference));
  }

  readonly isDarkMode = () => this.theme() === 'dark-theme';

  updateTheme(theme: Theme): void {
    this.preference = theme;
    this.applyTheme(theme);
    try {
      this.document.defaultView?.localStorage.setItem('user-theme', theme);
    } catch {
      // The choice remains active for the current session.
    }
  }

  private applyTheme(theme: Theme): void {
    this.theme.set(theme);
    this.document.documentElement.dataset['theme'] = theme;
    this.document.querySelector('meta[name="theme-color"]')
      ?.setAttribute('content', theme === 'dark-theme' ? '#303030' : '#3f51b5');
  }
}
