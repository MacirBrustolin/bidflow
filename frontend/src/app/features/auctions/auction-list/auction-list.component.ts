import { Component, OnInit, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { filter } from 'rxjs/operators';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';

import { AuthService } from '../../../core/auth/auth.service';
import { AuctionService } from '../../../core/services/auction.service';
import { Auction, AuctionSort, AuctionStatus, reserveStatusLabel } from '../../../core/models/auction.model';
import { PaginationComponent } from '../../../shared/pagination/pagination.component';

type ListScope = 'ALL' | 'MINE';

const PAGE_SIZE = 12;

@Component({
  selector: 'app-auction-list',
  imports: [RouterLink, DatePipe, DecimalPipe, PaginationComponent, FormsModule],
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
  protected readonly listScope = signal<ListScope>('ALL');
  protected readonly guestMode = signal(false);
  protected readonly page = signal(0);
  protected readonly totalPages = signal(1);
  protected readonly totalElements = signal(0);
  protected readonly pageSize = PAGE_SIZE;
  protected readonly searchQuery = signal('');
  protected readonly sortBy = signal<AuctionSort>('NEWEST');
  protected readonly watchlistOnly = signal(false);
  protected searchInput = '';

  ngOnInit(): void {
    void this.auth.init().then(() => {
      if (!this.auth.authenticated()) {
        this.guestMode.set(true);
        this.statusFilter.set('ENDED');
      }
      this.load();
    });
    this.router.events
      .pipe(filter((e) => e instanceof NavigationEnd))
      .subscribe(() => this.load());
  }

  setFilter(filter: AuctionStatus | 'ALL'): void {
    if (this.guestMode() && filter !== 'ENDED') {
      return;
    }
    this.statusFilter.set(filter);
    this.page.set(0);
    this.load();
  }

  setScope(scope: ListScope): void {
    if (this.guestMode()) {
      return;
    }
    this.listScope.set(scope);
    this.page.set(0);
    this.load();
  }

  setSort(sort: AuctionSort): void {
    this.sortBy.set(sort);
    this.page.set(0);
    this.load();
  }

  toggleWatchlistFilter(): void {
    if (this.guestMode()) {
      return;
    }
    this.watchlistOnly.update((v) => !v);
    this.page.set(0);
    this.load();
  }

  applySearch(): void {
    this.searchQuery.set(this.searchInput.trim());
    this.page.set(0);
    this.load();
  }

  clearSearch(): void {
    this.searchInput = '';
    this.searchQuery.set('');
    this.page.set(0);
    this.load();
  }

  goToPage(next: number): void {
    this.page.set(next);
    this.load();
  }

  canCreate(): boolean {
    return this.auth.authenticated() && this.auth.hasRealmRole('SELLER', 'ADMIN');
  }

  reserveLabel(auction: Auction): string | null {
    const isSeller =
      !!this.auth.userId() && auction.sellerId === this.auth.userId();
    return reserveStatusLabel(auction, isSeller);
  }

  toggleWatch(auction: Auction, event: Event): void {
    event.preventDefault();
    event.stopPropagation();
    if (!this.auth.authenticated()) {
      return;
    }
    this.auctionService.toggleWatch(auction.id).subscribe({
      next: ({ watched }) => {
        this.auctions.update((list) =>
          list.map((item) => (item.id === auction.id ? { ...item, watched } : item))
        );
      },
    });
  }

  load(): void {
    this.loading.set(true);
    this.error.set(null);
    const q = this.searchQuery() || undefined;
    const sort = this.sortBy();

    if (this.guestMode()) {
      this.auctionService.listPublicEnded(this.page(), PAGE_SIZE, q, sort).subscribe({
        next: (page) => {
          this.auctions.set(page.content);
          this.page.set(page.page);
          this.totalPages.set(Math.max(page.totalPages, 1));
          this.totalElements.set(page.totalElements);
          this.loading.set(false);
        },
        error: (err) => {
          this.error.set(err?.error?.message ?? 'Failed to load ended auctions.');
          this.loading.set(false);
        },
      });
      return;
    }

    if (!this.auth.authenticated()) {
      this.loading.set(false);
      return;
    }

    const status = this.statusFilter();
    const sellerId =
      this.listScope() === 'MINE' ? (this.auth.userId() ?? undefined) : undefined;

    this.auctionService
      .listPage({
        status: status === 'ALL' ? undefined : status,
        sellerId,
        q,
        watched: this.watchlistOnly(),
        sort,
        page: this.page(),
        size: PAGE_SIZE,
      })
      .subscribe({
        next: (page) => {
          this.auctions.set(page.content);
          this.page.set(page.page);
          this.totalPages.set(Math.max(page.totalPages, 1));
          this.totalElements.set(page.totalElements);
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
