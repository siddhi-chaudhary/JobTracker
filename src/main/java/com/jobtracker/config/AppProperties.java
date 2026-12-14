package com.jobtracker.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(String baseUrl, String encryptionKey, boolean devAutoVerifyEmail,
                            Mail mail, Google google, Ai ai) {
    public record Mail(boolean enabled, String from) {}
    public record Google(String clientId, String clientSecret, String redirectUri, long syncIntervalMs) {
        public boolean configured() { return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank(); }
    }
    public record Ai(String provider, String apiKey, String baseUrl, String model) {}
}
