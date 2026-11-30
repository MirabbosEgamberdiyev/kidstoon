package uz.kidstoon.api.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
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
import uz.kidstoon.common.i18n.AppLocale;
import uz.kidstoon.common.i18n.Messages;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Maps exceptions to RFC 7807 problem details. All client-facing text (detail and validation messages) is
 * localized to uz, ru or en from the request's Accept-Language header; the default is uz.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Pattern MESSAGE_KEY = Pattern.compile("^\\{([^{}]+)}$");

    @ExceptionHandler(KidsToonException.class)
    public ResponseEntity<ApiProblemDetails> handleKidsToonException(KidsToonException ex, HttpServletRequest request) {
        log.warn("KidsToonException handled on {}: [{}] {}",
                request.getRequestURI(), ex.getErrorCode(), ex.getMessage());

        String locale = resolveLocale(request);
        String detail = ex.localizedDetail(locale);
        if (detail == null) {
            detail = LegacyErrorMessages.translate(ex.getDetail(), locale);
        }
        if (detail == null) {
            // Unknown free-form/technical detail: never leak a fixed language, use the localized error-code text.
            detail = ex.getErrorCode().getMessage(locale);
        }

        ApiProblemDetails problem = ApiProblemDetails.fromErrorCode(
                ex.getErrorCode(),
                detail,
                request.getRequestURI(),
                locale
        );

        return ResponseEntity
                .status(ex.getErrorCode().getHttpStatus())
                .body(problem);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiProblemDetails> handleValidationException(MethodArgumentNotValidException ex, HttpServletRequest request) {
        String locale = resolveLocale(request);
        Map<String, Object> invalidParams = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            invalidParams.put(fieldError.getField(), localizeFieldError(fieldError, locale));
        }

        ApiProblemDetails problem = ApiProblemDetails.builder()
                .type(URI.create("https://kidstoon.uz/errors/validation"))
                .title("VALIDATION_ERROR")
                .status(HttpStatus.BAD_REQUEST.value())
                .detail(Messages.get(locale, "error.validation.failed"))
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
        String locale = resolveLocale(request);
        ApiProblemDetails problem = ApiProblemDetails.fromErrorCode(
                ErrorCode.INVALID_CREDENTIALS,
                ErrorCode.INVALID_CREDENTIALS.getMessage(locale),
                request.getRequestURI(),
                locale
        );
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(problem);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiProblemDetails> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        String locale = resolveLocale(request);
        ApiProblemDetails problem = ApiProblemDetails.fromErrorCode(
                ErrorCode.ACCESS_DENIED,
                ErrorCode.ACCESS_DENIED.getMessage(locale),
                request.getRequestURI(),
                locale
        );
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(problem);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiProblemDetails> handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        String locale = resolveLocale(request);
        log.warn("IllegalArgumentException handled on {}: {}", request.getRequestURI(), ex.getMessage());
        String detail = LegacyErrorMessages.translate(ex.getMessage(), locale);
        ApiProblemDetails problem = ApiProblemDetails.builder()
                .type(URI.create("https://kidstoon.uz/errors/illegal-argument"))
                .title("BAD_REQUEST")
                .status(HttpStatus.BAD_REQUEST.value())
                .detail(detail != null ? detail : Messages.get(locale, "error.badRequest"))
                .errorCode("REQ_001")
                .retryPolicy(ErrorRetryPolicy.REQUIRES_EDIT)
                .instance(URI.create(request.getRequestURI()))
                .timestamp(Instant.now())
                .build();

        return ResponseEntity.badRequest().body(problem);
    }

    @ExceptionHandler({
            org.springframework.http.converter.HttpMessageNotReadableException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class,
            org.springframework.web.bind.MissingRequestHeaderException.class,
            jakarta.validation.ConstraintViolationException.class
    })
    public ResponseEntity<ApiProblemDetails> handleMalformedRequest(Exception ex, HttpServletRequest request) {
        log.warn("Malformed request on {}: {}", request.getRequestURI(), ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "REQ_001", "error.badRequest", ErrorRetryPolicy.REQUIRES_EDIT, request);
    }

    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiProblemDetails> handleMethodNotSupported(Exception ex, HttpServletRequest request) {
        return problem(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "REQ_405", "error.badRequest", ErrorRetryPolicy.REQUIRES_EDIT, request);
    }

    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiProblemDetails> handleMediaTypeNotSupported(Exception ex, HttpServletRequest request) {
        return problem(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE", "REQ_415", "error.badRequest", ErrorRetryPolicy.REQUIRES_EDIT, request);
    }

    @ExceptionHandler({
            org.springframework.web.servlet.resource.NoResourceFoundException.class,
            org.springframework.web.servlet.NoHandlerFoundException.class
    })
    public ResponseEntity<ApiProblemDetails> handleNoResource(Exception ex, HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, "NOT_FOUND", "REQ_404", "error.badRequest", ErrorRetryPolicy.REQUIRES_EDIT, request);
    }

    private ResponseEntity<ApiProblemDetails> problem(HttpStatus status, String title, String code, String messageKey,
                                                      ErrorRetryPolicy retry, HttpServletRequest request) {
        ApiProblemDetails problem = ApiProblemDetails.builder()
                .type(URI.create("https://kidstoon.uz/errors/" + title.toLowerCase().replace('_', '-')))
                .title(title)
                .status(status.value())
                .detail(Messages.get(resolveLocale(request), messageKey))
                .errorCode(code)
                .retryPolicy(retry)
                .instance(URI.create(request.getRequestURI()))
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(status).body(problem);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiProblemDetails> handleGeneralException(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception on {}: {}", request.getRequestURI(), ex.getMessage(), ex);

        String locale = resolveLocale(request);
        ApiProblemDetails problem = ApiProblemDetails.builder()
                .type(URI.create("https://kidstoon.uz/errors/internal-server-error"))
                .title("INTERNAL_SERVER_ERROR")
                .status(HttpStatus.INTERNAL_SERVER_ERROR.value())
                .detail(Messages.get(locale, "error.internal"))
                .errorCode("SYS_500")
                .retryPolicy(ErrorRetryPolicy.RETRYABLE)
                .instance(URI.create(request.getRequestURI()))
                .timestamp(Instant.now())
                .build();

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(problem);
    }

    /** Resolves uz/ru/en from Accept-Language (e.g. "ru-RU,ru;q=0.9"); defaults to uz. */
    static String resolveLocale(HttpServletRequest request) {
        return AppLocale.resolve(request.getHeader("Accept-Language"));
    }

    /**
     * Resolves a Bean Validation message in the request locale. Constraint messages written as keys
     * ("{validation.password.size}") or left at the Jakarta default ("{jakarta.validation.constraints.NotBlank.message}")
     * are looked up in the i18n bundles using the constraint attributes (min, max, value) as arguments.
     */
    static String localizeFieldError(FieldError fieldError, String locale) {
        ConstraintViolation<?> violation = null;
        try {
            violation = fieldError.unwrap(ConstraintViolation.class);
        } catch (IllegalArgumentException ignored) {
            // not produced by Bean Validation (e.g. type mismatch)
        }
        if (violation != null) {
            Object[] args = constraintArgs(violation.getConstraintDescriptor().getAttributes());
            Matcher m = MESSAGE_KEY.matcher(violation.getMessageTemplate());
            if (m.matches() && Messages.has(locale, m.group(1))) {
                return Messages.get(locale, m.group(1), args);
            }
            String generic = "jakarta.validation.constraints."
                    + violation.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName() + ".message";
            if (Messages.has(locale, generic)) {
                return Messages.get(locale, generic, args);
            }
        }
        return fieldError.getDefaultMessage();
    }

    private static Object[] constraintArgs(Map<String, Object> attributes) {
        List<Object> args = new ArrayList<>();
        if (attributes.containsKey("min")) {
            args.add(attributes.get("min"));
        }
        if (attributes.containsKey("max")) {
            args.add(attributes.get("max"));
        }
        if (args.isEmpty() && attributes.containsKey("value")) {
            args.add(attributes.get("value"));
        }
        return args.toArray();
    }
}
