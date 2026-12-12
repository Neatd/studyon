package com.studyon.notebook.text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * AI 없이(키가 없거나 오늘 한도를 다 쓴 경우) 자료만으로 학습 자료를 만드는 규칙 기반 도구.
 * 품질은 AI 보다 낮지만 항상 동작하고 비용이 0 이다. 결과는 자료 문장을 그대로 쓰므로 사실이 틀리지 않는다.
 * - 핵심어: 여러 조각에 고르게 자주 나오는 단어 (조사를 떼고 셈)
 * - 요약: 핵심어를 많이 담은 문장
 * - 문제: 핵심어를 빈칸으로 만든 객관식 (오답 보기는 다른 핵심어)
 */
public final class OfflineKit {

    private static final Pattern JOSA = Pattern.compile(
            "(으로써|으로서|에서는|에게서|이라는|라는|이라고|라고|에서|에게|으로|부터|까지|처럼|보다|이며|이고|이다|입니다|은|는|이|가|을|를|의|에|와|과|도|만|로|며|고)$");
    private static final Set<String> STOP = Set.of(
            "있다", "없다", "한다", "된다", "하는", "되는", "있는", "없는", "위해", "통해", "대한", "대해", "경우", "때문",
            "그것", "이것", "저것", "다음", "모든", "각각", "또한", "따라서", "그리고", "하지만", "그러나", "또는",
            "성질", "상태", "과정", "방법", "단위", "사용", "결과", "기능", "정의", "의미", "종류", "특징", "문제", "내용",
            "the", "and", "for", "that", "this", "with", "from", "are", "was", "were", "which", "into", "than");
    /** 서술어(동사·형용사) 꼴은 핵심어에서 뺀다: 사용한다, 반영되는, 높이기 … */
    private static final Pattern PREDICATE = Pattern.compile(".*(다|는|된|한|하여|하고|하며|해야|되어|시키|기|게|지만|면서)$");

    private OfflineKit() {
    }

    public record Keyword(String word, double score, int chunkIndex, String sentence) {
    }

    public record Cloze(String question, List<String> choices, String answer, String explanation, int chunkIndex) {
    }

    /** 단어의 기본형 (한글이면 끝의 조사를 뗀다) */
    public static String stem(String word) {
        String w = word.toLowerCase(Locale.ROOT);
        if (w.chars().anyMatch(c -> c >= 0xAC00 && c <= 0xD7A3) && w.length() >= 3) {
            w = JOSA.matcher(w).replaceFirst("");
        }
        return w;
    }

    /** 자료 조각들에서 핵심어 상위 n개 (각 핵심어가 처음 잘 설명된 문장과 조각 번호 포함) */
    public static List<Keyword> keywords(List<String> chunks, int n) {
        Map<String, Integer> freq = new HashMap<>();
        Map<String, Set<Integer>> spread = new HashMap<>();
        Map<String, String> display = new HashMap<>();
        for (int i = 0; i < chunks.size(); i++) {
            for (String raw : chunks.get(i).split("[^\\p{L}\\p{N}]+")) {
                if (raw.isBlank()) {
                    continue;
                }
                String stem = stem(raw);
                boolean hangul = stem.chars().anyMatch(c -> c >= 0xAC00 && c <= 0xD7A3);
                if (stem.length() < 2 || STOP.contains(stem) || stem.chars().allMatch(Character::isDigit)
                        || (hangul && PREDICATE.matcher(stem).matches())) {
                    continue;
                }
                freq.merge(stem, 1, Integer::sum);
                spread.computeIfAbsent(stem, k -> new HashSet<>()).add(i);
                display.putIfAbsent(stem, raw.length() > stem.length() && stem(raw).equals(stem) ? stem : raw);
            }
        }
        List<Keyword> out = new ArrayList<>();
        freq.entrySet().stream()
                .filter(e -> e.getValue() >= 2)
                // 자주 + 여러 조각에 걸쳐 + 너무 흔한 기능어는 아닌 단어 (길이 가중치)
                .map(e -> Map.entry(e.getKey(), e.getValue() * Math.log(1 + spread.get(e.getKey()).size()) * Math.min(1.5, 0.6 + e.getKey().length() * 0.15)))
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .forEach(e -> {
                    if (out.size() >= n) {
                        return;
                    }
                    String word = display.get(e.getKey());
                    SentenceHit hit = definingSentence(chunks, word);
                    if (hit != null) {
                        out.add(new Keyword(word, e.getValue(), hit.chunk(), hit.sentence()));
                    }
                });
        return out;
    }

    /** 핵심어를 많이 담은 문장을 원래 순서대로 */
    public static List<String> summarySentences(List<String> chunks, List<Keyword> keywords, int count) {
        Map<String, Double> weight = new HashMap<>();
        keywords.forEach(k -> weight.put(k.word(), k.score()));
        List<String> sentences = new ArrayList<>();
        for (String chunk : chunks) {
            for (String s : TextChunker.splitSentences(chunk)) {
                if (s.length() >= 20 && s.length() <= 240) {
                    sentences.add(s);
                }
            }
        }
        Map<String, Double> scored = new LinkedHashMap<>();
        for (String s : sentences) {
            double score = 0;
            for (Map.Entry<String, Double> e : weight.entrySet()) {
                if (s.contains(e.getKey())) {
                    score += e.getValue();
                }
            }
            scored.merge(s, score / Math.sqrt(s.length()), Math::max);
        }
        Set<String> top = new HashSet<>();
        scored.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .limit(count)
                .forEach(e -> top.add(e.getKey()));
        return scored.keySet().stream().filter(top::contains).toList();
    }

    /** 빈칸 객관식: 핵심어마다 그 단어가 들어간 문장을 골라 단어를 빈칸으로 */
    public static List<Cloze> clozeQuestions(List<String> chunks, int count, long seed) {
        List<Keyword> keywords = keywords(chunks, Math.max(count + 4, 8));
        Random random = new Random(seed);
        List<Cloze> out = new ArrayList<>();
        for (Keyword k : keywords) {
            if (out.size() >= count) {
                break;
            }
            List<String> distractors = keywords.stream()
                    .map(Keyword::word)
                    .filter(w -> !w.equals(k.word()) && !k.sentence().contains(w))
                    .sorted(Comparator.comparingInt(w -> Math.abs(w.length() - k.word().length())))
                    .limit(3)
                    .toList();
            if (distractors.size() < 3) {
                continue;
            }
            List<String> choices = new ArrayList<>(distractors);
            choices.add(k.word());
            java.util.Collections.shuffle(choices, random);
            String question = "다음 빈칸에 들어갈 말로 알맞은 것은?\n" + k.sentence().replace(k.word(), "_____");
            out.add(new Cloze(question, choices, k.word(), "원문: " + k.sentence(), k.chunkIndex()));
        }
        return out;
    }

    /** 문장과 질문이 겹치는 검색 토큰 수 */
    public static long overlap(String sentence, String query) {
        Set<String> q = new HashSet<>(Tokenizer.tokens(query));
        return Tokenizer.tokens(sentence).stream().distinct().filter(q::contains).count();
    }

    /** 조각 안에서 질문과 낱말이 가장 많이 겹치는 문장 (AI 없이 답할 때 핵심 문장만 보여주기) */
    public static String bestSentence(String chunk, String query) {
        Set<String> q = new HashSet<>(Tokenizer.tokens(query));
        String best = null;
        long bestScore = -1;
        for (String s : TextChunker.splitSentences(chunk)) {
            long score = Tokenizer.tokens(s).stream().distinct().filter(q::contains).count();
            if (score > bestScore) {
                best = s;
                bestScore = score;
            }
        }
        return best == null ? chunk : best;
    }

    private record SentenceHit(int chunk, String sentence) {
    }

    /** 핵심어로 시작하는 정의 문장("격리성은 …")을 먼저, 없으면 핵심어가 들어간 적당한 길이의 첫 문장 */
    private static SentenceHit definingSentence(List<String> chunks, String word) {
        for (int i = 0; i < chunks.size(); i++) {
            for (String s : TextChunker.splitSentences(chunks.get(i))) {
                if (s.startsWith(word) && s.length() >= 20 && s.length() <= 220) {
                    return new SentenceHit(i, s);
                }
            }
        }
        SentenceHit fallback = null;
        for (int i = 0; i < chunks.size(); i++) {
            for (String s : TextChunker.splitSentences(chunks.get(i))) {
                if (!s.contains(word)) {
                    continue;
                }
                if (s.length() >= 25 && s.length() <= 220) {
                    return new SentenceHit(i, s);
                }
                if (fallback == null && s.length() <= 300) {
                    fallback = new SentenceHit(i, s);
                }
            }
        }
        return fallback;
    }
}
