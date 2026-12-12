package com.studyon.global.error;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.List;
import java.util.Map;

/**
 * 모든 에러를 RFC 9457 ProblemDetail 형식으로 응답한다.
 * {
 *   "type": "about:blank", "title": "Conflict", "status": 409,
 *   "detail": "스터디 정원이 가득 찼습니다.", "code": "STUDY_FULL"
 * }
 * (기존 코드는 상황마다 400 + "no session", 200 + null, 500 NPE 등 응답이 제각각이었음)
 *
 * HIGHEST_PRECEDENCE: Spring Boot 가 등록하는 기본 ProblemDetail 핸들러보다 먼저 실행되어야
 * 입력값 검증 오류에도 code / errors 필드가 붙는다.
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ProblemDetail> handleBusiness(BusinessException e) {
        return toResponse(e.getErrorCode(), e.getMessage(), null);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ProblemDetail> handleTooLarge(Exception e) {
        return toResponse(ErrorCode.FILE_TOO_LARGE, ErrorCode.FILE_TOO_LARGE.message(), null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException e) {
        List<Map<String, String>> errors = e.getBindingResult().getFieldErrors().stream()
                .map(fe -> Map.of(
                        "field", fe.getField(),
                        "message", fe.getDefaultMessage() == null ? "올바르지 않은 값입니다." : fe.getDefaultMessage()))
                .toList();
        return toResponse(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.message(), errors);
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            HandlerMethodValidationException.class
    })
    public ResponseEntity<ProblemDetail> handleBadRequest(Exception e) {
        return toResponse(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.message(), null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException e) {
        return toResponse(ErrorCode.ACCESS_DENIED, ErrorCode.ACCESS_DENIED.message(), null);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception e) {
        // 404(없는 경로), 405(지원하지 않는 메서드) 등 Spring MVC 예외는 원래 상태 코드와 ProblemDetail 을 그대로 사용
        if (e instanceof org.springframework.web.ErrorResponse errorResponse) {
            return ResponseEntity.status(errorResponse.getStatusCode()).body(errorResponse.getBody());
        }
        log.error("Unexpected error", e);
        return toResponse(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.message(), null);
    }

    private ResponseEntity<ProblemDetail> toResponse(ErrorCode code, String detail, Object errors) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(code.status(), detail);
        problem.setProperty("code", code.name());
        if (errors != null) {
            problem.setProperty("errors", errors);
        }
        return ResponseEntity.status(code.status()).body(problem);
    }
}
