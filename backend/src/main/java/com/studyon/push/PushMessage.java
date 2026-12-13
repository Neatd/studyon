package com.studyon.push;

/** 푸시로 보낼 내용. link 는 알림을 눌렀을 때 열 화면 */
public record PushMessage(String title, String body, String link, String tag) {

    /** 서비스 워커가 읽을 JSON (외부 라이브러리 없이 직접 이스케이프) */
    public String toJson() {
        return "{\"title\":" + quote(title) + ",\"body\":" + quote(body) + ",\"link\":" + quote(link == null ? "/" : link)
                + ",\"tag\":" + quote(tag == null ? "studyon" : tag) + "}";
    }

    static String quote(String s) {
        if (s == null) {
            return "\"\"";
        }
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }
}
