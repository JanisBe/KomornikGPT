import {describe, expect, it, vi} from 'vitest';
import {TestBed} from '@angular/core/testing';
import {TestbedHarnessEnvironment} from '@angular/cdk/testing/testbed';
import {MatButtonHarness} from '@angular/material/button/testing';
import {MatDialogRef} from '@angular/material/dialog';
import {ConfirmSettleDialog} from './settle-expenses-dialog.component';

describe('ConfirmSettleDialog', () => {
  it('returns boolean false when cancelled', async () => {
    const close = vi.fn();
    TestBed.configureTestingModule({providers: [{provide: MatDialogRef, useValue: {close}}]});
    const fixture = TestBed.createComponent(ConfirmSettleDialog);
    const loader = TestbedHarnessEnvironment.loader(fixture);
    const cancel = await loader.getHarness(MatButtonHarness.with({text: 'Anuluj'}));
    await cancel.click();
    expect(close).toHaveBeenCalledWith(false);
  });
});
