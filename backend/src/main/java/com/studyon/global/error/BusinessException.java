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

    /** 기본 메시지 대신 상황에 맞는 안내 (예: "PDF 가 312쪽이에요. 300쪽까지 올릴 수 있어요.") */
    public BusinessException(ErrorCode errorCode, String detail) {
        super(detail);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
