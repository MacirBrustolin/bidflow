import 'zone.js';

import { bootstrapApplication } from '@angular/platform-browser';

import { appConfig } from './app/app.config';
import { App } from './app/app';

// sockjs-client expects Node's `global` — without this the main bundle throws before Angular boots.
(globalThis as unknown as { global: typeof globalThis }).global = globalThis;

function showBootstrapError(error: unknown): void {
  console.error(error);
  const root = document.querySelector('app-root');
  const message = error instanceof Error ? error.message : String(error);
  if (root) {
    root.innerHTML = `
      <div style="padding:2rem;font-family:system-ui;color:#fecaca;background:#020617;max-width:640px;margin:0 auto">
        <h2 style="color:#e2e8f0">BidFlow failed to start</h2>
        <pre style="white-space:pre-wrap;color:#fca5a5">${message}</pre>
        <p style="color:#94a3b8">Open DevTools (F12) → Console for the full stack trace.</p>
      </div>`;
  }
}

bootstrapApplication(App, appConfig).catch(showBootstrapError);
