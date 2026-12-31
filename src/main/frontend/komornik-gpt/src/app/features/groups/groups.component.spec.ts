import {TestBed} from '@angular/core/testing';
import {provideRouter} from '@angular/router';
import {of} from 'rxjs';
import {expect, it, vi} from 'vitest';
import {AuthService} from '../../core/services/auth.service';
import {ExpenseService} from '../../core/services/expense.service';
import {GroupService} from '../../core/services/group.service';
import {NotificationService} from '../../core/services/notification.service';
import {GroupsComponent} from './groups.component';

it('moves a pinned card first and removes section headings after unpinning', () => {
  const groups = [{id: 1, name: 'Dom', members: []}, {id: 2, name: 'Urlop', members: []}];
  const savePreference = vi.fn(value => of(value));
  TestBed.configureTestingModule({
    providers: [
      provideRouter([]),
      {provide: AuthService, useValue: {user$: of({id: 1})}},
      {provide: GroupService, useValue: {getMyGroups: () => of(groups), savePreference}},
      {provide: ExpenseService, useValue: {}},
      {provide: NotificationService, useValue: {showSuccess: vi.fn()}}
    ]
  });
  const fixture = TestBed.createComponent(GroupsComponent);
  fixture.detectChanges();
  const element: HTMLElement = fixture.nativeElement;
  const pin = element.querySelector<HTMLButtonElement>('[aria-label="Przypnij grupę Urlop"]')!;
  const headings = () => element.querySelectorAll('.groups-grid h2');
  expect(headings()).toHaveLength(0);
  pin.focus();
  pin.click();
  fixture.detectChanges();
  expect(savePreference).toHaveBeenCalledWith(expect.objectContaining({groupId: 2, pinned: true}));
  expect(headings()).toHaveLength(2);
  expect(element.querySelector('app-group-card')?.textContent).toContain('Urlop');
  expect(pin.getAttribute('aria-pressed')).toBe('true');
  expect(document.activeElement).toBe(pin);
  pin.click();
  fixture.detectChanges();
  expect(document.activeElement).toBe(pin);
  expect(headings()).toHaveLength(0);
  expect(element.querySelector('app-group-card')?.textContent).toContain('Dom');
});
