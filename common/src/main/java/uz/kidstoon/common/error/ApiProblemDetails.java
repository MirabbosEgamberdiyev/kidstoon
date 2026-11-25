package uz.kidstoon.common.error;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.net.URI;
import java.time.Instant;
import java.util.Map;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApiProblemDetails {

    private URI type;
    private String title;
    private int status;
    private String detail;
    private String errorCode;
    private ErrorRetryPolicy retryPolicy;
    private URI instance;
    private Instant timestamp;
    private Map<String, Object> invalidParams;

    public static ApiProblemDetails fromErrorCode(ErrorCode errorCode, String detail, String path, String locale) {
        return ApiProblemDetails.builder()
                .type(URI.create("https://kidstoon.uz/errors/" + errorCode.getCode().toLowerCase()))
                .title(errorCode.name())
                .status(errorCode.getHttpStatus().value())
                .detail(detail != null ? detail : errorCode.getMessage(locale))
                .errorCode(errorCode.getCode())
                .retryPolicy(errorCode.getRetryPolicy())
                .instance(URI.create(path != null ? path : ""))
                .timestamp(Instant.now())
                .build();
    }
}
