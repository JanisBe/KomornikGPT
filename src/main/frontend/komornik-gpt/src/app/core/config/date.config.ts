import {DateAdapter, MAT_DATE_FORMATS, MAT_DATE_LOCALE, NativeDateAdapter} from '@angular/material/core';
import {Injectable} from '@angular/core';
import {formatDate} from '@angular/common';

export const APP_DATE_FORMATS = {
  parse: {
    dateInput: 'dd/MM/yyyy',
  },
  display: {
    dateInput: 'dd/MM/yyyy',
    monthYearLabel: 'MMM yyyy',
    dateA11yLabel: 'dd/MM/yyyy',
    monthYearA11yLabel: 'MMMM yyyy',
  },
};

@Injectable()
export class AppDateAdapter extends NativeDateAdapter {
  override getFirstDayOfWeek(): number {
    return 1; // Monday
  }

  override format(date: Date, displayFormat: string): string {
    if (displayFormat === 'input') {
      const day = date.getDate();
      const month = date.getMonth() + 1;
      const year = date.getFullYear();
      return `${this.padNumber(day)}/${this.padNumber(month)}/${year}`;
    } else if (displayFormat === 'monthYearLabel') {
      return formatDate(date, 'MMM yyyy', this.locale);
    }
    return formatDate(date, displayFormat, this.locale);
  }

  override parse(value: string): Date | null {
    const parts = value.split('/');
    if (parts.length === 3) {
      const day = Number.parseInt(parts[0], 10);
      const month = Number.parseInt(parts[1], 10) - 1;
      const year = Number.parseInt(parts[2], 10);
      return new Date(year, month, day);
    }
    return super.parse(value);
  }

  private padNumber(n: number): string {
    return n < 10 ? '0' + n : n.toString();
  }
}

export const DATE_PROVIDERS = [
  {
    provide: DateAdapter,
    useClass: AppDateAdapter
  },
  {provide: MAT_DATE_LOCALE, useValue: 'pl-PL'},
  {provide: MAT_DATE_FORMATS, useValue: APP_DATE_FORMATS}
];
