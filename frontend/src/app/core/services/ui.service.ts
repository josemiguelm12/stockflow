import { Injectable, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Observable, filter, map } from 'rxjs';
import { ConfirmDialog, ConfirmData } from '../../shared/components/confirm-dialog';
import { errorMessage } from './api-error';

@Injectable({ providedIn: 'root' })
export class UiService {
  private readonly snackBar = inject(MatSnackBar);
  private readonly dialog = inject(MatDialog);

  success(message: string): void {
    this.snackBar.open(message, 'Cerrar', { duration: 4000 });
  }

  error(error: unknown, overrides: Partial<Record<number, string>> = {}): void {
    this.snackBar.open(errorMessage(error, overrides), 'Cerrar', { duration: 8000, panelClass: 'snack-error' });
  }

  /** Emite una sola vez si el usuario confirma; con campo de texto, emite el texto escrito. */
  confirm(data: ConfirmData): Observable<string> {
    return this.dialog
      .open<ConfirmDialog, ConfirmData, string>(ConfirmDialog, { data, width: '460px', maxWidth: '95vw' })
      .afterClosed()
      .pipe(
        filter((result): result is string => result !== undefined),
        map((result) => result),
      );
  }
}
