package com.bidflow.bid.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;

/**
 * Identidade própria do bid-service (OAuth2 client credentials): ele troca o seu segredo por um token no Keycloak,
 * guarda o token em memória e pede outro quando está para vencer.
 */
@Configuration
public class ServiceIdentityConfig {

    /**
     * Nome do registro em spring.security.oauth2.client.registration
     */
    private static final String REGISTRATION_ID = "bid-service";

    @Bean
    OAuth2ClientHttpRequestInterceptor serviceTokenInterceptor(
            ClientRegistrationRepository registrations,
            OAuth2AuthorizedClientService authorizedClients
    ) {
        var interceptor = new OAuth2ClientHttpRequestInterceptor(
                new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, authorizedClients));
        interceptor.setClientRegistrationIdResolver(request -> REGISTRATION_ID);
        // Por padrão o token seria guardado por usuário logado. Ele é do serviço, então o dono é sempre o mesmo.
        Authentication service = new AnonymousAuthenticationToken(
                REGISTRATION_ID, REGISTRATION_ID, AuthorityUtils.createAuthorityList("ROLE_SERVICE"));
        interceptor.setPrincipalResolver(request -> service);
        return interceptor;
    }
}
