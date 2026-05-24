import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { DatePipe, DecimalPipe, JsonPipe } from '@angular/common';
import { Subscription } from 'rxjs';

import { AuthService } from '../../../core/auth/auth.service';
import { AuctionService } from '../../../core/services/auction.service';
import { BidService } from '../../../core/services/bid.service';
import { LiveEventsService } from '../../../core/services/live-events.service';
import { Auction } from '../../../core/models/auction.model';
import { Bid } from '../../../core/models/bid.model';
import { LiveNotification } from '../../../core/models/live-notification.model';

@Component({
  selector: 'app-auction-detail',
  imports: [ReactiveFormsModule, DatePipe, DecimalPipe, JsonPipe, RouterLink],
  templateUrl: './auction-detail.component.html',
  styleUrl: './auction-detail.component.scss',
})
export class AuctionDetailComponent implements OnInit, OnDestroy {
  private readonly route = inject(ActivatedRoute);
  private readonly auctionService = inject(AuctionService);
  private readonly bidService = inject(BidService);
  private readonly liveEvents = inject(LiveEventsService);
  protected readonly auth = inject(AuthService);
  private readonly fb = inject(FormBuilder);

  protected readonly auction = signal<Auction | null>(null);
  protected readonly bids = signal<Bid[]>([]);
  protected readonly events = signal<LiveNotification[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);
  protected readonly wsConnected = signal(false);
  protected readonly actionError = signal<string | null>(null);
  protected readonly placingBid = signal(false);

  protected readonly bidForm = this.fb.nonNullable.group({
    amount: [0, [Validators.required, Validators.min(0.01)]],
  });

  private liveSub?: Subscription;
  protected auctionId = '';

  ngOnInit(): void {
    this.auctionId = this.route.snapshot.paramMap.get('id') ?? '';
    this.loadAuction();
    this.loadBids();
    this.connectLive();
  }

  ngOnDestroy(): void {
    this.liveSub?.unsubscribe();
  }

  get currentUserId(): string | undefined {
    return this.auth.userId() ?? undefined;
  }

  loadAuction(): void {
    this.loading.set(true);
    this.auctionService.get(this.auctionId).subscribe({
      next: (auction) => {
        this.auction.set(auction);
        this.bidForm.patchValue({ amount: Math.max(auction.currentPrice + 1, auction.startingPrice) });
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(err?.error?.message ?? 'Failed to load auction.');
        this.loading.set(false);
      },
    });
  }

  loadBids(): void {
    this.bidService.listByAuction(this.auctionId).subscribe({
      next: (bids) => this.bids.set(bids),
    });
  }

  connectLive(): void {
    this.liveSub = this.liveEvents.watchAuction(this.auctionId).subscribe({
      next: (event) => {
        this.wsConnected.set(true);
        this.events.update((items) => [event, ...items].slice(0, 50));
        this.applyLiveEvent(event);
      },
      error: () => {
        this.wsConnected.set(false);
        this.actionError.set('Live feed disconnected. Check that /ws is proxied to api.local.');
      },
    });
  }

  startAuction(): void {
    this.runAction(() => this.auctionService.start(this.auctionId));
  }

  endAuction(): void {
    this.runAction(() => this.auctionService.end(this.auctionId));
  }

  placeBid(): void {
    const auction = this.auction();
    if (!auction || this.bidForm.invalid) {
      this.bidForm.markAllAsTouched();
      return;
    }

    const amount = this.bidForm.controls.amount.value;
    if (amount <= auction.currentPrice) {
      this.actionError.set(`Bid must be higher than $${auction.currentPrice}`);
      return;
    }

    this.placingBid.set(true);
    this.actionError.set(null);
    this.bidService.place({ auctionId: this.auctionId, amount }).subscribe({
      next: () => {
        this.placingBid.set(false);
        this.loadBids();
        this.loadAuction();
      },
      error: (err) => {
        this.actionError.set(err?.error?.message ?? 'Bid rejected.');
        this.placingBid.set(false);
      },
    });
  }

  private runAction(action: () => ReturnType<AuctionService['start']>): void {
    this.actionError.set(null);
    action().subscribe({
      next: (auction) => this.auction.set(auction),
      error: (err) => this.actionError.set(err?.error?.message ?? 'Action failed.'),
    });
  }

  private applyLiveEvent(event: LiveNotification): void {
    const auction = this.auction();
    if (!auction) {
      return;
    }

    if (event.type === 'AUCTION_PRICE_UPDATED' || event.type === 'BID_PLACED') {
      const payload = event.payload as { currentPrice?: number; amount?: number };
      const nextPrice = payload.currentPrice ?? payload.amount;
      if (typeof nextPrice === 'number') {
        this.auction.set({ ...auction, currentPrice: nextPrice, status: 'LIVE' });
        this.bidForm.patchValue({ amount: nextPrice + 1 });
        this.loadBids();
      }
    }

    if (event.type === 'AUCTION_STARTED') {
      this.auction.set({ ...auction, status: 'LIVE' });
    }

    if (event.type === 'AUCTION_ENDED') {
      this.auction.set({ ...auction, status: 'ENDED' });
    }
  }
}
