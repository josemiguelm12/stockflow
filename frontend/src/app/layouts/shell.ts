import { BreakpointObserver } from '@angular/cdk/layout';
import { Component, DestroyRef, computed, inject, viewChild } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { MatBadgeModule } from '@angular/material/badge';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { MatSidenav, MatSidenavModule } from '@angular/material/sidenav';
import { MatToolbarModule } from '@angular/material/toolbar';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter, interval, map, startWith } from 'rxjs';
import { AuthService } from '../core/auth/auth.service';
import { NotificationsService } from '../core/services/notifications.service';
import { STATUS_LABELS } from '../shared/components/ui';
import { menuFor } from './menu';

@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, MatSidenavModule, MatToolbarModule, MatButtonModule, MatIconModule, MatMenuModule, MatBadgeModule],
  template: `
    <mat-sidenav-container class="shell">
      <mat-sidenav #nav class="sidebar" [mode]="mobile() ? 'over' : 'side'" [opened]="!mobile()">
        <div class="brand"><mat-icon>inventory_2</mat-icon> StockFlow</div>
        <nav>
          @for (item of menu(); track item.path) {
            <a [routerLink]="item.path" routerLinkActive="active" (click)="closeOnMobile()">
              <mat-icon>{{ item.icon }}</mat-icon><span>{{ item.label }}</span>
            </a>
          }
        </nav>
      </mat-sidenav>
      <mat-sidenav-content>
        <mat-toolbar class="topbar">
          @if (mobile()) {
            <button mat-icon-button aria-label="Abrir menú" (click)="nav.toggle()"><mat-icon>menu</mat-icon></button>
          }
          <span class="spacer"></span>
          <a mat-icon-button routerLink="/notifications" [attr.aria-label]="'Notificaciones sin leer: ' + unread()">
            <mat-icon [matBadge]="unread()" [matBadgeHidden]="unread() === 0" matBadgeSize="small" aria-hidden="false">notifications</mat-icon>
          </a>
          <button mat-button [matMenuTriggerFor]="account" data-testid="account-menu">
            <mat-icon>account_circle</mat-icon>
            <span class="email">{{ auth.user()?.email }}</span>
          </button>
          <mat-menu #account="matMenu">
            <div class="menu-role">{{ roleLabel() }}</div>
            <a mat-menu-item routerLink="/profile"><mat-icon>person</mat-icon>Mi perfil</a>
            <button mat-menu-item (click)="logout()"><mat-icon>logout</mat-icon>Cerrar sesión</button>
          </mat-menu>
        </mat-toolbar>
        <main class="content"><router-outlet /></main>
      </mat-sidenav-content>
    </mat-sidenav-container>
  `,
})
export class Shell {
  readonly auth = inject(AuthService);
  private readonly notifications = inject(NotificationsService);
  private readonly sidenav = viewChild.required<MatSidenav>('nav');
  readonly unread = this.notifications.unread;
  readonly mobile = toSignal(inject(BreakpointObserver).observe('(max-width: 900px)').pipe(map((s) => s.matches)), { initialValue: false });
  readonly menu = computed(() => menuFor(this.auth.user()?.role));
  readonly roleLabel = computed(() => STATUS_LABELS[this.auth.user()?.role ?? ''] ?? '');

  constructor() {
    const destroy = inject(DestroyRef);
    inject(Router).events.pipe(filter((e) => e instanceof NavigationEnd), startWith(null), takeUntilDestroyed(destroy))
      .subscribe(() => this.notifications.refreshUnread());
    interval(60_000).pipe(takeUntilDestroyed(destroy)).subscribe(() => this.notifications.refreshUnread());
  }

  closeOnMobile(): void {
    if (this.mobile()) {
      void this.sidenav().close();
    }
  }

  logout(): void {
    this.auth.logout().subscribe();
  }
}
