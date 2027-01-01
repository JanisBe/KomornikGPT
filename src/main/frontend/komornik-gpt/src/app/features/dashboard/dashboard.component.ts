import {GROUP_MEMBERSHIPS} from '../../core/models/group.model';
import {GroupIconComponent} from '../../shared/ui/group-icon.component';
import {GroupStyleService} from '../../core/services/group-style.service';
import {DatePipe} from '@angular/common';
import {ChangeDetectionStrategy, Component, computed, DestroyRef, inject, signal} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {MatButtonModule} from '@angular/material/button';
import {MatCardModule} from '@angular/material/card';
import {MatIcon} from '@angular/material/icon';
import {RouterLink} from '@angular/router';
import {Dashboard} from '../../core/models/dashboard.model';
import {DashboardService} from '../../core/services/dashboard.service';
import {AmountDisplayComponent} from '../../shared/ui/amount-display.component';
import {EmptyStateComponent} from '../../shared/ui/empty-state.component';
import {PageHeaderComponent} from '../../shared/ui/page-header.component';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [GroupIconComponent, DatePipe, MatButtonModule, MatCardModule, MatIcon, RouterLink, AmountDisplayComponent,
    EmptyStateComponent, PageHeaderComponent],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class DashboardComponent {
  readonly currency = signal('PLN');
  readonly showTransfers = signal(false);
  readonly data = signal<Dashboard | null>(null);
  readonly selectedCurrency = computed(() => {
    const totals = this.data()?.totals ?? [];
    return totals.find(t => t.currency === this.currency())?.currency ?? totals[0]?.currency;
  });
  private readonly memberships = inject(GROUP_MEMBERSHIPS, {optional: true});
  readonly initials = computed(() => new Map(this.memberships?.().map(group => [
    group.id, group.members.slice(0, 4).map(member =>
      ((member.name?.[0] || member.username?.[0] || '') + (member.surname?.[0] || '')).toLocaleUpperCase('pl'))
  ])));
  readonly loading = signal(false);
  readonly estimateRequested = signal(false);
  readonly failed = signal(false);
  readonly foreign = computed(() => this.data()?.totals.some(t => t.currency !== 'PLN'));
  readonly groupNames = computed(() => new Map(this.data()?.groups.map(g => [g.id, g.name])));
  readonly styles = inject(GroupStyleService);
  readonly recentGroups = computed(() => {
    const data = this.data();
    if (!data) return [];
    const order = [...new Set(data.activity.map(item => item.groupId))];
    const rank = new Map(order.map((id, i) => [id, i]));
    return this.styles.ordered([...data.groups].sort((a, b) =>
      (rank.get(a.id) ?? order.length) - (rank.get(b.id) ?? order.length) || a.name.localeCompare(b.name, 'pl')));
  });
  private readonly service = inject(DashboardService);
  private readonly destroyRef = inject(DestroyRef);

  constructor() {
    this.load();
  }

  load(pln = false) {
    if (this.loading()) return;
    this.loading.set(true);
    this.failed.set(false);
    this.estimateRequested.set(pln);
    this.service.load(pln).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: data => {
        this.data.set(data);
        this.loading.set(false);
      },
      error: () => {
        this.failed.set(true);
        this.loading.set(false);
      }
    });
  }
}
