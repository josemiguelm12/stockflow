import { DatePipe, JsonPipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { AuditEntry } from '../../core/models/api.models';

export interface AuditDetailData { entry: AuditEntry; actor: string; action: string; }

@Component({
  selector: 'app-audit-detail',
  imports: [MatDialogModule, MatButtonModule, DatePipe, JsonPipe],
  template: `
    <h2 mat-dialog-title>Detalle del registro</h2>
    <mat-dialog-content data-testid="audit-detail">
      <dl class="details">
        <dt>Registro</dt><dd>{{ data.entry.id }}</dd>
        <dt>Actor</dt><dd>{{ data.actor }}<small class="muted block">{{ data.entry.userId }}</small></dd>
        <dt>Acción</dt><dd>{{ data.action }}<small class="muted block">{{ data.entry.action }}</small></dd>
        <dt>Entidad</dt><dd>{{ data.entry.entityType }}</dd>
        <dt>Identificador</dt><dd>{{ data.entry.entityId }}</dd>
        <dt>Fecha y hora</dt><dd>{{ data.entry.occurredAt | date: 'medium' }}<small class="muted block">{{ data.entry.occurredAt }} (UTC)</small></dd>
      </dl>
      <div class="diff">
        <div><h3>Valor anterior</h3><pre>{{ data.entry.previousValue | json }}</pre></div>
        <div><h3>Valor nuevo</h3><pre>{{ data.entry.newValue | json }}</pre></div>
      </div>
    </mat-dialog-content>
    <mat-dialog-actions align="end"><button mat-flat-button mat-dialog-close>Cerrar</button></mat-dialog-actions>
  `,
})
export class AuditDetail {
  readonly data = inject<AuditDetailData>(MAT_DIALOG_DATA);
}
