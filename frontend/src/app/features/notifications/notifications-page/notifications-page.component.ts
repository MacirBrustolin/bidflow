import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { DatePipe } from '@angular/common';

import { NotificationService } from '../../../core/services/notification.service';
import { UserNotification } from '../../../core/models/notification.model';

@Component({
  selector: 'app-notifications-page',
  imports: [RouterLink, DatePipe],
  templateUrl: './notifications-page.component.html',
  styleUrl: './notifications-page.component.scss',
})
export class NotificationsPageComponent implements OnInit {
  private readonly notificationService = inject(NotificationService);

  protected readonly notifications = signal<UserNotification[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.notificationService.list().subscribe({
      next: (items) => {
        this.notifications.set(items);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(err?.error?.message ?? 'Failed to load notifications.');
        this.loading.set(false);
      },
    });
  }

  markRead(item: UserNotification): void {
    if (item.read) {
      return;
    }
    this.notificationService.markRead(item.id).subscribe({
      next: (updated) => {
        this.notifications.update((list) =>
          list.map((n) => (n.id === updated.id ? updated : n))
        );
      },
    });
  }

  actionLink(item: UserNotification): string[] | null {
    if (item.orderId) {
      return ['/orders', item.orderId];
    }
    if (item.auctionId) {
      return ['/auctions', item.auctionId];
    }
    return null;
  }
}
