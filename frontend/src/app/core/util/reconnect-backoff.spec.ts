import { describe, expect, it } from 'vitest';

import { WS_RECONNECT_MAX_MS, wsReconnectDelayMs } from './reconnect-backoff';

describe('wsReconnectDelayMs', () => {
  it('starts at base delay', () => {
    expect(wsReconnectDelayMs(0)).toBe(1_000);
  });

  it('doubles each attempt until capped', () => {
    expect(wsReconnectDelayMs(1)).toBe(2_000);
    expect(wsReconnectDelayMs(2)).toBe(4_000);
    expect(wsReconnectDelayMs(4)).toBe(16_000);
    expect(wsReconnectDelayMs(5)).toBe(WS_RECONNECT_MAX_MS);
    expect(wsReconnectDelayMs(10)).toBe(WS_RECONNECT_MAX_MS);
  });
});
