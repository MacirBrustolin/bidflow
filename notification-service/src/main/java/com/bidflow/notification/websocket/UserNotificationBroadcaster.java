package com.bidflow.notification.websocket;

import com.bidflow.notification.domain.UserNotification;
import com.bidflow.notification.web.dto.NotificationResponse;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class UserNotificationBroadcaster {

    /**
     * O cliente assina /user/queue/notifications, sem dizer quem é: o Spring sabe pelo token da conexão.
     */
    public static final String DESTINATION = "/queue/notifications";

    private final LiveMessageRelay relay;

    public UserNotificationBroadcaster(LiveMessageRelay relay) {
        this.relay = relay;
    }

    public void push(UserNotification notification) {
        relay.sendToUser(
                notification.getUserId(),
                DESTINATION,
                Map.of(
                        "type", "USER_NOTIFICATION",
                        // Mesmo formato da API REST. Um Map.of aqui lançaria erro quando orderId é nulo.
                        "notification", NotificationResponse.from(notification)
                )
        );
    }
}
