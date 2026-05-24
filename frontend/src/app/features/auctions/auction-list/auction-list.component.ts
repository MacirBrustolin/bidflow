import { Component, OnInit, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { filter } from 'rxjs/operators';
import { DatePipe, DecimalPipe } from '@angular/common';

import { AuthService } from '../../../core/auth/auth.service';
import { AuctionService } from '../../../core/services/auction.service';
import { Auction, AuctionStatus } from '../../../core/models/auction.model';

@Component({
  selector: 'app-auction-list',
  imports: [RouterLink, DatePipe, DecimalPipe],
  templateUrl: './auction-list.component.html',
  styleUrl: './auction-list.component.scss',
})
export class AuctionListComponent implements OnInit {
  private readonly auctionService = inject(AuctionService);
  private readonly router = inject(Router);
  protected readonly auth = inject(AuthService);

  protected readonly auctions = signal<Auction[]>([]);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly statusFilter = signal<AuctionStatus | 'ALL'>('ALL');

  ngOnInit(): void {
    void this.auth.init().then(() => {
      if (this.auth.authenticated()) {
        this.load();
      }
    });
    this.router.events
      .pipe(filter((e) => e instanceof NavigationEnd))
      .subscribe(() => {
        if (this.auth.authenticated()) {
          this.load();
        }
      });
  }

  setFilter(filter: AuctionStatus | 'ALL'): void {
    this.statusFilter.set(filter);
    if (this.auth.authenticated()) {
      this.load();
    }
  }

  load(): void {
    if (!this.auth.authenticated()) {
      return;
    }

    this.loading.set(true);
    this.error.set(null);
    const status = this.statusFilter();
    this.auctionService.list(status === 'ALL' ? undefined : status).subscribe({
      next: (auctions) => {
        this.auctions.set(auctions);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(
          err?.error?.message ??
            'Failed to load auctions. Check the dev-server proxy and token issuer (keycloak.local).'
        );
        this.loading.set(false);
      },
    });
  }

  statusClass(status: AuctionStatus): string {
    return status.toLowerCase();
  }
}
