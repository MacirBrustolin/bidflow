export type AuctionStatus = 'DRAFT' | 'LIVE' | 'ENDED';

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
}

export interface CreateAuctionRequest {
  title: string;
  description?: string;
  startingPrice: number;
}
