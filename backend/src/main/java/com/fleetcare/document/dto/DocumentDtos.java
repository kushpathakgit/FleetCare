package com.fleetcare.document.dto;

import com.fleetcare.document.DocumentCategory;
import com.fleetcare.document.IngestionStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public class DocumentDtos {

    public record DocumentResponse(
            UUID id,
            UUID vehicleId,
            String title,
            String originalFilename,
            String contentType,
            long fileSizeBytes,
            DocumentCategory category,
            String storageProvider,
            IngestionStatus ingestionStatus,
            String ingestionError,
            Integer pageCount,
            Instant createdAt
    ) {
    }

    public record PresignUploadRequest(
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 255) String filename,
            @NotBlank @Size(max = 120) String contentType,
            @Min(1) long fileSizeBytes,
            @NotNull DocumentCategory category,
            UUID vehicleId
    ) {
    }

    public record PresignUploadResponse(
            UUID documentId,
            String storageProvider,
            String presignedUploadUrl,
            String storageKey
    ) {
    }

    public record DownloadUrlResponse(
            UUID documentId,
            String storageProvider,
            String downloadUrl
    ) {
    }
}
