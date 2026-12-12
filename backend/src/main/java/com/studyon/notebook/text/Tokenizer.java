package com.studyon.notebook.text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 검색용 토큰화 (형태소 분석기 없이).
 * 한국어는 조사·어미가 붙어 "트랜잭션은"과 "트랜잭션"이 다른 단어가 되므로,
 * 한글 단어는 2글자씩 겹쳐 자른 조각(bigram)도 함께 토큰으로 쓴다 → "트랜잭션" 검색이 "트랜잭션은"에도 맞는다.
 */
public final class Tokenizer {

    private static final Set<String> STOPWORDS = Set.of(
            "the", "a", "an", "of", "to", "and", "or", "in", "on", "is", "are", "for", "with", "that", "this",
            "그리고", "그러나", "하지만", "또는", "있다", "있는", "있습니다", "합니다", "한다", "하는", "것이", "것은", "그", "이", "저");

    private Tokenizer() {
    }

    public static List<String> tokens(String text) {
        List<String> out = new ArrayList<>();
        for (String word : words(text)) {
            if (STOPWORDS.contains(word)) {
                continue;
            }
            if (isHangul(word)) {
                if (word.length() == 1) {
                    continue;
                }
                for (int i = 0; i + 2 <= word.length(); i++) {
                    out.add(word.substring(i, i + 2));
                }
            } else if (word.length() >= 2 || Character.isDigit(word.charAt(0))) {
                out.add(word);
            }
        }
        return out;
    }

    /** 공백·문장부호로 나눈 소문자 단어 */
    public static List<String> words(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) {
            return out;
        }
        for (String w : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            // "acid를", "b-tree인덱스" 처럼 한글과 다른 문자가 붙은 경우 경계에서 나눈다
            for (String part : w.split("(?<=[가-힣])(?=[^가-힣])|(?<=[^가-힣])(?=[가-힣])")) {
                if (!part.isEmpty()) {
                    out.add(part);
                }
            }
        }
        return out;
    }

    static boolean isHangul(String word) {
        return word.chars().anyMatch(c -> c >= 0xAC00 && c <= 0xD7A3);
    }
}
