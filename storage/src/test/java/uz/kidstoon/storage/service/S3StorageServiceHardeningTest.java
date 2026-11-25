package uz.kidstoon.storage.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.http.AbortableInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import uz.kidstoon.storage.config.StorageProperties;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class S3StorageServiceHardeningTest {

    @Mock private S3Client s3Client;
    @Mock private S3Presigner s3Presigner;

    private S3StorageServiceImpl storageService;

    @BeforeEach
    void setUp() {
        StorageProperties props = new StorageProperties();
        props.setBucket("kidstoon-assets");
        storageService = new S3StorageServiceImpl(s3Client, s3Presigner, props);
    }

    @Test
    @DisplayName("deletePrefix paginates truncated ListObjectsV2 responses across all pages")
    void shouldPaginateDeletePrefixAcrossMultiplePages() {
        ListObjectsV2Response page1 = ListObjectsV2Response.builder()
                .contents(S3Object.builder().key("jobs/1/a.png").build())
                .isTruncated(true)
                .nextContinuationToken("page-2-token")
                .build();
        ListObjectsV2Response page2 = ListObjectsV2Response.builder()
                .contents(S3Object.builder().key("jobs/1/b.png").build())
                .isTruncated(false)
                .build();

        when(s3Client.listObjectsV2(any(ListObjectsV2Request.class)))
                .thenReturn(page1)
                .thenReturn(page2);

        storageService.deletePrefix("jobs/1/");

        verify(s3Client, times(2)).listObjectsV2(any(ListObjectsV2Request.class));
        verify(s3Client, times(2)).deleteObjects(any(DeleteObjectsRequest.class));
    }

    @Test
    @DisplayName("downloadBytes closes ResponseInputStream in try-with-resources")
    void shouldCloseResponseInputStreamOnDownloadBytes() {
        AtomicBoolean closed = new AtomicBoolean(false);
        InputStream tracked = new ByteArrayInputStream(new byte[]{1, 2, 3}) {
            @Override
            public void close() throws java.io.IOException {
                closed.set(true);
                super.close();
            }
        };
        ResponseInputStream<GetObjectResponse> s3Stream = new ResponseInputStream<>(
                GetObjectResponse.builder().build(),
                AbortableInputStream.create(tracked)
        );
        when(s3Client.getObject(any(GetObjectRequest.class))).thenReturn(s3Stream);

        byte[] result = storageService.downloadBytes("tenants/1/test.bin");

        assertThat(result).containsExactly(1, 2, 3);
        assertThat(closed.get()).isTrue();
    }

    @Test
    @DisplayName("Presigned URL cache is bounded so memory does not grow indefinitely")
    void shouldBoundPresignedUrlCacheSize() throws Exception {
        PresignedGetObjectRequest mockPresigned = mock(PresignedGetObjectRequest.class);
        when(mockPresigned.url()).thenReturn(URI.create("https://minio.local/presigned").toURL());
        when(s3Presigner.presignGetObject(any(GetObjectPresignRequest.class))).thenReturn(mockPresigned);

        for (int i = 0; i < 1200; i++) {
            storageService.generatePresignedUrl("tenants/t1/jobs/k-" + i + ".mp4", Duration.ofMinutes(15));
        }

        assertThat(storageService.getPresignedUrlCacheSize()).isLessThanOrEqualTo(1000);
    }
}
