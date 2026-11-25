package uz.kidstoon.youtube.error;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;

import static org.assertj.core.api.Assertions.assertThat;

class YouTubeErrorClassifierTest {

    private YouTubeErrorClassifier errorClassifier;

    @BeforeEach
    void setUp() {
        errorClassifier = new YouTubeErrorClassifier(new ObjectMapper());
    }

    @Test
    @DisplayName("Should classify quotaExceeded JSON error as YT_QUOTA_EXCEEDED")
    void shouldClassifyQuotaExceeded() {
        String json = """
                {
                  "error": {
                    "code": 403,
                    "message": "The request cannot be completed because you have exceeded your quota.",
                    "errors": [
                      {
                        "message": "The request cannot be completed because you have exceeded your quota.",
                        "domain": "youtube.quota",
                        "reason": "quotaExceeded"
                      }
                    ]
                  }
                }
                """;

        KidsToonException ex = errorClassifier.classifyError(403, json);

        assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.YT_QUOTA_EXCEEDED);
    }

    @Test
    @DisplayName("Should classify invalid_grant and 401 as YT_INVALID_GRANT")
    void shouldClassifyInvalidGrant() {
        String json = """
                {
                  "error": "invalid_grant",
                  "error_description": "Token has been expired or revoked."
                }
                """;

        KidsToonException ex = errorClassifier.classifyError(401, json);

        assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.YT_INVALID_GRANT);
    }

    @Test
    @DisplayName("Should classify uploadLimitExceeded as YT_UPLOAD_LIMIT_EXCEEDED")
    void shouldClassifyUploadLimitExceeded() {
        String json = """
                {
                  "error": {
                    "code": 403,
                    "message": "The user has exceeded the number of videos they may upload.",
                    "errors": [
                      {
                        "domain": "youtube.video",
                        "reason": "uploadLimitExceeded"
                      }
                    ]
                  }
                }
                """;

        KidsToonException ex = errorClassifier.classifyError(403, json);

        assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.YT_UPLOAD_LIMIT_EXCEEDED);
    }

    @Test
    @DisplayName("Should classify 404 video not found as YT_VIDEO_NOT_FOUND")
    void shouldClassifyVideoNotFound() {
        KidsToonException ex = errorClassifier.classifyError(404, "{\"error\": {\"message\": \"Video not found\"}}");

        assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.YT_VIDEO_NOT_FOUND);
    }
}
