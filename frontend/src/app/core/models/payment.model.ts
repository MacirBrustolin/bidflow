export type PaymentStatus = 'INITIATED' | 'PROCESSING' | 'SUCCEEDED' | 'FAILED';

export interface Payment {
  id: string;
  orderId: string;
  auctionId: string;
  buyerId: string;
  sellerId: string;
  amount: number;
  status: PaymentStatus;
  gatewayReference: string | null;
  createdAt: string;
  completedAt: string | null;
}
