import type {MatDialogConfig} from '@angular/material/dialog';

// CSS handles viewport changes while a form is open. Avoid opening the soft keyboard on entry.
export const responsiveDialog = {
  panelClass: 'app-dialog',
  autoFocus: 'dialog'
} satisfies MatDialogConfig;
