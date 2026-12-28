package com.bidflow.bid.infrastructure.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;

import java.time.Duration;

@Configuration
public class HttpTimeoutConfig {

    /**
     * Para toda chamada HTTP deste serviço: sem um tempo limite, um servidor que não responde prende a thread para sempre.
     * O gateway desiste em 5 s. Precisamos desistir antes, para responder que o lance ficou pendente.
     */
    @Bean
    ClientHttpRequestFactory requestFactoryWithTimeouts(
            @Value("${bidflow.http.connect-timeout:1s}") Duration connectTimeout,
            @Value("${bidflow.http.read-timeout:2s}") Duration readTimeout
    ) {
        return ClientHttpRequestFactoryBuilder.detect().build(ClientHttpRequestFactorySettings.defaults()
                .withConnectTimeout(connectTimeout)
                .withReadTimeout(readTimeout));
    }
}
