package com.bidflow.notification.security;

import com.bidflow.notification.websocket.UserNotificationBroadcaster;
import jakarta.annotation.Nonnull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Confere tudo o que um cliente envia pelo WebSocket. As regras HTTP do SecurityConfig só valem para abrir a conexão.
 * <p>
 * Uma exceção aqui devolve um erro ao cliente e encerra a conexão dele.
 */
@Component
public class JwtStompChannelInterceptor
        implements ChannelInterceptor {

    private static final Logger log = LoggerFactory.getLogger(JwtStompChannelInterceptor.class);

    /**
     * Um id exato, porque o broker aceita curingas: /topic/** receberia as mensagens de todos.
     */
    private static final Pattern AUCTION_TOPIC = Pattern.compile("/topic/auctions/[0-9a-fA-F-]{36}");

    /**
     * O Spring entrega este destino só às conexões do próprio usuário.
     */
    private static final String OWN_NOTIFICATIONS = "/user" + UserNotificationBroadcaster.DESTINATION;

    private final JwtDecoder jwtDecoder;

    public JwtStompChannelInterceptor(
            JwtDecoder jwtDecoder
    ) {
        this.jwtDecoder = jwtDecoder;
    }

    @Override
    public Message<?> preSend(
            @Nonnull Message<?> message,
            @Nonnull MessageChannel channel
    ) {

        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }

        // Pelo tipo, e não pelo comando: no protocolo, CONNECT e STOMP são dois nomes para a mesma coisa
        SimpMessageType type = accessor.getMessageType();
        if (type == SimpMessageType.CONNECT) {
            authenticate(accessor);
        } else if (type == SimpMessageType.SUBSCRIBE) {
            authorizeSubscription(accessor);
        } else if (type == SimpMessageType.MESSAGE) {
            // Só o servidor publica. Quem quer dar um lance usa a API.
            throw refused(accessor, "Clients cannot send messages");
        }
        return message;
    }

    private void authenticate(StompHeaderAccessor accessor) {
        final String authorization = accessor.getFirstNativeHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new MessageDeliveryException("Missing Authorization header");
        }

        String token = authorization.substring(7);

        try {
            final Jwt jwt = jwtDecoder.decode(token);
            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(jwt.getSubject(), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
            accessor.setUser(auth);

        } catch (Exception ex) {
            throw new MessageDeliveryException("Invalid JWT token");
        }
    }

    /**
     * Uma lista do que pode, e não do que não pode: um destino novo nasce fechado.
     */
    private static void authorizeSubscription(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        boolean allowed = accessor.getUser() != null
                && destination != null
                && (destination.equals(OWN_NOTIFICATIONS) || AUCTION_TOPIC.matcher(destination).matches());
        if (!allowed) {
            throw refused(accessor, "Subscription not allowed");
        }
    }

    private static MessageDeliveryException refused(StompHeaderAccessor accessor, String reason) {
        var user = accessor.getUser() != null ? accessor.getUser().getName() : "anonymous";
        // O destino vem do cliente: sem as quebras de linha, ele não consegue forjar outra linha de log
        var destination = String.valueOf(accessor.getDestination()).replaceAll("\\p{Cntrl}", "_");
        log.warn("{}: user {} tried {}", reason, user, destination);
        return new MessageDeliveryException(reason);
    }
}
