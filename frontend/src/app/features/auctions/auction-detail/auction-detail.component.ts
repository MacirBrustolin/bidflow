import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { PaginationComponent } from '../../../shared/pagination/pagination.component';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { DatePipe, DecimalPipe } from '@angular/common';
import { Subscription } from 'rxjs';

import { AuthService } from '../../../core/auth/auth.service';
import { AuctionService } from '../../../core/services/auction.service';
import { BidService } from '../../../core/services/bid.service';
import { LiveEventsService } from '../../../core/services/live-events.service';
import { Auction, minimumNextBid, reserveStatusLabel } from '../../../core/models/auction.model';
import { Bid } from '../../../core/models/bid.model';
import { LiveNotification } from '../../../core/models/live-notification.model';
import { newIdempotencyKey } from '../../../core/util/idempotency';

type FeedStatus = 'connecting' | 'live' | 'disconnected' | 'ended';

const BIDS_PAGE_SIZE = 10;
const EVENTS_PAGE_SIZE = 10;

@Component({
  selector: 'app-auction-detail',
  imports: [ReactiveFormsModule, DatePipe, DecimalPipe, RouterLink, PaginationComponent],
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
  protected readonly feedStatus = signal<FeedStatus>('connecting');
  protected readonly actionError = signal<string | null>(null);
  protected readonly placingBid = signal(false);
  protected readonly leaderBidderId = signal<string | null>(null);
  protected readonly confirmEnd = signal(false);
  protected readonly now = signal(Date.now());
  protected readonly guestMode = signal(false);
  protected readonly bidsPage = signal(0);
  protected readonly bidsTotalPages = signal(1);
  protected readonly bidsTotalElements = signal(0);
  protected readonly eventsPage = signal(0);
  protected readonly bidsPageSize = BIDS_PAGE_SIZE;

  protected readonly isOwnAuction = computed(() => {
    const item = this.auction();
    const userId = this.currentUserId;
    return !!item && !!userId && item.sellerId === userId;
  });

  protected readonly canBid = computed(() => {
    const item = this.auction();
    if (!item || this.guestMode() || this.isOwnAuction()) {
      return false;
    }
    return this.auth.hasRealmRole('BIDDER', 'ADMIN') && item.status === 'LIVE';
  });

  protected readonly pagedEvents = computed(() => {
    const all = this.events();
    const page = this.eventsPage();
    const start = page * EVENTS_PAGE_SIZE;
    return all.slice(start, start + EVENTS_PAGE_SIZE);
  });

  protected readonly eventsTotalPages = computed(() =>
    Math.max(1, Math.ceil(this.events().length / EVENTS_PAGE_SIZE))
  );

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

  protected readonly minimumBidAmount = computed(() => {
    const item = this.auction();
    return item ? minimumNextBid(item) : 0;
  });

  protected readonly isOutbid = computed(() => {
    const item = this.auction();
    const userId = this.currentUserId;
    if (!item || item.status !== 'LIVE' || !userId || this.isOwnAuction()) {
      return false;
    }
    const leader = this.displayLeaderId();
    const userHasBid = this.bids().some((bid) => bid.bidderId === userId);
    return userHasBid && leader != null && leader !== userId;
  });

  protected readonly timeUntilEndLabel = computed(() => {
    const item = this.auction();
    if (!item?.endsAt || item.status !== 'LIVE') {
      return null;
    }
    const ms = new Date(item.endsAt).getTime() - this.now();
    if (ms <= 0) {
      return 'Scheduled end passed — closing soon';
    }
    const totalSeconds = Math.floor(ms / 1000);
    const hours = Math.floor(totalSeconds / 3600);
    const minutes = Math.floor((totalSeconds % 3600) / 60);
    const seconds = totalSeconds % 60;
    if (hours > 0) {
      return `${hours}h ${minutes}m ${seconds}s remaining`;
    }
    if (minutes > 0) {
      return `${minutes}m ${seconds}s remaining`;
    }
    return `${seconds}s remaining`;
  });

  protected readonly bidForm = this.fb.nonNullable.group({
    amount: [0, [Validators.required, Validators.min(0.01)]],
    maxAmount: [''],
  });

  protected readonly myProxyMax = signal<number | null>(null);

  private liveSub?: Subscription;
  private countdownTimer?: ReturnType<typeof setInterval>;
  private pendingBidKey: string | null = null;
  protected auctionId = '';

  ngOnInit(): void {
    this.auctionId = this.route.snapshot.paramMap.get('id') ?? '';
    this.countdownTimer = setInterval(() => this.now.set(Date.now()), 1000);
    void this.auth.init().then(() => {
      this.guestMode.set(!this.auth.authenticated());
      this.loadAuction();
      this.loadBids();
      if (!this.guestMode() && this.auth.authenticated()) {
        this.loadProxyBid();
        this.connectLive();
      } else {
        this.loading.set(false);
        this.feedStatus.set('ended');
      }
    });
  }

  ngOnDestroy(): void {
    this.liveSub?.unsubscribe();
    if (this.countdownTimer) {
      clearInterval(this.countdownTimer);
    }
  }

  get currentUserId(): string | undefined {
    return this.auth.userId() ?? undefined;
  }

  canManage(item: Auction): boolean {
    return (
      this.auth.hasRealmRole('ADMIN') ||
      (this.auth.hasRealmRole('SELLER') && item.sellerId === this.currentUserId)
    );
  }

  goToBidsPage(next: number): void {
    this.bidsPage.set(next);
    this.loadBids();
  }

  reserveLabel(): string | null {
    const item = this.auction();
    if (!item) {
      return null;
    }
    return reserveStatusLabel(item, this.isOwnAuction());
  }

  toggleWatch(): void {
    const item = this.auction();
    if (!item || this.guestMode()) {
      return;
    }
    this.auctionService.toggleWatch(item.id).subscribe({
      next: ({ watched }) => {
        this.auction.update((a) => (a ? { ...a, watched } : a));
      },
    });
  }

  goToEventsPage(next: number): void {
    this.eventsPage.set(next);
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

  loadAuction(options: { showLoading?: boolean } = {}): void {
    const showLoading = options.showLoading ?? true;
    if (showLoading) {
      this.loading.set(true);
    }
    this.error.set(null);
    const request = this.guestMode()
      ? this.auctionService.getPublicEnded(this.auctionId)
      : this.auctionService.get(this.auctionId);
    request.subscribe({
      next: (auction) => {
        this.auction.set(auction);
        this.syncLeaderFromAuction(auction);
        this.patchBidFormMinimum(auction);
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

  loadProxyBid(): void {
    this.bidService.getProxyBid(this.auctionId).subscribe({
      next: (proxy) => this.myProxyMax.set(proxy.maxAmount),
      error: () => this.myProxyMax.set(null),
    });
  }

  loadBids(): void {
    const request = this.guestMode()
      ? this.bidService.listPublicByAuctionPage(this.auctionId, this.bidsPage(), BIDS_PAGE_SIZE)
      : this.bidService.listByAuctionPage(this.auctionId, this.bidsPage(), BIDS_PAGE_SIZE);
    request.subscribe({
      next: (page) => {
        this.bids.set(page.content);
        this.bidsPage.set(page.page);
        this.bidsTotalPages.set(Math.max(page.totalPages, 1));
        this.bidsTotalElements.set(page.totalElements);
        const item = this.auction();
        if (!item?.leadingBidderId && !item?.winningBidderId && page.content.length > 0) {
          const leader = page.content.reduce<Bid | null>(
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
      error: (err: unknown) => {
        if (this.auction()?.status === 'ENDED') {
          return;
        }
        this.feedStatus.set('disconnected');
        const message =
          err instanceof Error
            ? err.message
            : 'Live feed disconnected. Sign in again and refresh the page.';
        this.actionError.set(message);
      },
    });
  }

  startAuction(): void {
    this.confirmEnd.set(false);
    this.runAction(() => this.auctionService.start(this.auctionId));
  }

  requestEndAuction(): void {
    if (!this.confirmEnd()) {
      this.confirmEnd.set(true);
      return;
    }
    this.confirmEnd.set(false);
    this.runAction(() => this.auctionService.end(this.auctionId));
  }

  cancelEndConfirm(): void {
    this.confirmEnd.set(false);
  }

  placeBid(): void {
    const auction = this.auction();
    if (!auction || this.bidForm.invalid || this.placingBid()) {
      this.bidForm.markAllAsTouched();
      return;
    }

    const amount = this.bidForm.controls.amount.value;
    const maxRaw = this.bidForm.controls.maxAmount.value;
    const maxAmount = maxRaw !== '' && maxRaw != null ? Number(maxRaw) : undefined;
    const minBid = minimumNextBid(auction);
    if (amount < minBid) {
      this.actionError.set(
        `Bid must be at least $${minBid} (current $${auction.currentPrice} + increment $${auction.minBidIncrement ?? 1})`
      );
      return;
    }
    if (maxAmount != null && maxAmount < amount) {
      this.actionError.set('Maximum bid must be at least your bid amount.');
      return;
    }

    if (!this.pendingBidKey) {
      this.pendingBidKey = newIdempotencyKey();
    }

    this.placingBid.set(true);
    this.actionError.set(null);
    this.bidService
      .place({ auctionId: this.auctionId, amount, maxAmount }, this.pendingBidKey)
      .subscribe({
      next: (bid) => {
        this.placingBid.set(false);
        this.pendingBidKey = null;
        if (bid.status === 'PENDING') {
          this.actionError.set('Bid received, but the auction is slow to answer. It will show up here if it is accepted.');
          return;
        }
        this.upsertBid(bid);
        this.patchAuctionFromBid(bid.amount, bid.bidderId);
        if (maxAmount != null) {
          this.myProxyMax.set(maxAmount);
        }
        this.loadAuction({ showLoading: false });
        this.loadBids();
      },
      error: (err) => {
        this.actionError.set(err?.error?.message ?? 'Bid rejected.');
        this.placingBid.set(false);
      },
    });
  }

  isLeadingBid(bid: Bid): boolean {
    const item = this.auction();
    const leaderId = this.displayLeaderId();
    if (!item || !leaderId) {
      return false;
    }
    return bid.bidderId === leaderId && bid.amount === item.currentPrice;
  }

  eventTrackId(event: LiveNotification): string {
    const payload = event.payload as Record<string, unknown>;
    if (event.type === 'BID_PLACED' && typeof payload['bidId'] === 'string') {
      return `${event.type}-${payload['bidId']}`;
    }
    return `${event.type}-${event.timestamp}`;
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
      case 'AUCTION_EXTENDED':
        return `End time extended to ${payload['endsAt'] ?? '—'}`;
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
        this.patchBidFormMinimum(auction);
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
      const payload = event.payload as {
        bidId?: string;
        bidderId?: string;
        amount?: number;
        placedAt?: string;
      };
      const bid = this.bidFromLivePayload(payload);
      if (bid) {
        this.upsertBid(bid);
      }
      const nextPrice = payload.amount;
      if (typeof nextPrice === 'number' && payload.bidderId) {
        this.patchAuctionFromBid(nextPrice, payload.bidderId);
      }
    }

    if (event.type === 'AUCTION_PRICE_UPDATED') {
      const payload = event.payload as { currentPrice?: number; leadingBidderId?: string };
      if (typeof payload.currentPrice === 'number') {
        const leadingBidderId = payload.leadingBidderId ?? auction.leadingBidderId;
        const next = {
          ...auction,
          currentPrice: payload.currentPrice,
          status: 'LIVE' as const,
          leadingBidderId,
        };
        this.auction.set(next);
        this.syncLeaderFromAuction(next);
        this.patchBidFormMinimum(next);
      }
    }

    if (event.type === 'AUCTION_STARTED') {
      this.auction.set({ ...auction, status: 'LIVE' });
    }

    if (event.type === 'AUCTION_EXTENDED') {
      const payload = event.payload as { endsAt?: string };
      if (payload.endsAt) {
        const auction = this.auction();
        if (auction) {
          this.auction.set({ ...auction, endsAt: payload.endsAt });
        }
      }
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
      this.confirmEnd.set(false);
      this.loadAuction({ showLoading: false });
      this.loadBids();
    }
  }

  private bidFromLivePayload(payload: {
    bidId?: string;
    bidderId?: string;
    amount?: number;
    placedAt?: string;
  }): Bid | null {
    if (!payload.bidId || !payload.bidderId || typeof payload.amount !== 'number') {
      return null;
    }
    return {
      id: payload.bidId,
      auctionId: this.auctionId,
      bidderId: payload.bidderId,
      amount: payload.amount,
      placedAt: payload.placedAt ?? new Date().toISOString(),
    };
  }

  private upsertBid(bid: Bid): void {
    if (this.bidsPage() !== 0) {
      return;
    }
    this.bids.update((list) => {
      if (list.some((existing) => existing.id === bid.id)) {
        return list;
      }
      this.bidsTotalElements.update((n) => n + 1);
      return [bid, ...list].sort(
        (a, b) => new Date(b.placedAt).getTime() - new Date(a.placedAt).getTime()
      );
    });
  }

  private patchAuctionFromBid(amount: number, leadingBidderId: string): void {
    const auction = this.auction();
    if (!auction) {
      return;
    }
    const next = {
      ...auction,
      currentPrice: amount,
      leadingBidderId,
      status: 'LIVE' as const,
    };
    this.auction.set(next);
    this.syncLeaderFromAuction(next);
    this.patchBidFormMinimum(next);
  }

  private patchBidFormMinimum(auction: Auction): void {
    this.bidForm.patchValue({ amount: minimumNextBid(auction) });
  }

  private syncLeaderFromAuction(auction: Auction): void {
    const leader =
      auction.status === 'ENDED'
        ? (auction.winningBidderId ?? auction.leadingBidderId)
        : auction.leadingBidderId;
    this.leaderBidderId.set(leader ?? null);
  }
}
