package uz.kidstoon.storage.service;

import uz.kidstoon.storage.model.StoredObjectMetadata;

import java.io.InputStream;
import java.nio.file.Path;
import java.time.Duration;

public interface StorageService {

    StoredObjectMetadata upload(String key, InputStream inputStream, long contentLength, String contentType);

    StoredObjectMetadata uploadFile(String key, Path filePath, String contentType);

    StoredObjectMetadata uploadBytes(String key, byte[] data, String contentType);

    InputStream download(String key);

    Path downloadToFile(String key, Path targetPath);

    byte[] downloadBytes(String key);

    String generatePresignedUrl(String key, Duration duration);

    boolean exists(String key);

    void delete(String key);

    void deletePrefix(String prefix);

    long cleanupIntermediates(int retentionDays);
}
