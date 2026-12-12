package com.studyon.notebook.text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 노트북 자료 조각을 대상으로 한 BM25 키워드 검색 (메모리).
 * 노트북 하나의 조각은 많아야 수백 개라 요청마다 색인을 만들어도 수 ms 면 끝난다.
 * 임베딩 API 를 쓰지 않으니 비용이 0 이고, "왜 이 구절이 나왔는지" 설명하기도 쉽다.
 */
public final class Bm25Index {

    private static final double K1 = 1.2;
    private static final double B = 0.75;

    private final List<Map<String, Integer>> termFreqs = new ArrayList<>();
    private final int[] lengths;
    private final Map<String, Integer> docFreq = new HashMap<>();
    private final double avgLength;

    public record Hit(int index, double score) {
    }

    public Bm25Index(List<String> documents) {
        lengths = new int[documents.size()];
        long total = 0;
        for (int i = 0; i < documents.size(); i++) {
            Map<String, Integer> tf = new HashMap<>();
            List<String> tokens = Tokenizer.tokens(documents.get(i));
            for (String t : tokens) {
                tf.merge(t, 1, Integer::sum);
            }
            tf.keySet().forEach(t -> docFreq.merge(t, 1, Integer::sum));
            termFreqs.add(tf);
            lengths[i] = tokens.size();
            total += tokens.size();
        }
        avgLength = documents.isEmpty() ? 1 : Math.max(1.0, (double) total / documents.size());
    }

    public List<Hit> search(String query, int limit) {
        List<String> terms = Tokenizer.tokens(query).stream().distinct().toList();
        int n = termFreqs.size();
        List<Hit> hits = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double score = 0;
            for (String term : terms) {
                Integer f = termFreqs.get(i).get(term);
                if (f == null) {
                    continue;
                }
                int df = docFreq.getOrDefault(term, 0);
                double idf = Math.log(1 + (n - df + 0.5) / (df + 0.5));
                score += idf * (f * (K1 + 1)) / (f + K1 * (1 - B + B * lengths[i] / avgLength));
            }
            if (score > 0) {
                hits.add(new Hit(i, score));
            }
        }
        hits.sort(Comparator.comparingDouble(Hit::score).reversed().thenComparingInt(Hit::index));
        return hits.size() > limit ? hits.subList(0, limit) : hits;
    }
}
