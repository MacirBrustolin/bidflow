export type AuctionStatus = 'DRAFT' | 'LIVE' | 'ENDED';

export type AuctionSort = 'NEWEST' | 'ENDING_SOON' | 'PRICE_HIGH' | 'PRICE_LOW';

export interface Auction {
  id: string;
  title: string;
  description: string | null;
  sellerId: string;
  status: AuctionStatus;
  startingPrice: number;
  currentPrice: number;
  leadingBidderId: string | null;
  winningBidderId: string | null;
  winningBidId: string | null;
  createdAt: string;
  startedAt: string | null;
  endedAt: string | null;
  endsAt: string | null;
  minBidIncrement: number;
  hasReserve: boolean;
  reservePrice: number | null;
  reserveMet: boolean | null;
  watched: boolean;
}

export interface CreateAuctionRequest {
  title: string;
  description?: string;
  startingPrice: number;
  minBidIncrement?: number;
  reservePrice?: number;
  endsAt?: string;
}

export interface UpdateAuctionRequest {
  title?: string;
  description?: string;
  startingPrice?: number;
  minBidIncrement?: number;
  reservePrice?: number;
  endsAt?: string;
}

export function minimumNextBid(auction: Pick<Auction, 'currentPrice' | 'minBidIncrement'>): number {
  return auction.currentPrice + (auction.minBidIncrement ?? 1);
}

export function reserveStatusLabel(auction: Auction, isSeller: boolean): string | null {
  if (!auction.hasReserve) {
    return null;
  }
  if (auction.status !== 'ENDED') {
    return isSeller && auction.reservePrice != null
      ? `Reserve $${auction.reservePrice}`
      : 'Reserve price set';
  }
  if (auction.reserveMet === false) {
    return 'Reserve not met — no sale';
  }
  if (auction.reserveMet === true) {
    return isSeller && auction.reservePrice != null ? `Reserve met ($${auction.reservePrice})` : 'Reserve met';
  }
  return null;
}
