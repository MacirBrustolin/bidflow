export type OrderStatus = 'PENDING_PAYMENT' | 'PAID' | 'CANCELLED';

export interface AuctionOrder {
  id: string;
  auctionId: string;
  sellerId: string;
  sellerUsername: string | null;
  buyerId: string;
  buyerUsername: string | null;
  amount: number;
  status: OrderStatus;
  createdAt: string;
  paidAt: string | null;
}
