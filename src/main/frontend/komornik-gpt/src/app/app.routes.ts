import {environment} from '../environments/environment';
import {Router, Routes} from '@angular/router';
import {LayoutComponent} from './layout/layout.component';
import {AuthService} from './core/services/auth.service';
import {inject} from '@angular/core';
import {AuthGuard} from './core/guards/auth.guard';

const redirectToDashboardIfAuthenticated = () => {
  const authService = inject(AuthService);
  // Don't redirect if URL contains token
  if (window.location.href.includes('token=')) {
    return true;
  }
  if (authService.isAuthenticated()) {
    return inject(Router).parseUrl('/dashboard');
  }
  return true;
};

export const routes: Routes = [
  {
    path: '',
    component: LayoutComponent,
    children: [
      {
        path: '',
        redirectTo: 'dashboard',
        pathMatch: 'full'
      },
      {
        path: 'login',
        loadComponent: () => import('./features/auth/login.component').then(m => m.LoginComponent),
        canActivate: [redirectToDashboardIfAuthenticated]
      },
      {
        path: 'set-password',
        loadComponent: () => import('./features/auth/set-password.component').then(m => m.SetPasswordComponent)
      },
      {
        path: 'auth/callback',
        loadComponent: () => import('./features/auth/auth-callback.component').then(m => m.AuthCallbackComponent)
      },
      {
        path: 'mobile-auth',
        loadComponent: () => import('./features/auth/mobile-auth.component').then(m => m.MobileAuthComponent)
      },
      {
        path: 'mobile-auth/complete',
        loadComponent: () => import('./features/auth/mobile-auth.component').then(m => m.MobileAuthComponent)
      },
      {
        path: 'register',
        loadComponent: () => import('./features/auth/register.component').then(m => m.RegisterComponent)
      },
      {
        path: 'forgot-password',
        loadComponent: () => import('./features/auth/forgot-password.component').then(m => m.ForgotPasswordComponent)
      },
      {
        path: 'reset-password',
        loadComponent: () => import('./features/auth/reset-password.component').then(m => m.ResetPasswordComponent)
      },
      {
        path: 'confirm-email',
        loadComponent: () => import('./features/auth/confirm-email.component').then(m => m.ConfirmEmailComponent)
      },
      {
        path: 'dashboard',
        loadComponent: () => import('./features/dashboard/dashboard.component').then(m => m.DashboardComponent),
        canActivate: [AuthGuard]
      },
      {
        path: 'activity',
        loadComponent: () => import('./features/insights/history.component').then(m => m.HistoryComponent),
        canActivate: [AuthGuard]
      },
      {
        path: 'analytics',
        loadComponent: () => import('./features/insights/analytics.component').then(m => m.AnalyticsComponent),
        canActivate: [AuthGuard]
      },
      {
        path: 'groups',
        loadComponent: () => import('./features/groups/groups.component').then(m => m.GroupsComponent),
        canActivate: [AuthGuard]
      },
      {
        path: 'groups/:id',
        loadComponent: () => import('./features/groups/group-details.component').then(m => m.GroupDetailsComponent)
      },
      {
        path: 'profile',
        loadComponent: () => import('./features/profile/profile.component').then(m => m.ProfileComponent),
        canActivate: [AuthGuard]
      },
      {
        path: 'add-expense',
        loadComponent: () => import('./features/expenses/add-expense.component').then(m => m.AddExpenseComponent),
        canActivate: [AuthGuard]
      },
      {
        path: 'expenses',
        loadComponent: () => import('./features/expenses/my-expenses/my-expenses.component').then(m => m.MyExpensesComponent),
        canActivate: [AuthGuard]
      },
      {
        path: 'groups/:id/expenses',
        loadComponent: () => import('./features/expenses/view-expenses.component').then(m => m.ViewExpensesComponent)
      },
      {
        path: 'o',
        canMatch: [() => !environment.production],
        loadComponent: () => import('./features/about/about.component').then(m => m.AboutComponent)
      }
    ]
  },
  {
    path: '**',
    redirectTo: 'dashboard'
  }
];
