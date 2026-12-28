import {MatDialog} from '@angular/material/dialog';
import {registerLocaleData} from '@angular/common';
import localePl from '@angular/common/locales/pl';
import {provideHttpClient} from '@angular/common/http';
import {HttpTestingController, provideHttpClientTesting} from '@angular/common/http/testing';
import {TestBed} from '@angular/core/testing';
import {TestbedHarnessEnvironment} from '@angular/cdk/testing/testbed';
import {MatSelectHarness} from '@angular/material/select/testing';
import {By} from '@angular/platform-browser';
import {provideRouter, Router} from '@angular/router';
import {firstValueFrom, of} from 'rxjs';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {AuthService} from '../../core/services/auth.service';
import {GroupService} from '../../core/services/group.service';
import {NotificationService} from '../../core/services/notification.service';
import {enumValueToCategory} from '../../core/models/expense-category.model';
import {CategoryPreferencesService} from '../../core/services/category-preferences.service';
import {ExpenseNotesComponent} from './expense-notes.component';
import {AddExpenseComponent} from './add-expense.component';
import {AddExpenseDialogComponent} from './add-expense-dialog/add-expense-dialog.component';

describe('AddExpenseComponent', () => {
  const groups = [
    {id: 11, name: 'Dom', members: [{id: 3}, {id: 1}], defaultCurrency: 'PLN', currencies: ['PLN']},
    {id: 22, name: 'Urlop', members: [{id: 1}, {id: 2}], defaultCurrency: 'EUR', currencies: ['USD', 'EUR']}
  ];
  const key = 'lastExpenseGroup:1';

  beforeEach(() => {
    registerLocaleData(localePl);
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        {provide: AuthService, useValue: {getLoggedUser: () => ({id: 1})}},
        {provide: GroupService, useValue: {getMyGroups: () => of(groups)}},
        {provide: NotificationService, useValue: {showSuccess: vi.fn(), showError: vi.fn()}}
      ]
    });
  });

  afterEach(() => {
    for (const name of [key, 'komornik:1:draft:11', 'komornik:1:draft:22', 'komornik:1:draft-group', 'komornik:1:categories', 'komornik:1:suggestions:v1']) {
      localStorage.removeItem(name);
    }
  });

  it('switches members and currency, keeping the draft and remembering only a successful save', async () => {
    localStorage.setItem(key, '22');
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AddExpenseComponent);
    fixture.detectChanges();
    const loader = TestbedHarnessEnvironment.loader(fixture);
    const select = await loader.getHarness(MatSelectHarness);
    expect(await select.getValueText()).toBe('Urlop');
    const form: AddExpenseDialogComponent = fixture.debugElement.query(By.directive(AddExpenseDialogComponent)).componentInstance;
    expect(form.currencies).toEqual(['EUR', 'USD']);
    form.expenseForm.patchValue({description: 'Obiad', amount: '12'});
    form.splitEqually();
    await select.clickOptions({text: 'Dom'});
    expect(form.expenseForm.value).toMatchObject({currency: 'PLN', payerId: 1, description: 'Obiad', amount: '12'});
    expect(form.expenseForm.value.splits).toEqual({1: '', 3: ''});
    expect(form.isSplitValid).toBe(false);
    form.splitEqually();
    form.onSubmit();
    http.expectOne('/api/v1/expenses/similar').flush(false);
    const request = http.expectOne(req => req.method === 'POST');
    expect(request.request.body).toMatchObject({
      groupId: 11, currency: 'PLN', payerId: 1, splits: [{userId: 1, amountOwed: 6}, {userId: 3, amountOwed: 6}]
    });
    request.flush({}, {status: 400, statusText: 'Bad Request'});
    expect(localStorage.getItem(key)).toBe('22');
    form.onSubmit();
    http.expectOne('/api/v1/expenses/similar').flush(false);
    http.expectOne(req => req.method === 'POST').flush({});
    expect(localStorage.getItem(key)).toBe('11');
    expect(navigate).toHaveBeenCalledWith(['/groups', 11, 'expenses'], {replaceUrl: true});
    http.verify();
  });

  it('keeps the group fixed when opened from a group dialog', () => {
    localStorage.setItem(key, '22');
    const dialog = TestBed.inject(MatDialog).open(AddExpenseDialogComponent, {data: {group: groups[0]}});
    TestBed.tick();
    const form = dialog.componentInstance;
    expect(form.group.id).toBe(11);
    expect(form.expenseForm.value).toMatchObject({payerId: 1, currency: 'PLN'});
    form.expenseForm.patchValue({description: 'Obiad', amount: '10'});
    form.splitEqually();
    const close = vi.spyOn(dialog, 'close');
    form.onSubmit();
    TestBed.inject(HttpTestingController).expectOne('/api/v1/expenses/similar').flush(false);
    expect(close).toHaveBeenCalledWith(expect.objectContaining({groupId: 11, amount: 10}));
  });

  it('keeps the draft when declining a duplicate and resets it after saving another', async () => {
    const dialog = TestBed.inject(MatDialog).open(AddExpenseDialogComponent, {data: {group: groups[0]}});
    TestBed.tick();
    const form = dialog.componentInstance;
    const http = TestBed.inject(HttpTestingController);
    form.expenseForm.patchValue({description: 'Obiad', amount: '10'});
    form.splitEqually();
    const dialogs = TestBed.inject(MatDialog);
    form.onSubmit(true);
    http.expectOne('/api/v1/expenses/similar').flush(true);
    expect(dialogs.openDialogs).toHaveLength(2);
    const closed = firstValueFrom(dialogs.openDialogs[1].afterClosed());
    dialogs.openDialogs[1].close(false);
    await closed;
    TestBed.tick();
    http.expectNone('/api/expenses');
    expect(localStorage.getItem('komornik:1:draft:11')).toContain('Obiad');
    form.onSubmit(true);
    http.expectOne('/api/v1/expenses/similar').flush(false);
    http.expectOne('/api/expenses').flush({});
    expect(form.expenseForm.value.description).toBeFalsy();
    expect(localStorage.getItem('komornik:1:draft:11')).toBeNull();
    http.verify();
  });

  it('only includes the file in the final multipart request', () => {
    const fixture = TestBed.createComponent(AddExpenseComponent);
    fixture.detectChanges();
    const http = TestBed.inject(HttpTestingController);
    const form: AddExpenseDialogComponent = fixture.debugElement.query(By.directive(AddExpenseDialogComponent)).componentInstance;
    const note: ExpenseNotesComponent = fixture.debugElement.query(By.directive(ExpenseNotesComponent)).componentInstance;
    note.body.set('Rachunek');
    note.file.set(new File(['%PDF-1.7'], 'receipt.pdf', {type: 'application/pdf'}));
    form.expenseForm.patchValue({description: 'Obiad', amount: '10'});
    form.splitEqually();
    const draft = JSON.parse(localStorage.getItem('komornik:1:draft:11')!);
    expect(draft.comment).toBe('Rachunek');
    expect(draft).not.toHaveProperty('file');
    form.onSubmit(true);
    const check = http.expectOne('/api/v1/expenses/similar');
    expect(check.request.body).not.toHaveProperty('note');
    check.flush(false);
    const save = http.expectOne('/api/v1/expenses/with-note');
    const data: FormData = save.request.body;
    expect(data.get('body')).toBe('Rachunek');
    expect(data.get('file')).toBe(note.file());
    expect(data.get('expense')).toBeInstanceOf(Blob);
    save.flush({});
    expect(note.value()).toBeUndefined();
    http.verify();
  });

  it('fills another group from quick entry, uses personal categories and waits for explicit submit', () => {
    const fixture = TestBed.createComponent(AddExpenseComponent);
    fixture.detectChanges();
    const form: AddExpenseDialogComponent = fixture.debugElement.query(By.directive(AddExpenseDialogComponent)).componentInstance;
    const input: HTMLTextAreaElement = fixture.nativeElement.querySelector('.quick-entry textarea');
    input.value = 'Urlop 49,99 Netflix';
    input.dispatchEvent(new Event('input'));
    input.dispatchEvent(new KeyboardEvent('keydown', {key: 'Enter', cancelable: true}));
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/category-preferences').flush({
      automatic: true,
      entries: [{name: 'netflix', rule: true, count: 0, choices: [{category: 'HOME_OTHER', percent: 100}]}]
    });
    expect(form.group.id).toBe(22);
    expect(form.selectedCategory()).toBe(enumValueToCategory('HOME_OTHER'));
    expect(form.expenseForm.value).toMatchObject({
      description: 'Netflix', currency: 'EUR', payerId: 1, splits: {1: 24.99, 2: 25}
    });
    expect(form.isSplitValid).toBe(true);
    http.expectNone(req => req.method === 'POST');
    form.onSubmit();
    const check = http.expectOne('/api/v1/expenses/similar');
    expect(check.request.body).toMatchObject({amount: 49.99, groupId: 22, category: 'HOME_OTHER'});
    check.flush(false);
    http.expectOne('/api/expenses').flush({}, {status: 400, statusText: 'Test failure'});
    http.verify();
  });

  it('keeps form data intact on a bad quick entry and never switches groups in a dialog', () => {
    const dialog = TestBed.inject(MatDialog).open(AddExpenseDialogComponent, {data: {group: groups[0]}});
    TestBed.tick();
    const form = dialog.componentInstance;
    form.expenseForm.patchValue({description: 'Bilety', amount: '45'});
    form.quickText.set('Urlop 90 Hotel');
    form.applyQuickEntry();
    expect(form.quickError()).toBeTruthy();
    expect(form.group.id).toBe(11);
    expect(form.expenseForm.value).toMatchObject({description: 'Bilety', amount: '45'});
  });

  it('preserves a manual category when the history request completes late', () => {
    const fixture = TestBed.createComponent(AddExpenseComponent);
    fixture.detectChanges();
    const form: AddExpenseDialogComponent = fixture.debugElement.query(By.directive(AddExpenseDialogComponent)).componentInstance;
    const input: HTMLInputElement = fixture.nativeElement.querySelector('input[formControlName=description]');
    input.value = 'Biedronka';
    input.dispatchEvent(new Event('input'));
    const chosen = enumValueToCategory('HOME_OTHER');
    form.choose(chosen);
    TestBed.inject(HttpTestingController).expectOne('/api/v1/category-preferences').flush({
      automatic: true,
      entries: [{name: 'biedronka', rule: true, count: 0, choices: [{category: 'FOOD_GROCERIES', percent: 100}]}]
    });
    input.value = 'Biedronka 28.12';
    input.dispatchEvent(new Event('input'));
    expect(form.selectedCategory()).toBe(chosen);
    expect(form.suggestion()).toBeUndefined();
  });

  it('uses the account cache offline without applying a category automatically', () => {
    const service = TestBed.inject(CategoryPreferencesService);
    const http = TestBed.inject(HttpTestingController);
    const entries = [{name: 'kino', rule: true, count: 0, choices: [{category: 'ENTERTAINMENT_MOVIES', percent: 100}]}];
    service.update({name: 'kino', category: 'ENTERTAINMENT_MOVIES'}).subscribe();
    http.expectOne('/api/v1/category-preferences').flush({automatic: true, entries});
    const result = vi.fn();
    service.suggestions().subscribe(result);
    http.expectOne('/api/v1/category-preferences').error(new ProgressEvent('offline'));
    expect(result).toHaveBeenCalledWith({automatic: false, entries});
    http.verify();
  });

  it('falls back to the first available group if the previous group is gone', async () => {
    localStorage.setItem(key, '99');
    const fixture = TestBed.createComponent(AddExpenseComponent);
    const select = await TestbedHarnessEnvironment.loader(fixture).getHarness(MatSelectHarness);
    expect(await select.getValueText()).toBe('Dom');
  });
});
