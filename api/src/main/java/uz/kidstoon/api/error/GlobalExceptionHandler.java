package uz.kidstoon.api.error;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import uz.kidstoon.common.error.ApiProblemDetails;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.ErrorRetryPolicy;
import uz.kidstoon.common.error.KidsToonException;

import java.net.URI;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(KidsToonException.class)
    public ResponseEntity<ApiProblemDetails> handleKidsToonException(KidsToonException ex, HttpServletRequest request) {
        log.warn("KidsToonException handled on {}: [{}] {}",
                request.getRequestURI(), ex.getErrorCode(), ex.getMessage());

        String locale = request.getHeader("Accept-Language");
        if (locale == null || locale.isBlank()) {
            locale = "uz";
        }

        ApiProblemDetails problem = ApiProblemDetails.fromErrorCode(
                ex.getErrorCode(),
                ex.getMessage(),
                request.getRequestURI(),
                locale
        );

        return ResponseEntity
                .status(ex.getErrorCode().getHttpStatus())
                .body(problem);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiProblemDetails> handleValidationException(MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, Object> invalidParams = new HashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            invalidParams.put(fieldError.getField(), fieldError.getDefaultMessage());
        }

        ApiProblemDetails problem = ApiProblemDetails.builder()
                .type(URI.create("https://kidstoon.uz/errors/validation"))
                .title("VALIDATION_ERROR")
                .status(HttpStatus.BAD_REQUEST.value())
                .detail("Request validation failed")
                .errorCode("VAL_001")
                .retryPolicy(ErrorRetryPolicy.REQUIRES_EDIT)
                .instance(URI.create(request.getRequestURI()))
                .timestamp(Instant.now())
                .invalidParams(invalidParams)
                .build();

        return ResponseEntity.badRequest().body(problem);
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiProblemDetails> handleBadCredentials(BadCredentialsException ex, HttpServletRequest request) {
        ApiProblemDetails problem = ApiProblemDetails.fromErrorCode(
                ErrorCode.INVALID_CREDENTIALS,
                ex.getMessage(),
                request.getRequestURI(),
                "uz"
        );
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(problem);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiProblemDetails> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        ApiProblemDetails problem = ApiProblemDetails.fromErrorCode(
                ErrorCode.ACCESS_DENIED,
                ex.getMessage(),
                request.getRequestURI(),
                "uz"
        );
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(problem);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiProblemDetails> handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        ApiProblemDetails problem = ApiProblemDetails.builder()
                .type(URI.create("https://kidstoon.uz/errors/illegal-argument"))
                .title("BAD_REQUEST")
                .status(HttpStatus.BAD_REQUEST.value())
                .detail(ex.getMessage())
                .errorCode("REQ_001")
                .retryPolicy(ErrorRetryPolicy.REQUIRES_EDIT)
                .instance(URI.create(request.getRequestURI()))
                .timestamp(Instant.now())
                .build();

        return ResponseEntity.badRequest().body(problem);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiProblemDetails> handleGeneralException(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception on {}: {}", request.getRequestURI(), ex.getMessage(), ex);

        ApiProblemDetails problem = ApiProblemDetails.builder()
                .type(URI.create("https://kidstoon.uz/errors/internal-server-error"))
                .title("INTERNAL_SERVER_ERROR")
                .status(HttpStatus.INTERNAL_SERVER_ERROR.value())
                .detail("An unexpected internal server error occurred")
                .errorCode("SYS_500")
                .retryPolicy(ErrorRetryPolicy.RETRYABLE)
                .instance(URI.create(request.getRequestURI()))
                .timestamp(Instant.now())
                .build();

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(problem);
    }
}
