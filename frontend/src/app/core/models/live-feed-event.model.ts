import { LiveNotification } from './live-notification.model';

export type LiveFeedEvent =
  | { kind: 'connected' }
  | { kind: 'disconnected' }
  | { kind: 'notification'; data: LiveNotification };
