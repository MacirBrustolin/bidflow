import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

import { REALM_ROLES } from '../../core/auth/role-info';

@Component({
  selector: 'app-permissions-panel',
  imports: [RouterLink],
  template: `
    <aside class="permissions-panel card">
      <h2>How roles work</h2>
      <p class="intro">
        BidFlow uses account roles from Keycloak. You need <strong>Seller</strong> to list items;
        <strong>Bidder</strong> is separate and only applies on other people’s live auctions.
      </p>
      <ul class="role-list">
        @for (role of roles; track role.id) {
          <li>
            <span class="role-name">{{ role.label }}</span>
            <p>{{ role.description }}</p>
          </li>
        }
      </ul>
      <p class="footnote">
        Demo accounts: <code>seller1</code>, <code>bidder1</code>, <code>admin1</code> (password
        <code>password</code>).
        <a routerLink="/login">Sign in</a> to switch roles.
      </p>
    </aside>
  `,
  styles: `
    .permissions-panel {
      display: flex;
      flex-direction: column;
      gap: 0.85rem;
    }

    .permissions-panel h2 {
      font-size: 1rem;
      margin: 0;
    }

    .intro,
    .footnote {
      margin: 0;
      font-size: 0.9rem;
      color: var(--muted);
      line-height: 1.5;
    }

    .role-list {
      list-style: none;
      margin: 0;
      padding: 0;
      display: flex;
      flex-direction: column;
      gap: 0.65rem;
    }

    .role-list li {
      padding: 0.75rem 0.85rem;
      border-radius: 0.75rem;
      border: 1px solid var(--border);
      background: rgba(var(--brand-dark-rgb), 0.35);
    }

    .role-name {
      display: inline-block;
      font-weight: 700;
      color: var(--text);
      margin-bottom: 0.25rem;
    }

    .role-list p {
      margin: 0;
      font-size: 0.85rem;
      color: var(--muted);
      line-height: 1.45;
    }

    .footnote a {
      color: var(--accent);
    }
  `,
})
export class PermissionsPanelComponent {
  protected readonly roles = REALM_ROLES;
}
