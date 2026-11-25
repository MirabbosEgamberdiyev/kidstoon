package uz.kidstoon.storage.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.core.sync.RequestBody;
import uz.kidstoon.storage.config.StorageProperties;

import java.net.URI;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class S3PresignedUrlCacheTest {

    @Mock
    private S3Client s3Client;

    @Mock
    private S3Presigner s3Presigner;

    private StorageProperties properties;
    private S3StorageServiceImpl storageService;

    @BeforeEach
    void setUp() {
        properties = new StorageProperties();
        properties.setBucket("kidstoon-test-bucket");
        storageService = new S3StorageServiceImpl(s3Client, s3Presigner, properties);
    }

    @Test
    void shouldCacheAndReusePresignedUrl() throws Exception {
        String key = "tenants/t1/videos/job1/master.mp4";
        PresignedGetObjectRequest mockPresigned = mock(PresignedGetObjectRequest.class);
        when(mockPresigned.url()).thenReturn(URI.create("https://s3.kidstoon.uz/master.mp4?sig=xyz123").toURL());
        when(s3Presigner.presignGetObject(any(GetObjectPresignRequest.class))).thenReturn(mockPresigned);

        // 1st invocation -> presigner called
        String url1 = storageService.generatePresignedUrl(key, Duration.ofMinutes(15));
        assertThat(url1).isEqualTo("https://s3.kidstoon.uz/master.mp4?sig=xyz123");
        verify(s3Presigner, times(1)).presignGetObject(any(GetObjectPresignRequest.class));

        // 2nd invocation with same key -> served from cache, presigner NOT called again
        String url2 = storageService.generatePresignedUrl(key, Duration.ofMinutes(15));
        assertThat(url2).isEqualTo(url1);
        verify(s3Presigner, times(1)).presignGetObject(any(GetObjectPresignRequest.class));
        assertThat(storageService.getPresignedUrlCacheSize()).isEqualTo(1);
    }

    @Test
    void shouldInvalidateCacheOnDelete() throws Exception {
        String key = "tenants/t1/videos/job1/thumbnail.jpg";
        PresignedGetObjectRequest mockPresigned = mock(PresignedGetObjectRequest.class);
        when(mockPresigned.url()).thenReturn(URI.create("https://s3.kidstoon.uz/thumb.jpg?sig=abc").toURL());
        when(s3Presigner.presignGetObject(any(GetObjectPresignRequest.class))).thenReturn(mockPresigned);

        storageService.generatePresignedUrl(key, Duration.ofMinutes(15));
        assertThat(storageService.getPresignedUrlCacheSize()).isEqualTo(1);

        // Delete object
        storageService.delete(key);
        assertThat(storageService.getPresignedUrlCacheSize()).isEqualTo(0);
        verify(s3Client).deleteObject(any(DeleteObjectRequest.class));

        // Calling again re-triggers presigner
        storageService.generatePresignedUrl(key, Duration.ofMinutes(15));
        verify(s3Presigner, times(2)).presignGetObject(any(GetObjectPresignRequest.class));
    }

    @Test
    void shouldInvalidateCacheOnUploadBytes() throws Exception {
        String key = "tenants/t1/videos/job1/preview.png";
        PresignedGetObjectRequest mockPresigned = mock(PresignedGetObjectRequest.class);
        when(mockPresigned.url()).thenReturn(URI.create("https://s3.kidstoon.uz/preview.png?sig=preview").toURL());
        when(s3Presigner.presignGetObject(any(GetObjectPresignRequest.class))).thenReturn(mockPresigned);
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenReturn(PutObjectResponse.builder().eTag("etag123").build());

        storageService.generatePresignedUrl(key, Duration.ofMinutes(15));
        assertThat(storageService.getPresignedUrlCacheSize()).isEqualTo(1);

        // Uploading new version invalidates cached URL
        storageService.uploadBytes(key, new byte[]{1, 2, 3}, "image/png");
        assertThat(storageService.getPresignedUrlCacheSize()).isEqualTo(0);
    }
}
