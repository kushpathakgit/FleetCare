package com.fleetcare.unit;

import com.fleetcare.ai.config.AiFeatureProperties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AiProviderConfigurationTest {

    @Test
    void geminiRequiresValidApiKeyWhenEnabled() {
        var missingKey = new AiFeatureProperties(true, "google-genai", "not-configured",
                "http://host.docker.internal:11434", "google-genai", 1536, 30, 10, 1000, 150, 5, 0.35);
        assertFalse(missingKey.isChatConfigured());
        assertFalse(missingKey.isEmbeddingConfigured());

        var withKey = new AiFeatureProperties(true, "google-genai", "test-placeholder-key",
                "http://host.docker.internal:11434", "google-genai", 1536, 30, 10, 1000, 150, 5, 0.35);
        assertTrue(withKey.isChatConfigured());
        assertTrue(withKey.isEmbeddingConfigured());
    }

    @Test
    void ollamaWorksWithoutGeminiKeyWhileEmbeddingRemainsSeparate() {
        var ollamaOnly = new AiFeatureProperties(true, "ollama", "not-configured",
                "http://host.docker.internal:11434", "google-genai", 1536, 30, 10, 1000, 150, 5, 0.35);
        assertTrue(ollamaOnly.isChatConfigured());
        assertTrue(ollamaOnly.isConfigured());
        assertFalse(ollamaOnly.isEmbeddingConfigured());
    }

    @Test
    void disabledFlagTurnsOffBothChatAndEmbeddings() {
        var disabled = new AiFeatureProperties(false, "ollama", "test-placeholder-key",
                "http://host.docker.internal:11434", "google-genai", 1536, 30, 10, 1000, 150, 5, 0.35);
        assertFalse(disabled.isChatConfigured());
        assertFalse(disabled.isEmbeddingConfigured());
    }
}
