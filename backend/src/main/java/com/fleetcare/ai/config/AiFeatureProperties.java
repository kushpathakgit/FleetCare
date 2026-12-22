package com.fleetcare.ai.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AiFeatureProperties {

    private final boolean enabled;
    private final String provider;
    private final String geminiApiKey;
    private final String ollamaBaseUrl;
    private final String embeddingProvider;
    private final int embeddingDimensions;
    private final long timeoutSeconds;
    private final int rateLimitPerMinute;
    private final int chunkSizeChars;
    private final int chunkOverlapChars;
    private final int topK;
    private final double similarityThreshold;

    @Autowired
    public AiFeatureProperties(
            @Value("${fleetcare.ai.enabled:false}") boolean enabled,
            @Value("${spring.ai.model.chat:google-genai}") String provider,
            @Value("${spring.ai.google.genai.api-key:not-configured}") String geminiApiKey,
            @Value("${spring.ai.ollama.base-url:http://host.docker.internal:11434}") String ollamaBaseUrl,
            @Value("${spring.ai.model.embedding.text:google-genai}") String embeddingProvider,
            @Value("${fleetcare.ai.embedding-dimensions:1536}") int embeddingDimensions,
            @Value("${fleetcare.ai.timeout-seconds:30}") long timeoutSeconds,
            @Value("${fleetcare.ai.rate-limit-per-minute:10}") int rateLimitPerMinute,
            @Value("${fleetcare.ai.chunk-size-chars:1000}") int chunkSizeChars,
            @Value("${fleetcare.ai.chunk-overlap-chars:150}") int chunkOverlapChars,
            @Value("${fleetcare.ai.top-k:5}") int topK,
            @Value("${fleetcare.ai.similarity-threshold:0.35}") double similarityThreshold) {
        this.enabled = enabled;
        this.provider = provider == null ? "google-genai" : provider.trim().toLowerCase();
        this.geminiApiKey = geminiApiKey;
        this.ollamaBaseUrl = ollamaBaseUrl;
        this.embeddingProvider = embeddingProvider == null ? "google-genai" : embeddingProvider.trim().toLowerCase();
        this.embeddingDimensions = embeddingDimensions;
        this.timeoutSeconds = timeoutSeconds;
        this.rateLimitPerMinute = rateLimitPerMinute;
        this.chunkSizeChars = chunkSizeChars;
        this.chunkOverlapChars = chunkOverlapChars;
        this.topK = topK;
        this.similarityThreshold = similarityThreshold;
    }

    /**
     * Convenience constructor defaulting to Google GenAI provider (used in unit tests).
     */
    public AiFeatureProperties(boolean enabled, String geminiApiKey, int embeddingDimensions,
                               long timeoutSeconds, int rateLimitPerMinute,
                               int chunkSizeChars, int chunkOverlapChars,
                               int topK, double similarityThreshold) {
        this(enabled, "google-genai", geminiApiKey, "http://host.docker.internal:11434",
                "google-genai", embeddingDimensions, timeoutSeconds, rateLimitPerMinute,
                chunkSizeChars, chunkOverlapChars, topK, similarityThreshold);
    }

    public boolean isConfigured() {
        return isChatConfigured();
    }

    public boolean isChatConfigured() {
        if (!enabled) {
            return false;
        }
        if ("ollama".equals(provider)) {
            return ollamaBaseUrl != null && !ollamaBaseUrl.isBlank();
        }
        if ("google-genai".equals(provider)) {
            return isValidApiKey(geminiApiKey);
        }
        return false;
    }

    public boolean isEmbeddingConfigured() {
        if (!enabled) {
            return false;
        }
        if ("google-genai".equals(embeddingProvider)) {
            return isValidApiKey(geminiApiKey);
        }
        return false;
    }

    private boolean isValidApiKey(String key) {
        return key != null && !key.isBlank() && !"not-configured".equalsIgnoreCase(key.trim());
    }

    public boolean isEnabled() { return enabled; }
    public String getProvider() { return provider; }
    public String getEmbeddingProvider() { return embeddingProvider; }
    public String getOllamaBaseUrl() { return ollamaBaseUrl; }
    public int getEmbeddingDimensions() { return embeddingDimensions; }
    public long getTimeoutSeconds() { return timeoutSeconds; }
    public int getRateLimitPerMinute() { return rateLimitPerMinute; }
    public int getChunkSizeChars() { return chunkSizeChars; }
    public int getChunkOverlapChars() { return chunkOverlapChars; }
    public int getTopK() { return topK; }
    public double getSimilarityThreshold() { return similarityThreshold; }
}
