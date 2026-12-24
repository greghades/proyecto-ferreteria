package com.ferreteriavm.api.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private final Jwt jwt = new Jwt();
    private final Bcv bcv = new Bcv();
    private final Cors cors = new Cors();
    private final Agent agent = new Agent();

    public Jwt getJwt() {
        return jwt;
    }

    public Bcv getBcv() {
        return bcv;
    }

    public Cors getCors() {
        return cors;
    }

    public Agent getAgent() {
        return agent;
    }

    public static class Jwt {
        private String secret;
        private long expirationSeconds = 43200L;

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }

        public long getExpirationSeconds() {
            return expirationSeconds;
        }

        public void setExpirationSeconds(long expirationSeconds) {
            this.expirationSeconds = expirationSeconds;
        }
    }

    public static class Bcv {
        private String url = "https://ve.dolarapi.com/v1/dolares/oficial";
        private int timeoutMs = 4000;
        private boolean syncOnStartup = true;
        private long autoSyncCooldownSeconds = 300L;

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public int getTimeoutMs() {
            return timeoutMs;
        }

        public void setTimeoutMs(int timeoutMs) {
            this.timeoutMs = timeoutMs;
        }

        public boolean isSyncOnStartup() {
            return syncOnStartup;
        }

        public void setSyncOnStartup(boolean syncOnStartup) {
            this.syncOnStartup = syncOnStartup;
        }

        public long getAutoSyncCooldownSeconds() {
            return autoSyncCooldownSeconds;
        }

        public void setAutoSyncCooldownSeconds(long autoSyncCooldownSeconds) {
            this.autoSyncCooldownSeconds = autoSyncCooldownSeconds;
        }
    }

    public static class Cors {
        private List<String> allowedOrigins = List.of("http://localhost:5173", "http://localhost:3000");

        public List<String> getAllowedOrigins() {
            return allowedOrigins;
        }

        public void setAllowedOrigins(List<String> allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }
    }

    public static class Agent {
        private String apiKey;

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }
    }
}
