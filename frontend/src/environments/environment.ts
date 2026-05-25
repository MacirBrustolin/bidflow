export const environment = {
  production: false,
  apiUrl: '/api',
  wsUrl: '/ws',
  keycloak: {
    realm: 'bidflow',
    clientId: 'bidflow-web',
    /** Proxied to Keycloak — same origin in dev (ng serve) and in the frontend pod (nginx). */
    tokenUrl: '/auth/realms/bidflow/protocol/openid-connect/token',
    /** Base URL for keycloak-js (token refresh); resolved at runtime from the browser origin. */
    url: '/auth',
  },
};
