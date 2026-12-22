package com.fleetcare.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleetcare.ai.config.AiFeatureProperties;
import com.fleetcare.common.exception.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Feature A: Structured Inspection Report Summarizer powered by Spring AI ChatClient.
 * Output always marks reviewRequired=true so technicians confirm before safety-critical actions.
 */
@Service
public class InspectionSummarizerService {

    private static final Logger log = LoggerFactory.getLogger(InspectionSummarizerService.class);

    private static final String SYSTEM_PROMPT = """
            You are a fleet maintenance triage assistant.
            Analyze the technician's inspection observations and return structured JSON matching the exact schema.
            Never instruct bypassing safety checks. Never fabricate faults not mentioned in the input.
            Keep the summary concise and factual.
            suggestedMaintenanceCategory must be one of: BRAKES, ENGINE, TRANSMISSION, ELECTRICAL, TIRES, STEERING, SUSPENSION, COOLING, HVAC, BODY, GENERAL.
            prioritySuggestion must be one of: LOW, MEDIUM, HIGH, CRITICAL.
            """;

    private final ObjectProvider<ChatModel> chatModelProvider;
    private final AiFeatureProperties properties;
    private final ObjectMapper objectMapper;

    public InspectionSummarizerService(ObjectProvider<ChatModel> chatModelProvider,
                                       AiFeatureProperties properties,
                                       ObjectMapper objectMapper) {
        this.chatModelProvider = chatModelProvider;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public InspectionSummaryResult summarize(String observations) {
        ChatModel chatModel = chatModelProvider.getIfAvailable();
        if (!properties.isChatConfigured() || chatModel == null) {
            throw new ServiceUnavailableException(
                    "AI chat provider '" + properties.getProvider()
                            + "' is not configured. Set AI_ENABLED=true and configure GEMINI_API_KEY (for google-genai) or OLLAMA_BASE_URL (for ollama)."
            );
        }

        ChatClient chatClient = ChatClient.create(chatModel);
        try {
            CompletableFuture<RawAiSummary> future = CompletableFuture.supplyAsync(() ->
                    chatClient.prompt()
                            .system(SYSTEM_PROMPT)
                            .user("Inspection observations:\n" + observations)
                            .call()
                            .entity(RawAiSummary.class)
            );

            RawAiSummary raw = future.get(properties.getTimeoutSeconds(), TimeUnit.SECONDS);
            return validateAndNormalize(raw);
        } catch (TimeoutException ex) {
            log.warn("AI inspection summarization timed out after {}s", properties.getTimeoutSeconds());
            throw new ServiceUnavailableException("AI provider timed out. You can continue saving the inspection normally.", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ServiceUnavailableException("AI summarization was interrupted.", ex);
        } catch (ExecutionException ex) {
            log.error("AI inspection summarization failed: {}", ex.getCause() == null ? ex.getMessage() : ex.getCause().getMessage());
            throw new ServiceUnavailableException("AI provider is currently unavailable. Please complete the inspection manually.", ex);
        }
    }

    public String toJson(InspectionSummaryResult result) {
        try {
            return objectMapper.writeValueAsString(result);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize AI inspection summary", ex);
        }
    }

    private InspectionSummaryResult validateAndNormalize(RawAiSummary raw) {
        if (raw == null || raw.summary() == null || raw.summary().isBlank()) {
            throw new ServiceUnavailableException("AI provider returned an empty or invalid summary.");
        }
        List<String> obs = (raw.observations() == null) ? List.of() :
                raw.observations().stream().filter(s -> s != null && !s.isBlank()).toList();
        String category = normalizeCategory(raw.suggestedMaintenanceCategory());
        String priority = normalizePriority(raw.prioritySuggestion());
        // Safety rule: AI output ALWAYS requires human technician review
        return new InspectionSummaryResult(raw.summary().trim(), obs, category, priority, true);
    }

    private String normalizeCategory(String value) {
        if (value == null) {
            return "GENERAL";
        }
        String upper = value.trim().toUpperCase();
        return switch (upper) {
            case "BRAKES", "ENGINE", "TRANSMISSION", "ELECTRICAL", "TIRES",
                 "STEERING", "SUSPENSION", "COOLING", "HVAC", "BODY", "GENERAL" -> upper;
            default -> "GENERAL";
        };
    }

    private String normalizePriority(String value) {
        if (value == null) {
            return "MEDIUM";
        }
        String upper = value.trim().toUpperCase();
        return switch (upper) {
            case "LOW", "MEDIUM", "HIGH", "CRITICAL" -> upper;
            default -> "MEDIUM";
        };
    }

    public record RawAiSummary(
            String summary,
            List<String> observations,
            String suggestedMaintenanceCategory,
            String prioritySuggestion
    ) {
    }

    public record InspectionSummaryResult(
            String summary,
            List<String> observations,
            String suggestedMaintenanceCategory,
            String prioritySuggestion,
            boolean reviewRequired
    ) {
    }
}
