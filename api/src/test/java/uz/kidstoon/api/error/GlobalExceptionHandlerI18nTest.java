package uz.kidstoon.api.error;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.core.MethodParameter;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.beanvalidation.SpringValidatorAdapter;
import org.springframework.web.bind.MethodArgumentNotValidException;
import uz.kidstoon.api.dto.AuthDtos.SignUpRequest;
import uz.kidstoon.common.error.ApiProblemDetails;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerI18nTest {

    private static ValidatorFactory factory;
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @BeforeAll
    static void init() {
        factory = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void close() {
        factory.close();
    }

    @SuppressWarnings("unused")
    void signup(SignUpRequest request) {
    }

    private ApiProblemDetails validationProblem(String acceptLanguage) throws Exception {
        SignUpRequest bad = SignUpRequest.builder().email("not-an-email").password("short").displayName(" ").build();
        BeanPropertyBindingResult result = new BeanPropertyBindingResult(bad, "signUpRequest");
        new SpringValidatorAdapter(factory.getValidator()).validate(bad, result);
        Method m = getClass().getDeclaredMethod("signup", SignUpRequest.class);
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(new MethodParameter(m, 0), result);
        ResponseEntity<ApiProblemDetails> response = handler.handleValidationException(ex, request(acceptLanguage));
        assertThat(response.getStatusCode().value()).isEqualTo(400);
        return response.getBody();
    }

    private static MockHttpServletRequest request(String acceptLanguage) {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/signup");
        if (acceptLanguage != null) {
            req.addHeader("Accept-Language", acceptLanguage);
        }
        return req;
    }

    @Test
    void validationMessagesAreRussianForRu() throws Exception {
        ApiProblemDetails p = validationProblem("ru-RU,ru;q=0.9");
        assertThat(p.getDetail()).isEqualTo("Ошибка валидации запроса");
        assertThat(p.getInvalidParams())
                .containsEntry("password", "Пароль должен содержать не менее 8 символов")
                .containsEntry("email", "Адрес электронной почты указан неверно")
                .containsEntry("displayName", "Отображаемое имя не должно быть пустым");
    }

    @Test
    void validationMessagesAreEnglishForEn() throws Exception {
        ApiProblemDetails p = validationProblem("en-US");
        assertThat(p.getDetail()).isEqualTo("Request validation failed");
        assertThat(p.getInvalidParams())
                .containsEntry("password", "Password must be at least 8 characters")
                .containsEntry("email", "Email must be valid");
    }

    @Test
    void validationMessagesAreUzbekForUzAndAsDefault() throws Exception {
        for (String header : new String[]{"uz", "uz-UZ", null, "", "fr-FR"}) {
            ApiProblemDetails p = validationProblem(header);
            assertThat(p.getDetail()).as("detail for %s", header).isEqualTo("So‘rov parametrlari noto‘g‘ri kiritildi");
            assertThat(p.getInvalidParams().get("password")).as("password for %s", header)
                    .isEqualTo("Parol kamida 8 ta belgidan iborat bo‘lishi kerak");
        }
    }

    @ParameterizedTest
    @CsvSource({
            "ru, Не найдено: задача (42)",
            "en, Job not found: 42",
            "uz, Vazifa topilmadi (ID: 42)"
    })
    void legacyEnglishExceptionDetailIsLocalized(String lang, String expected) {
        var response = handler.handleKidsToonException(
                new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Job not found: 42"), request(lang));
        assertThat(response.getBody().getDetail()).isEqualTo(expected);
    }

    @Test
    void signupBusinessRulesAreLocalized() {
        KidsToonException age = new KidsToonException(ErrorCode.VALIDATION_FAILED,
                "Creators must be at least 18 years of age. Kids are viewers and may not create accounts.");
        assertThat(handler.handleKidsToonException(age, request("ru")).getBody().getDetail())
                .startsWith("Создателям контента должно быть не менее 18 лет");
        assertThat(handler.handleKidsToonException(age, request("en")).getBody().getDetail())
                .startsWith("Creators must be at least 18");
        KidsToonException terms = new KidsToonException(ErrorCode.VALIDATION_FAILED,
                "Terms of Service must be accepted to create an account.");
        assertThat(handler.handleKidsToonException(terms, request("uz")).getBody().getDetail())
                .startsWith("Hisob yaratish uchun Foydalanish shartlarini");
    }

    @Test
    void keyedAndPlainExceptionsFollowAcceptLanguage() {
        KidsToonException keyed = KidsToonException.localized(ErrorCode.RESOURCE_NOT_FOUND, "error.job.scriptNotFoundForJob", "abc");
        assertThat(handler.handleKidsToonException(keyed, request("ru")).getBody().getDetail())
                .isEqualTo("Сценарий для задачи не найден: abc");

        KidsToonException plain = new KidsToonException(ErrorCode.INSUFFICIENT_CREDITS);
        assertThat(handler.handleKidsToonException(plain, request("ru-RU")).getBody().getDetail())
                .isEqualTo("Недостаточно кредитов на балансе");
        assertThat(handler.handleKidsToonException(plain, request("en")).getBody().getDetail())
                .isEqualTo("Insufficient credit balance");

        // unknown technical detail never leaks as a fixed language
        KidsToonException technical = new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "Upload failed: boom");
        assertThat(handler.handleKidsToonException(technical, request("en")).getBody().getDetail())
                .isEqualTo("S3 object storage operation failed");
    }

    @Test
    void securityAndGenericHandlersAreLocalized() {
        assertThat(handler.handleAccessDenied(new AccessDeniedException("Access Denied"), request("ru")).getBody().getDetail())
                .isEqualTo("Доступ запрещен: недостаточно прав");
        assertThat(handler.handleGeneralException(new RuntimeException("x"), request("en")).getBody().getDetail())
                .isEqualTo("An unexpected internal server error occurred");
        assertThat(handler.handleGeneralException(new RuntimeException("x"), request("ru")).getBody().getDetail())
                .isEqualTo("Произошла непредвиденная внутренняя ошибка сервера");
    }

    @Test
    void malformedRequestsReturn400NotInternalServerError() {
        ResponseEntity<ApiProblemDetails> missingBody = handler.handleMalformedRequest(
                new org.springframework.http.converter.HttpMessageNotReadableException("Required request body is missing",
                        new org.springframework.http.server.ServletServerHttpRequest(request("ru"))),
                request("ru"));
        assertThat(missingBody.getStatusCode().value()).isEqualTo(400);
        assertThat(missingBody.getBody().getDetail()).isEqualTo("Некорректный запрос");

        ResponseEntity<ApiProblemDetails> notAllowed = handler.handleMethodNotSupported(
                new org.springframework.web.HttpRequestMethodNotSupportedException("PATCH"), request("en"));
        assertThat(notAllowed.getStatusCode().value()).isEqualTo(405);
    }
}
