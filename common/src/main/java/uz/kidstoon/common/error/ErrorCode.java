package uz.kidstoon.common.error;

import org.springframework.http.HttpStatus;

import java.util.Map;

public enum ErrorCode {

    // --------------------------------------------------------------------------
    // Auth & Access Control
    // --------------------------------------------------------------------------
    UNAUTHORIZED(
            "AUTH_001",
            HttpStatus.UNAUTHORIZED,
            ErrorRetryPolicy.REQUIRES_EDIT,
            "Tizimga kirish talab etiladi",
            "Authentication required",
            "Требуется авторизация"
    ),
    ACCESS_DENIED(
            "AUTH_002",
            HttpStatus.FORBIDDEN,
            ErrorRetryPolicy.FATAL,
            "Sizda ushbu amalni bajarish uchun yetarli huquq yo‘q",
            "Access denied: insufficient permissions",
            "Доступ запрещен: недостаточно прав"
    ),
    INVALID_CREDENTIALS(
            "AUTH_003",
            HttpStatus.UNAUTHORIZED,
            ErrorRetryPolicy.REQUIRES_EDIT,
            "Email yoki parol noto‘g‘ri",
            "Invalid email or password",
            "Неверный адрес электронной почты или пароль"
    ),
    CONFLICT(
            "AUTH_004",
            HttpStatus.CONFLICT,
            ErrorRetryPolicy.REQUIRES_EDIT,
            "Resurs allaqachon mavjud",
            "Resource conflict: duplicate entry",
            "Конфликт ресурсов: запись уже существует"
    ),
    VALIDATION_FAILED(
            "REQ_001",
            HttpStatus.BAD_REQUEST,
            ErrorRetryPolicy.REQUIRES_EDIT,
            "So‘rov parametrlari noto‘g‘ri kiritildi",
            "Request validation failed",
            "Ошибка валидации запроса"
    ),

    // --------------------------------------------------------------------------
    // YouTube OAuth & Authorization
    // --------------------------------------------------------------------------
    YT_INVALID_GRANT(
            "YT_001",
            HttpStatus.UNAUTHORIZED,
            ErrorRetryPolicy.REQUIRES_RECONNECT,
            "Google ruxsati eskirgan yoki bekor qilingan. Iltimos, YouTube hisobini qayta ulang",
            "Google authorization is expired or revoked. Please reconnect the YouTube account",
            "Авторизация Google устарела или отозвана. Пожалуйста, переподключите аккаунт YouTube"
    ),
    YT_INSUFFICIENT_PERMISSIONS(
            "YT_002",
            HttpStatus.FORBIDDEN,
            ErrorRetryPolicy.REQUIRES_RECONNECT,
            "YouTube hisobida ushbu amal uchun yetarli scope ruxsatlari yo‘q",
            "YouTube account lacks necessary OAuth scopes for this operation",
            "У аккаунта YouTube недостаточно прав (scopes) для этой операции"
    ),
    YT_FORBIDDEN(
            "YT_003",
            HttpStatus.FORBIDDEN,
            ErrorRetryPolicy.FATAL,
            "YouTube ushbu so‘rovni rad etdi (taqiqlangan)",
            "YouTube rejected the request (forbidden)",
            "YouTube отклонил запрос (доступ запрещен)"
    ),

    // --------------------------------------------------------------------------
    // YouTube Quota & Rate Limits
    // --------------------------------------------------------------------------
    YT_QUOTA_EXCEEDED(
            "YT_004",
            HttpStatus.TOO_MANY_REQUESTS,
            ErrorRetryPolicy.RETRYABLE,
            "Kunlik YouTube API kvotasi tugadi. Yuklash Tinch okeani vaqti bilan yarim tunda davom etadi",
            "Daily YouTube API quota exceeded. Uploads will resume after Pacific midnight reset",
            "Дневная квота YouTube API исчерпана. Загрузки возобновятся после сброса в полночь по тихоокеанскому времени"
    ),
    YT_RATE_LIMIT_EXCEEDED(
            "YT_005",
            HttpStatus.TOO_MANY_REQUESTS,
            ErrorRetryPolicy.RETRYABLE,
            "YouTube so‘rovlar chastotasi chegarasidan oshdi. Kutilmoqda...",
            "YouTube user rate limit exceeded. Backing off...",
            "Превышен лимит частоты запросов YouTube. Ожидание..."
    ),
    YT_UPLOAD_LIMIT_EXCEEDED(
            "YT_006",
            HttpStatus.TOO_MANY_REQUESTS,
            ErrorRetryPolicy.RETRYABLE,
            "Kanalning kunlik video yuklash limiti tugadi",
            "Channel daily video upload limit exceeded",
            "Превышен дневной лимит загрузки видео на канал"
    ),

    // --------------------------------------------------------------------------
    // YouTube Video & Channel Management
    // --------------------------------------------------------------------------
    YT_VIDEO_NOT_FOUND(
            "YT_007",
            HttpStatus.NOT_FOUND,
            ErrorRetryPolicy.FATAL,
            "YouTube videosi topilmadi yoki o‘chirib yuborilgan",
            "YouTube video was not found or was deleted",
            "Видео YouTube не найдено или было удалено"
    ),
    YT_INVALID_METADATA(
            "YT_008",
            HttpStatus.BAD_REQUEST,
            ErrorRetryPolicy.REQUIRES_EDIT,
            "Video sarlavhasi, tavsifi yoki teglari YouTube talablariga mos kelmadi",
            "Video title, description, or tags violate YouTube metadata length or character limits",
            "Название, описание или теги видео не соответствуют требованиям длины или формата YouTube"
    ),
    YT_THUMBNAIL_NOT_ALLOWED(
            "YT_009",
            HttpStatus.FORBIDDEN,
            ErrorRetryPolicy.REQUIRES_EDIT,
            "Ushbu kanalda maxsus muqova (custom thumbnail) yuklash yoqilmagan (telefon orqali tasdiqlash talab etiladi)",
            "Channel is not eligible for custom thumbnails. Intermediate feature verification required",
            "Канал не поддерживает пользовательские значки (требуется подтверждение по телефону)"
    ),
    YT_THUMBNAIL_TOO_LARGE(
            "YT_010",
            HttpStatus.BAD_REQUEST,
            ErrorRetryPolicy.REQUIRES_EDIT,
            "Muqova tasviri hajmi 2 MB dan oshib ketdi",
            "Thumbnail image size exceeds the 2 MB YouTube limit",
            "Размер значка видео превышает допустимый предел 2 МБ"
    ),
    YT_PLAYLIST_NOT_FOUND(
            "YT_011",
            HttpStatus.NOT_FOUND,
            ErrorRetryPolicy.REQUIRES_EDIT,
            "YouTube pleylisti topilmadi",
            "YouTube playlist not found",
            "Плейлист YouTube не найден"
    ),
    YT_COMMENTS_DISABLED(
            "YT_012",
            HttpStatus.OK,
            ErrorRetryPolicy.FATAL,
            "Videoda izohlar o‘chirilgan (bolalar kontenti sababli)",
            "Comments are disabled on this video (Made for Kids policy)",
            "Комментарии отключены для этого видео (политика контента для детей)"
    ),

    // --------------------------------------------------------------------------
    // Content Safety, Moderation & Anti-Duplication
    // --------------------------------------------------------------------------
    PROMPT_SAFETY_VIOLATION(
            "SAFE_001",
            HttpStatus.BAD_REQUEST,
            ErrorRetryPolicy.REQUIRES_EDIT,
            "Mavzu yoki matnda xavfli, qo‘rqinchli yoki brend belgilar aniqlandi. Bolalar xavfsizligi qoidalariga zid",
            "Topic or text violates child safety, copyright, or brand restriction policies",
            "Тема или текст нарушают правила детской безопасности, авторских прав или брендовых ограничений"
    ),
    DUPLICATE_DISTRIBUTION_DETECTED(
            "SAFE_002",
            HttpStatus.CONFLICT,
            ErrorRetryPolicy.REQUIRES_EDIT,
            "Anti-duplication guard: aynan bir xil video va metadata bir nechta kanalga yuklanishi taqiqlandi",
            "Anti-duplication guard blocked uploading identical video and metadata to multiple channels",
            "Защита от спама: запрещена загрузка идентичного видео и метаданных на несколько каналов"
    ),

    // --------------------------------------------------------------------------
    // Pipeline Stages & Generation Errors
    // --------------------------------------------------------------------------
    SCRIPT_VALIDATION_FAILED(
            "PIPE_001",
            HttpStatus.UNPROCESSABLE_ENTITY,
            ErrorRetryPolicy.RETRYABLE,
            "Stsenariy JSON sxemasi yoki mantiqiy qoidalarga javob bermadi",
            "Generated script failed JSON Schema validation or timing consistency checks",
            "Сгенерированный сценарий не прошел проверку JSON-схемы или временных интервалов"
    ),
    CHARACTER_GENERATION_FAILED(
            "PIPE_002",
            HttpStatus.BAD_GATEWAY,
            ErrorRetryPolicy.RETRYABLE,
            "Qahramon varaqasi (character sheet) generatsiyasida xatolik yuz berdi",
            "Character sheet generation failed",
            "Сбой генерации карточки персонажа"
    ),
    MUSIC_GENERATION_FAILED(
            "PIPE_003",
            HttpStatus.BAD_GATEWAY,
            ErrorRetryPolicy.RETRYABLE,
            "Musiqa va vokal generatsiya qilishda xatolik yuz berdi",
            "Music and vocal track generation failed",
            "Сбой генерации музыки и вокала"
    ),
    IMAGE_GENERATION_FAILED(
            "PIPE_004",
            HttpStatus.BAD_GATEWAY,
            ErrorRetryPolicy.RETRYABLE,
            "Sahna rasmini generatsiya qilish yoki sifat nazorati (QC) dan o‘tmadi",
            "Scene image generation or vision quality control check failed",
            "Сбой генерации изображения сцены или проверки качества Vision QC"
    ),
    CLIP_GENERATION_FAILED(
            "PIPE_005",
            HttpStatus.BAD_GATEWAY,
            ErrorRetryPolicy.RETRYABLE,
            "Video klip generatsiya qilishda xatolik yuz berdi",
            "Scene video clip generation failed",
            "Сбой генерации видеоклипа сцены"
    ),
    RENDER_EXECUTION_FAILED(
            "PIPE_006",
            HttpStatus.INTERNAL_SERVER_ERROR,
            ErrorRetryPolicy.RETRYABLE,
            "FFmpeg orqali yakuniy videoni montaj qilishda xatolik yuz berdi",
            "FFmpeg composition and encoding execution failed",
            "Сбой рендеринга и кодирования FFmpeg"
    ),
    FFPROBE_VERIFICATION_FAILED(
            "PIPE_007",
            HttpStatus.UNPROCESSABLE_ENTITY,
            ErrorRetryPolicy.FATAL,
            "Tayyorlangan video fayl formati yoki davomiyligi ffprobe tekshiruvidan o‘tmadi",
            "Rendered video failed ffprobe stream, duration, or resolution verification",
            "Готовое видео не прошло проверку потоков, длительности или разрешения ffprobe"
    ),

    // --------------------------------------------------------------------------
    // State, Budget & General System Errors
    // --------------------------------------------------------------------------
    ILLEGAL_STATE_TRANSITION(
            "SYS_001",
            HttpStatus.CONFLICT,
            ErrorRetryPolicy.FATAL,
            "Ushbu holatdan ko‘rsatilgan yangi holatga o‘tish mumkin emas",
            "Illegal state transition requested for the job",
            "Недопустимый переход состояния задачи"
    ),
    RESOURCE_NOT_FOUND(
            "SYS_002",
            HttpStatus.NOT_FOUND,
            ErrorRetryPolicy.FATAL,
            "So‘ralgan ob’yekt topilmadi",
            "Requested resource was not found",
            "Запрашиваемый ресурс не найден"
    ),
    BUDGET_EXCEEDED(
            "SYS_003",
            HttpStatus.PAYMENT_REQUIRED,
            ErrorRetryPolicy.FATAL,
            "Ajratilgan xarajat budjeti limitidan oshib ketdi",
            "Operation exceeds allocated budget limit",
            "Превышен установленный лимит бюджета"
    ),
    INSUFFICIENT_CREDITS(
            "BILL_001",
            HttpStatus.PAYMENT_REQUIRED,
            ErrorRetryPolicy.FATAL,
            "Hisobda yetarli kredit mavjud emas",
            "Insufficient credit balance",
            "Недостаточно кредитов на балансе"
    ),
    PLAN_LIMIT_EXCEEDED(
            "BILL_002",
            HttpStatus.FORBIDDEN,
            ErrorRetryPolicy.FATAL,
            "Tanlangan tarif rejasi limitidan oshib ketdi",
            "Operation exceeds subscription plan limits",
            "Превышен лимит тарифного плана"
    ),
    PROMO_CODE_INVALID(
            "BILL_003",
            HttpStatus.BAD_REQUEST,
            ErrorRetryPolicy.REQUIRES_EDIT,
            "Promo-kod noto‘g‘ri yoki mavjud emas",
            "Promo code is invalid or does not exist",
            "Промокод недействителен или не существует"
    ),
    PROMO_CODE_ALREADY_USED(
            "BILL_004",
            HttpStatus.CONFLICT,
            ErrorRetryPolicy.FATAL,
            "Ushbu promo-kod hisobingizda allaqachon faollashtirilgan",
            "Promo code has already been redeemed by this tenant",
            "Этот промокод уже был активирован"
    ),
    PROMO_CODE_EXPIRED(
            "BILL_005",
            HttpStatus.BAD_REQUEST,
            ErrorRetryPolicy.FATAL,
            "Promo-kodning amal qilish muddati tugagan",
            "Promo code has expired",
            "Срок действия промокода истек"
    ),
    PROMO_CODE_EXHAUSTED(
            "BILL_006",
            HttpStatus.BAD_REQUEST,
            ErrorRetryPolicy.FATAL,
            "Promo-kod limitlari to‘liq tugagan",
            "Promo code redemption limit has been reached",
            "Лимит активаций промокода исчерпан"
    ),
    PAYMENT_FAILED(
            "BILL_007",
            HttpStatus.BAD_REQUEST,
            ErrorRetryPolicy.REQUIRES_EDIT,
            "To‘lov amalga oshirilmadi",
            "Payment processing failed",
            "Сбой обработки платежа"
    ),
    STORAGE_OPERATION_FAILED(
            "SYS_004",
            HttpStatus.INTERNAL_SERVER_ERROR,
            ErrorRetryPolicy.RETRYABLE,
            "S3 fayl omborida o‘qish yoki yozishda xatolik yuz berdi",
            "S3 object storage operation failed",
            "Сбой операции объектного хранилища S3"
    ),
    NETWORK_TIMEOUT(
            "SYS_005",
            HttpStatus.GATEWAY_TIMEOUT,
            ErrorRetryPolicy.RETRYABLE,
            "Tashqi xizmatga ulanishda vaqt tugadi (timeout)",
            "Network timeout while communicating with external service",
            "Таймаут сетевого подключения к внешнему сервису"
    ),
    INTERNAL_SERVER_ERROR(
            "SYS_999",
            HttpStatus.INTERNAL_SERVER_ERROR,
            ErrorRetryPolicy.FATAL,
            "Tizimda ichki kutilmagan xatolik yuz berdi",
            "Internal server error occurred",
            "Произошла внутренняя ошибка сервера"
    );

    private final String code;
    private final HttpStatus httpStatus;
    private final ErrorRetryPolicy retryPolicy;
    private final Map<String, String> localizedMessages;

    ErrorCode(
            String code,
            HttpStatus httpStatus,
            ErrorRetryPolicy retryPolicy,
            String uzMessage,
            String enMessage,
            String ruMessage
    ) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.retryPolicy = retryPolicy;
        this.localizedMessages = Map.of(
                "uz", uzMessage,
                "en", enMessage,
                "ru", ruMessage
        );
    }

    public String getCode() {
        return code;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public ErrorRetryPolicy getRetryPolicy() {
        return retryPolicy;
    }

    public String getMessage(String locale) {
        if (locale == null || !localizedMessages.containsKey(locale.toLowerCase())) {
            return localizedMessages.get("uz");
        }
        return localizedMessages.get(locale.toLowerCase());
    }

    public String getDefaultMessage() {
        return localizedMessages.get("uz");
    }
}
