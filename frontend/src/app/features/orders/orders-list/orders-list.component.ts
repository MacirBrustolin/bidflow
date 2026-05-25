import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { DatePipe, DecimalPipe } from '@angular/common';

import { AuthService } from '../../../core/auth/auth.service';
import { OrderService } from '../../../core/services/order.service';
import { AuctionOrder } from '../../../core/models/order.model';

@Component({
  selector: 'app-orders-list',
  imports: [RouterLink, DatePipe, DecimalPipe],
  templateUrl: './orders-list.component.html',
  styleUrl: './orders-list.component.scss',
})
export class OrdersListComponent implements OnInit {
  private readonly orderService = inject(OrderService);
  protected readonly auth = inject(AuthService);

  protected readonly orders = signal<AuctionOrder[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);

  ngOnInit(): void {
    void this.auth.init().then(() => this.load());
  }

  load(): void {
    this.loading.set(true);
    this.orderService.list().subscribe({
      next: (orders) => {
        this.orders.set(orders);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(err?.error?.message ?? 'Failed to load orders.');
        this.loading.set(false);
      },
    });
  }

  roleLabel(order: AuctionOrder): string {
    const userId = this.auth.userId();
    if (order.buyerId === userId) {
      return 'Buyer';
    }
    if (order.sellerId === userId) {
      return 'Seller';
    }
    return 'Participant';
  }
}
