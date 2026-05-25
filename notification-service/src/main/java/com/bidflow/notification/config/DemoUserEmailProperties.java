package com.bidflow.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashMap;
import java.util.Map;

@ConfigurationProperties(prefix = "bidflow.notification")
public class DemoUserEmailProperties {

    private Map<String, String> emailsByUsername = new HashMap<>();

    public Map<String, String> getEmailsByUsername() {
        return emailsByUsername;
    }

    public void setEmailsByUsername(Map<String, String> emailsByUsername) {
        this.emailsByUsername = emailsByUsername;
    }
}
