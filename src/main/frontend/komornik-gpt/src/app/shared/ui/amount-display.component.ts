import {ChangeDetectionStrategy, Component, input} from '@angular/core';
import {DecimalPipe} from '@angular/common';

@Component({
  selector: 'app-amount-display',
  standalone: true,
  imports: [DecimalPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `{{ signed() && value() > 0 ? '+' : '' }}{{ value() | number:'1.2-2':'pl' }} {{ currency() }}`,
  styles: [':host { font-variant-numeric: tabular-nums; overflow-wrap: anywhere; }']
})
export class AmountDisplayComponent {
  readonly value = input.required<number>();
  readonly currency = input.required<string>();
  readonly signed = input(false);
}
