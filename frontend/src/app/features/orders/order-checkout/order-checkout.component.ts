import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { DatePipe, DecimalPipe } from '@angular/common';

import { AuthService } from '../../../core/auth/auth.service';
import { OrderService } from '../../../core/services/order.service';
import { PaymentService } from '../../../core/services/payment.service';
import { AuctionOrder } from '../../../core/models/order.model';
import { Payment } from '../../../core/models/payment.model';

@Component({
  selector: 'app-order-checkout',
  imports: [RouterLink, DatePipe, DecimalPipe],
  templateUrl: './order-checkout.component.html',
  styleUrl: './order-checkout.component.scss',
})
export class OrderCheckoutComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly orderService = inject(OrderService);
  private readonly paymentService = inject(PaymentService);
  protected readonly auth = inject(AuthService);

  protected readonly order = signal<AuctionOrder | null>(null);
  protected readonly payment = signal<Payment | null>(null);
  protected readonly loading = signal(true);
  protected readonly paying = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly success = signal<string | null>(null);

  private orderId = '';

  ngOnInit(): void {
    this.orderId = this.route.snapshot.paramMap.get('id') ?? '';
    void this.auth.init().then(() => this.load());
  }

  load(): void {
    this.loading.set(true);
    this.orderService.get(this.orderId).subscribe({
      next: (order) => {
        this.order.set(order);
        this.loading.set(false);
        if (order.status === 'PENDING_PAYMENT') {
          this.paymentService.getByOrder(order.id).subscribe({
            next: (payment) => this.payment.set(payment),
            error: () => this.payment.set(null),
          });
        }
      },
      error: (err) => {
        this.error.set(err?.error?.message ?? 'Order not found.');
        this.loading.set(false);
      },
    });
  }

  isBuyer(order: AuctionOrder): boolean {
    return order.buyerId === this.auth.userId();
  }

  pay(): void {
    const item = this.order();
    if (!item || this.paying()) {
      return;
    }
    this.paying.set(true);
    this.error.set(null);
    this.paymentService.confirmByOrder(item.id).subscribe({
      next: () => {
        this.orderService.get(item.id).subscribe({
          next: (updated) => this.order.set(updated),
        });
        this.paying.set(false);
        this.success.set('Payment completed. Thank you!');
      },
      error: (err) => {
        this.error.set(err?.error?.message ?? 'Payment failed.');
        this.paying.set(false);
      },
    });
  }
}
