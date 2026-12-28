import {DatePipe} from '@angular/common';
import {ChangeDetectionStrategy, Component, DestroyRef, inject, signal} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {ActivatedRoute, Router, RouterLink} from '@angular/router';
import {MatButtonModule} from '@angular/material/button';
import {MatFormFieldModule} from '@angular/material/form-field';
import {MatSelectModule} from '@angular/material/select';
import {MatIcon} from '@angular/material/icon';
import {forkJoin, of} from 'rxjs';
import {Change} from '../../core/models/insights.model';
import {enumValueToCategory} from '../../core/models/expense-category.model';
import {Group} from '../../core/models/group.model';
import {GroupService} from '../../core/services/group.service';
import {InsightsService} from '../../core/services/insights.service';
import {NotificationService} from '../../core/services/notification.service';
import {AmountDisplayComponent} from '../../shared/ui/amount-display.component';
import {PageHeaderComponent} from '../../shared/ui/page-header.component';

@Component({
  selector: 'app-history',
  standalone: true,
  imports: [DatePipe, RouterLink, MatButtonModule, MatFormFieldModule, MatSelectModule, MatIcon,
    AmountDisplayComponent, PageHeaderComponent],
  templateUrl: './history.component.html',
  styleUrl: './insights.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class HistoryComponent {
  readonly group = signal(Number(inject(ActivatedRoute).snapshot.queryParamMap.get('group')) || 0);
  readonly groups = signal<Group[]>([]);
  readonly rows = signal<Change[]>([]);
  readonly loading = signal(false);
  readonly failed = signal(false);
  readonly more = signal(false);
  readonly confirmId = signal<number | null>(null);
  readonly category = enumValueToCategory;
  readonly labels = {
    CREATED: 'Dodano wydatek', EDITED: 'Zmieniono wydatek', DELETED: 'Usunięto wydatek',
    SETTLED: 'Rozliczono wydatek', UNDONE: 'Cofnięto zmianę',
    GROUP_CREATED: 'Utworzono grupę', GROUP_EDITED: 'Zmieniono grupę'
  };
  private readonly service = inject(InsightsService);
  private readonly groupsApi = inject(GroupService);
  private readonly notifications = inject(NotificationService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly router = inject(Router);

  constructor() {
    this.load();
  }

  groupName(id: number) {
    return this.groups().find(g => g.id === id)?.name;
  }

  select(id: number) {
    this.group.set(id);
    void this.router.navigate([], {queryParams: {group: id || null}, replaceUrl: true});
    this.load();
  }

  load(append = false) {
    this.loading.set(true);
    this.failed.set(false);
    this.confirmId.set(null);
    if (!append) this.rows.set([]);
    forkJoin({
      groups: append ? of(this.groups()) : this.groupsApi.getMyGroups(),
      page: this.service.history(this.group(), this.rows().at(-1)?.id)
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ({groups, page}) => {
        this.groups.set(groups);
        this.rows.update(current => [...current, ...page]);
        this.more.set(page.length === 30);
        this.loading.set(false);
      },
      error: () => {
        this.failed.set(true);
        this.loading.set(false);
      }
    });
  }

  undo(id: number) {
    this.loading.set(true);
    this.service.undo(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.notifications.showSuccess('Cofnięto zmianę');
        this.load();
      },
      error: () => {
        this.notifications.showError('Nie można cofnąć tej zmiany. Sprawdź najnowszą historię.');
        this.load();
      }
    });
  }
}
