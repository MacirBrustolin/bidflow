package com.bidflow.notification.config;

import com.bidflow.notification.websocket.LiveMessageRelay;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.data.redis.listener.adapter.RedisListenerExecutionFailedException;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@Configuration
public class RedisPubSubConfig {

    private static final Logger log = LoggerFactory.getLogger(RedisPubSubConfig.class);
    private static final long RETRY_SECONDS = 5;

    @Bean
    RedisMessageListenerContainer liveMessageListener(RedisConnectionFactory connectionFactory, LiveMessageRelay relay) {
        var container = new RetryingListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(relay, LiveMessageRelay.TOPIC);
        return container;
    }

    /**
     * O container do Spring volta sozinho quando a conexão cai, mas desiste quando o Redis já está fora na partida,
     * e isso impediria o serviço de iniciar. Aqui a primeira conexão também é tentada de novo.
     */
    private static class RetryingListenerContainer extends RedisMessageListenerContainer {

        private volatile boolean destroyed;

        @Override
        public void start() {
            try {
                super.start();
            } catch (RedisListenerExecutionFailedException ex) {
                log.warn("Could not subscribe to Redis, trying again in {} s: {}", RETRY_SECONDS, ex.getMessage());
                stop();
                CompletableFuture.delayedExecutor(RETRY_SECONDS, TimeUnit.SECONDS).execute(() -> {
                    if (!destroyed) {
                        start();
                    }
                });
            }
        }

        @Override
        public void destroy() throws Exception {
            destroyed = true;
            super.destroy();
        }
    }
}
