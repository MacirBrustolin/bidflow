import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { AuthService } from '../auth/auth.service';
import { LiveFeedEvent } from '../models/live-feed-event.model';
import { LiveNotification } from '../models/live-notification.model';
import { wsReconnectDelayMs } from '../util/reconnect-backoff';
import { createSockJS, createStompClient } from '../websocket/stomp-sockjs';

@Injectable({ providedIn: 'root' })
export class LiveEventsService {
  private readonly auth = inject(AuthService);

  watchAuction(auctionId: string): Observable<LiveFeedEvent> {
    return new Observable((subscriber) => {
      let client: ReturnType<typeof createStompClient> | null = null;
      let active = true;
      let reconnectAttempt = 0;

      const bumpReconnectDelay = (): void => {
        if (!client) {
          return;
        }
        client.reconnectDelay = wsReconnectDelayMs(reconnectAttempt);
        reconnectAttempt += 1;
      };

      const connect = async (): Promise<void> => {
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

        if (!active) {
          return;
        }

        const wsUrl = environment.wsUrl.startsWith('/')
          ? `${window.location.origin}${environment.wsUrl}`
          : environment.wsUrl;

        const reconnectDelay = wsReconnectDelayMs(reconnectAttempt);
        reconnectAttempt += 1;

        client = createStompClient({
          webSocketFactory: () => createSockJS(wsUrl),
          connectHeaders: {
            Authorization: `Bearer ${token}`,
          },
          reconnectDelay,
          heartbeatIncoming: 10000,
          heartbeatOutgoing: 10000,
          debug: (msg) => console.debug('[stomp]', msg),
          onConnect: () => {
            reconnectAttempt = 0;
            if (client) {
              client.reconnectDelay = wsReconnectDelayMs(0);
            }
            subscriber.next({ kind: 'connected' });
            client?.subscribe(`/topic/auctions/${auctionId}`, (message) => {
              subscriber.next({
                kind: 'notification',
                data: JSON.parse(message.body) as LiveNotification,
              });
            });
          },
          onDisconnect: () => {
            if (active) {
              bumpReconnectDelay();
              subscriber.next({ kind: 'disconnected' });
            }
          },
          onStompError: (frame) => {
            console.error('[stomp] broker error', frame.headers, frame.body);
            if (!active) {
              return;
            }
            bumpReconnectDelay();
            subscriber.next({ kind: 'disconnected' });
            const message =
              frame.headers['message'] ?? frame.body ?? 'STOMP connection rejected';
            if (/jwt|authorization|token/i.test(message)) {
              subscriber.error(new Error(`${message}. Sign out and sign in again.`));
            }
          },
          onWebSocketClose: () => {
            if (active) {
              bumpReconnectDelay();
              subscriber.next({ kind: 'disconnected' });
            }
          },
          onWebSocketError: (event) => {
            console.error('[stomp] transport error', event);
            if (active) {
              bumpReconnectDelay();
              subscriber.next({ kind: 'disconnected' });
            }
          },
        });

        client.activate();
      };

      void connect().catch((error) => subscriber.error(error));

      return () => {
        active = false;
        void client?.deactivate();
      };
    });
  }
}
