import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { AuthService } from '../auth/auth.service';
import { LiveFeedEvent } from '../models/live-feed-event.model';
import { LiveNotification } from '../models/live-notification.model';

@Injectable({ providedIn: 'root' })
export class LiveEventsService {
  private readonly auth = inject(AuthService);

  watchAuction(auctionId: string): Observable<LiveFeedEvent> {
    return new Observable((subscriber) => {
      let client: import('@stomp/stompjs').Client | null = null;
      let active = true;

      void (async () => {
        try {
          await this.auth.init();
          if (!this.auth.authenticated()) {
            subscriber.error(new Error('Sign in required for the live auction feed.'));
            return;
          }
          await this.auth.ensureToken();

          const token = this.auth.instance.token?.trim();

          if (!token) {
            subscriber.error(new Error('Authentication token is not available.'));
            return;
          }

          const [{ Client }, { default: SockJS }] = await Promise.all([
            import('@stomp/stompjs'),
            import('sockjs-client'),
          ]);

          if (!active) {
            return;
          }

          client = new Client({
            webSocketFactory: () => new SockJS(environment.wsUrl),
            connectHeaders: {
              Authorization: `Bearer ${token}`,
            },
            reconnectDelay: 5000,
            heartbeatIncoming: 10000,
            heartbeatOutgoing: 10000,
            debug: (msg) => console.log(msg),
            onConnect: () => {
              subscriber.next({ kind: 'connected' });
              client?.subscribe(`/topic/auctions/${auctionId}`, (message) => {
                subscriber.next({
                  kind: 'notification',
                  data: JSON.parse(message.body) as LiveNotification,
                });
              });
            },
            onDisconnect: () => {
              subscriber.next({ kind: 'disconnected' });
            },
            onStompError: (frame) => {
              subscriber.next({ kind: 'disconnected' });
              subscriber.error(frame.headers['message'] ?? 'STOMP error');
            },
            onWebSocketClose: () => {
              subscriber.next({ kind: 'disconnected' });
            },
            onWebSocketError: (event) => {
              subscriber.next({ kind: 'disconnected' });
              subscriber.error(event);
            },
          });

          client.activate();
        } catch (error) {
          subscriber.error(error);
        }
      })();

      return () => {
        active = false;
        void client?.deactivate();
      };
    });
  }
}
