import { Component, inject, signal } from '@angular/core';
import { MatCardModule } from '@angular/material/card';
import { MatSlideToggleChange, MatSlideToggleModule } from '@angular/material/slide-toggle';
import { NotificationsService } from '../../core/services/notifications.service';
import { UiService } from '../../core/services/ui.service';

@Component({
  selector: 'app-email-preference',
  imports: [MatCardModule, MatSlideToggleModule],
  template: `
    <mat-card class="pad">
      <mat-slide-toggle [checked]="enabled() ?? false" [disabled]="enabled() === null" (change)="change($event)" data-testid="email-toggle">
        Recibir correo de avisos funcionales
      </mat-slide-toggle>
      <p class="muted">Desactivarlo no elimina las notificaciones internas ni afecta a los correos de activación y recuperación.</p>
    </mat-card>
  `,
})
export class EmailPreference {
  private readonly service = inject(NotificationsService);
  private readonly ui = inject(UiService);
  readonly enabled = signal<boolean | null>(null);

  constructor() {
    this.service.preferences().subscribe({ next: (p) => this.enabled.set(p.functionalEmailEnabled), error: (e: unknown) => this.ui.error(e) });
  }

  change(event: MatSlideToggleChange): void {
    this.service.updatePreferences(event.checked).subscribe({
      next: (p) => {
        this.enabled.set(p.functionalEmailEnabled);
        this.ui.success('Preferencia guardada.');
      },
      error: (e: unknown) => {
        event.source.checked = !event.checked;
        this.ui.error(e);
      },
    });
  }
}
