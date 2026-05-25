import { Client } from '@stomp/stompjs';
import SockJSImport from 'sockjs-client';

type SockJSConstructor = new (
  url: string,
  _reserved?: string | string[] | null,
  options?: object
) => WebSocket;

/** sockjs-client is CommonJS; default vs namespace differs between dev and production bundles. */
const SockJS: SockJSConstructor =
  (SockJSImport as unknown as { default?: SockJSConstructor }).default ??
  (SockJSImport as unknown as SockJSConstructor);

export function createSockJS(url: string): WebSocket {
  return new SockJS(url) as unknown as WebSocket;
}

export function createStompClient(config: ConstructorParameters<typeof Client>[0]): Client {
  return new Client(config);
}
