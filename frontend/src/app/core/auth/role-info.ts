export interface RoleInfo {
  id: string;
  label: string;
  description: string;
}

export const REALM_ROLES: RoleInfo[] = [
  {
    id: 'SELLER',
    label: 'Seller',
    description: 'Create auctions, start live sessions, and end listings.',
  },
  {
    id: 'BIDDER',
    label: 'Bidder',
    description: 'Place bids on live auctions run by other sellers.',
  },
  {
    id: 'ADMIN',
    label: 'Admin',
    description: 'Manage any auction and use all seller and bidder actions.',
  },
];

export function roleInfoFor(id: string): RoleInfo | undefined {
  return REALM_ROLES.find((role) => role.id === id);
}
