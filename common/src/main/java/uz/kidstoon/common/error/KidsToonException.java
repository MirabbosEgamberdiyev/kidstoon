package uz.kidstoon.common.error;

import lombok.Getter;

@Getter
public class KidsToonException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String detail;

    public KidsToonException(ErrorCode errorCode) {
        super(errorCode.getDefaultMessage());
        this.errorCode = errorCode;
        this.detail = errorCode.getDefaultMessage();
    }

    public KidsToonException(ErrorCode errorCode, String detail) {
        super(detail != null ? detail : errorCode.getDefaultMessage());
        this.errorCode = errorCode;
        this.detail = detail;
    }

    public KidsToonException(ErrorCode errorCode, String detail, Throwable cause) {
        super(detail != null ? detail : errorCode.getDefaultMessage(), cause);
        this.errorCode = errorCode;
        this.detail = detail;
    }
}
