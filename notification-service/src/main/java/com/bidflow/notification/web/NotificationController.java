package com.bidflow.notification.web;

import com.bidflow.notification.domain.UserNotification;
import com.bidflow.notification.repository.UserNotificationRepository;
import com.bidflow.notification.web.dto.NotificationResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/notifications")
public class NotificationController {

    private final UserNotificationRepository repository;

    public NotificationController(UserNotificationRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<NotificationResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return repository.findByUserIdOrderByCreatedAtDesc(jwt.getSubject()).stream()
                .map(NotificationResponse::from)
                .toList();
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("count", repository.countByUserIdAndReadFalse(jwt.getSubject()));
    }

    @PostMapping("/{id}/read")
    public NotificationResponse markRead(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        var notification = repository.findById(id)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND,
                        "Notification not found"
                ));
        if (!notification.getUserId().equals(jwt.getSubject())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN,
                    "Not your notification"
            );
        }
        notification.markRead();
        return NotificationResponse.from(repository.save(notification));
    }
}
