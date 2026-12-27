package com.ferreteriavm.api.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private final Jwt jwt = new Jwt();
    private final Bcv bcv = new Bcv();
    private final Cors cors = new Cors();
    private final Agent agent = new Agent();
    private final Ai ai = new Ai();
    private final Demo demo = new Demo();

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

    public Ai getAi() {
        return ai;
    }

    public Demo getDemo() {
        return demo;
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

    public static class Ai {
        private String n8nBaseUrl = "http://localhost:5678";
        private String webhookSecret = "CAMBIAR_POR_SECRET_COMPARTIDO_WEBHOOK";
        private int chatTimeoutMs = 20000;
        private int replyTimeoutMs = 8000;

        public String getN8nBaseUrl() {
            return n8nBaseUrl;
        }

        public void setN8nBaseUrl(String n8nBaseUrl) {
            this.n8nBaseUrl = n8nBaseUrl;
        }

        public String getWebhookSecret() {
            return webhookSecret;
        }

        public void setWebhookSecret(String webhookSecret) {
            this.webhookSecret = webhookSecret;
        }

        public int getChatTimeoutMs() {
            return chatTimeoutMs;
        }

        public void setChatTimeoutMs(int chatTimeoutMs) {
            this.chatTimeoutMs = chatTimeoutMs;
        }

        public int getReplyTimeoutMs() {
            return replyTimeoutMs;
        }

        public void setReplyTimeoutMs(int replyTimeoutMs) {
            this.replyTimeoutMs = replyTimeoutMs;
        }
    }

    public static class Demo {
        private boolean enabled = false;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }
}
