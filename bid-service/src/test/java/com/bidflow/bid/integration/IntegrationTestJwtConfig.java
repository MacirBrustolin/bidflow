package com.bidflow.bid.integration;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.util.List;
import java.util.Map;

@TestConfiguration
@Profile("integration-test")
public class IntegrationTestJwtConfig {

    @Bean
    @Primary
    JwtDecoder jwtDecoder() {
        return token -> {
            var value = token == null ? "" : token.replace("Bearer ", "").trim();
            if (value.contains("bidder")) {
                return jwtFor("bidder-1", List.of("BIDDER"));
            }
            if (value.contains("seller")) {
                return jwtFor("seller-1", List.of("SELLER"));
            }
            return jwtFor("integration-test", List.of());
        };
    }

    private static Jwt jwtFor(String subject, List<String> roles) {
        return Jwt.withTokenValue(subject)
                .header("alg", "none")
                .subject(subject)
                .claim("email", subject + "@example.com")
                .claim("preferred_username", subject.replace("-", ""))
                .claim("realm_access", Map.of("roles", roles))
                .build();
    }
}
