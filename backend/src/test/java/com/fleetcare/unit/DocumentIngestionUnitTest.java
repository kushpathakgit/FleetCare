package com.fleetcare.unit;

import com.fleetcare.ai.config.AiFeatureProperties;
import com.fleetcare.ai.ingestion.DocumentIngestionService;
import com.fleetcare.document.Document;
import com.fleetcare.document.DocumentCategory;
import com.fleetcare.document.DocumentRepository;
import com.fleetcare.document.DocumentStorageProvider;
import com.fleetcare.document.IngestionStatus;
import com.fleetcare.ai.ingestion.DocumentChunkRepository;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;

import java.io.ByteArrayOutputStream;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DocumentIngestionUnitTest {

    private byte[] createValidPdf(String text) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 700);
                cs.showText(text);
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void ingestsValidPdfChunksAndEmbeddingsSuccessfully() throws Exception {
        UUID orgId = UUID.randomUUID();
        UUID docId = UUID.randomUUID();
        byte[] pdfBytes = createValidPdf("Recommended brake inspection interval is every 10000 kilometers or 6 months.");

        Document doc = new Document(orgId, null, null, "Brake Manual", "brake.pdf",
                "application/pdf", pdfBytes.length, DocumentCategory.MANUAL, "LOCAL", "key/brake.pdf", IngestionStatus.PENDING);

        DocumentRepository docRepo = mock(DocumentRepository.class);
        when(docRepo.findByIdAndOrganizationId(docId, orgId)).thenReturn(Optional.of(doc));

        DocumentStorageProvider storage = mock(DocumentStorageProvider.class);
        when(storage.read("key/brake.pdf")).thenReturn(pdfBytes);

        DocumentChunkRepository chunkRepo = mock(DocumentChunkRepository.class);
        EmbeddingModel embeddingModel = mock(EmbeddingModel.class);
        when(embeddingModel.embed(anyString())).thenReturn(new float[]{0.1f, 0.2f, 0.3f});

        ObjectProvider<EmbeddingModel> embProvider = mock(ObjectProvider.class);
        when(embProvider.getIfAvailable()).thenReturn(embeddingModel);

        AiFeatureProperties props = new AiFeatureProperties(true, "sk-test", 1536, 10, 10, 500, 100, 5, 0.35);
        DocumentIngestionService service = new DocumentIngestionService(docRepo, storage, chunkRepo, embProvider, props);

        service.ingestDocument(orgId, docId);

        assertEquals(IngestionStatus.INGESTED, doc.getIngestionStatus());
        assertEquals(1, doc.getPageCount());
        assertNull(doc.getIngestionError());
        verify(chunkRepo, times(1)).insertChunk(eq(orgId), any(), eq(1), eq(0), contains("brake inspection"), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void marksFailedWhenEmbeddingProviderNotConfigured() throws Exception {
        UUID orgId = UUID.randomUUID();
        UUID docId = UUID.randomUUID();
        byte[] pdfBytes = createValidPdf("Sample maintenance manual text for testing unconfigured embedding model.");

        Document doc = new Document(orgId, null, null, "Manual", "m.pdf",
                "application/pdf", pdfBytes.length, DocumentCategory.MANUAL, "LOCAL", "key/m.pdf", IngestionStatus.PENDING);

        DocumentRepository docRepo = mock(DocumentRepository.class);
        when(docRepo.findByIdAndOrganizationId(docId, orgId)).thenReturn(Optional.of(doc));
        DocumentStorageProvider storage = mock(DocumentStorageProvider.class);
        when(storage.read("key/m.pdf")).thenReturn(pdfBytes);
        ObjectProvider<EmbeddingModel> embProvider = mock(ObjectProvider.class);
        when(embProvider.getIfAvailable()).thenReturn(null);

        AiFeatureProperties props = new AiFeatureProperties(false, "not-configured", 1536, 10, 10, 500, 100, 5, 0.35);
        DocumentIngestionService service = new DocumentIngestionService(docRepo, storage, mock(DocumentChunkRepository.class), embProvider, props);

        service.ingestDocument(orgId, docId);

        assertEquals(IngestionStatus.FAILED, doc.getIngestionStatus());
        assertTrue(doc.getIngestionError().contains("not configured"));
    }
}
