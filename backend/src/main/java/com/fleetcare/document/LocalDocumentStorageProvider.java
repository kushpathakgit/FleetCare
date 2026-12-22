package com.fleetcare.document;

import com.fleetcare.common.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

/**
 * Local filesystem storage provider for development when AWS S3 credentials are not configured.
 */
@Component
@ConditionalOnProperty(name = "fleetcare.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalDocumentStorageProvider implements DocumentStorageProvider {

    private final Path baseDir;

    public LocalDocumentStorageProvider(@Value("${fleetcare.storage.local-dir:./uploads}") String localDir) {
        this.baseDir = Path.of(localDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.baseDir);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize local document storage directory: " + this.baseDir, ex);
        }
    }

    @Override
    public String providerName() {
        return "LOCAL";
    }

    @Override
    public void store(String storageKey, InputStream data, long contentLength, String contentType) {
        Path target = resolveSafe(storageKey);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(data, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to write document to local storage", ex);
        }
    }

    @Override
    public byte[] read(String storageKey) {
        Path target = resolveSafe(storageKey);
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read document from local storage: " + storageKey, ex);
        }
    }

    @Override
    public void delete(String storageKey) {
        Path target = resolveSafe(storageKey);
        try {
            Files.deleteIfExists(target);
        } catch (IOException ignored) {
        }
    }

    @Override
    public Optional<String> createPresignedUploadUrl(String storageKey, String contentType) {
        return Optional.empty();
    }

    @Override
    public Optional<String> createPresignedDownloadUrl(String storageKey) {
        return Optional.empty();
    }

    private Path resolveSafe(String storageKey) {
        Path resolved = baseDir.resolve(storageKey).normalize();
        if (!resolved.startsWith(baseDir)) {
            throw new BadRequestException("Invalid storage key path");
        }
        return resolved;
    }
}
