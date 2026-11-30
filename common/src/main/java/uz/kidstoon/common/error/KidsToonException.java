package uz.kidstoon.common.error;

import lombok.Getter;
import uz.kidstoon.common.i18n.Messages;

@Getter
public class KidsToonException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String detail;
    /** Optional i18n key (see i18n/messages_*.properties) used to localize the response detail. */
    private final String messageKey;
    private final Object[] messageArgs;

    public KidsToonException(ErrorCode errorCode) {
        super(errorCode.getMessage("en"));
        this.errorCode = errorCode;
        this.detail = null;
        this.messageKey = null;
        this.messageArgs = new Object[0];
    }

    public KidsToonException(ErrorCode errorCode, String detail) {
        super(detail != null ? detail : errorCode.getMessage("en"));
        this.errorCode = errorCode;
        this.detail = detail;
        this.messageKey = null;
        this.messageArgs = new Object[0];
    }

    public KidsToonException(ErrorCode errorCode, String detail, Throwable cause) {
        super(detail != null ? detail : errorCode.getMessage("en"), cause);
        this.errorCode = errorCode;
        this.detail = detail;
        this.messageKey = null;
        this.messageArgs = new Object[0];
    }

    private KidsToonException(ErrorCode errorCode, String messageKey, Object[] args, Throwable cause) {
        super(Messages.get("en", messageKey, args), cause);
        this.errorCode = errorCode;
        this.detail = getMessage();
        this.messageKey = messageKey;
        this.messageArgs = args == null ? new Object[0] : args;
    }

    /** Creates an exception whose client-facing detail is localized per request locale from {@code messageKey}. */
    public static KidsToonException localized(ErrorCode errorCode, String messageKey, Object... args) {
        return new KidsToonException(errorCode, messageKey, args, null);
    }

    /** Resolves the client-facing detail for the given locale, or null when no explicit detail/key was supplied. */
    public String localizedDetail(String locale) {
        if (messageKey != null) {
            return Messages.get(locale, messageKey, messageArgs);
        }
        return null;
    }
}
