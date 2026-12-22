package com.fleetcare.ai.controller;

import com.fleetcare.ai.config.AiFeatureProperties;
import com.fleetcare.ai.ingestion.DocumentChunkRepository;
import com.fleetcare.ai.rag.RagAssistantService;
import com.fleetcare.ai.service.AiRateLimiterService;
import com.fleetcare.ai.service.InspectionSummarizerService;
import com.fleetcare.common.security.TenantContext;
import com.fleetcare.inspection.InspectionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/ai")
public class AiController {

    private final AiFeatureProperties properties;
    private final AiRateLimiterService rateLimiterService;
    private final InspectionSummarizerService summarizerService;
    private final RagAssistantService ragAssistantService;
    private final InspectionService inspectionService;
    private final DocumentChunkRepository chunkRepository;

    public AiController(AiFeatureProperties properties,
                        AiRateLimiterService rateLimiterService,
                        InspectionSummarizerService summarizerService,
                        RagAssistantService ragAssistantService,
                        InspectionService inspectionService,
                        DocumentChunkRepository chunkRepository) {
        this.properties = properties;
        this.rateLimiterService = rateLimiterService;
        this.summarizerService = summarizerService;
        this.ragAssistantService = ragAssistantService;
        this.inspectionService = inspectionService;
        this.chunkRepository = chunkRepository;
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status() {
        UUID orgId = TenantContext.currentOrgId();
        long indexedChunks = 0;
        try {
            indexedChunks = chunkRepository.countByOrganizationId(orgId);
        } catch (Exception ignored) {
        }
        return ResponseEntity.ok(Map.of(
                "enabled", properties.isEnabled(),
                "provider", properties.getProvider(),
                "configured", properties.isConfigured(),
                "chatConfigured", properties.isChatConfigured(),
                "embeddingProvider", properties.getEmbeddingProvider(),
                "embeddingConfigured", properties.isEmbeddingConfigured(),
                "rateLimitPerMinute", properties.getRateLimitPerMinute(),
                "indexedChunks", indexedChunks
        ));
    }

    @PostMapping("/inspections/summarize")
    public ResponseEntity<InspectionSummarizerService.InspectionSummaryResult> summarizeInspection(
            @Valid @RequestBody SummarizeInspectionRequest request) {
        UUID userId = TenantContext.currentUserId();
        rateLimiterService.checkLimit(userId);

        InspectionSummarizerService.InspectionSummaryResult result =
                summarizerService.summarize(request.observations());

        if (request.inspectionId() != null) {
            inspectionService.attachAiSummary(request.inspectionId(), summarizerService.toJson(result), userId);
        }
        return ResponseEntity.ok(result);
    }

    @PostMapping("/assistant/ask")
    public ResponseEntity<RagAssistantService.RagAnswer> askAssistant(
            @Valid @RequestBody AskAssistantRequest request) {
        rateLimiterService.checkLimit(TenantContext.currentUserId());
        return ResponseEntity.ok(ragAssistantService.ask(TenantContext.currentOrgId(), request.question()));
    }

    public record SummarizeInspectionRequest(
            @NotBlank @Size(min = 5, max = 5000) String observations,
            UUID inspectionId
    ) {
    }

    public record AskAssistantRequest(
            @NotBlank @Size(min = 3, max = 1000) String question
    ) {
    }
}
