package com.fleetcare.ai.ingestion;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Direct pgvector repository using JdbcTemplate for explicit multi-tenant vector retrieval.
 * Every similarity search enforces WHERE organization_id = ? at the SQL level.
 */
@Repository
public class DocumentChunkRepository {

    private final JdbcTemplate jdbcTemplate;

    public DocumentChunkRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void deleteByDocumentId(UUID documentId) {
        jdbcTemplate.update("DELETE FROM document_chunks WHERE document_id = ?", documentId);
    }

    public void insertChunk(UUID organizationId, UUID documentId, int pageNumber,
                            int chunkIndex, String content, float[] embedding) {
        String vectorLiteral = toVectorLiteral(embedding);
        jdbcTemplate.update("""
                INSERT INTO document_chunks (id, organization_id, document_id, page_number, chunk_index, content, embedding, created_at)
                VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, ?::vector, NOW())
                """,
                organizationId, documentId, pageNumber, chunkIndex, content, vectorLiteral
        );
    }

    public List<RetrievedChunk> findSimilarChunks(UUID organizationId, float[] queryEmbedding,
                                                  int topK, double similarityThreshold) {
        String vectorLiteral = toVectorLiteral(queryEmbedding);
        return jdbcTemplate.query("""
                SELECT c.document_id, d.title, d.original_filename, c.page_number, c.chunk_index, c.content,
                       (1 - (c.embedding <=> ?::vector)) AS similarity
                FROM document_chunks c
                INNER JOIN documents d ON d.id = c.document_id AND d.organization_id = c.organization_id
                WHERE c.organization_id = ?
                  AND d.active = TRUE
                  AND (1 - (c.embedding <=> ?::vector)) >= ?
                ORDER BY c.embedding <=> ?::vector ASC
                LIMIT ?
                """,
                (rs, rowNum) -> new RetrievedChunk(
                        UUID.fromString(rs.getString("document_id")),
                        rs.getString("title"),
                        rs.getString("original_filename"),
                        rs.getInt("page_number"),
                        rs.getInt("chunk_index"),
                        rs.getString("content"),
                        rs.getDouble("similarity")
                ),
                vectorLiteral, organizationId, vectorLiteral, similarityThreshold, vectorLiteral, topK
        );
    }

    public long countByOrganizationId(UUID organizationId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM document_chunks WHERE organization_id = ?",
                Long.class, organizationId
        );
        return count == null ? 0L : count;
    }

    private String toVectorLiteral(float[] embedding) {
        return IntStream.range(0, embedding.length)
                .mapToObj(i -> Float.toString(embedding[i]))
                .collect(Collectors.joining(",", "[", "]"));
    }

    public record RetrievedChunk(
            UUID documentId,
            String documentTitle,
            String filename,
            int pageNumber,
            int chunkIndex,
            String content,
            double similarity
    ) {
    }
}
