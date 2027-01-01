import {TestBed} from '@angular/core/testing';
import {provideRouter} from '@angular/router';
import {RouterTestingHarness} from '@angular/router/testing';
import {NEVER, of, Subject} from 'rxjs';
import {expect, it, vi} from 'vitest';
import {AuthService} from '../../core/services/auth.service';
import {ExpenseService} from '../../core/services/expense.service';
import {GroupService} from '../../core/services/group.service';
import {GroupDetailsComponent} from './group-details.component';

it('switches groups in place and ignores late expenses from the previous group', async () => {
  const previous = new Subject<{ id: number }[]>();
  const getGroup = vi.fn((id: number) => of({id}));
  TestBed.configureTestingModule({
    providers: [
      provideRouter([{path: 'groups/:id', component: GroupDetailsComponent}]),
      {provide: AuthService, useValue: {getCurrentUserOrNull: () => of(null)}},
      {provide: GroupService, useValue: {getGroup}},
      {
        provide: ExpenseService, useValue: {
          addedAnother: NEVER, restored$: NEVER,
          getExpensesByGroup: (id: number) => id === 1 ? previous : of([{id: 20}]),
          normalizeExpenseCategories: (items: unknown[]) => items
        }
      }
    ]
  }).overrideComponent(GroupDetailsComponent, {set: {template: '', imports: []}});
  const harness = await RouterTestingHarness.create();
  const first = await harness.navigateByUrl('/groups/1?token=shared', GroupDetailsComponent);
  first.expandedMembers.set(true);
  const second = await harness.navigateByUrl('/groups/2', GroupDetailsComponent);
  previous.next([{id: 10}]);
  expect(second).toBe(first);
  expect(getGroup.mock.calls).toEqual([[1, 'shared'], [2, null]]);
  expect(second.group?.id).toBe(2);
  expect(second.expandedMembers()).toBe(false);
  expect(second.expenses).toEqual([{id: 20}]);
});
