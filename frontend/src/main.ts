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
      <div style="padding:2rem;font-family:Inter,system-ui;color:#fecaca;background:#0b1426;max-width:640px;margin:0 auto">
        <h2 style="color:#f1f3f6">bidflow não iniciou</h2>
        <pre style="white-space:pre-wrap;color:var(--error-muted)">${message}</pre>
        <p style="color:#8b9cb8">Abra o DevTools (F12) → Console para o stack trace completo.</p>
      </div>`;
  }
}

bootstrapApplication(App, appConfig).catch(showBootstrapError);
