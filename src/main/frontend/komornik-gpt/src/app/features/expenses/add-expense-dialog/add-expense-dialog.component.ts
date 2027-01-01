import {CategoryIconComponent} from '../../../shared/ui/category-icon.component';
import {CdkTextareaAutosize} from '@angular/cdk/text-field';
import {Router} from '@angular/router';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  input,
  OnInit,
  output,
  signal,
  viewChild
} from '@angular/core';
import {ConfirmDialogComponent} from '../../../shared/ui/confirm-dialog.component';
import {of, switchMap} from 'rxjs';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {ExpenseNotesComponent} from '../expense-notes.component';
import {Draft, ExpenseToolsService} from '../../../core/services/expense-tools.service';
import {
  categoryToEnumValue,
  DEFAULT_CATEGORY,
  enumValueToCategory,
  ExpenseCategory
} from '../../../core/models/expense-category.model';
import {
  CategoryHint,
  CategoryPreferencesService,
  CategorySettings,
  suggestCategory
} from '../../../core/services/category-preferences.service';
import {compactLayout} from '../../../shared/ui/compact-layout';
import {ConfirmDeleteDialogComponent} from '../view-expenses-dialog/confirm-delete-dialog.component';
import {MatBottomSheet} from '@angular/material/bottom-sheet';
import {CategoryPickerComponent} from '../../../shared/ui/category-picker.component';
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
import {ExpenseService} from '../../../core/services/expense.service';
import {NotificationService} from '../../../core/services/notification.service';
import {GroupStyleService} from '../../../core/services/group-style.service';
import {parseQuickExpense, previewQuickGroup} from './quick-expense';
import {expenseAmountInCents, splitAmountInCents} from './expense-amount';

@Component({
  selector: 'app-add-expense-dialog',
  standalone: true,
  imports: [
    CategoryIconComponent, ExpenseNotesComponent, CommonModule, CdkTextareaAutosize,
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
          @if (isEditMode) {
            <button type="button" mat-stroked-button (click)="duplicate()">
              <mat-icon>content_copy</mat-icon>
              Duplikuj wydatek
            </button>
          } @else if (draft(); as saved) {
            <div class="draft">
              <span>Szkic: {{ saved.description || 'Bez nazwy' }}</span>
              <button type="button" mat-button (click)="restoreDraft(saved)">Wznów</button>
              <button type="button" mat-button (click)="forgetDraft()">Odrzuć</button>
            </div>
          }
          @if (!isEditMode && !copied()) {
            <details class="quick-tools">
              <summary>Szybki wpis{{ quickText().trim() ? ' — uzupełnij lub wyczyść' : '' }}</summary>
            <div class="quick-entry">
              <mat-form-field appearance="outline" subscriptSizing="dynamic">
                <mat-label>Szybki wpis</mat-label>
                <mat-icon matPrefix>bolt</mat-icon>
                <textarea matInput #quick maxlength="300" autocomplete="off" enterkeyhint="done"
                          cdkTextareaAutosize cdkAutosizeMinRows="1" cdkAutosizeMaxRows="4"
                          [value]="quickText()" [disabled]="busy()" aria-describedby="quick-feedback"
                          (input)="quickText.set(quick.value); quickError.set(''); quickSummary.set('')"
                          (keydown.enter)="applyQuickEntry($event)"></textarea>
                @if (quickText()) {
                  <button type="button" mat-icon-button matSuffix aria-label="Wyczyść szybki wpis"
                          (click)="quickText.set(''); quickError.set(''); quick.focus()">
                    <mat-icon>close</mat-icon>
                  </button>
                }
              </mat-form-field>
              <button type="button" mat-stroked-button [disabled]="busy() || !quickText().trim()"
                      (click)="applyQuickEntry()">
                Uzupełnij
              </button>
            </div>
            @if (quickError()) {
              <p id="quick-feedback" role="alert">{{ quickError() }}</p>
            } @else if (quickSummary()) {
              <p id="quick-feedback" class="quick-hint" role="status">{{ quickSummary() }}</p>
            } @else {
              <p id="quick-feedback" class="quick-hint">
                @if (quickTarget(); as target) {
                  Wydatek trafi do grupy „{{ target.name }}”.
                  @if (!quickText()) { Np. „Biedronka 100”. }
                } @else {
                  Wpisz nazwę grupy przed wydatkiem lub wybierz grupę poniżej.
                }
                Enter uzupełni formularz.
              </p>
            }
            </details>
          }
          @if (copied()) {
            <p role="status">Kopia wydatku z dzisiejszą datą. Sprawdź kwotę i podział.</p>
          }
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
                  placeholder="np. 100 + 10"
                />
                @let keyboardHint = calculateMode() ? 'Włącz klawiaturę numeryczną' : 'Włącz klawiaturę tekstową do działań';
                <button mat-icon-button matSuffix class="keyboard-toggle" type="button"
                        [attr.aria-label]="keyboardHint" [matTooltip]="keyboardHint"
                        (click)="calculateMode.set(!calculateMode()); amountInput.focus()">
                  <mat-icon>{{ calculateMode() ? 'dialpad' : 'calculate' }}</mat-icon>
                </button>
                @if (totalAmountCents !== null && expression()) {
                  <mat-hint>Wynik: {{ totalAmountCents / 100 | number:'1.2-2':'pl' }}</mat-hint>
                }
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
                <select matNativeControl formControlName="currency" required>
                  @for (currency of currencies; track currency) {
                    <option [value]="currency">{{ currency }}</option>
                  }
                </select>
                @if (expenseForm.get('currency')?.errors?.['required']) {
                  <mat-error>Waluta jest wymagana</mat-error>
                }
              </mat-form-field>
            </div>
          </div>
            <div class="form-field flex-1">
              <mat-form-field appearance="outline" class="full-width">
                <mat-label>Nazwa wydatku</mat-label>
                <input matInput formControlName="description" (input)="suggest($any($event.target).value)" required
                       placeholder="Nazwa wydatku"/>
                <mat-icon matSuffix>description</mat-icon>
                @if (expenseForm.get('description')?.errors?.['required']) {
                  <mat-error>Nazwa wydatku jest wymagana</mat-error>
                }
              </mat-form-field>
            </div>
          @if (suggestion(); as hint) {
            <div class="suggestions" role="status">
              <span>{{ hint.automatic ? 'Wybrano automatycznie · ' : '' }}{{ hint.source }}</span>
              @if (hint.automatic) {
                <button mat-button type="button" (click)="choose(defaultCategory)">Cofnij</button>
              } @else {
                @for (option of hint.categories; track option) {
                  <button mat-stroked-button type="button" (click)="choose(option)">
                    <app-category-icon class="inline" [category]="option"/>
                    {{ option.subCategory === 'Inne' ? option.mainCategory + ' · Inne' : option.subCategory }}
                  </button>
                }
              }
            </div>
          }
          @if (!dialogRef) {
            <mat-form-field appearance="outline" class="full-width">
              <mat-label>Grupa</mat-label>
              <mat-select [value]="quickText().trim() ? quickTarget() : group"
                          (selectionChange)="selectGroup($event.value)" [disabled]="busy()">
                @for (option of quickText().trim() ? activeGroups() : groups(); track option.id) {
                  <mat-option [value]="option">{{ option.name }}</mat-option>
                }
              </mat-select>
              <mat-icon matSuffix>groups</mat-icon>
            </mat-form-field>
          }
            <button type="button" class="category-selector" (click)="pickCategory()" aria-haspopup="dialog">
              <app-category-icon [category]="selectedCategory()"/>
              <span>Kategoria: {{ selectedCategory().subCategory }}</span>
              <mat-icon>expand_more</mat-icon>
            </button>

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
          <details class="form-field splits-section">
            <summary>Podział wydatku ({{ group.members.length }} os.)
              @if (equalShare; as amount) {
                <strong>Po {{ amount | number:'1.2-2':'pl' }} {{ expenseForm.value.currency }}</strong>
              } @else if (totalAmountCents && !isSplitValid) {
                <strong role="alert">Sprawdź udziały</strong>
              }
            </summary>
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
              <div class="total-info" aria-live="polite">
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
          </details>
          @if (isMember) {
            <app-expense-notes (modified)="storeDraft()" [expenseId]="isEditMode ? editedId : undefined"/>
          }
          @if (!isEditMode) {
            <div class="draft">
              <button mat-button type="button" [disabled]="busy()" (click)="storeDraft(true)">
                <mat-icon>save</mat-icon>
                Zapisz szkic
              </button>
              <button mat-stroked-button type="button"
                      [disabled]="busy() || !!quickText().trim() || !expenseForm.valid || !isSplitValid"
                      (click)="onSubmit(true)">Zapisz i dodaj kolejny
              </button>
            </div>
            @if (draftStored()) {
              <small role="status">Szkic zapisany na tym urządzeniu bez pliku.</small>
            }
          }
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
              <button mat-button type="button" (click)="cancel()" [disabled]="busy()">
                <mat-icon>close</mat-icon>
                Anuluj
              </button>
              <button mat-flat-button
                      color="primary"
                      type="submit"
                      [disabled]="busy() || !!quickText().trim() || !expenseForm.valid || !isSplitValid">
                <mat-icon>add_circle</mat-icon>
                @if (busy()) {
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
    summary {
      cursor: pointer;
      padding: 12px 0;
      color: var(--mat-sys-primary);
      font-weight: 650;
    }
    summary strong { margin-inline-start: 8px; }
    .quick-tools { margin-bottom: 8px; }
    .category-selector { width: 100%; margin-bottom: 16px; }
    .currency-field select { font-weight: 700; }
    :host([data-page]) form mat-dialog-content { padding-bottom: 24px; }
    :host([data-page]) .dialog-container, :host([data-page]) form {
      overflow: visible;
      height: auto;
      padding: 0;
    }
    :host([data-page]) form mat-dialog-content { overflow: visible; flex: auto; }
    :host([data-page]) form mat-dialog-actions {
      position: sticky;
      bottom: -10px;
      z-index: 3;
      background: var(--mat-sys-surface);
    }
    .draft {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      align-items: center;
      justify-content: space-between;
      background: var(--mat-sys-surface-container-low);
      padding: 12px;
      border-radius: var(--app-radius-small);
      overflow-wrap: anywhere;
      margin-block: 12px;
    }

    .draft button {
      height: auto;
      min-height: 44px;
    }

    small {
      color: var(--mat-sys-on-surface-variant);
    }

    :host {
      display: flex;
      flex-direction: column;
      height: 100%;
      max-height: 90dvh;
      box-sizing: border-box;
      min-height: 0;
      padding-bottom: env(safe-area-inset-bottom, 0px);
    }

    :host([data-page]) {
      height: auto;
      max-height: none;
      padding: 0;
    }

    :host([data-page]) .dialog-container {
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

    .suggestions {
      display: flex;
      gap: 6px 10px;
      flex-wrap: wrap;
      align-items: center;
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-body-small);
      overflow-wrap: anywhere;
      margin-bottom: 12px;
    }

    .suggestions button {
      max-width: 100%;
      height: auto;
      min-height: 36px;
      padding-block: 6px;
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

    .quick-entry {
      display: flex;
      gap: 8px;
      align-items: center;
      flex-wrap: wrap;
    }

    .quick-entry mat-form-field {
      min-width: 0;
      flex: 1 1 180px;
    }

    @media (max-width: 520px) {
      .quick-entry {
        display: grid;
        grid-template-columns: minmax(0, 1fr) auto;
      }

      .quick-entry:has([matSuffix]) {
        grid-template-columns: minmax(0, 1fr);
        justify-items: end;
      }

      .quick-entry mat-form-field {
        width: 100%;
      }
    }

    .quick-hint {
      margin: 6px 0 20px;
      font: var(--mat-sys-body-small);
      color: var(--mat-sys-on-surface-variant);
      overflow-wrap: anywhere;
    }

    .category-name-row {
      display: grid;
      grid-template-columns: minmax(0, 1fr);
      gap: 20px;
    }

    @media (width > 768px) {
      .amount-field .keyboard-toggle {
        display: none;
      }
    }

    .amount-field input {
      font-variant-numeric: tabular-nums;

      &::placeholder {
        color: var(--mat-sys-on-surface-variant);
        font-style: italic;
      }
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
      grid-template-columns: repeat(auto-fit, minmax(min(100%, 200px), 1fr));
      gap: 16px;
    }

    .total-info {
      margin: 16px 0;
      padding: 12px;
      color: var(--mat-sys-on-surface);
      font-variant-numeric: tabular-nums;
      border-top: 1px solid var(--mat-sys-outline-variant);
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
  readonly editedId = this.data?.expense?.id;
  readonly draft = signal<Draft | null>(null);
  readonly copied = signal(false);
  readonly quickText = signal('');
  readonly quickError = signal('');
  readonly quickSummary = signal('');
  readonly draftStored = signal(false);
  readonly suggestion = signal<CategoryHint | undefined>(undefined);
  readonly defaultCategory = DEFAULT_CATEGORY;
  private readonly preferences = inject(CategoryPreferencesService);
  private settings?: CategorySettings;
  private fetching = false;
  private manualCategory = false;
  private readonly tools = inject(ExpenseToolsService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly notes = viewChild(ExpenseNotesComponent);
  private readonly processing = signal(false);
  private switching = false;

  busy() {
    return this.processing() || this.saving();
  }

  expression() {
    return /[+-]/.test(String(this.expenseForm.value.amount));
  }

  duplicate() {
    if (!this.data?.expense) return;
    this.tools.duplicate(this.data.expense, this.group.id);
    this.dialogRef?.close();
    void this.router.navigate(['/add-expense']);
  }

  private readonly styles = inject(GroupStyleService);
  readonly activeGroups = computed(() => this.styles.ordered(this.groups()));
  private readonly selectedGroup = signal<Group | null>(null);
  private readonly quickDefault = computed(() => {
    if (this.dialogRef) return this.group;
    return this.activeGroups().find(g => g.id === this.selectedGroup()?.id) ?? this.styles.quickDefault(this.groups());
  });
  readonly quickTarget = computed(() => this.dialogRef ? this.group :
    previewQuickGroup(this.quickText(), this.activeGroups(), this.quickDefault()));

  selectGroup(group: Group) {
    this.selectedGroup.set(group);
    this.quickError.set('');
    if (group.id !== this.group.id) this.changeGroup(group);
  }

  applyQuickEntry(event?: Event) {
    event?.preventDefault();
    if (this.busy() || !this.quickText().trim()) return;
    const groups = this.dialogRef ? [this.group] : this.activeGroups();
    const user = this.authService.getLoggedUser();
    if (!user) {
      this.quickError.set('Zaloguj się ponownie, aby dodać wydatek.');
      return;
    }
    const result = parseQuickExpense(this.quickText(), groups, this.quickDefault(), user.id);
    if ('error' in result) {
      this.quickError.set(result.error);
      return;
    }
    const {group, description, cents, date, currency, payerId, participants} = result;
    if (group.id !== this.group.id && this.notes()?.value()) {
      this.quickError.set('Przed zmianą grupy usuń komentarz lub odłącz plik.');
      return;
    }
    if (group.id !== this.group.id) this.changeGroup(group);
    this.switching = true;
    this.selectedGroup.set(group);
    this.lastEditedField = null;
    const splits = Object.fromEntries(group.members.map(m => [m.id, '0']));
    this.expenseForm.patchValue({description, amount: String(cents / 100), currency, date, payerId, splits});
    this.distributeAmount(cents, participants);
    this.switching = false;
    this.suggest(description);
    this.storeDraft();
    this.quickError.set('');
    this.quickText.set('');
    const payer = group.members.find(m => m.id === payerId)!;
    const amount = (cents / 100).toLocaleString('pl-PL', {minimumFractionDigits: 2});
    const shares = participants.length === group.members.length ? 'cała grupa' :
      participants.map(m => m.name || m.username).join(', ');
    this.quickSummary.set(`${group.name} · ${amount} ${currency} · ${date.toLocaleDateString('pl-PL')} · Płaci ${payer.name || payer.username} · Podział: ${shares}`);
  }

  suggest(name: string) {
    if (this.manualCategory || this.busy()) return;
    if (!this.settings && !this.fetching && name.trim().length >= 2) {
      this.fetching = true;
      this.preferences.suggestions().pipe(takeUntilDestroyed(this.destroyRef)).subscribe(settings => {
        this.settings = settings;
        this.fetching = false;
        this.suggest(this.expenseForm.value.description ?? '');
      });
    }
    const hint = suggestCategory(name, this.settings ?? {entries: [], automatic: false});
    const preserve = this.isEditMode || this.copied();
    if (!preserve) this.selectedCategory.set(hint?.automatic ? hint.categories[0] : DEFAULT_CATEGORY);
    if (hint && preserve) {
      hint.automatic = false;
      hint.categories = hint.categories.filter(c => categoryToEnumValue(c) !== categoryToEnumValue(this.selectedCategory()));
    }
    this.suggestion.set(hint?.categories.length ? hint : undefined);
    this.storeDraft();
  }

  choose(category: ExpenseCategory) {
    this.manualCategory = true;
    this.selectedCategory.set(category);
    this.suggestion.set(undefined);
    this.storeDraft();
  }

  storeDraft(explicit = false) {
    if (this.isEditMode || this.switching || !this.group || this.draft() && !explicit) return;
    const value = this.expenseForm.getRawValue();
    if (!explicit && !value.description && !value.amount && !this.notes()?.body()) return;
    const saved = this.tools.saveDraft({
      ...value, groupId: this.group.id, category: categoryToEnumValue(this.selectedCategory()),
      comment: this.notes()?.body() ?? ''
    });
    this.draftStored.set(saved);
    if (explicit && saved) this.draft.set(null);
    if (explicit && !saved) this.notificationService.showError('Nie można zapisać szkicu w tej przeglądarce.');
  }

  forgetDraft() {
    this.tools.clearDraft(this.group.id);
    this.draft.set(null);
    this.draftStored.set(false);
  }

  isMember = false;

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
      if (category) this.choose(category);
    });
  }

  ngOnInit() {
    this.isEditMode = !!this.data?.isEdit;
    this.dateAdapter.setLocale('pl');
    const groups = this.groups();
    const copy = this.data ? undefined : this.tools.takeCopy();
    const lastId = copy?.groupId ?? this.tools.draftGroup() ?? this.expenseService.getLastExpenseGroupId();
    this.initForm();
    this.changeGroup(this.data?.group ?? groups.find(group => group.id === lastId) ?? groups[0]);

    if (this.isEditMode && this.data?.expense) {
      this.populateForm(this.data.expense, this.data.expense.currency);
    } else if (copy?.groupId === this.group.id) {
      this.populateForm({...copy.expense, date: new Date()}, copy.expense.currency);
      this.copied.set(true);
    }
    this.expenseForm.valueChanges.subscribe(() => {
      this.quickSummary.set('');
      this.storeDraft();
    });
    this.expenseForm.get('amount')?.valueChanges.subscribe(() => this.updateTotalSplit());
  }

  cancel() {
    if (this.dialogRef) this.dialogRef.close();
    else this.cancelled.emit();
  }

  get equalShare(): number | null {
    if (!this.isSplitValid || !this.group.members.length) return null;
    const shares = Object.values(this.expenseForm.value.splits ?? {}).map(splitAmountInCents);
    const first = shares[0];
    return first && shares.every(s => s === first) ? first / 100 : null;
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
    this.lastEditedField = null;
    ConfirmDialogComponent.ask(this.dialog, {
      title: 'Rozdziel pozostałą kwotę',
      message: `Do podziału zostało ${(remaining / 100).toFixed(2)} ${this.expenseForm.value.currency}. Rozdzielić tę kwotę po równo między pozostałe osoby?`,
      action: 'Rozdziel'
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe(confirmed => {
      if (confirmed) this.distributeAmount(remaining, otherMembers);
    });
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

  onSubmit(another = false) {
    if (this.quickText().trim()) {
      this.applyQuickEntry();
      return;
    }
    if (this.busy()) return;
    const total = this.totalAmountCents;
    if (total !== null && this.expenseForm.valid && this.isSplitValid) {
      const formValue = this.expenseForm.value;
      const splits = Object.entries(formValue.splits).map(([userId, amountOwed]) => ({
        userId: Number.parseInt(userId),
        amountOwed: splitAmountInCents(amountOwed)! / 100
      }));

      const categoryEnumValue = categoryToEnumValue(this.selectedCategory());

      const expenseData: CreateExpenseDto = {
        description: formValue.description,
        amount: total / 100,
        currency: formValue.currency,
        date: new Date(formValue.date.getTime() - formValue.date.getTimezoneOffset() * 60000).toISOString().slice(0, -1),
        payerId: Number.parseInt(formValue.payerId),
        groupId: this.group.id,
        splits,
        category: categoryEnumValue
      };

      if (this.isEditMode) {
        this.dialogRef?.close(expenseData);
        return;
      }
      const note = this.notes()?.value();
      if (note) expenseData.note = note;
      this.processing.set(true);
      this.tools.similar(expenseData).pipe(
        switchMap(similar => similar ? ConfirmDialogComponent.ask(this.dialog, {
          title: 'Możliwy duplikat',
          message: 'W tej grupie jest już wydatek z taką samą nazwą, datą, kwotą, walutą i płatnikiem.',
          action: 'Dodaj mimo to'
        }) : of(true)),
        takeUntilDestroyed(this.destroyRef)
      ).subscribe({
        next: confirmed => {
          this.processing.set(false);
          if (!confirmed) return;
          if (another) this.saveAndContinue(expenseData);
          else if (this.dialogRef) this.dialogRef.close(expenseData);
          else this.submitted.emit(expenseData);
        },
        error: () => {
          this.processing.set(false);
          this.notificationService.showError('Nie udało się sprawdzić duplikatów. Spróbuj ponownie.');
        }
      });
    }
  }

  restoreDraft(draft: Draft) {
    this.switching = true;
    const validPayer = this.group.members.some(m => m.id === draft.payerId);
    this.expenseForm.patchValue({
      description: draft.description, amount: draft.amount, date: draft.date ? new Date(draft.date) : null,
      currency: this.currencies.includes(draft.currency as Currency) ? draft.currency : this.group.defaultCurrency,
      payerId: validPayer ? draft.payerId : '', splits: draft.splits
    });
    this.manualCategory = true;
    this.suggestion.set(undefined);
    this.selectedCategory.set(enumValueToCategory(draft.category));
    this.notes()?.reset();
    this.notes()?.body.set(draft.comment);
    this.draft.set(null);
    this.switching = false;
    this.updateTotalSplit();
  }

  changeGroup(group: Group) {
    if (this.group && this.group.id !== group.id && this.notes()?.value()) {
      this.notes()?.reset();
      this.notificationService.showInfo('Komentarz i plik nie zostały przeniesione do innej grupy.');
    }
    this.switching = true;
    this.group = group;
    this.draft.set(this.isEditMode ? null : this.tools.draft(group.id));
    this.draftStored.set(false);
    this.lastEditedField = null;
    const available = group.currencies?.length ? group.currencies :
      group.defaultCurrency ? [group.defaultCurrency] : Object.values(Currency);
    const currency = group.defaultCurrency ?? available[0];
    this.currencies = [currency, ...available.filter(value => value !== currency)];
    const userId = this.authService.getLoggedUser()?.id;
    const member = group.members.find(member => member.id === userId);
    this.isMember = !!member;
    const payer = member ?? group.members[0];
    this.expenseForm.patchValue({currency, payerId: payer?.id ?? ''});

    const splitsGroup = this.fb.group({});
    this.group.members.forEach(member => {
      splitsGroup.addControl(
        member.id.toString(),
        this.fb.control('', [Validators.required, control => splitAmountInCents(control.value) === null ? {amount: true} : null])
      );
    });
    this.expenseForm.setControl('splits', splitsGroup);
    this.switching = false;
    this.updateTotalSplit();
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
          this.dialogRef?.close({deleted: true});
        },
        error: (error) => {
          console.error(error);
          this.notificationService.showError('Błąd podczas usuwania wydatku');
        }
      });
    });
  }

  private saveAndContinue(expense: CreateExpenseDto) {
    this.processing.set(true);
    this.expenseService.createExpense(expense).subscribe({
      next: () => {
        this.processing.set(false);
        this.expenseService.addedAnother.next();
        this.notificationService.showSuccess('Dodano wydatek. Możesz wprowadzić kolejny.');
        this.switching = true;
        this.notes()?.reset();
        this.expenseForm.reset({date: new Date()});
        this.selectedCategory.set(DEFAULT_CATEGORY);
        this.suggestion.set(undefined);
        this.manualCategory = false;
        this.settings = undefined;
        this.copied.set(false);
        this.changeGroup(this.group);
      },
      error: () => {
        this.processing.set(false);
        this.notificationService.showError('Nie udało się zapisać wydatku.');
      }
    });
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
