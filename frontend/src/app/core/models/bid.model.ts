export interface Bid {
  id: string;
  auctionId: string;
  bidderId: string;
  amount: number;
  placedAt: string;
}

export interface PlaceBidRequest {
  auctionId: string;
  amount: number;
}
