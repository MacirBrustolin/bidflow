import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';

import { AuthService } from '../../core/auth/auth.service';
import { NotificationService } from '../../core/services/notification.service';
import { RoleBadgesComponent } from '../../shared/role-badges/role-badges.component';

@Component({
  selector: 'app-header',
  imports: [RouterLink, RouterLinkActive, RoleBadgesComponent],
  templateUrl: './header.component.html',
  styleUrl: './header.component.scss',
})
export class HeaderComponent implements OnInit {
  protected readonly auth = inject(AuthService);
  private readonly notificationService = inject(NotificationService);

  protected readonly unreadCount = signal(0);

  ngOnInit(): void {
    void this.auth.init().then(() => this.refreshUnread());
  }

  refreshUnread(): void {
    if (!this.auth.authenticated()) {
      this.unreadCount.set(0);
      return;
    }
    this.notificationService.unreadCount().subscribe({
      next: (res) => this.unreadCount.set(res.count),
      error: () => this.unreadCount.set(0),
    });
  }
}
