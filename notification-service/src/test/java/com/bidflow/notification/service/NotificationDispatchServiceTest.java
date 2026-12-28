package com.bidflow.notification.service;

import com.bidflow.notification.domain.UserNotification;
import com.bidflow.notification.messaging.AuctionEvent;
import com.bidflow.notification.repository.UserNotificationRepository;
import com.bidflow.notification.websocket.UserNotificationBroadcaster;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Usa o broadcaster real, porque a falha original estava na montagem da mensagem do WebSocket. */
@ExtendWith(MockitoExtension.class)
class NotificationDispatchServiceTest {

    @Mock
    private UserNotificationRepository repository;

    @Mock
    private ObjectProvider<EmailDeliveryService> emailProvider;

    @Mock
    private UserDirectory userDirectory;

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    private NotificationDispatchService service;

    @BeforeEach
    void setUp() {
        when(repository.save(any(UserNotification.class))).thenAnswer(invocation -> invocation.getArgument(0));
        // app.email.enabled=false, o padrão: o bean de e-mail não existe
        when(emailProvider.getIfAvailable()).thenReturn(null);
        service = new NotificationDispatchService(
                repository, emailProvider, userDirectory, new UserNotificationBroadcaster(messagingTemplate));
    }

    @Test
    void leilaoEncerradoComVencedor_avisaVendedorEVencedor_mesmoSemPedidoESemEmail() {
        var auctionId = UUID.randomUUID();

        service.onAuctionEvent(new AuctionEvent(
                "AUCTION_ENDED", auctionId, "seller-id", "seller1", "Relógio", "ENDED", new BigDecimal("150"),
                "bidder-id", "bidder-id", UUID.randomUUID(), "bidder1", true, null, Instant.now(), null));

        verify(messagingTemplate).convertAndSendToUser(eq("seller-id"), eq("/queue/notifications"), any(Object.class));
        verify(messagingTemplate).convertAndSendToUser(eq("bidder-id"), eq("/queue/notifications"), any(Object.class));
    }
}
