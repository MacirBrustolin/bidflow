package com.bidflow.auction.service;

import com.bidflow.auction.domain.entity.Auction;
import com.bidflow.auction.domain.entity.AuctionOrder;
import com.bidflow.auction.domain.enums.OrderStatus;
import com.bidflow.auction.messaging.AuctionEventPublisher;
import com.bidflow.auction.repository.AuctionOrderRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class OrderService {

    private final AuctionOrderRepository orderRepository;
    private final AuctionEventPublisher eventPublisher;

    public OrderService(AuctionOrderRepository orderRepository, AuctionEventPublisher eventPublisher) {
        this.orderRepository = orderRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public void createFromEndedAuction(Auction auction, String buyerUsername) {
        if (auction.getWinningBidderId() == null) {
            return;
        }
        if (Boolean.FALSE.equals(auction.getReserveMet())) {
            return;
        }
        if (orderRepository.findByAuctionId(auction.getId()).isPresent()) {
            return;
        }
        var order = orderRepository.save(AuctionOrder.fromWinningAuction(auction, buyerUsername));
        eventPublisher.publishOrderCreated(order);
    }

    @Transactional(readOnly = true)
    public List<AuctionOrder> listForUser(String userId) {
        return orderRepository.findBySellerIdOrBuyerIdOrderByCreatedAtDesc(userId, userId);
    }

    /**
     * Saber o id não basta: o token precisa ser do comprador, do vendedor ou de um administrador.
     */
    @Transactional(readOnly = true)
    public AuctionOrder getForUser(UUID id, Jwt jwt) {
        var order = orderRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!order.involves(jwt.getSubject()) && !isAdmin(jwt)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot view this order");
        }
        return order;
    }

    @Transactional
    public AuctionOrder confirmPayment(UUID id, Jwt jwt) {
        throw new ResponseStatusException(
                HttpStatus.GONE,
                "Payments are processed by payment-service. Use POST /api/payments/by-order/" + id + "/confirm"
        );
    }

    @Transactional
    public void markPaidFromPayment(UUID orderId) {
        orderRepository.findById(orderId).ifPresent(order -> {
            if (order.getStatus() == OrderStatus.PAID) {
                return;
            }
            if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
                return;
            }
            order.markPaid();
            orderRepository.save(order);
        });
    }

    private static boolean isAdmin(Jwt jwt) {
        var realmAccess = jwt.getClaimAsMap("realm_access");
        return realmAccess != null && realmAccess.get("roles") instanceof List<?> roles && roles.contains("ADMIN");
    }
}
