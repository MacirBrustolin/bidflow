import { Component, input } from '@angular/core';

import { RoleInfo, roleInfoFor } from '../../core/auth/role-info';

@Component({
  selector: 'app-role-badges',
  template: `
    <div class="role-badges" [class.compact]="compact()">
      @for (role of displayRoles(); track role.id) {
        <span class="role-badge" [attr.data-role]="role.id" [title]="role.description">
          {{ role.label }}
        </span>
      }
    </div>
  `,
  styles: `
    .role-badges {
      display: flex;
      flex-wrap: wrap;
      gap: 0.4rem;
    }

    .role-badges.compact .role-badge {
      font-size: 0.7rem;
      padding: 0.15rem 0.45rem;
    }

    .role-badge {
      display: inline-flex;
      align-items: center;
      padding: 0.2rem 0.55rem;
      border-radius: 999px;
      font-size: 0.75rem;
      font-weight: 700;
      letter-spacing: 0.02em;
      border: 1px solid transparent;
    }

    .role-badge[data-role='SELLER'] {
      background: rgba(250, 204, 21, 0.15);
      color: #fde68a;
      border-color: rgba(250, 204, 21, 0.35);
    }

    .role-badge[data-role='BIDDER'] {
      background: rgba(var(--brand-primary-rgb), 0.15);
      color: var(--brand-accent);
      border-color: rgba(var(--brand-primary-rgb), 0.35);
    }

    .role-badge[data-role='ADMIN'] {
      background: rgba(var(--brand-purple-rgb), 0.15);
      color: #c4b5fd;
      border-color: rgba(var(--brand-purple-rgb), 0.35);
    }
  `,
})
export class RoleBadgesComponent {
  readonly roleIds = input<string[]>([]);
  readonly compact = input(false);

  protected displayRoles(): RoleInfo[] {
    const ids = this.roleIds();
    const known = ids
      .map((id) => roleInfoFor(id))
      .filter((role): role is RoleInfo => role != null);
    if (known.length > 0) {
      return known;
    }
    return ids.map((id) => ({ id, label: id, description: id }));
  }
}
