import { Component } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { EmptyState } from '../../shared/components/ui';

@Component({
  selector: 'app-forbidden',
  imports: [EmptyState, MatButtonModule, RouterLink],
  template: `
    <app-empty-state icon="lock" message="Acceso denegado (403): su rol no permite ver esta página." />
    <p class="center"><a mat-flat-button routerLink="/dashboard">Volver al panel</a></p>
  `,
})
export class ForbiddenPage {}
