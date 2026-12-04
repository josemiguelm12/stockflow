import { Component, inject } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';

export interface ConfirmData {
  title: string;
  message: string;
  action: string;
  textLabel?: string;
  maxLength?: number;
}

@Component({
  selector: 'app-confirm-dialog',
  imports: [MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule, ReactiveFormsModule],
  template: `
    <h2 mat-dialog-title>{{ data.title }}</h2>
    <mat-dialog-content>
      <p>{{ data.message }}</p>
      @if (data.textLabel) {
        <mat-form-field class="full">
          <mat-label>{{ data.textLabel }}</mat-label>
          <textarea matInput rows="4" [formControl]="text" [attr.maxlength]="data.maxLength ?? null"></textarea>
          <mat-hint align="end">{{ text.value.length }}/{{ data.maxLength }}</mat-hint>
          <mat-error>Este campo es obligatorio.</mat-error>
        </mat-form-field>
      }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Volver</button>
      <button mat-flat-button (click)="accept()">{{ data.action }}</button>
    </mat-dialog-actions>
  `,
})
export class ConfirmDialog {
  readonly data = inject<ConfirmData>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<ConfirmDialog, string>>(MatDialogRef);
  readonly text = new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.pattern(/[\s\S]*\S[\s\S]*/)] });

  accept(): void {
    if (this.data.textLabel && this.text.invalid) {
      this.text.markAsTouched();
      return;
    }
    this.ref.close(this.text.value);
  }
}
