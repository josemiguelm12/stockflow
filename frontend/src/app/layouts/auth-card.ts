import { Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

@Component({
  selector: 'app-auth-card',
  imports: [MatIconModule],
  template: `
    <div class="auth-page">
      <section class="auth-card">
        <div class="brand"><mat-icon>inventory_2</mat-icon> StockFlow</div>
        <h1>{{ title() }}</h1>
        <ng-content />
      </section>
    </div>
  `,
})
export class AuthCard {
  readonly title = input.required<string>();
}
