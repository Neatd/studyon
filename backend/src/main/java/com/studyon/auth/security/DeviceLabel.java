package com.studyon.auth.security;

import java.util.Locale;

/**
 * 로그인한 기기를 사람이 알아볼 이름으로: User-Agent → "Chrome · macOS", "Safari · iPhone".
 * 버전은 빼서 브라우저가 업데이트돼도 같은 기기로 본다 (새 기기 알림이 쏟아지지 않게).
 */
public final class DeviceLabel {

    public static final String UNKNOWN = "알 수 없는 기기";

    private DeviceLabel() {
    }

    public static String of(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return UNKNOWN;
        }
        String ua = userAgent.toLowerCase(Locale.ROOT);
        String browser = ua.contains("edg/") ? "Edge"
                : ua.contains("samsungbrowser") ? "삼성 인터넷"
                : ua.contains("whale") ? "Whale"
                : ua.contains("opr/") || ua.contains("opera") ? "Opera"
                : ua.contains("firefox") || ua.contains("fxios") ? "Firefox"
                : ua.contains("chrome") || ua.contains("crios") ? "Chrome"
                : ua.contains("safari") ? "Safari"
                : null;
        String os = ua.contains("iphone") ? "iPhone"
                : ua.contains("ipad") ? "iPad"
                : ua.contains("android") ? "Android"
                : ua.contains("windows") ? "Windows"
                : ua.contains("mac os x") || ua.contains("macintosh") ? "macOS"
                : ua.contains("cros") ? "ChromeOS"
                : ua.contains("linux") ? "Linux"
                : null;
        if (browser == null && os == null) {
            return UNKNOWN;
        }
        if (browser == null) {
            return os;
        }
        return os == null ? browser : browser + " · " + os;
    }

    /** IP 는 전부 보여 주지 않는다: 1.2.3.4 → 1.2.*.*, IPv6 는 앞 두 묶음 */
    public static String maskIp(String ip) {
        if (ip == null || ip.isBlank()) {
            return null;
        }
        if (ip.contains(".") && !ip.contains(":")) {
            String[] p = ip.split("\\.");
            return p.length == 4 ? p[0] + "." + p[1] + ".*.*" : null;
        }
        String[] p = ip.split(":");
        return p.length >= 2 ? p[0] + ":" + p[1] + ":…" : null;
    }
}
