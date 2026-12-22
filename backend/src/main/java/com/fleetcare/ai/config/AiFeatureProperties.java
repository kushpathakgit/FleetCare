package com.fleetcare.ai.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AiFeatureProperties {

    private final boolean enabled;
    private final String apiKey;
    private final int embeddingDimensions;
    private final long timeoutSeconds;
    private final int rateLimitPerMinute;
    private final int chunkSizeChars;
    private final int chunkOverlapChars;
    private final int topK;
    private final double similarityThreshold;

    public AiFeatureProperties(
            @Value("${fleetcare.ai.enabled:false}") boolean enabled,
            @Value("${spring.ai.openai.api-key:not-configured}") String apiKey,
            @Value("${fleetcare.ai.embedding-dimensions:1536}") int embeddingDimensions,
            @Value("${fleetcare.ai.timeout-seconds:30}") long timeoutSeconds,
            @Value("${fleetcare.ai.rate-limit-per-minute:10}") int rateLimitPerMinute,
            @Value("${fleetcare.ai.chunk-size-chars:1000}") int chunkSizeChars,
            @Value("${fleetcare.ai.chunk-overlap-chars:150}") int chunkOverlapChars,
            @Value("${fleetcare.ai.top-k:5}") int topK,
            @Value("${fleetcare.ai.similarity-threshold:0.35}") double similarityThreshold) {
        this.enabled = enabled;
        this.apiKey = apiKey;
        this.embeddingDimensions = embeddingDimensions;
        this.timeoutSeconds = timeoutSeconds;
        this.rateLimitPerMinute = rateLimitPerMinute;
        this.chunkSizeChars = chunkSizeChars;
        this.chunkOverlapChars = chunkOverlapChars;
        this.topK = topK;
        this.similarityThreshold = similarityThreshold;
    }

    public boolean isConfigured() {
        return enabled && apiKey != null && !apiKey.isBlank() && !"not-configured".equalsIgnoreCase(apiKey.trim());
    }

    public boolean isEnabled() { return enabled; }
    public int getEmbeddingDimensions() { return embeddingDimensions; }
    public long getTimeoutSeconds() { return timeoutSeconds; }
    public int getRateLimitPerMinute() { return rateLimitPerMinute; }
    public int getChunkSizeChars() { return chunkSizeChars; }
    public int getChunkOverlapChars() { return chunkOverlapChars; }
    public int getTopK() { return topK; }
    public double getSimilarityThreshold() { return similarityThreshold; }
}
