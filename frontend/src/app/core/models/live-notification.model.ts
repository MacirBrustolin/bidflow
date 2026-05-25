export type LiveEventType =
  | 'BID_PLACED'
  | 'AUCTION_STARTED'
  | 'AUCTION_ENDED'
  | 'AUCTION_PRICE_UPDATED'
  | 'AUCTION_EXTENDED'
  | 'AUCTION_CREATED';

export interface LiveNotification<T = unknown> {
  type: LiveEventType;
  payload: T;
  timestamp: string;
}
