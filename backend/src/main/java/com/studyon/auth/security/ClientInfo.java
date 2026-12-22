package com.studyon.auth.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;

/** 로그인 요청을 보낸 기기 (User-Agent 로 만든 이름, 접속 IP). IP 는 프록시 뒤 실제 주소 (forward-headers-strategy) */
public record ClientInfo(String device, String ip) {

    public static final ClientInfo UNKNOWN = new ClientInfo(DeviceLabel.UNKNOWN, null);

    public static ClientInfo from(HttpServletRequest request) {
        if (request == null) {
            return UNKNOWN;
        }
        String ip = request.getRemoteAddr();
        return new ClientInfo(DeviceLabel.of(request.getHeader(HttpHeaders.USER_AGENT)),
                ip == null || ip.length() > 45 ? null : ip);
    }
}
