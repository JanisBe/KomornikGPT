import {BreakpointObserver} from '@angular/cdk/layout';
import {inject} from '@angular/core';
import {toSignal} from '@angular/core/rxjs-interop';
import {map} from 'rxjs';

// Render only one version of potentially long expense lists.
export function compactLayout() {
  const observer = inject(BreakpointObserver);
  const query = '(max-width: 768px)';
  return toSignal(observer.observe(query).pipe(map(state => state.matches)), {
    initialValue: observer.isMatched(query)
  });
}
