import { Component, inject, signal } from '@angular/core';
import { switchMap } from 'rxjs';
import { ExtractionDraft, StoredDocument } from '../../core/models/api.models';
import { errorMessage } from '../../core/services/api-error';
import { DocumentsService } from '../../core/services/documents.service';
import { UiService } from '../../core/services/ui.service';
import { PAGE_IMPORTS } from '../page-imports';

const EXTRACTABLE = ['application/pdf', 'image/jpeg', 'image/png'];
export const MAX_BYTES = 10 * 1024 * 1024;

@Component({
  selector: 'app-documents',
  imports: [...PAGE_IMPORTS],
  template: `
    <app-page-header title="Documentos" subtitle="Cada usuario gestiona los suyos; un administrador, todos">
      <input #picker type="file" hidden accept=".pdf,.png,.jpg,.jpeg,application/pdf,image/png,image/jpeg" (change)="upload(picker)" data-testid="file" />
      <button mat-flat-button (click)="picker.click()" [disabled]="busy()"><mat-icon>upload</mat-icon>Subir documento</button>
    </app-page-header>
    @if (busy()) {
      <mat-progress-bar mode="indeterminate" />
    }
    <mat-card>
      @if (documents().length) {
        <div class="table-wrap">
          <table class="data">
            <thead><tr><th>Archivo</th><th>Tipo</th><th>Tamaño</th><th>Subido</th><th>Acciones</th></tr></thead>
            <tbody>
              @for (doc of documents(); track doc.id) {
                <tr>
                  <td>{{ doc.filename }}<small class="muted block">{{ doc.id }}</small></td>
                  <td>{{ doc.mediaType }}</td>
                  <td>{{ doc.sizeBytes / 1024 | number: '1.0-1' }} KB</td>
                  <td>{{ doc.uploadedAt | date: 'short' }}</td>
                  <td class="row-actions">
                    <button mat-stroked-button (click)="download(doc)" data-testid="download">Descargar</button>
                    @if (extractable(doc)) {
                      <button mat-stroked-button (click)="extract(doc)" [disabled]="busy()" data-testid="extract">Extraer datos</button>
                      <button mat-stroked-button (click)="showDraft(doc)">Ver borrador</button>
                    }
                    <button mat-stroked-button class="danger-text" (click)="remove(doc)" data-testid="delete">Eliminar</button>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      } @else if (!busy()) {
        <app-empty-state message="No hay documentos." icon="description" />
      }
    </mat-card>
    @if (selected(); as name) {
      <mat-card class="pad" data-testid="draft">
        <h2>Extracción financiera (Mindee) · {{ name }}</h2>
        @if (draftError()) {
          <p class="alert error" role="alert">{{ draftError() }}</p>
        }
        @if (draft(); as d) {
          <dl class="details">
            <dt>Procesamiento</dt><dd><app-status [value]="d.processingStatus" /></dd>
            <dt>Revisión</dt><dd><app-status [value]="d.reviewStatus" /></dd>
            <dt>Proveedor</dt><dd>{{ d.supplierName ?? '—' }}</dd>
            <dt>Número de factura</dt><dd>{{ d.invoiceNumber ?? '—' }}</dd>
            <dt>Fecha de factura</dt><dd>{{ d.invoiceDate ?? '—' }}</dd>
            <dt>Importe</dt><dd>{{ d.totalAmount !== null ? (d.totalAmount | number: '1.2-2') : '—' }} {{ d.currency ?? '' }}</dd>
            <dt>Actualizado</dt><dd>{{ d.updatedAt | date: 'medium' }}</dd>
          </dl>
          <p class="muted">Borrador para revisión: no modifica órdenes ni inventario.</p>
        }
      </mat-card>
    }
  `,
})
export class DocumentsPage {
  private readonly service = inject(DocumentsService);
  private readonly ui = inject(UiService);
  readonly documents = signal<StoredDocument[]>([]);
  readonly busy = signal(false);
  readonly selected = signal('');
  readonly draft = signal<ExtractionDraft | null>(null);
  readonly draftError = signal('');

  constructor() {
    this.load();
  }

  extractable(doc: StoredDocument): boolean {
    return EXTRACTABLE.includes(doc.mediaType.toLowerCase());
  }

  load(): void {
    this.busy.set(true);
    this.service.list().subscribe({
      next: (items) => {
        this.documents.set(items);
        this.busy.set(false);
      },
      error: (e: unknown) => this.fail(e),
    });
  }

  upload(input: HTMLInputElement): void {
    const file = input.files?.[0];
    input.value = '';
    if (!file) {
      return;
    }
    if (file.size === 0 || file.size > MAX_BYTES) {
      this.ui.success('El archivo debe pesar entre 1 byte y 10 MB.');
      return;
    }
    this.busy.set(true);
    this.service.upload(file).subscribe({
      next: () => {
        this.ui.success('Documento subido.');
        this.load();
      },
      error: (e: unknown) => this.fail(e),
    });
  }

  download(doc: StoredDocument): void {
    this.service.download(doc.id).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = doc.filename;
        link.click();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
      },
      error: (e: unknown) => this.ui.error(e),
    });
  }

  remove(doc: StoredDocument): void {
    this.ui
      .confirm({ title: 'Eliminar documento', message: `¿Eliminar «${doc.filename}»?`, action: 'Eliminar' })
      .pipe(switchMap(() => this.service.delete(doc.id)))
      .subscribe({
        next: () => {
          this.selected.set('');
          this.ui.success('Documento eliminado.');
          this.load();
        },
        error: (e: unknown) => this.fail(e),
      });
  }

  extract(doc: StoredDocument): void {
    this.open(doc);
    this.busy.set(true);
    this.service.extract(doc.id).subscribe({
      next: (draft) => {
        this.draft.set(draft);
        this.busy.set(false);
      },
      error: (e: unknown) => {
        this.busy.set(false);
        const message = errorMessage(e, {
          503: 'La extracción no está disponible: Mindee no está configurado o el proveedor rechazó la solicitud.',
          409: 'Ya hay una extracción en curso o el contenido no está disponible.',
        });
        this.draftError.set(message);
        // El intento fallido queda registrado en el borrador persistido.
        this.service.draft(doc.id).subscribe({ next: (draft) => this.draft.set(draft), error: () => undefined });
      },
    });
  }

  showDraft(doc: StoredDocument): void {
    this.open(doc);
    this.service.draft(doc.id).subscribe({
      next: (draft) => this.draft.set(draft),
      error: (e: unknown) => this.draftError.set(errorMessage(e, { 404: 'Este documento todavía no tiene un borrador de extracción.' })),
    });
  }

  private open(doc: StoredDocument): void {
    this.selected.set(doc.filename);
    this.draft.set(null);
    this.draftError.set('');
  }

  private fail(error: unknown): void {
    this.busy.set(false);
    this.ui.error(error);
  }
}
