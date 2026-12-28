package com.bidflow.auction.presentation.controller;

import com.bidflow.auction.service.OrderService;
import com.bidflow.auction.presentation.dto.OrderResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public List<OrderResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return orderService.listForUser(jwt.getSubject()).stream()
                .map(OrderResponse::from)
                .toList();
    }

    @GetMapping("/{id}")
    public OrderResponse get(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return OrderResponse.from(orderService.getForUser(id, jwt));
    }

    @PostMapping("/{id}/pay")
    public OrderResponse pay(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return OrderResponse.from(orderService.confirmPayment(id, jwt));
    }
}
