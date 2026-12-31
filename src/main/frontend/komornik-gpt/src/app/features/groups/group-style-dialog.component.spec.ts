import {TestBed} from '@angular/core/testing';
import {MAT_DIALOG_DATA, MatDialogRef} from '@angular/material/dialog';
import {expect, it, vi} from 'vitest';
import {GroupStyleDialogComponent} from './group-style-dialog.component';

it('previews all group icons and changes the icon and color without changing other preferences', () => {
  const data = {groupId: 7, icon: 'directions_car', color: 'blue', pinned: true, archived: true};
  TestBed.configureTestingModule({
    providers: [
      {provide: MAT_DIALOG_DATA, useValue: data},
      {provide: MatDialogRef, useValue: {close: vi.fn()}}
    ]
  });
  const fixture = TestBed.createComponent(GroupStyleDialogComponent);
  fixture.detectChanges();
  const element: HTMLElement = fixture.nativeElement;
  const button = (label: string) => element.querySelector<HTMLButtonElement>(`[aria-label="${label}"]`)!;
  const paths = element.querySelectorAll('app-group-icon path');
  expect(paths).toHaveLength(30);
  expect(new Set(Array.from(paths, path => path.getAttribute('d'))).size).toBe(30);
  expect(button('Samochód').getAttribute('aria-pressed')).toBe('true');
  button('Góry').click();
  button('Fioletowy').click();
  fixture.detectChanges();
  expect(button('Góry').getAttribute('aria-pressed')).toBe('true');
  expect(element.querySelectorAll('app-group-icon[data-group-color="violet"]')).toHaveLength(30);
  expect(fixture.componentInstance.style).toEqual({...data, icon: 'mountains', color: 'violet'});
  expect(data.icon).toBe('directions_car');
});
