-- ==============================================================================
-- FleetCare Database Schema - V2: pgvector Document Chunks for Multi-Tenant RAG
-- ==============================================================================

CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE document_chunks (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    document_id     UUID NOT NULL,
    page_number     INT NOT NULL DEFAULT 1,
    chunk_index     INT NOT NULL,
    content         TEXT NOT NULL,
    embedding       vector(1536) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_chunk_doc_org FOREIGN KEY (document_id, organization_id)
        REFERENCES documents(id, organization_id) ON DELETE CASCADE,
    CONSTRAINT uq_chunk_doc_idx UNIQUE (document_id, chunk_index)
);

-- HNSW index for cosine similarity search
CREATE INDEX idx_document_chunks_embedding_hnsw
    ON document_chunks USING hnsw (embedding vector_cosine_ops);

CREATE INDEX idx_document_chunks_org_doc
    ON document_chunks (organization_id, document_id);
