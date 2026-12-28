import {ChangeDetectionStrategy, Component, inject, OnInit, signal} from '@angular/core';
import {ActivatedRoute, Router} from '@angular/router';
import {AuthService} from '../../core/services/auth.service';
import {takeMobileFlow} from '../../core/services/mobile-auth-flow';

import {MatProgressSpinnerModule} from "@angular/material/progress-spinner";

@Component({
  selector: 'app-auth-callback',
  standalone: true,
  imports: [
    MatProgressSpinnerModule
  ],
  template: `
    <div class="flex justify-content-center align-items-center min-h-screen">
      @if (isLoading()) {
        <mat-spinner></mat-spinner>
      } @else {
        <div class="text-center">
          <p>Redirecting...</p>
        </div>
      }
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: []
})
export class AuthCallbackComponent implements OnInit {
  isLoading = signal(true);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly authService = inject(AuthService);

  ngOnInit(): void {
    const mobile = takeMobileFlow();
    if (mobile) {
      void this.router.navigate(['/mobile-auth'], {state: {mobile}, replaceUrl: true});
      return;
    }
    this.route.queryParams.subscribe(params => {
      const requiresPassword = params['requiresPassword'] === 'true';
      this.authService.getCurrentUser().subscribe({
        next: (user) => {
          if (user.authenticated) {
            if (requiresPassword) {
              void this.router.navigate(['/set-password']);
            } else {
              void this.router.navigate(['/dashboard']);
            }
          } else {
            void this.router.navigate(['/login']);
          }
          this.isLoading.set(false);
        },
        error: (err) => {
          console.log(err);
          void this.router.navigate(['/login']);
          this.isLoading.set(false);
        }
      });
    });
  }
}
