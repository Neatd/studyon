package com.studyon.global.security;

import com.studyon.global.error.ErrorCode;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 필터 단계(컨트롤러 이전)에서 발생한 401/403/429 를
 * GlobalExceptionHandler 와 같은 ProblemDetail 형식으로 써준다.
 */
public final class ProblemJsonWriter {

    private ProblemJsonWriter() {
    }

    public static void write(HttpServletResponse response, ErrorCode code) throws IOException {
        response.setStatus(code.status().value());
        response.setContentType("application/problem+json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        // 메시지는 ErrorCode 상수라 따옴표 등 이스케이프가 필요한 문자가 없다
        String body = """
                {"type":"about:blank","title":"%s","status":%d,"detail":"%s","code":"%s"}"""
                .formatted(code.status().getReasonPhrase(), code.status().value(), code.message(), code.name());
        response.getWriter().write(body);
    }
}
