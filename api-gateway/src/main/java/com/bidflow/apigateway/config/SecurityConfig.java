package com.bidflow.apigateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    SecurityWebFilterChain gatewaySecurity(ServerHttpSecurity http) {
        http.cors(Customizer.withDefaults())
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .authorizeExchange(auth ->
                        auth.pathMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                                // O Prometheus lê as métricas de dentro do cluster. O Ingress só leva /api e /ws para fora.
                                .pathMatchers("/actuator/prometheus").permitAll()
                                .pathMatchers("/actuator/health/**", "/**/actuator/health", "/**/actuator/info").permitAll()
                                .pathMatchers("/*/actuator/**").hasAuthority("SCOPE_monitoring")
                                .pathMatchers("/auth/**", "/ws/**").permitAll()
                                .pathMatchers(HttpMethod.GET, "/api/auctions/public", "/api/auctions/public/**")
                                .permitAll()
                                .pathMatchers(HttpMethod.GET, "/api/bids/public", "/api/bids/public/**")
                                .permitAll()
                                .anyExchange().authenticated()
                )
                .oauth2ResourceServer(oauth2 ->
                        oauth2.jwt(Customizer.withDefaults())
                );

        return http.build();
    }
}
