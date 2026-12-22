package com.fleetcare.ai.rag;

import com.fleetcare.ai.config.AiFeatureProperties;
import com.fleetcare.ai.ingestion.DocumentChunkRepository;
import com.fleetcare.ai.ingestion.DocumentChunkRepository.RetrievedChunk;
import com.fleetcare.common.exception.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/**
 * Feature B: Straightforward multi-tenant RAG assistant over maintenance manuals.
 * Strictly filters pgvector similarity search by authenticated organizationId.
 */
@Service
public class RagAssistantService {

    private static final Logger log = LoggerFactory.getLogger(RagAssistantService.class);

    static final String INSUFFICIENT_EVIDENCE_MESSAGE =
            "The uploaded maintenance manuals for your organization do not provide sufficient evidence to answer this question.";

    private static final String SYSTEM_PROMPT = """
            You are FleetCare's maintenance manual assistant.
            Answer the user's question ONLY using the provided context excerpts from their organization's maintenance manuals.
            Rules:
            1. If the context does not clearly contain the answer, respond exactly with:
               "The uploaded maintenance manuals for your organization do not provide sufficient evidence to answer this question."
            2. Do not invent maintenance intervals, torque specs, or safety procedures.
            3. Do not attempt to trigger or execute repair actions.
            4. Cite source document title and page number inline, e.g. [Brake Manual, p. 12].
            """;

    private final DocumentChunkRepository chunkRepository;
    private final ObjectProvider<EmbeddingModel> embeddingModelProvider;
    private final ObjectProvider<ChatModel> chatModelProvider;
    private final AiFeatureProperties properties;

    public RagAssistantService(DocumentChunkRepository chunkRepository,
                               ObjectProvider<EmbeddingModel> embeddingModelProvider,
                               ObjectProvider<ChatModel> chatModelProvider,
                               AiFeatureProperties properties) {
        this.chunkRepository = chunkRepository;
        this.embeddingModelProvider = embeddingModelProvider;
        this.chatModelProvider = chatModelProvider;
        this.properties = properties;
    }

    public RagAnswer ask(UUID organizationId, String question) {
        EmbeddingModel embeddingModel = embeddingModelProvider.getIfAvailable();
        ChatModel chatModel = chatModelProvider.getIfAvailable();
        if (!properties.isEmbeddingConfigured() || embeddingModel == null) {
            throw new ServiceUnavailableException(
                    "AI embedding provider '" + properties.getEmbeddingProvider()
                            + "' is not configured. Set AI_ENABLED=true and GEMINI_API_KEY to enable RAG manual search."
            );
        }
        if (!properties.isChatConfigured() || chatModel == null) {
            throw new ServiceUnavailableException(
                    "AI chat provider '" + properties.getProvider()
                            + "' is not configured. Set AI_ENABLED=true and configure GEMINI_API_KEY (for google-genai) or OLLAMA_BASE_URL (for ollama)."
            );
        }

        try {
            CompletableFuture<RagAnswer> future = CompletableFuture.supplyAsync(() -> {
                float[] queryEmbedding = embeddingModel.embed(question);
                List<RetrievedChunk> chunks = chunkRepository.findSimilarChunks(
                        organizationId,
                        queryEmbedding,
                        properties.getTopK(),
                        properties.getSimilarityThreshold()
                );

                if (chunks.isEmpty()) {
                    return new RagAnswer(INSUFFICIENT_EVIDENCE_MESSAGE, false, List.of());
                }

                String context = chunks.stream()
                        .map(c -> "[Source: " + c.documentTitle() + " | File: " + c.filename()
                                + " | Page: " + c.pageNumber() + "]\n" + c.content())
                        .collect(Collectors.joining("\n\n---\n\n"));

                ChatClient chatClient = ChatClient.create(chatModel);
                String answer = chatClient.prompt()
                        .system(SYSTEM_PROMPT)
                        .user("Context:\n" + context + "\n\nQuestion: " + question)
                        .call()
                        .content();

                if (answer == null || answer.isBlank()) {
                    return new RagAnswer(INSUFFICIENT_EVIDENCE_MESSAGE, false, List.of());
                }

                boolean sufficient = !answer.contains("do not provide sufficient evidence");
                List<SourceReference> sources = chunks.stream()
                        .map(c -> new SourceReference(
                                c.documentId(), c.documentTitle(), c.filename(), c.pageNumber(),
                                Math.round(c.similarity() * 1000.0) / 1000.0
                        ))
                        .toList();
                return new RagAnswer(answer.trim(), sufficient, sources);
            });

            return future.get(properties.getTimeoutSeconds(), TimeUnit.SECONDS);
        } catch (TimeoutException ex) {
            log.warn("RAG query timed out after {}s for org={}", properties.getTimeoutSeconds(), organizationId);
            throw new ServiceUnavailableException("AI provider timed out while answering your question.", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ServiceUnavailableException("AI request was interrupted.", ex);
        } catch (ExecutionException ex) {
            log.error("RAG query failed for org={}: {}", organizationId,
                    ex.getCause() == null ? ex.getMessage() : ex.getCause().getMessage());
            throw new ServiceUnavailableException("AI assistant is temporarily unavailable.", ex);
        }
    }

    public record SourceReference(
            UUID documentId,
            String documentTitle,
            String filename,
            int pageNumber,
            double similarity
    ) {
    }

    public record RagAnswer(
            String answer,
            boolean sufficientEvidence,
            List<SourceReference> sources
    ) {
    }
}
