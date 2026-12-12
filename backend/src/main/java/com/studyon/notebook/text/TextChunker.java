package com.studyon.notebook.text;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 페이지별 텍스트를 검색·인용 단위 조각으로 나눈다.
 * - 목표 길이 약 1,000자, 문장 경계에서 자르고, 앞 조각의 마지막 문장을 다음 조각에 겹쳐(overlap) 문맥이 끊기지 않게 한다.
 * - 조각마다 시작·끝 쪽 번호를 기억해 "자료명 p.3" 처럼 인용할 수 있게 한다.
 */
public final class TextChunker {

    public static final int TARGET = 1000;
    public static final int MAX = 1400;
    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?。…])\\s+|(?<=다\\.)\\s*|\\n{2,}");

    private TextChunker() {
    }

    public record Chunk(int pageFrom, int pageTo, String content) {
    }

    private record Sentence(int page, String text) {
    }

    /** pages: 1쪽부터 순서대로. 쪽 정보가 없는 텍스트는 pageNumbered=false 로 (쪽 번호 0) */
    public static List<Chunk> chunk(List<String> pages, boolean pageNumbered) {
        List<Sentence> sentences = new ArrayList<>();
        for (int i = 0; i < pages.size(); i++) {
            int page = pageNumbered ? i + 1 : 0;
            for (String s : splitSentences(normalize(pages.get(i)))) {
                // 아주 긴 문장(표, 줄바꿈 없는 텍스트)은 강제로 자른다
                for (int start = 0; start < s.length(); start += MAX) {
                    sentences.add(new Sentence(page, s.substring(start, Math.min(s.length(), start + MAX))));
                }
            }
        }

        List<Chunk> chunks = new ArrayList<>();
        StringBuilder buf = new StringBuilder();
        int from = -1;
        int to = -1;
        Sentence last = null;
        for (Sentence s : sentences) {
            if (buf.length() > 0 && buf.length() + s.text().length() > TARGET) {
                chunks.add(new Chunk(from, to, buf.toString().trim()));
                buf.setLength(0);
                // 겹치기: 직전 문장을 새 조각의 앞에 다시 넣는다 (너무 길면 생략)
                if (last != null && last.text().length() < 300) {
                    buf.append(last.text()).append(' ');
                    from = last.page();
                } else {
                    from = s.page();
                }
            }
            if (buf.length() == 0) {
                from = s.page();
            }
            buf.append(s.text()).append(' ');
            to = s.page();
            last = s;
        }
        if (!buf.toString().isBlank()) {
            chunks.add(new Chunk(from, to, buf.toString().trim()));
        }
        return chunks;
    }

    /** PDF 특유의 줄바꿈·하이픈·연속 공백을 정리한다 (빈 줄은 문단 구분으로 유지) */
    public static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        String text = raw.replace("\r", "")
                .replace(' ', ' ')
                .replaceAll("-\\n(?=[a-z])", "")       // 영어 단어 하이픈 줄바꿈
                .replaceAll("[ \\t]+", " ");
        text = text.replaceAll("\\n[ ]*\\n+", "\u0000"); // 문단 구분 보존
        text = text.replace('\n', ' ').replace("\u0000", "\n\n");
        return text.trim();
    }

    static List<String> splitSentences(String text) {
        List<String> out = new ArrayList<>();
        for (String s : SENTENCE_END.split(text)) {
            String t = s.trim();
            if (!t.isEmpty()) {
                out.add(t);
            }
        }
        return out;
    }
}
