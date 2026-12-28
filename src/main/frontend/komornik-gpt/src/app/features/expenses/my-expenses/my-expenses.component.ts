import {ExpenseFiltersComponent} from '../../../shared/ui/expense-filters.component';
import {AmountDisplayComponent} from '../../../shared/ui/amount-display.component';
import {compactLayout} from '../../../shared/ui/compact-layout';
import {EmptyStateComponent} from '../../../shared/ui/empty-state.component';
import {PageHeaderComponent} from '../../../shared/ui/page-header.component';
import {responsiveDialog} from '../../../shared/ui/responsive-dialog';
import {ExpenseCardComponent} from '../../../shared/ui/expense-card.component';
import {ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {CommonModule} from '@angular/common';
import {MatTableModule} from '@angular/material/table';
import {MatButtonModule, MatIconButton} from '@angular/material/button';
import {ExpenseService} from '../../../core/services/expense.service';
import {AuthService} from '../../../core/services/auth.service';
import {Expense} from '../../../core/models/expense.model';
import {Group, GroupExpenses} from '../../../core/models/group.model';
import {RouterLink} from '@angular/router';
import {ConfirmDeleteDialogComponent} from '../view-expenses-dialog/confirm-delete-dialog.component';
import {AddExpenseDialogComponent} from '../add-expense-dialog/add-expense-dialog.component';
import {MatDialog} from '@angular/material/dialog';
import {NotificationService} from '../../../core/services/notification.service';
import {MatIconModule} from '@angular/material/icon';
import {MatTooltipModule} from '@angular/material/tooltip';
import {MatDividerModule} from '@angular/material/divider';
import {Subscription} from 'rxjs';
import * as XLSX from 'xlsx';
import {Currency, CurrencyDetails} from '../../../core/models/currency.model';

@Component({
  selector: 'app-my-expenses',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ExpenseFiltersComponent, AmountDisplayComponent, EmptyStateComponent, PageHeaderComponent, ExpenseCardComponent, CommonModule, MatTableModule, RouterLink, MatIconModule, MatIconButton, MatTooltipModule, MatDividerModule, MatButtonModule],
  styles: [`
    :host {
      display: block;
      max-width: var(--app-max-width);
      margin: auto;
    }

    .green-icon {
      color: var(--app-success);
    }

    .paid-icon {
      font-size: 16px;
      height: 16px;
      width: 16px;
    }

    .expense-group-divider {
      margin-top: 20px;
      margin-bottom: 10px;
    }

    .cell {
      display: flex;
      align-items: center;
      flex-direction: row;
      gap: 5px;
    }

    .sticky-header {
      position: sticky;
      top: 0;
      background-color: var(--mat-sys-surface-container-lowest);
      border-radius: var(--app-radius-medium) var(--app-radius-medium) 0 0;
      margin-bottom: 0;
      z-index: 1;
      padding: 5px;
      font-size: 20px;
      font-weight: bold;
    }

    .group-link {
      text-decoration: none;
      color: inherit;
      display: block;
      box-sizing: border-box;
      padding: 12px;
      overflow-wrap: anywhere;
    }

    .filtered-expense {
      background: var(--mat-sys-surface-container-lowest);
      border: 1px solid var(--mat-sys-outline-variant);
      border-radius: var(--app-radius-medium);
      overflow: hidden;
      margin-bottom: 12px;
    }

    .filtered-expense .group-link {
      color: var(--mat-sys-primary);
      font: var(--mat-sys-title-small);
      background: var(--mat-sys-surface-container-low);
      border-bottom: 1px solid var(--mat-sys-outline-variant);
    }

    .group-link:is(:hover, :focus-visible) {
      background: var(--app-row-hover);
      color: var(--mat-sys-primary);
    }

    .expense-table {
      width: 100%;
      table-layout: fixed;
    }

    .expense-table .mat-column-description {
      flex: 1;
      min-width: 150px;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }

    .expense-table .mat-column-category {
      width: 120px;
    }

    .category-cell {
      display: flex;
      align-items: center;
      gap: 8px;
    }

    .category-name {
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
      max-width: 80px;
    }

    .expense-table .mat-column-amount {
      width: 140px;
      text-align: right;
      font-weight: 750;
      font-variant-numeric: tabular-nums;
    }

    .expense-table .mat-column-date {
      width: 120px;
    }

    .expense-table .mat-column-paid {
      width: 80px;
      text-align: center;
    }

    .expense-table .mat-column-actions {
      width: 128px;
      text-align: center;
    }

    @media (max-width: 768px) {
      app-page-header button {
        width: 100%;
      }

      .sticky-header {
        margin: 0;
        padding: 0;
        border-radius: 16px 16px 0 0;
        font: var(--mat-sys-title-medium);
      }

      .mobile-list {
        border-radius: 0 0 16px 16px;
      }
    }
  `],
  template: `
    @if (loadError()) {
      <p role="alert">Nie udało się załadować wydatków.</p>
      <button mat-stroked-button (click)="loadExpenses()">Spróbuj ponownie</button>
    }
    @if (expensesByGroupKeys().length > 0) {
      <app-page-header heading="Moje wydatki">
        <button mat-stroked-button (click)="exportToExcel()"
                [disabled]="expensesByGroupKeys().length === 0"
                matTooltip="Eksportuj wszystkie wydatki do Excel (.xlsx)">
          <mat-icon>table_chart</mat-icon>
          Eksportuj do Excela
        </button>
      </app-page-header>
      <app-expense-filters #filters [items]="allExpenses()" [byGroup]="true"/>
      @if (filters.active()) {
        @for (section of filters.sections(); track $index) {
          <h2>{{ section.label }}</h2>
          @for (expense of section.expenses; track expense.id) {
            <div class="filtered-expense">
              <a class="group-link" [routerLink]="['/groups', expense.group.id]">{{ expense.group.name }}</a>
              <app-expense-card [expense]="expense" [showDate]="true" [deletable]="true"
                                (edit)="editExpense(expense, expense.group)" (remove)="deleteExpense(expense)"/>
            </div>
          }
        }
      } @else {
      @for (group of expensesByGroupKeys(); track group.id) {
        <h2 class="sticky-header"><a [routerLink]="['/groups', group.id]" class="group-link">
          {{ group.name }}
        </a></h2>
        @if (compact()) {
          <div class="mobile-list">
            @for (expense of expensesByGroup().get(group); track expense.id) {
              <app-expense-card [expense]="expense" [showDate]="true" [deletable]="true"
                                (edit)="editExpense(expense, group)" (remove)="deleteExpense(expense)"/>
            }
          </div>
        } @else {
          <table mat-table [dataSource]="expensesByGroup().get(group) ?? []" class="expense-table">
            <ng-container matColumnDef="description">
              <th mat-header-cell *matHeaderCellDef> Opis</th>
              <td mat-cell *matCellDef="let expense">
                <span class="cell">
                {{ expense.description }}
                  @if (expense.isPaid) {
                    <mat-icon matTooltip="Uregulowane" class="paid-icon green-icon">check_circle</mat-icon>
                  } @else {
                    <mat-icon matTooltip="Nieuregulowane" color="warn" class="paid-icon">cancel</mat-icon>
                  }
                  </span>
              </td>
            </ng-container>
            <ng-container matColumnDef="category">
              <th mat-header-cell *matHeaderCellDef>Kategoria</th>
              <td mat-cell *matCellDef="let expense">
                @if (expense.category) {
                  <span class="cell category-cell">
          <mat-icon [matTooltip]="expense.category.mainCategory + ' - ' + expense.category.subCategory">
            {{ expense.category.icon }}
          </mat-icon>
          <span class="category-name">{{ expense.category.subCategory }}</span>
        </span>
                } @else {
                  <span class="cell category-cell">
          <mat-icon matTooltip="Bez kategorii">category</mat-icon>
          <span class="category-name">Ogólne</span>
        </span>
                }
              </td>
            </ng-container>
            <ng-container matColumnDef="amount">
              <th mat-header-cell *matHeaderCellDef> Kwota</th>
              <td mat-cell *matCellDef="let expense">
                <app-amount-display [value]="expense.amount" [currency]="expense.currency"/>
              </td>
            </ng-container>
            <ng-container matColumnDef="date">
              <th mat-header-cell *matHeaderCellDef> Data</th>
              <td mat-cell *matCellDef="let expense">
                <span matTooltip="{{ expense.date | date:'medium':'':'pl' }}">
                {{ expense.date | date:'shortDate':'':'pl' }}
                </span>
              </td>
            </ng-container>
            <ng-container matColumnDef="actions">
              <th mat-header-cell *matHeaderCellDef> Akcje</th>
              <td mat-cell *matCellDef="let expense">
                <button mat-icon-button color="primary"
                        (click)="editExpense(expense, group)"
                        aria-label="Edytuj wydatek" matTooltip="Edytuj wydatek">
                  <mat-icon>edit</mat-icon>
                </button>
                <button mat-icon-button color="warn"
                        (click)="deleteExpense(expense)"
                        aria-label="Skasuj wydatek" matTooltip="Skasuj wydatek">
                  <mat-icon>delete</mat-icon>
                </button>
              </td>
            </ng-container>

            <tr mat-header-row *matHeaderRowDef="columns"></tr>
            <tr mat-row *matRowDef="let row; columns: columns;"></tr>
          </table>
        }

        <mat-divider class="expense-group-divider"/>
      }
      }
    } @else if (isLoading()) {
      <p role="status">Ładowanie wydatków…</p>
    } @else if (!loadError()) {
      <app-empty-state icon="receipt_long" heading="Nie masz jeszcze wydatków"/>
    }
  `
})
export class MyExpensesComponent implements OnInit {
  readonly compact = compactLayout();
  currentUserId = 0;
  readonly allExpenses = signal<Expense[]>([]);
  expensesByGroup = signal<Map<Group, Expense[]>>(new Map());
  expensesByGroupKeys = signal<Group[]>([]);
  columns = ['description', 'category', 'amount', 'date', 'actions'];
  readonly isLoading = signal(true);
  readonly loadError = signal(false);
  private readonly destroyRef = inject(DestroyRef);
  private pendingLoad?: Subscription;
  private readonly expenseService = inject(ExpenseService);
  private readonly authService = inject(AuthService);
  private readonly notificationService = inject(NotificationService);
  private readonly dialog = inject(MatDialog);


  ngOnInit(): void {
    this.loadExpenses();
  }

  deleteExpense(expense: Expense) {
    const dialogRef = this.dialog.open(ConfirmDeleteDialogComponent, {
      data: expense,
      width: '400px'
    });

    dialogRef.afterClosed().subscribe(result => {
      if (result) {
        this.expenseService.deleteExpense(expense.id).subscribe({
          next: () => {
            this.loadExpenses();
          },
          error: (error) => {
            console.error(error);
            this.notificationService.showError('Nie udało się usunąć wydatku');
          }
        });
      }
    });
  }

  editExpense(expense: Expense, group: Group) {
    const dialogConfig = {
      data: {
        group: group,
        expense,
        isEdit: true
      },
      ...responsiveDialog
    };

    const dialogRef = this.dialog.open(AddExpenseDialogComponent, dialogConfig);

    dialogRef.afterClosed().subscribe(result => {
      if (result?.deleted) {
        this.loadExpenses();
      } else if (result) {
        this.expenseService.updateExpense(expense.id, result).subscribe({
          next: () => {
            this.notificationService.showSuccess('Zaktualizowano wydatek');
            this.loadExpenses();
          },
          error: (error) => {
            console.error(error);
            this.notificationService.showError('Nie udało się zaktualizować wydatku');
          }
        });
      }
    });
  }

  getCurrencySymbol(code: Currency | undefined): string {
    if (!code) return '';
    return CurrencyDetails[code]?.symbol || code;
  }

  exportToExcel(): void {
    try {
      // Przygotuj dane w formacie dla SheetJS
      const worksheetData = this.prepareWorksheetData();

      // Utwórz workbook i worksheet
      const workbook = XLSX.utils.book_new();
      const worksheet = XLSX.utils.aoa_to_sheet(worksheetData);

      // Ustaw szerokości kolumn
      worksheet['!cols'] = [
        {wch: 25}, // Grupa
        {wch: 12}, // Data
        {wch: 30}, // Opis
        {wch: 25}, // Kategoria
        {wch: 10}, // Kwota
        {wch: 8},  // Waluta
        {wch: 12}  // Uregulowane
      ];

      // Dodaj formatowanie nagłówków
      const headerRange = XLSX.utils.decode_range(worksheet['!ref'] || 'A1:G1');
      for (let col = headerRange.s.c; col <= headerRange.e.c; col++) {
        const cellAddress = XLSX.utils.encode_cell({r: 0, c: col});
        if (!worksheet[cellAddress]) continue;

        worksheet[cellAddress].s = {
          font: {bold: true, color: {rgb: "FFFFFF"}},
          fill: {fgColor: {rgb: "1976D2"}},
          alignment: {horizontal: "center", vertical: "center"}
        };
      }

      // Formatuj kolumnę z kwotami jako liczby
      const dataRange = XLSX.utils.decode_range(worksheet['!ref'] || 'A1:G1');
      for (let row = 1; row <= dataRange.e.r; row++) {
        const amountCell = XLSX.utils.encode_cell({r: row, c: 4}); // Kolumna kwoty
        if (worksheet[amountCell]) {
          worksheet[amountCell].t = 'n'; // number type
          worksheet[amountCell].z = '#,##0.00'; // format liczby
        }
      }

      // Dodaj worksheet do workbook
      const sheetName = 'Moje wydatki';
      XLSX.utils.book_append_sheet(workbook, worksheet, sheetName);

      // Generuj nazwę pliku
      const fileName = `moje_wydatki_${new Date().toISOString().split('T')[0]}.xlsx`;

      // Zapisz plik
      XLSX.writeFile(workbook, fileName);

      this.notificationService.showSuccess('Plik Excel został pobrany');
    } catch (error) {
      console.error('Błąd podczas eksportu do Excel:', error);
      this.notificationService.showError('Błąd podczas eksportu do Excel');
    }
  }

  private readonly restoreSubscription = this.expenseService.restored$.pipe(takeUntilDestroyed())
    .subscribe(() => this.loadExpenses());

  loadExpenses(): void {
    this.pendingLoad?.unsubscribe();
    this.currentUserId = this.authService.getLoggedUser()?.id ?? 0;
    this.loadError.set(!this.currentUserId);
    this.isLoading.set(Boolean(this.currentUserId));
    if (!this.currentUserId) {
      return;
    }

    this.pendingLoad = this.expenseService.getExpenseForUser(this.currentUserId).pipe(
      takeUntilDestroyed(this.destroyRef)
    ).subscribe({
      next: (result: GroupExpenses[]) => {
        const expensesByGroup = new Map<Group, Expense[]>();
        for (const {group, expenses} of result ?? []) {
          if (group && expenses?.length) {
            const normalizedExpenses = this.expenseService.normalizeExpenseCategories(expenses).map(expense => ({
              ...expense, group,
              date: new Date(expense.date)
            }));
            expensesByGroup.set(group, normalizedExpenses);
          }
        }
        this.allExpenses.set([...expensesByGroup.values()].flat());
        this.expensesByGroup.set(expensesByGroup);
        this.expensesByGroupKeys.set([...expensesByGroup.keys()]);
        this.isLoading.set(false);
      },
      error: () => {
        this.loadError.set(true);
        this.isLoading.set(false);
      }
    });
  }

  private prepareWorksheetData(): (string | number)[][] {
    // Nagłówki
    const headers = ['Grupa', 'Data', 'Opis', 'Kategoria', 'Kwota', 'Waluta', 'Uregulowane'];

    // Zbierz wszystkie wydatki z wszystkich grup
    const allExpenses: { group: Group, expense: Expense }[] = [];

    this.expensesByGroupKeys().forEach(group => {
      const expenses = this.expensesByGroup().get(group) || [];
      expenses.forEach(expense => {
        allExpenses.push({group, expense});
      });
    });

    // Sortuj chronologicznie (najnowsze pierwsze)
    allExpenses.sort((a, b) =>
      new Date(b.expense.date).getTime() - new Date(a.expense.date).getTime()
    );

    // Przygotuj wiersze danych
    const rows = allExpenses.map(({group, expense}) => [
      group.name,
      new Date(expense.date).toLocaleDateString('pl-PL'),
      expense.description,
      `${expense.category?.mainCategory || 'Bez Kategorii'} - ${expense.category?.subCategory || 'Ogólne'}`,
      expense.amount,
      this.getCurrencySymbol(expense.currency),
      expense.isPaid ? 'Tak' : 'Nie'
    ]);

    return [headers, ...rows];
  }
}
