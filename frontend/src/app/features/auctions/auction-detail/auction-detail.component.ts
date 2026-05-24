import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { DatePipe, DecimalPipe } from '@angular/common';
import { Subscription } from 'rxjs';

import { AuthService } from '../../../core/auth/auth.service';
import { AuctionService } from '../../../core/services/auction.service';
import { BidService } from '../../../core/services/bid.service';
import { LiveEventsService } from '../../../core/services/live-events.service';
import { Auction } from '../../../core/models/auction.model';
import { Bid } from '../../../core/models/bid.model';
import { LiveNotification } from '../../../core/models/live-notification.model';

type FeedStatus = 'connecting' | 'live' | 'disconnected' | 'ended';

@Component({
  selector: 'app-auction-detail',
  imports: [ReactiveFormsModule, DatePipe, DecimalPipe, RouterLink],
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
  protected readonly authChecking = signal(true);
  protected readonly error = signal<string | null>(null);
  protected readonly feedStatus = signal<FeedStatus>('connecting');
  protected readonly actionError = signal<string | null>(null);
  protected readonly placingBid = signal(false);
  protected readonly leaderBidderId = signal<string | null>(null);

  protected readonly displayLeaderId = computed(() => {
    const item = this.auction();
    if (!item) {
      return this.leaderBidderId();
    }
    if (item.status === 'ENDED') {
      return item.winningBidderId ?? item.leadingBidderId ?? this.leaderBidderId();
    }
    return item.leadingBidderId ?? this.leaderBidderId();
  });

  protected readonly leadingBid = computed(() => {
    const bids = this.bids();
    if (bids.length === 0) {
      return null;
    }
    return bids.reduce((best, bid) => (bid.amount > best.amount ? bid : best), bids[0]);
  });

  protected readonly bidForm = this.fb.nonNullable.group({
    amount: [0, [Validators.required, Validators.min(0.01)]],
  });

  private liveSub?: Subscription;
  protected auctionId = '';

  ngOnInit(): void {
    this.auctionId = this.route.snapshot.paramMap.get('id') ?? '';
    void this.auth.init().then(() => {
      this.authChecking.set(false);
      if (!this.auth.authenticated()) {
        this.loading.set(false);
        return;
      }
      this.loadAuction();
      this.loadBids();
    });
    this.connectLive();
  }

  ngOnDestroy(): void {
    this.liveSub?.unsubscribe();
  }

  get currentUserId(): string | undefined {
    return this.auth.userId() ?? undefined;
  }

  leaderLabel(bidderId: string | null | undefined): string {
    if (!bidderId) {
      return '—';
    }
    return bidderId === this.currentUserId ? 'You' : this.shortId(bidderId);
  }

  shortId(id: string): string {
    if (id.length <= 12) {
      return id;
    }
    return `${id.slice(0, 8)}…`;
  }

  feedStatusLabel(): string {
    switch (this.feedStatus()) {
      case 'live':
        return 'Live';
      case 'ended':
        return 'Auction ended';
      case 'disconnected':
        return 'Reconnecting…';
      default:
        return 'Connecting…';
    }
  }

  loadAuction(): void {
    this.loading.set(true);
    this.error.set(null);
    this.auctionService.get(this.auctionId).subscribe({
      next: (auction) => {
        this.auction.set(auction);
        this.syncLeaderFromAuction(auction);
        this.bidForm.patchValue({ amount: Math.max(auction.currentPrice + 1, auction.startingPrice) });
        if (auction.status === 'ENDED') {
          this.feedStatus.set('ended');
        }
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
      next: (bids) => {
        this.bids.set(bids);
        const item = this.auction();
        if (!item?.leadingBidderId && !item?.winningBidderId) {
          const leader = bids.reduce<Bid | null>(
            (best, bid) => (!best || bid.amount > best.amount ? bid : best),
            null
          );
          this.leaderBidderId.set(leader?.bidderId ?? null);
        }
      },
      error: () => {
        this.actionError.set('Could not load bid history.');
      },
    });
  }

  connectLive(): void {
    this.liveSub = this.liveEvents.watchAuction(this.auctionId).subscribe({
      next: (event) => {
        if (event.kind === 'connected') {
          this.onFeedConnected();
          return;
        }
        if (event.kind === 'disconnected') {
          if (this.auction()?.status !== 'ENDED') {
            this.feedStatus.set('disconnected');
          }
          return;
        }

        this.events.update((items) => [event.data, ...items].slice(0, 50));
        this.applyLiveEvent(event.data);
      },
      error: () => {
        if (this.auction()?.status !== 'ENDED') {
          this.feedStatus.set('disconnected');
          this.actionError.set('Live feed disconnected. Check that /ws is proxied to api.local.');
        }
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

  isLeadingBid(bid: Bid): boolean {
    const leader = this.leadingBid();
    return leader?.id === bid.id;
  }

  eventSummary(event: LiveNotification): string {
    const payload = event.payload as Record<string, unknown>;
    switch (event.type) {
      case 'BID_PLACED': {
        const amount = payload['amount'];
        const bidderId = payload['bidderId'] as string | undefined;
        return `New bid $${amount} from ${this.leaderLabel(bidderId)}`;
      }
      case 'AUCTION_PRICE_UPDATED':
        return `Price updated to $${payload['currentPrice']}`;
      case 'AUCTION_STARTED':
        return 'Auction is now live';
      case 'AUCTION_ENDED':
        return `Auction ended at $${payload['currentPrice'] ?? '—'}`;
      case 'AUCTION_CREATED':
        return 'Auction created';
      default:
        return 'Update received';
    }
  }

  private runAction(action: () => ReturnType<AuctionService['start']>): void {
    this.actionError.set(null);
    action().subscribe({
      next: (auction) => {
        this.auction.set(auction);
        this.syncLeaderFromAuction(auction);
        if (auction.status === 'ENDED') {
          this.feedStatus.set('ended');
        }
      },
      error: (err) => this.actionError.set(err?.error?.message ?? 'Action failed.'),
    });
  }

  private onFeedConnected(): void {
    if (this.auction()?.status === 'ENDED') {
      this.feedStatus.set('ended');
      return;
    }
    this.feedStatus.set('live');
  }

  private applyLiveEvent(event: LiveNotification): void {
    const auction = this.auction();
    if (!auction) {
      return;
    }

    if (event.type === 'BID_PLACED') {
      const payload = event.payload as { bidderId?: string; amount?: number; currentPrice?: number };
      if (payload.bidderId) {
        this.leaderBidderId.set(payload.bidderId);
      }
      const nextPrice = payload.amount ?? payload.currentPrice;
      if (typeof nextPrice === 'number') {
        this.auction.set({ ...auction, currentPrice: nextPrice, status: 'LIVE' });
        this.bidForm.patchValue({ amount: nextPrice + 1 });
        this.loadBids();
      }
    }

    if (event.type === 'AUCTION_PRICE_UPDATED') {
      const payload = event.payload as { currentPrice?: number; leadingBidderId?: string };
      if (typeof payload.currentPrice === 'number') {
        const next = {
          ...auction,
          currentPrice: payload.currentPrice,
          status: 'LIVE' as const,
          leadingBidderId: payload.leadingBidderId ?? auction.leadingBidderId,
        };
        this.auction.set(next);
        this.syncLeaderFromAuction(next);
        this.bidForm.patchValue({ amount: payload.currentPrice + 1 });
        this.loadBids();
      }
    }

    if (event.type === 'AUCTION_STARTED') {
      this.auction.set({ ...auction, status: 'LIVE' });
    }

    if (event.type === 'AUCTION_ENDED') {
      const payload = event.payload as {
        currentPrice?: number;
        winningBidderId?: string;
        leadingBidderId?: string;
      };
      const next = {
        ...auction,
        status: 'ENDED' as const,
        currentPrice: payload.currentPrice ?? auction.currentPrice,
        winningBidderId: payload.winningBidderId ?? auction.winningBidderId,
        leadingBidderId: payload.leadingBidderId ?? payload.winningBidderId ?? auction.leadingBidderId,
      };
      this.auction.set(next);
      this.syncLeaderFromAuction(next);
      this.feedStatus.set('ended');
      this.loadAuction();
      this.loadBids();
    }
  }

  private syncLeaderFromAuction(auction: Auction): void {
    const leader =
      auction.status === 'ENDED'
        ? (auction.winningBidderId ?? auction.leadingBidderId)
        : auction.leadingBidderId;
    this.leaderBidderId.set(leader ?? null);
  }
}
