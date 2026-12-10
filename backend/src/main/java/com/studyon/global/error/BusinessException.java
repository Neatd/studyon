package com.studyon.global.error;

/**
 * 비즈니스 규칙 위반을 나타내는 예외. GlobalExceptionHandler 에서 ProblemDetail 로 변환된다.
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.message());
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
