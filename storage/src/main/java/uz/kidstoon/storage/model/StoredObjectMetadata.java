package uz.kidstoon.storage.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StoredObjectMetadata {
    private String s3Key;
    private String bucket;
    private String mimeType;
    private long sizeBytes;
    private String sha256;
    private String etag;
}
