export const environment = {
  production: true,
  apiUrl: '/api',
  wsUrl: '/ws',
  keycloak: {
    realm: 'bidflow',
    clientId: 'bidflow-web',
    tokenUrl: '/auth/realms/bidflow/protocol/openid-connect/token',
    url: '/auth',
  },
};
