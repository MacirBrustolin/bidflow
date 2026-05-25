export const WS_RECONNECT_BASE_MS = 1_000;
export const WS_RECONNECT_MAX_MS = 30_000;

/** Exponential backoff delay for WebSocket/STOMP reconnect attempts. */
export function wsReconnectDelayMs(attempt: number): number {
  const exponent = Math.max(0, attempt);
  return Math.min(WS_RECONNECT_MAX_MS, WS_RECONNECT_BASE_MS * 2 ** exponent);
}
