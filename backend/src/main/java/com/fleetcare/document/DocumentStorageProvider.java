package com.fleetcare.document;

import java.io.InputStream;
import java.util.Optional;

public interface DocumentStorageProvider {
    String providerName();
    void store(String storageKey, InputStream data, long contentLength, String contentType);
    byte[] read(String storageKey);
    void delete(String storageKey);
    Optional<String> createPresignedUploadUrl(String storageKey, String contentType);
    Optional<String> createPresignedDownloadUrl(String storageKey);
}
