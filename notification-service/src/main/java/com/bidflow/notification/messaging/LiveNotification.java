package com.bidflow.notification.messaging;

import java.time.Instant;

public record LiveNotification(
        String type,
        Object payload,
        Instant timestamp
) {
}
