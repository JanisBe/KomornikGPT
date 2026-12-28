import {ChangeDetectionStrategy, Component} from '@angular/core';
import {environment} from '../../../environments/environment';

@Component({
  selector: 'app-about',
  standalone: true,
  template: `
    <table>
      <thead>
      <tr>
        <th>Nazwa zmiennej</th>
        <th>Wartość</th>
      </tr>
      </thead>
      <tbody>
        @for (key of envKeys; track key) {
          <tr>
            <td>{{ key }}</td>
            <td>{{ getEnvValue(key) }}</td>
          </tr>
        }
      </tbody>
    </table>
  `,
  imports: [],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `table {
    width: 100%;
    border-collapse: collapse;
    table-layout: fixed;
    overflow-wrap: anywhere;
    max-width: 800px;
    margin: auto;
  }

  th, td {
    border: 1px solid var(--mat-sys-outline-variant);
    padding: 8px;
    text-align: left;
  }

  th {
    background: var(--mat-sys-surface-container);
  }
  `
})
export class AboutComponent {
  environment = environment;
  envKeys: string[] = Object.keys(environment);

  getEnvValue(key: string): unknown {
    return (this.environment as Record<string, unknown>)[key];
  }
}
