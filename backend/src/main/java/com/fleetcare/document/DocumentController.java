package com.fleetcare.document;

import com.fleetcare.common.util.PageResponse;
import com.fleetcare.document.dto.DocumentDtos.*;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<DocumentResponse>> list(
            @RequestParam(required = false) DocumentCategory category,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(documentService.list(category, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100))));
    }

    @GetMapping("/{id}")
    public ResponseEntity<DocumentResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(documentService.getById(id));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER', 'TECHNICIAN')")
    public ResponseEntity<DocumentResponse> upload(
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String title,
            @RequestParam DocumentCategory category,
            @RequestParam(required = false) UUID vehicleId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(documentService.upload(file, title, category, vehicleId));
    }

    @PostMapping("/presign-upload")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER')")
    public ResponseEntity<PresignUploadResponse> presignUpload(@Valid @RequestBody PresignUploadRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(documentService.createPresignedUpload(request));
    }

    @PostMapping("/{id}/confirm-upload")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER')")
    public ResponseEntity<DocumentResponse> confirmUpload(@PathVariable UUID id) {
        return ResponseEntity.ok(documentService.confirmUpload(id));
    }

    @GetMapping("/{id}/download-url")
    public ResponseEntity<DownloadUrlResponse> downloadUrl(@PathVariable UUID id) {
        return ResponseEntity.ok(documentService.getDownloadUrl(id));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable UUID id) {
        DocumentResponse doc = documentService.getById(id);
        byte[] content = documentService.downloadContent(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(doc.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(doc.originalFilename()).build().toString())
                .body(content);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER')")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        documentService.deactivate(id);
        return ResponseEntity.noContent().build();
    }
}
