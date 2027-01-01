import {ChangeDetectionStrategy, Component, computed, DestroyRef, inject, signal} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {ActivatedRoute, Router, RouterLink} from '@angular/router';
import {MatButtonModule} from '@angular/material/button';
import {MatFormFieldModule} from '@angular/material/form-field';
import {MatSelectModule} from '@angular/material/select';
import {MatIcon} from '@angular/material/icon';
import {forkJoin} from 'rxjs';
import {Analytics} from '../../core/models/insights.model';
import {Group} from '../../core/models/group.model';
import {AuthService} from '../../core/services/auth.service';
import {GroupService} from '../../core/services/group.service';
import {InsightsService} from '../../core/services/insights.service';
import {AmountDisplayComponent} from '../../shared/ui/amount-display.component';
import {PageHeaderComponent} from '../../shared/ui/page-header.component';
import {summarize} from './analytics';

@Component({
  selector: 'app-analytics',
  standalone: true,
  imports: [RouterLink, MatButtonModule, MatFormFieldModule, MatSelectModule, MatIcon,
    AmountDisplayComponent, PageHeaderComponent],
  templateUrl: './analytics.component.html',
  styleUrl: './insights.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class AnalyticsComponent {
  readonly group = signal(Number(inject(ActivatedRoute).snapshot.queryParamMap.get('group')) || 0);
  readonly groups = signal<Group[]>([]);
  readonly data = signal<Analytics>({entries: [], movements: []});
  readonly loading = signal(false);
  readonly failed = signal(false);
  readonly percent = new Intl.NumberFormat('pl-PL', {style: 'percent', maximumFractionDigits: 1}).format;
  private readonly monthFormat = new Intl.DateTimeFormat('pl-PL', {month: 'long', year: 'numeric'});

  monthLabel(key: string) {
    const [year, month] = key.split('-').map(Number);
    const label = this.monthFormat.format(new Date(year, month - 1, 1));
    return label[0].toLocaleUpperCase('pl') + label.slice(1);
  }
  readonly month = signal('');
  readonly currency = signal('PLN');
  readonly records = computed(() => this.data().entries.filter(e => !this.group() || e.groupId === this.group()));
  readonly currencies = computed(() => [...new Set([...this.records(), ...this.data().movements.filter(
    m => !this.group() || m.groupId === this.group())].map(e => e.currency))].sort((a, b) => a.localeCompare(b)));
  readonly months = computed(() => [...new Set(this.records().filter(e => e.currency === this.currency())
    .map(e => e.date.slice(0, 7)))].sort((a, b) => a.localeCompare(b)).reverse());
  private readonly service = inject(InsightsService);
  private readonly groupsApi = inject(GroupService);
  private readonly auth = inject(AuthService);
  readonly report = computed(() => summarize(this.data(), this.auth.getLoggedUser()!.id,
    this.group(), this.currency(), this.month()));
  private readonly destroyRef = inject(DestroyRef);
  private readonly router = inject(Router);

  constructor() {
    this.load();
  }

  selectGroup(id: number) {
    if (this.group() !== id) {
      void this.router.navigate([], {queryParams: {group: id || null}, replaceUrl: true});
    }
    this.group.set(id);
    this.month.set('');
    if (!this.currencies().includes(this.currency())) this.currency.set(this.currencies()[0] ?? 'PLN');
  }

  load() {
    this.loading.set(true);
    this.failed.set(false);
    forkJoin({groups: this.groupsApi.getMyGroups(), stats: this.service.analytics()})
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: result => {
        this.groups.set(result.groups);
        this.data.set(result.stats);
        this.selectGroup(this.group());
        this.loading.set(false);
      },
      error: () => {
        this.failed.set(true);
        this.loading.set(false);
      }
    });
  }
}
