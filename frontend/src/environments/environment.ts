export const environment = {
  production: false,
  apiUrl: '/api',
  wsUrl: '/ws',
  keycloak: {
    realm: 'bidflow',
    clientId: 'bidflow-web',
    /** Proxied to keycloak.local — avoids CORS from the dev server */
    tokenUrl: '/auth/realms/bidflow/protocol/openid-connect/token',
  },
};
