export interface UserNotification {
  id: string;
  type: string;
  title: string;
  body: string;
  auctionId: string | null;
  orderId: string | null;
  read: boolean;
  createdAt: string;
}
