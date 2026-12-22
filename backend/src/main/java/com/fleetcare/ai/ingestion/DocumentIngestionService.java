package com.fleetcare.ai.ingestion;

import com.fleetcare.ai.config.AiFeatureProperties;
import com.fleetcare.document.Document;
import com.fleetcare.document.DocumentRepository;
import com.fleetcare.document.DocumentStorageProvider;
import com.fleetcare.document.IngestionStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Extracts text from uploaded PDF maintenance manuals page-by-page,
 * splits into overlapping chunks, generates embeddings via Spring AI EmbeddingModel,
 * and stores vectors in PostgreSQL pgvector (scoped by organization_id).
 */
@Service
public class DocumentIngestionService {

    private static final Logger log = LoggerFactory.getLogger(DocumentIngestionService.class);

    private final DocumentRepository documentRepository;
    private final DocumentStorageProvider storageProvider;
    private final DocumentChunkRepository chunkRepository;
    private final ObjectProvider<EmbeddingModel> embeddingModelProvider;
    private final AiFeatureProperties properties;

    public DocumentIngestionService(DocumentRepository documentRepository,
                                    DocumentStorageProvider storageProvider,
                                    DocumentChunkRepository chunkRepository,
                                    ObjectProvider<EmbeddingModel> embeddingModelProvider,
                                    AiFeatureProperties properties) {
        this.documentRepository = documentRepository;
        this.storageProvider = storageProvider;
        this.chunkRepository = chunkRepository;
        this.embeddingModelProvider = embeddingModelProvider;
        this.properties = properties;
    }

    @Transactional
    public void ingestDocument(UUID organizationId, UUID documentId) {
        Document doc = documentRepository.findByIdAndOrganizationId(documentId, organizationId).orElse(null);
        if (doc == null || !doc.isActive()) {
            log.warn("Document not found or inactive for ingestion: org={}, doc={}", organizationId, documentId);
            return;
        }

        doc.setIngestionStatus(IngestionStatus.PROCESSING);
        doc.setIngestionError(null);
        documentRepository.save(doc);

        try {
            byte[] pdfBytes = storageProvider.read(doc.getStorageKey());
            List<PageText> pages = extractPdfPages(pdfBytes);
            if (pages.isEmpty()) {
                throw new IllegalArgumentException("PDF contains no extractable text");
            }

            List<TextChunk> chunks = chunkPages(pages, properties.getChunkSizeChars(), properties.getChunkOverlapChars());
            if (chunks.isEmpty()) {
                throw new IllegalArgumentException("No text chunks produced from PDF");
            }

            doc.setPageCount(pages.size());

            EmbeddingModel embeddingModel = embeddingModelProvider.getIfAvailable();
            if (!properties.isEmbeddingConfigured() || embeddingModel == null) {
                throw new IllegalStateException(
                        "AI embedding provider '" + properties.getEmbeddingProvider()
                                + "' not configured. Set AI_ENABLED=true and GEMINI_API_KEY to ingest manuals."
                );
            }

            // Re-ingest cleanly (idempotent even if triggered twice)
            chunkRepository.deleteByDocumentId(doc.getId());
            int index = 0;
            for (TextChunk chunk : chunks) {
                float[] embedding = embeddingModel.embed(chunk.content());
                chunkRepository.insertChunk(organizationId, doc.getId(), chunk.pageNumber(), index++, chunk.content(), embedding);
            }

            doc.setIngestionStatus(IngestionStatus.INGESTED);
            doc.setIngestionError(null);
            log.info("Ingested PDF document id={} org={} pages={} chunks={}", doc.getId(), organizationId, pages.size(), index);
        } catch (Exception ex) {
            doc.setIngestionStatus(IngestionStatus.FAILED);
            String msg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            doc.setIngestionError(msg.substring(0, Math.min(msg.length(), 1000)));
            log.error("PDF ingestion failed for doc={} org={}: {}", doc.getId(), organizationId, msg);
        }
        documentRepository.save(doc);
    }

    List<PageText> extractPdfPages(byte[] pdfBytes) {
        if (pdfBytes == null || pdfBytes.length < 5) {
            throw new IllegalArgumentException("Invalid or empty PDF file");
        }
        PagePdfDocumentReader reader = new PagePdfDocumentReader(new ByteArrayResource(pdfBytes));
        List<org.springframework.ai.document.Document> aiDocs = reader.get();
        List<PageText> pages = new ArrayList<>();
        for (int i = 0; i < aiDocs.size(); i++) {
            org.springframework.ai.document.Document pageDoc = aiDocs.get(i);
            String text = pageDoc.getText();
            int pageNum = i + 1;
            Object metaPage = pageDoc.getMetadata().get("page_number");
            if (metaPage instanceof Number n) {
                pageNum = n.intValue();
            }
            if (text != null && !text.isBlank()) {
                pages.add(new PageText(pageNum, text.trim()));
            }
        }
        return pages;
    }

    List<TextChunk> chunkPages(List<PageText> pages, int chunkSize, int overlap) {
        int safeChunkSize = Math.max(chunkSize, 200);
        int safeOverlap = Math.min(Math.max(overlap, 0), safeChunkSize / 2);
        List<TextChunk> chunks = new ArrayList<>();

        for (PageText page : pages) {
            String text = page.text().replaceAll("\\s+", " ").trim();
            int start = 0;
            while (start < text.length()) {
                int end = Math.min(text.length(), start + safeChunkSize);
                String slice = text.substring(start, end).trim();
                if (!slice.isEmpty()) {
                    chunks.add(new TextChunk(page.pageNumber(), slice));
                }
                if (end >= text.length()) {
                    break;
                }
                start = Math.max(start + 1, end - safeOverlap);
            }
        }
        return chunks;
    }

    public record PageText(int pageNumber, String text) {
    }

    public record TextChunk(int pageNumber, String content) {
    }
}
