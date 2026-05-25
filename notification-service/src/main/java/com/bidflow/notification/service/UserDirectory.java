package com.bidflow.notification.service;

import com.bidflow.notification.config.DemoUserEmailProperties;
import org.springframework.stereotype.Component;

@Component
public class UserDirectory {

    private final DemoUserEmailProperties properties;

    public UserDirectory(DemoUserEmailProperties properties) {
        this.properties = properties;
    }

    public String emailForUsername(String username) {
        if (username == null || username.isBlank()) {
            return null;
        }
        return properties.getEmailsByUsername().get(username);
    }

    public String emailForBidder(BidPlacedEventView event) {
        if (event.bidderEmail() != null && !event.bidderEmail().isBlank()) {
            return event.bidderEmail();
        }
        return emailForUsername(event.bidderUsername());
    }

    public record BidPlacedEventView(String bidderEmail, String bidderUsername) {
    }
}
