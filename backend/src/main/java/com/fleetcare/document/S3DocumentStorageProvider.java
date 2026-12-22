package com.fleetcare.document;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.io.InputStream;
import java.time.Duration;
import java.util.Optional;

/**
 * AWS S3 storage provider using default AWS credential chain (IAM role on EC2 or env vars).
 */
@Component
@ConditionalOnProperty(name = "fleetcare.storage.provider", havingValue = "s3")
public class S3DocumentStorageProvider implements DocumentStorageProvider {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final String bucket;
    private final Duration presignDuration;

    public S3DocumentStorageProvider(
            @Value("${fleetcare.storage.aws.region:ap-south-1}") String region,
            @Value("${fleetcare.storage.aws.bucket}") String bucket,
            @Value("${fleetcare.storage.aws.presign-expiration-minutes:15}") long presignMinutes) {
        Region awsRegion = Region.of(region);
        this.s3Client = S3Client.builder().region(awsRegion).build();
        this.s3Presigner = S3Presigner.builder().region(awsRegion).build();
        this.bucket = bucket;
        this.presignDuration = Duration.ofMinutes(presignMinutes);
    }

    @Override
    public String providerName() {
        return "S3";
    }

    @Override
    public void store(String storageKey, InputStream data, long contentLength, String contentType) {
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(storageKey)
                .contentType(contentType)
                .build();
        s3Client.putObject(request, RequestBody.fromInputStream(data, contentLength));
    }

    @Override
    public byte[] read(String storageKey) {
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucket)
                .key(storageKey)
                .build();
        return s3Client.getObjectAsBytes(request).asByteArray();
    }

    @Override
    public void delete(String storageKey) {
        s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(storageKey).build());
    }

    @Override
    public Optional<String> createPresignedUploadUrl(String storageKey, String contentType) {
        PutObjectRequest put = PutObjectRequest.builder()
                .bucket(bucket)
                .key(storageKey)
                .contentType(contentType)
                .build();
        String url = s3Presigner.presignPutObject(PutObjectPresignRequest.builder()
                .signatureDuration(presignDuration)
                .putObjectRequest(put)
                .build()).url().toString();
        return Optional.of(url);
    }

    @Override
    public Optional<String> createPresignedDownloadUrl(String storageKey) {
        GetObjectRequest get = GetObjectRequest.builder()
                .bucket(bucket)
                .key(storageKey)
                .build();
        String url = s3Presigner.presignGetObject(GetObjectPresignRequest.builder()
                .signatureDuration(presignDuration)
                .getObjectRequest(get)
                .build()).url().toString();
        return Optional.of(url);
    }
}
