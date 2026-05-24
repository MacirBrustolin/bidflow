import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { LiveNotification } from '../models/live-notification.model';

@Injectable({ providedIn: 'root' })
export class LiveEventsService {
  watchAuction(auctionId: string): Observable<LiveNotification> {
    return new Observable((subscriber) => {
      let client: import('@stomp/stompjs').Client | null = null;
      let active = true;

      void (async () => {
        try {
          const [{ Client }, { default: SockJS }] = await Promise.all([
            import('@stomp/stompjs'),
            import('sockjs-client'),
          ]);

          if (!active) {
            return;
          }

          client = new Client({
            webSocketFactory: () => new SockJS(environment.wsUrl) as WebSocket,
            reconnectDelay: 5000,
            heartbeatIncoming: 10000,
            heartbeatOutgoing: 10000,
            debug: () => undefined,
            onConnect: () => {
              client?.subscribe(`/topic/auctions.${auctionId}`, (message) => {
                subscriber.next(JSON.parse(message.body) as LiveNotification);
              });
            },
            onStompError: (frame) => {
              subscriber.error(frame.headers['message'] ?? 'STOMP error');
            },
            onWebSocketError: (event) => subscriber.error(event),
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
