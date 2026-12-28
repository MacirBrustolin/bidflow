package com.bidflow.notification.websocket;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Leva cada mensagem a todas as réplicas, por um canal do Redis.
 * <p>
 * O evento do Kafka chega a uma réplica só, mas a conexão WebSocket da pessoa pode estar em outra. Quem recebe
 * o evento publica no canal, e cada réplica entrega às conexões que são dela, inclusive a que publicou.
 */
@Component
public class LiveMessageRelay implements MessageListener {

    public static final ChannelTopic TOPIC = new ChannelTopic("notification-service:live");

    private static final Logger log = LoggerFactory.getLogger(LiveMessageRelay.class);

    private final StringRedisTemplate redis;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;

    public LiveMessageRelay(StringRedisTemplate redis, SimpMessagingTemplate messagingTemplate, ObjectMapper objectMapper) {
        this.redis = redis;
        this.messagingTemplate = messagingTemplate;
        this.objectMapper = objectMapper;
    }

    public void sendToAll(String destination, Object payload) {
        publish(new LiveMessage(null, destination, payload));
    }

    public void sendToUser(String userId, String destination, Object payload) {
        publish(new LiveMessage(userId, destination, payload));
    }

    private void publish(LiveMessage message) {
        try {
            var receivers = redis.convertAndSend(TOPIC.getTopic(), objectMapper.writeValueAsString(message));
            if (receivers != null && receivers > 0) {
                return;
            }
            log.warn("No replica is listening to Redis, delivering only to local connections");
        } catch (DataAccessException ex) {
            // Um erro aqui faria o Kafka repetir o evento. O aviso na tela não vale isso: a notificação já está no banco.
            log.warn("Redis is unavailable, delivering only to local connections: {}", ex.getMessage());
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Live message cannot be written as JSON", ex);
        }
        deliver(message);
    }

    /** Chamado em cada réplica, para cada mensagem do canal. */
    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            deliver(objectMapper.readValue(message.getBody(), LiveMessage.class));
        } catch (IOException ex) {
            log.error("Discarding an unreadable live message", ex);
        }
    }

    private void deliver(LiveMessage message) {
        if (message.userId() == null) {
            messagingTemplate.convertAndSend(message.destination(), message.payload());
        } else {
            messagingTemplate.convertAndSendToUser(message.userId(), message.destination(), message.payload());
        }
    }
}
