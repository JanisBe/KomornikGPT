import '@angular/common/locales/global/pl';
import {TestBed} from '@angular/core/testing';
import {provideRouter} from '@angular/router';
import {TestbedHarnessEnvironment} from '@angular/cdk/testing/testbed';
import {MatButtonHarness} from '@angular/material/button/testing';
import {of, throwError} from 'rxjs';
import {expect, it, vi} from 'vitest';
import {GroupStyleService} from '../../core/services/group-style.service';
import {DashboardService} from '../../core/services/dashboard.service';
import {Dashboard} from '../../core/models/dashboard.model';
import {DashboardComponent} from './dashboard.component';

const empty: Dashboard = {name: 'Jan', groups: [], totals: [], activity: [], transfers: [], estimatedPln: null};

function setup(load: ReturnType<typeof vi.fn>) {
  TestBed.configureTestingModule({providers: [provideRouter([]), {provide: DashboardService, useValue: {load}}]});
  const fixture = TestBed.createComponent(DashboardComponent);
  fixture.detectChanges();
  return {element: fixture.nativeElement as HTMLElement, loader: TestbedHarnessEnvironment.loader(fixture)};
}

it('marks pinned groups and lists them first', () => {
  const groups = [{id: 1, name: 'Dom', balances: []}, {id: 2, name: 'Urlop', balances: []}];
  const load = vi.fn().mockReturnValue(of({...empty, groups}));
  const {element} = setup(load);
  const styles = TestBed.inject(GroupStyleService);
  styles.update({...styles.get(2), pinned: true});
  TestBed.tick();
  expect(element.querySelector('.row')?.getAttribute('href')).toBe('/groups/2');
  expect(element.querySelectorAll('[aria-label="Przypięta grupa"]')).toHaveLength(1);
});

it('does not present a failed request as an empty account', async () => {
  const load = vi.fn().mockReturnValueOnce(throwError(() => new Error('offline'))).mockReturnValue(of(empty));
  const {element, loader} = setup(load);
  expect(element.textContent).not.toContain('Saldo zerowe');
  await (await loader.getHarness(MatButtonHarness.with({text: 'Spróbuj ponownie'}))).click();
  expect(element.textContent).toContain('Zacznij od pierwszej grupy');
});

it('prioritizes recently active groups and keeps currency balances if NBP is unavailable', async () => {
  const data: Dashboard = {
    ...empty,
    groups: [{id: 1, name: 'Dom', balances: []}, {id: 2, name: 'Wyjazd', balances: [{amount: -10, currency: 'EUR'}]}],
    totals: [{currency: 'EUR', net: -10, incoming: 0, outgoing: 10}],
    transfers: [{groupId: 2, personId: 3, name: 'Anna', amount: -10, currency: 'EUR'}],
    activity: [{
      id: 5, groupId: 2, description: 'Bilet', payer: 'Anna', amount: 10,
      currency: 'EUR', paid: false, time: '2026-01-02T10:00:00'
    }]
  };
  const load = vi.fn().mockReturnValue(of(data));
  const {element, loader} = setup(load);
  expect(element.querySelector('.row')?.getAttribute('href')).toBe('/groups/2');
  expect(load).toHaveBeenCalledWith(false);
  await (await loader.getHarness(MatButtonHarness.with({text: /Przelicz saldo/}))).click();
  expect(load).toHaveBeenLastCalledWith(true);
  expect(element.textContent).toContain('Nie udało się przeliczyć');
  expect(element.textContent).toContain('EUR');
  load.mockReturnValue(of({...data, estimatedPln: -43}));
  await (await loader.getHarness(MatButtonHarness.with({text: 'Spróbuj ponownie'}))).click();
  expect(element.querySelector('.estimate')?.textContent).toContain('PLN');
});
