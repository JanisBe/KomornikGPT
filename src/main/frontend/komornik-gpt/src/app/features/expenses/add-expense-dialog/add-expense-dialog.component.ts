import {compactLayout} from '../../../shared/ui/compact-layout';
import {ConfirmDeleteDialogComponent} from '../view-expenses-dialog/confirm-delete-dialog.component';
import {MatBottomSheet} from '@angular/material/bottom-sheet';
import {CategoryPickerComponent} from '../../../shared/ui/category-picker.component';
import {ChangeDetectionStrategy, Component, inject, input, OnInit, output, signal} from '@angular/core';
import {CommonModule} from '@angular/common';
import {FormBuilder, FormGroup, ReactiveFormsModule, Validators} from '@angular/forms';
import {MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef} from '@angular/material/dialog';
import {MatButtonModule} from '@angular/material/button';
import {MatFormFieldModule} from '@angular/material/form-field';
import {MatInputModule} from '@angular/material/input';
import {MatSelectModule} from '@angular/material/select';
import {MatDatepickerModule} from '@angular/material/datepicker';
import {DateAdapter, MatNativeDateModule} from '@angular/material/core';
import {MatIconModule} from '@angular/material/icon';
import {MatTooltipModule} from '@angular/material/tooltip';
import {Group} from '../../../core/models/group.model';
import {Currency} from '../../../core/models/currency.model';
import {CreateExpenseDto, Expense} from '../../../core/models/expense.model';
import {DATE_PROVIDERS} from '../../../core/config/date.config';
import {AuthService} from '../../../core/services/auth.service';
import {categoryToEnumValue, DEFAULT_CATEGORY, ExpenseCategory} from '../../../core/models/expense-category.model';
import {ExpenseService} from '../../../core/services/expense.service';
import {NotificationService} from '../../../core/services/notification.service';
import {expenseAmountInCents, splitAmountInCents} from './expense-amount';

@Component({
  selector: 'app-add-expense-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    MatDialogModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatDatepickerModule,
    MatNativeDateModule,
    MatIconModule,
    MatTooltipModule
  ],
  providers: [
    MatDatepickerModule,
    MatNativeDateModule,
    ...DATE_PROVIDERS
  ],
  template: `
    <div class="dialog-container">
      @if (dialogRef) {
        <div class="dialog-header">
          @if (this.isEditMode) {
            <h2 mat-dialog-title>Edytuj wydatek</h2>
          } @else {
            <h2 mat-dialog-title>Dodaj wydatek</h2>
          }
          <button mat-icon-button mat-dialog-close class="close-button" aria-label="Zamknij formularz">
            <mat-icon>close</mat-icon>
          </button>
        </div>
      }
      <form [formGroup]="expenseForm" (ngSubmit)="onSubmit()">
        <mat-dialog-content>
          @if (!dialogRef) {
            <mat-form-field appearance="outline" class="full-width">
              <mat-label>Grupa</mat-label>
              <mat-select [value]="group" (selectionChange)="changeGroup($event.value)" [disabled]="saving()">
                @for (option of groups(); track option.id) {
                  <mat-option [value]="option">{{ option.name }}</mat-option>
                }
              </mat-select>
              <mat-icon matSuffix>groups</mat-icon>
            </mat-form-field>
          }
          <div class="form-row category-name-row">
            <button type="button" class="category-selector" (click)="pickCategory()" aria-haspopup="dialog">
              <mat-icon>{{ selectedCategory().icon }}</mat-icon>
              <span>Kategoria · {{ selectedCategory().subCategory }}</span>
              <mat-icon>expand_more</mat-icon>
            </button>
            <div class="form-field flex-1">
              <mat-form-field appearance="outline" class="full-width">
                <mat-label>Nazwa wydatku</mat-label>
                <input matInput formControlName="description" required placeholder="Nazwa wydatku"/>
                <mat-icon matSuffix>description</mat-icon>
                @if (expenseForm.get('description')?.errors?.['required']) {
                  <mat-error>Nazwa wydatku jest wymagana</mat-error>
                }
              </mat-form-field>
            </div>
          </div>

          <div class="form-row">
            <div class="form-field amount-field">
              <mat-form-field appearance="outline" class="full-width">
                <mat-label>Kwota</mat-label>
                <input
                  (input)="onAmountInput($event); splitEqually()"
                  matInput
                  type="text"
                  #amountInput [attr.inputmode]="calculateMode() ? 'text' : 'decimal'"
                  formControlName="amount"
                  required
                  placeholder="100+10"
                />
                <button mat-icon-button matSuffix type="button" aria-label="Przełącz klawiaturę do działań"
                        [attr.aria-pressed]="calculateMode()"
                        (click)="calculateMode.set(!calculateMode()); amountInput.focus()">
                  <mat-icon>{{ calculateMode() ? 'dialpad' : 'calculate' }}</mat-icon>
                </button>
                @if (expenseForm.get('amount')?.errors?.['required']) {
                  <mat-error>Kwota jest wymagana</mat-error>
                }
                @if (expenseForm.get('amount')?.errors?.['amount']) {
                  <mat-error>Wpisz poprawną kwotę lub działanie z dodatnim wynikiem</mat-error>
                }
              </mat-form-field>
            </div>

            <div class="form-field currency-field">
              <mat-form-field appearance="outline" class="full-width">
                <mat-label>Waluta</mat-label>
                <mat-select formControlName="currency" required>
                  @for (currency of currencies; track currency) {
                    <mat-option [value]="currency">{{ currency }}</mat-option>
                  }
                </mat-select>
                <mat-icon matSuffix>currency_exchange</mat-icon>
                @if (expenseForm.get('currency')?.errors?.['required']) {
                  <mat-error>Waluta jest wymagana</mat-error>
                }
              </mat-form-field>
            </div>
          </div>

          <div class="form-row">
            <div class="form-field flex-1">
              <mat-form-field appearance="outline" class="full-width">
                <mat-label>Data wydatku</mat-label>
                <input matInput [matDatepicker]="picker" formControlName="date" required/>
                <mat-datepicker-toggle matSuffix [for]="picker"></mat-datepicker-toggle>
                <mat-datepicker #picker [touchUi]="compact()"></mat-datepicker>
                @if (expenseForm.get('date')?.errors?.['required']) {
                  <mat-error>Data jest wymagana</mat-error>
                }
              </mat-form-field>
            </div>

            <div class="form-field flex-1">
              <mat-form-field appearance="outline" class="full-width">
                <mat-label>Kto zapłacił</mat-label>
                <mat-select formControlName="payerId" required>
                  @for (member of group.members; track member.id) {
                    <mat-option [value]="member.id">{{ member.username }} ({{ member.name }})</mat-option>
                  }
                </mat-select>
                <mat-icon matSuffix>person</mat-icon>
                @if (expenseForm.get('payerId')?.errors?.['required']) {
                  <mat-error>Płatnik jest wymagany</mat-error>
                }
              </mat-form-field>
            </div>
          </div>
          <div class="form-field splits-section">
            <div class="splits-header">
              <h3>Rozdziel pomiędzy</h3>
              <button
                type="button"
                mat-stroked-button
                color="primary"
                (click)="splitEqually()"
                [disabled]="!expenseForm.get('amount')?.value || expenseForm.get('amount')?.invalid"
                matTooltip="Rozdziel po równo pomiędzy wszystkich"
              >
                <mat-icon>balance</mat-icon>
                Rozdziel po równo
              </button>
            </div>

            @if (totalSplitAmount > 0) {
              <div class="total-info">
                  <span [class.error]="!isSplitValid">
                    W sumie: {{ totalSplitAmount | number: '1.2-2':'pl' }}
                    @if (totalAmountCents !== null) {
                      z {{ totalAmountCents / 100 | number: '1.2-2':'pl' }}
                      ({{ getSplitPercentage() | number: '1.0-0' }}%)
                    }
                  </span>
              </div>
            }

            <div formGroupName="splits" class="splits-container">
              @for (member of group.members; track member.id) {
                <mat-form-field appearance="outline" class="full-width mb-2">
                  <mat-label>{{ member.name }} - udział</mat-label>
                  <input
                    matInput
                    type="text"
                    [formControlName]="member.id.toString()"
                    required
                    inputmode="decimal"
                    (input)="onAmountInput($event, member.id.toString()); updateTotalSplit()"
                    (focus)="onSplitFocus(member.id.toString())"
                    (blur)="onSplitBlur()"
                  />
                  <button type="button" mat-icon-button matSuffix
                          [attr.aria-label]="'Przypisz całą kwotę do ' + member.name"
                            (click)="assignFullAmountToMember(member.id)"
                          matTooltip="Przypisz całą kwotę do {{ member.name }}">
                    <mat-icon>person_outline</mat-icon>
                  </button>
                  @if (getSplitControl(member.id.toString())?.errors?.['required']) {
                    <mat-error>Kwota wymagana</mat-error>
                  }
                  @if (getSplitControl(member.id.toString())?.errors?.['amount']) {
                    <mat-error>Wpisz poprawny udział z maksymalnie dwoma miejscami po przecinku</mat-error>
                  }
                </mat-form-field>
              }
            </div>
          </div>
        </mat-dialog-content>

        <mat-dialog-actions>
          <div class="dialog-actions-container">
            <div class="left-actions">
              @if (this.isEditMode && this.data?.expense) {
                <button mat-raised-button
                        color="warn"
                        type="button"
                        aria-label="Usuń wydatek" (click)="deleteExpense()">
                  <mat-icon>delete</mat-icon>
                  <span class="delete-label">Usuń wydatek</span>
                </button>
              }
            </div>
            <div class="right-actions">
              <button mat-button type="button" (click)="cancel()" [disabled]="saving()">
                <mat-icon>close</mat-icon>
                Anuluj
              </button>
              <button mat-flat-button
                      color="primary"
                      type="submit"
                      [disabled]="saving() || !expenseForm.valid || !isSplitValid">
                <mat-icon>add_circle</mat-icon>
                @if (saving()) {
                  Zapisywanie…
                } @else if (this.isEditMode) {
                  Zapisz wydatek
                } @else {
                  Dodaj wydatek
                }
              </button>
            </div>
          </div>
        </mat-dialog-actions>
      </form>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: [`
    :host {
      display: flex;
      flex-direction: column;
      height: 100%;
      max-height: 90dvh;
      box-sizing: border-box;
      min-height: 0;
      padding-bottom: env(safe-area-inset-bottom, 0px);
    }

    :host(.page) {
      height: auto;
      max-height: none;
      padding: 0;
    }

    :host(.page) .dialog-container {
      height: auto;
      padding: 0;
    }

    .dialog-container {
      display: flex;
      flex-direction: column;
      height: 100%;
      min-height: 0;
      padding: 24px;
      box-sizing: border-box;
    }

    form {
      display: flex;
      flex-direction: column;
      flex: 1;
      overflow: hidden;
    }

    .form-field {
      margin-bottom: 4px;
    }

    .full-width {
      width: 100%;
    }

    form mat-dialog-content {
      flex: 1;
      overflow-y: auto;
      min-width: 0;
      max-height: none;
      padding: 8px;
      margin: 0 -8px;
    }

    form mat-dialog-actions {
      margin: 0;
      min-height: 52px;
      border-top: 1px solid var(--mat-sys-outline-variant);
      padding: 12px 0;
    }

    .dialog-actions-container {
      display: flex;
      justify-content: space-between;
      align-items: center;
      width: 100%;
    }

    .left-actions {
      display: flex;
      gap: 8px;
    }

    .right-actions {
      display: flex;
      gap: 8px;
    }

    .dialog-header {
      display: flex;
      align-items: center;
      justify-content: space-between;
      padding-bottom: 16px;
    }

    .close-button {
      margin-left: auto;
    }

    .category-selector {
      display: flex;
      align-items: center;
      gap: 10px;
      background: var(--mat-sys-secondary-container);
      color: var(--mat-sys-on-secondary-container);
      border: 0;
      border-radius: 16px;
      padding: 12px 16px;
      cursor: pointer;
      font: var(--mat-sys-label-large);
      text-align: left;
      min-height: 52px;
    }

    .category-selector mat-icon:last-child {
      margin-left: auto;
    }

    .form-row {
      display: flex;
      gap: 12px;
      align-items: flex-start;
    }

    .form-field {
      min-width: 0;
    }

    .category-name-row {
      display: grid;
      grid-template-columns: minmax(0, 1fr);
      gap: 20px;
    }

    .amount-field {
      flex: 2;
    }

    .currency-field {
      flex: 1;
    }

    .flex-1 {
      flex: 1;
    }

    .splits-section {
      margin: 24px 0;
      background-color: var(--mat-sys-surface-container-low);
      border-radius: 16px;
      padding: 24px;
    }

    .splits-header {
      display: flex;
      justify-content: space-between;
      align-items: center;
      margin-bottom: 16px;
      flex-wrap: wrap;
      gap: 8px;
    }

    .splits-container {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
      gap: 16px;
    }

    .total-info {
      margin: 16px 0;
      padding: 12px;
      background-color: var(--mat-sys-surface-container-high);
      border-radius: 16px;
      font-size: 14px;
    }

    .total-info .error {
      color: var(--mat-sys-error);
    }

    h2 {
      margin: 0;
      font-size: 20px;
      font-weight: 500;
    }

    h3 {
      margin: 0 0 16px 0;
      font-weight: 500;
    }

    .mb-2 {
      margin-bottom: 8px;
    }

    @media (max-width: 768px) {
      :host {
        max-height: 100dvh;
      }

      .dialog-container {
        padding: 12px 16px 0;
      }

      .dialog-header {
        padding-bottom: 4px;
      }

      .dialog-header h2 {
        padding: 0;
        font: var(--mat-sys-title-large);
      }

      .form-row:not(.category-name-row) {
        flex-wrap: wrap;
        gap: 0 12px;
      }

      .flex-1 {
        flex-basis: 100%;
      }

      .currency-field {
        min-width: 112px;
      }

      .currency-field mat-icon {
        display: none;
      }

      .splits-section {
        margin: 0;
        padding: 12px;
      }

      .splits-container {
        grid-template-columns: minmax(0, 1fr);
        gap: 0;
      }

      .right-actions {
        flex: 1;
      }

      .right-actions button[type=submit] {
        width: 100%;
        min-height: 48px;
      }

      .right-actions button[type=button] {
        display: none;
      }

      .dialog-actions-container {
        gap: 8px;
      }

      .left-actions button {
        min-width: 48px;
        padding: 0;
      }

      .left-actions mat-icon {
        margin: 0;
      }

      .delete-label {
        display: none;
      }
    }
  `]
})
export class AddExpenseDialogComponent implements OnInit {
  readonly groups = input<Group[]>([]);
  readonly saving = input(false);
  readonly submitted = output<CreateExpenseDto>();
  readonly cancelled = output<void>();
  readonly dialogRef = inject(MatDialogRef<AddExpenseDialogComponent>, {optional: true});
  readonly compact = compactLayout();
  private readonly fb = inject(FormBuilder);
  private readonly data = inject<{
    group: Group;
    expense?: Expense;
    isEdit?: boolean;
  }>(MAT_DIALOG_DATA, {optional: true});
  private readonly dateAdapter = inject(DateAdapter<Date>);
  private readonly authService = inject(AuthService);
  private readonly expenseService = inject(ExpenseService);
  private readonly notificationService = inject(NotificationService);
  expenseForm!: FormGroup;
  currencies = Object.values(Currency);
  totalSplitAmount = 0;
  isSplitValid = false;
  isEditMode = false;
  group!: Group;
  readonly calculateMode = signal(false);
  readonly selectedCategory = signal<ExpenseCategory>(DEFAULT_CATEGORY);
  private readonly dialog = inject(MatDialog);
  private readonly bottomSheet = inject(MatBottomSheet);
  lastEditedField: string | null = null;

  pickCategory(): void {
    this.bottomSheet.open<CategoryPickerComponent, ExpenseCategory, ExpenseCategory>(CategoryPickerComponent, {
      data: this.selectedCategory(),
      ariaLabel: 'Kategoria wydatku'
    }).afterDismissed().subscribe(category => {
      if (category) this.selectedCategory.set(category);
    });
  }

  ngOnInit() {
    this.isEditMode = !!this.data?.isEdit;
    this.dateAdapter.setLocale('pl');
    const groups = this.groups();
    const lastId = this.data ? null : this.expenseService.getLastExpenseGroupId();
    this.initForm();
    this.changeGroup(this.data?.group ?? groups.find(group => group.id === lastId) ?? groups[0]);

    if (this.isEditMode && this.data?.expense) {
      this.populateForm(this.data.expense, this.group.defaultCurrency);
    }
    this.expenseForm.get('amount')?.valueChanges.subscribe(() => this.updateTotalSplit());
  }

  cancel() {
    if (this.dialogRef) this.dialogRef.close();
    else this.cancelled.emit();
  }

  get totalAmountCents(): number | null {
    return expenseAmountInCents(this.expenseForm.get('amount')?.value);
  }

  updateTotalSplit() {
    const splits = this.expenseForm.get('splits')?.value;
    if (!splits) return;

    const shares = Object.values(splits).map(splitAmountInCents);
    const sum = shares.reduce<number>((total, share) => total + (share ?? 0), 0);
    this.totalSplitAmount = sum / 100;
    this.isSplitValid = shares.every(share => share !== null) && sum === this.totalAmountCents;
  }

  onSplitFocus(memberId: string) {
    this.lastEditedField = memberId;
  }

  onAmountInput(event: Event, controlName?: string): void {
    const input = event.target as HTMLInputElement;
    const disallowed = controlName ? /[^0-9.,]/g : /[^0-9.,+-]/g;
    const value = input.value.replace(disallowed, '');
    if (value !== input.value) {
      const cursor = input.value.slice(0, input.selectionStart ?? input.value.length).replace(disallowed, '').length;
      input.value = value;
      input.setSelectionRange(cursor, cursor);
    }

    const control = controlName ? this.getSplitControl(controlName) : this.expenseForm.get('amount');
    if (control?.value !== value) {
      control?.setValue(value, {emitModelToViewChange: false});
    }
  }

  onSplitBlur() {
    const total = this.totalAmountCents;
    if (total === null || this.isSplitValid || !this.lastEditedField) return;

    const editedShare = splitAmountInCents(this.getSplitControl(this.lastEditedField)?.value);
    const otherMembers = this.group.members.filter(member => member.id.toString() !== this.lastEditedField);
    if (editedShare === null || editedShare > total || otherMembers.length === 0) return;

    const remaining = total - editedShare;
    const confirmed = confirm(
      `Przypisana suma (${this.totalSplitAmount.toFixed(2)}) różni się od całkowitej kwoty (${(total / 100).toFixed(2)}).\n` +
      `Pozostała kwota do rozdzielenia: ${(remaining / 100).toFixed(2)}\n\n` +
      `Czy przypisać resztę po równo pomiędzy pozostałych ${otherMembers.length} użytkowników?`
    );

    if (confirmed) this.distributeAmount(remaining, otherMembers);
  }

  private distributeAmount(cents: number, members: Group['members']) {
    if (members.length === 0) return;

    const share = Math.round(cents / members.length);
    const firstShare = cents - share * (members.length - 1);
    const baseShare = Math.floor(cents / members.length);
    const remainder = cents % members.length;
    members.forEach((member, index) => {
      let memberShare = index === 0 ? firstShare : share;
      if (firstShare < 0) memberShare = baseShare + (index < remainder ? 1 : 0);
      this.getSplitControl(member.id.toString())?.setValue(memberShare / 100);
    });
    this.updateTotalSplit();
  }

  onSubmit() {
    if (this.saving()) return;
    const total = this.totalAmountCents;
    if (total !== null && this.expenseForm.valid && this.isSplitValid) {
      const formValue = this.expenseForm.value;
      const splits = Object.entries(formValue.splits).map(([userId, amountOwed]) => ({
        userId: Number.parseInt(userId),
        amountOwed: splitAmountInCents(amountOwed)! / 100
      }));

      const categoryEnumValue = categoryToEnumValue(this.selectedCategory());

      const expenseData = {
        description: formValue.description,
        amount: total / 100,
        currency: formValue.currency,
        date: formValue.date.toISOString(),
        payerId: Number.parseInt(formValue.payerId),
        groupId: this.group.id,
        splits,
        category: categoryEnumValue
      };

      if (this.dialogRef) this.dialogRef.close(expenseData);
      else this.submitted.emit(expenseData);
    }
  }

  getSplitControl(memberId: string) {
    return (this.expenseForm.get('splits') as FormGroup).get(memberId);
  }

  getSplitPercentage(): number {
    const total = this.totalAmountCents;
    return total === null ? 0 : Math.round(this.totalSplitAmount * 10000 / total);
  }

  splitEqually() {
    const total = this.totalAmountCents;
    if (total !== null) this.distributeAmount(total, this.group.members);
  }

  assignFullAmountToMember(memberId: number) {
    const total = this.totalAmountCents;
    if (total === null) return;

    this.group.members.forEach(member => {
      this.getSplitControl(member.id.toString())?.setValue(member.id === memberId ? total / 100 : 0);
    });
    this.updateTotalSplit();
  }

  deleteExpense(): void {
    if (!this.data?.expense) return;

    const expense = this.data?.expense;
    this.dialog.open(ConfirmDeleteDialogComponent, {
      data: expense,
      width: '400px'
    }).afterClosed().subscribe(confirmed => {
      if (confirmed !== true) return;
      this.expenseService.deleteExpense(expense.id).subscribe({
        next: () => {
          this.notificationService.showSuccess('Wydatek został usunięty');
          this.dialogRef?.close({deleted: true});
        },
        error: (error) => {
          console.error(error);
          this.notificationService.showError('Błąd podczas usuwania wydatku');
        }
      });
    });
  }

  changeGroup(group: Group) {
    this.group = group;
    this.lastEditedField = null;
    const available = group.currencies?.length ? group.currencies :
      group.defaultCurrency ? [group.defaultCurrency] : Object.values(Currency);
    const currency = group.defaultCurrency ?? available[0];
    this.currencies = [currency, ...available.filter(value => value !== currency)];
    const userId = this.authService.getLoggedUser()?.id;
    const payer = group.members.find(member => member.id === userId) ?? group.members[0];
    this.expenseForm.patchValue({currency, payerId: payer?.id ?? ''});

    const splitsGroup = this.fb.group({});
    this.group.members.forEach(member => {
      splitsGroup.addControl(
        member.id.toString(),
        this.fb.control('', [Validators.required, control => splitAmountInCents(control.value) === null ? {amount: true} : null])
      );
    });
    this.expenseForm.setControl('splits', splitsGroup);
    this.updateTotalSplit();
  }

  private populateForm(expense: Expense, defaultCurrency: Currency | undefined) {
    this.expenseForm.patchValue({
      description: expense.description,
      amount: expense.amount,
      currency: defaultCurrency,
      date: new Date(expense.date),
      payerId: expense.payer.id
    });

    const splitsGroup = this.expenseForm.get('splits') as FormGroup;
    expense.splits.forEach(split => {
      splitsGroup.get(split.user.id.toString())?.setValue(split.amountOwed);
    });

    if (expense.category) {
      this.selectedCategory.set(expense.category);
    }

    this.updateTotalSplit();
  }

  private initForm() {
    this.expenseForm = this.fb.group({
      description: ['', Validators.required],
      amount: ['', [Validators.required, control => expenseAmountInCents(control.value) === null ? {amount: true} : null]],
      currency: ['', Validators.required],
      date: [new Date(), Validators.required],
      payerId: ['', Validators.required],
      splits: this.fb.group({}),
      category: ['']
    });
  }

}
