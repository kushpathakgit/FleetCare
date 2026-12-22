package com.fleetcare.unit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleetcare.ai.config.AiFeatureProperties;
import com.fleetcare.ai.ingestion.DocumentChunkRepository;
import com.fleetcare.ai.rag.RagAssistantService;
import com.fleetcare.ai.service.AiRateLimiterService;
import com.fleetcare.ai.service.InspectionSummarizerService;
import com.fleetcare.analytics.DashboardCacheService;
import com.fleetcare.common.exception.RateLimitExceededException;
import com.fleetcare.common.exception.ServiceUnavailableException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AiAndRedisResilienceTest {

    @Test
    @SuppressWarnings("unchecked")
    void summarizerFailsGracefullyWhenNotConfigured() {
        ObjectProvider<ChatModel> provider = mock(ObjectProvider.class);
        AiFeatureProperties props = new AiFeatureProperties(false, "not-configured", 1536, 5, 10, 1000, 150, 5, 0.35);
        InspectionSummarizerService service = new InspectionSummarizerService(provider, props, new ObjectMapper());

        assertThrows(ServiceUnavailableException.class, () -> service.summarize("Brake pads worn"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void summarizerHandlesProviderTimeout() {
        ChatModel slowModel = mock(ChatModel.class);
        when(slowModel.call(any(Prompt.class))).thenAnswer(inv -> {
            Thread.sleep(3000);
            return new ChatResponse(List.of(new Generation(new AssistantMessage("{}"))));
        });
        ObjectProvider<ChatModel> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(slowModel);

        AiFeatureProperties props = new AiFeatureProperties(true, "sk-test-key", 1536, 1, 10, 1000, 150, 5, 0.35);
        InspectionSummarizerService service = new InspectionSummarizerService(provider, props, new ObjectMapper());

        assertThrows(ServiceUnavailableException.class, () -> service.summarize("Unusual braking noise"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void summarizerReturnsStructuredResultWithMandatoryReviewFlag() {
        String json = """
                {
                  "summary": "Worn brake pads and steering wobble detected.",
                  "observations": ["Noise during braking", "Brake pads worn"],
                  "suggestedMaintenanceCategory": "BRAKES",
                  "prioritySuggestion": "HIGH"
                }
                """;
        ChatModel model = mock(ChatModel.class);
        when(model.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(json)))));
        ObjectProvider<ChatModel> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(model);

        AiFeatureProperties props = new AiFeatureProperties(true, "sk-test-key", 1536, 5, 10, 1000, 150, 5, 0.35);
        InspectionSummarizerService service = new InspectionSummarizerService(provider, props, new ObjectMapper());

        var result = service.summarize("Brake noise and worn pads");
        assertTrue(result.reviewRequired());
        assertEquals("BRAKES", result.suggestedMaintenanceCategory());
        assertEquals("HIGH", result.prioritySuggestion());
        assertEquals(2, result.observations().size());
    }

    @Test
    @SuppressWarnings("unchecked")
    void ragReturnsInsufficientEvidenceWhenNoChunksMatchOrg() {
        DocumentChunkRepository repo = mock(DocumentChunkRepository.class);
        EmbeddingModel emb = mock(EmbeddingModel.class);
        ChatModel chat = mock(ChatModel.class);
        when(emb.embed(anyString())).thenReturn(new float[]{0.1f, 0.2f});
        when(repo.findSimilarChunks(any(), any(), anyInt(), anyDouble())).thenReturn(List.of());

        ObjectProvider<EmbeddingModel> embProvider = mock(ObjectProvider.class);
        ObjectProvider<ChatModel> chatProvider = mock(ObjectProvider.class);
        when(embProvider.getIfAvailable()).thenReturn(emb);
        when(chatProvider.getIfAvailable()).thenReturn(chat);

        AiFeatureProperties props = new AiFeatureProperties(true, "sk-test-key", 1536, 5, 10, 1000, 150, 5, 0.35);
        RagAssistantService rag = new RagAssistantService(repo, embProvider, chatProvider, props);

        var answer = rag.ask(UUID.randomUUID(), "What is brake torque spec?");
        assertFalse(answer.sufficientEvidence());
        assertTrue(answer.sources().isEmpty());
        verifyNoInteractions(chat);
    }

    @Test
    @SuppressWarnings("unchecked")
    void aiRateLimiterBlocksRequestsBeyondLimitAndFailsOpenWhenRedisDown() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.increment(anyString())).thenReturn(1L, 11L);

        AiFeatureProperties props = new AiFeatureProperties(true, "sk-test-key", 1536, 5, 10, 1000, 150, 5, 0.35);
        AiRateLimiterService limiter = new AiRateLimiterService(redis, props);
        UUID userId = UUID.randomUUID();

        assertDoesNotThrow(() -> limiter.checkLimit(userId));
        assertThrows(RateLimitExceededException.class, () -> limiter.checkLimit(userId));

        // Simulate Redis outage -> must fail open
        when(ops.increment(anyString())).thenThrow(new RuntimeException("Redis connection refused"));
        assertDoesNotThrow(() -> limiter.checkLimit(userId));
    }

    @Test
    void dashboardCacheFailsOpenWhenRedisUnavailable() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenThrow(new RuntimeException("Connection refused"));
        doThrow(new RuntimeException("Connection refused")).when(redis).delete(anyString());

        DashboardCacheService cache = new DashboardCacheService(redis, new ObjectMapper(), new SimpleMeterRegistry(), 60);
        UUID orgId = UUID.randomUUID();

        assertEquals("fleetcare:dashboard:" + orgId + ":monthly", cache.keyFor(orgId));
        assertTrue(cache.get(orgId, String.class).isEmpty());
        assertDoesNotThrow(() -> cache.put(orgId, "value"));
        assertDoesNotThrow(() -> cache.evict(orgId));
    }
}
