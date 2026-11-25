package uz.kidstoon.storage.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.util.HashUtils;
import uz.kidstoon.storage.config.StorageProperties;
import uz.kidstoon.storage.model.StoredObjectMetadata;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class S3StorageServiceImpl implements StorageService {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final StorageProperties properties;

    public record CachedPresignedUrl(String url, Instant expiresAt) {}
    private final Map<String, CachedPresignedUrl> presignedUrlCache = new ConcurrentHashMap<>();

    @Override
    public StoredObjectMetadata upload(String key, InputStream inputStream, long contentLength, String contentType) {
        try {
            byte[] allBytes = inputStream.readAllBytes();
            return uploadBytes(key, allBytes, contentType);
        } catch (IOException e) {
            log.error("Failed to read input stream for S3 key: {}", key, e);
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "Failed to read data for S3 upload: " + key, e);
        }
    }

    @Override
    public StoredObjectMetadata uploadFile(String key, Path filePath, String contentType) {
        try {
            if (!Files.exists(filePath)) {
                throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "File not found: " + filePath);
            }
            long size = Files.size(filePath);
            byte[] fileBytes = Files.readAllBytes(filePath);
            String sha256 = HashUtils.sha256(fileBytes);

            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(properties.getBucket())
                    .key(key)
                    .contentType(contentType != null ? contentType : "application/octet-stream")
                    .contentLength(size)
                    .build();

            PutObjectResponse response = s3Client.putObject(request, RequestBody.fromBytes(fileBytes));
            presignedUrlCache.remove(key);
            log.info("Uploaded file to S3: bucket={}, key={}, size={}, sha256={}",
                    properties.getBucket(), key, size, sha256);

            return StoredObjectMetadata.builder()
                    .bucket(properties.getBucket())
                    .s3Key(key)
                    .mimeType(contentType)
                    .sizeBytes(size)
                    .sha256(sha256)
                    .etag(response.eTag())
                    .build();
        } catch (S3Exception | IOException e) {
            log.error("S3 upload failed for key: {}", key, e);
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "S3 upload failed for key " + key, e);
        }
    }

    @Override
    public StoredObjectMetadata uploadBytes(String key, byte[] data, String contentType) {
        try {
            long size = data.length;
            String sha256 = HashUtils.sha256(data);

            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(properties.getBucket())
                    .key(key)
                    .contentType(contentType != null ? contentType : "application/octet-stream")
                    .contentLength(size)
                    .build();

            PutObjectResponse response = s3Client.putObject(request, RequestBody.fromBytes(data));
            presignedUrlCache.remove(key);
            log.info("Uploaded bytes to S3: bucket={}, key={}, size={}, sha256={}",
                    properties.getBucket(), key, size, sha256);

            return StoredObjectMetadata.builder()
                    .bucket(properties.getBucket())
                    .s3Key(key)
                    .mimeType(contentType)
                    .sizeBytes(size)
                    .sha256(sha256)
                    .etag(response.eTag())
                    .build();
        } catch (S3Exception e) {
            log.error("S3 uploadBytes failed for key: {}", key, e);
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "S3 uploadBytes failed for key " + key, e);
        }
    }

    @Override
    public InputStream download(String key) {
        try {
            GetObjectRequest request = GetObjectRequest.builder()
                    .bucket(properties.getBucket())
                    .key(key)
                    .build();

            ResponseInputStream<GetObjectResponse> responseInputStream = s3Client.getObject(request);
            byte[] allBytes = responseInputStream.readAllBytes();
            return new ByteArrayInputStream(allBytes);
        } catch (NoSuchKeyException e) {
            log.warn("S3 object not found: {}", key);
            throw new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "S3 object not found: " + key, e);
        } catch (S3Exception | IOException e) {
            log.error("S3 download failed for key: {}", key, e);
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "S3 download failed for key " + key, e);
        }
    }

    @Override
    public Path downloadToFile(String key, Path destinationPath) {
        try {
            if (destinationPath.getParent() != null) {
                Files.createDirectories(destinationPath.getParent());
            }

            GetObjectRequest request = GetObjectRequest.builder()
                    .bucket(properties.getBucket())
                    .key(key)
                    .build();

            try (ResponseInputStream<GetObjectResponse> s3Stream = s3Client.getObject(request)) {
                Files.copy(s3Stream, destinationPath, StandardCopyOption.REPLACE_EXISTING);
            }

            log.info("Downloaded S3 object {} to {}", key, destinationPath);
            return destinationPath;
        } catch (NoSuchKeyException e) {
            log.warn("S3 object not found: {}", key);
            throw new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "S3 object not found: " + key, e);
        } catch (S3Exception | IOException e) {
            log.error("S3 download to file failed for key: {}", key, e);
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "S3 downloadToFile failed for key " + key, e);
        }
    }

    @Override
    public byte[] downloadBytes(String key) {
        try {
            GetObjectRequest request = GetObjectRequest.builder()
                    .bucket(properties.getBucket())
                    .key(key)
                    .build();

            ResponseInputStream<GetObjectResponse> responseInputStream = s3Client.getObject(request);
            return responseInputStream.readAllBytes();
        } catch (NoSuchKeyException e) {
            log.warn("S3 object not found: {}", key);
            throw new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "S3 object not found: " + key, e);
        } catch (S3Exception | IOException e) {
            log.error("S3 downloadBytes failed for key: {}", key, e);
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "S3 downloadBytes failed for key " + key, e);
        }
    }

    @Override
    public String generatePresignedUrl(String key, Duration duration) {
        if (key == null || key.isBlank()) {
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "Storage key cannot be empty");
        }

        // Enforce tenant ownership check if tenant context is active
        uz.kidstoon.common.tenant.TenantContextHolder.getTenantId().ifPresent(currentTenantId ->
                TenantStorageKeyResolver.validateOwnership(key, currentTenantId)
        );

        // Cap expiry duration to maximum 60 minutes (short expiry defense)
        Duration effectiveDuration = duration != null && duration.toMinutes() <= 60
                ? duration
                : Duration.ofMinutes(15);

        CachedPresignedUrl cached = presignedUrlCache.get(key);
        if (cached != null && Instant.now().plus(Duration.ofMinutes(3)).isBefore(cached.expiresAt())) {
            log.debug("Reusing valid cached presigned URL for key: {}", key);
            return cached.url();
        }

        try {
            GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                    .bucket(properties.getBucket())
                    .key(key)
                    .build();

            GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                    .signatureDuration(effectiveDuration)
                    .getObjectRequest(getObjectRequest)
                    .build();

            PresignedGetObjectRequest presigned = s3Presigner.presignGetObject(presignRequest);
            String url = presigned.url().toString();
            presignedUrlCache.put(key, new CachedPresignedUrl(url, Instant.now().plus(effectiveDuration)));
            return url;
        } catch (Exception e) {
            log.error("Error generating presigned URL for key: {}", key, e);
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "Failed to generate presigned URL for " + key, e);
        }
    }

    @Override
    public boolean exists(String key) {
        try {
            HeadObjectRequest request = HeadObjectRequest.builder()
                    .bucket(properties.getBucket())
                    .key(key)
                    .build();
            s3Client.headObject(request);
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return false;
            }
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "S3 headObject error: " + key, e);
        }
    }

    @Override
    public void delete(String key) {
        try {
            DeleteObjectRequest request = DeleteObjectRequest.builder()
                    .bucket(properties.getBucket())
                    .key(key)
                    .build();
            s3Client.deleteObject(request);
            presignedUrlCache.remove(key);
            log.info("Deleted S3 object: key={}", key);
        } catch (S3Exception e) {
            log.error("Failed to delete S3 object: {}", key, e);
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "Failed to delete S3 object: " + key, e);
        }
    }

    @Override
    public void deletePrefix(String prefix) {
        try {
            ListObjectsV2Request listRequest = ListObjectsV2Request.builder()
                    .bucket(properties.getBucket())
                    .prefix(prefix)
                    .build();

            ListObjectsV2Response listResponse = s3Client.listObjectsV2(listRequest);
            List<ObjectIdentifier> toDelete = listResponse.contents().stream()
                    .map(o -> {
                        presignedUrlCache.remove(o.key());
                        return ObjectIdentifier.builder().key(o.key()).build();
                    })
                    .toList();

            if (!toDelete.isEmpty()) {
                DeleteObjectsRequest deleteRequest = DeleteObjectsRequest.builder()
                        .bucket(properties.getBucket())
                        .delete(Delete.builder().objects(toDelete).build())
                        .build();
                s3Client.deleteObjects(deleteRequest);
                log.info("Deleted {} objects under prefix: {}", toDelete.size(), prefix);
            }
        } catch (S3Exception e) {
            log.error("Failed to delete S3 objects under prefix: {}", prefix, e);
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "Failed to delete prefix: " + prefix, e);
        }
    }

    @Override
    public long cleanupIntermediates(int retentionDays) {
        int days = retentionDays > 0 ? retentionDays : 30;
        Instant cutoff = Instant.now().minus(Duration.ofDays(days));
        long deletedCount = 0;
        try {
            ListObjectsV2Request listRequest = ListObjectsV2Request.builder()
                    .bucket(properties.getBucket())
                    .prefix("intermediates/")
                    .build();
            ListObjectsV2Response listResponse = s3Client.listObjectsV2(listRequest);
            for (S3Object obj : listResponse.contents()) {
                if (obj.lastModified().isBefore(cutoff)) {
                    delete(obj.key());
                    deletedCount++;
                }
            }
        } catch (Exception e) {
            log.error("Error during cleanupIntermediates", e);
        }
        return deletedCount;
    }

    public int getPresignedUrlCacheSize() {
        return presignedUrlCache.size();
    }

    public void clearPresignedUrlCache() {
        presignedUrlCache.clear();
    }
}
