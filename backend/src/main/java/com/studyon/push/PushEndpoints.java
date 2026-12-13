package com.studyon.push;



import java.net.URI;
import java.util.List;
import java.util.Locale;

/**
 * 구독 주소 검사. 서버가 이 주소로 요청을 보내므로, 아무 주소나 받으면
 * 서버를 이용해 내부망·임의 사이트를 찌르게 할 수 있다(SSRF). 실제 브라우저 푸시 서비스만 허용한다.
 */
public final class PushEndpoints {

    /** 크롬·엣지(FCM), 파이어폭스, 사파리, 윈도우 */
    static final List<String> ALLOWED_SUFFIXES = List.of(
            "fcm.googleapis.com", "push.services.mozilla.com", "push.apple.com", "notify.windows.com");

    private PushEndpoints() {
    }

    public static boolean allowed(String endpoint) {
        if (endpoint == null || endpoint.length() > 600) {
            return false;
        }
        try {
            URI uri = URI.create(endpoint);
            if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                    || (uri.getPort() != -1 && uri.getPort() != 443)) {
                return false;
            }
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            return ALLOWED_SUFFIXES.stream().anyMatch(s -> host.equals(s) || host.endsWith("." + s));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
