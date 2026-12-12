package com.studyon.notebook.service;

import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.notebook.domain.NotebookSource;
import com.studyon.notebook.domain.NotebookSourceRepository;
import com.studyon.notebook.domain.SourceChunk;
import com.studyon.notebook.domain.SourceChunkRepository;
import com.studyon.notebook.service.NotebookDtos.Citation;
import com.studyon.notebook.text.Bm25Index;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * AI 에게 넘길 "근거 자료"를 고른다.
 * - 질문에 답할 때: BM25 로 관련 조각 상위 N개 (retrieve)
 * - 요약·문제집처럼 자료 전체가 필요할 때: 글자 예산 안에서 자료 전체에 고르게 퍼지도록 (spread)
 * 고른 조각에 1부터 번호를 붙여 프롬프트에 넣고, AI 가 [번호]로 인용하면 다시 조각으로 되돌린다.
 */
@Component
@RequiredArgsConstructor
public class NotebookContext {

    private final SourceChunkRepository chunkRepository;
    private final NotebookSourceRepository sourceRepository;

    /** 번호 붙은 근거 조각 묶음 */
    public record Passages(List<SourceChunk> chunks, Map<Long, NotebookSource> sources) {

        public boolean isEmpty() {
            return chunks.isEmpty();
        }

        /** 프롬프트용: [1] 자료명 p.3\n본문 */
        public String numbered(int maxCharsPerChunk) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < chunks.size(); i++) {
                SourceChunk c = chunks.get(i);
                NotebookSource s = sources.get(c.getSourceId());
                String content = c.getContent();
                if (content.length() > maxCharsPerChunk) {
                    content = content.substring(0, maxCharsPerChunk);
                }
                sb.append('[').append(i + 1).append("] ")
                        .append(s == null ? "자료" : s.getTitle()).append(' ').append(c.pageLabel()).append('\n')
                        .append(content).append("\n\n");
            }
            return sb.toString();
        }

        /** 1부터 시작하는 번호 → 인용 정보. 범위 밖 번호는 null */
        public Citation citation(int number) {
            if (number < 1 || number > chunks.size()) {
                return null;
            }
            SourceChunk c = chunks.get(number - 1);
            NotebookSource s = sources.get(c.getSourceId());
            String excerpt = c.getContent().length() > 160 ? c.getContent().substring(0, 160) + "…" : c.getContent();
            return new Citation(number, c.getId(), c.getSourceId(), s == null ? "자료" : s.getTitle(), c.pageLabel(), excerpt);
        }

        public List<Citation> citations(Collection<Integer> numbers) {
            List<Citation> out = new ArrayList<>();
            for (Integer n : new LinkedHashSet<>(numbers)) {
                Citation c = citation(n);
                if (c != null) {
                    out.add(c);
                }
            }
            return out;
        }
    }

    public Passages retrieve(Long notebookId, String query, int limit) {
        List<SourceChunk> all = load(notebookId, null);
        Bm25Index index = new Bm25Index(all.stream().map(SourceChunk::getContent).toList());
        List<SourceChunk> picked = index.search(query, limit).stream().map(h -> all.get(h.index())).toList();
        return new Passages(picked, sources(notebookId));
    }

    /**
     * 자료 전체에서 글자 예산만큼 고르게. 자료가 예산보다 작으면 전부.
     * sourceIds 가 비어 있으면 노트북의 모든 자료. focus 가 있으면 그 주제와 관련된 조각을 먼저 채운다.
     */
    public Passages spread(Long notebookId, Collection<Long> sourceIds, String focus, int budgetChars) {
        List<SourceChunk> all = load(notebookId, sourceIds);
        Set<Integer> chosen = new LinkedHashSet<>();
        int used = 0;
        if (focus != null && !focus.isBlank()) {
            Bm25Index index = new Bm25Index(all.stream().map(SourceChunk::getContent).toList());
            for (Bm25Index.Hit hit : index.search(focus, all.size())) {
                int len = all.get(hit.index()).getContent().length();
                if (used + len > budgetChars * 0.7) {
                    break;
                }
                chosen.add(hit.index());
                used += len;
            }
        }
        int total = all.stream().mapToInt(c -> c.getContent().length()).sum();
        if (total - used <= budgetChars - used) {
            for (int i = 0; i < all.size(); i++) {
                chosen.add(i);
            }
        } else {
            // 균등 간격으로 뽑아 앞부분만 다루는 문제를 막는다
            double step = (double) total / Math.max(1, budgetChars - used);
            for (int i = 0; i < all.size() && used < budgetChars; i = Math.max(i + 1, (int) Math.round(i + step))) {
                if (chosen.add(i)) {
                    used += all.get(i).getContent().length();
                }
            }
        }
        List<SourceChunk> picked = chosen.stream().sorted().map(all::get).toList();
        return new Passages(picked, sources(notebookId));
    }

    private List<SourceChunk> load(Long notebookId, Collection<Long> sourceIds) {
        List<SourceChunk> chunks = sourceIds == null || sourceIds.isEmpty()
                ? chunkRepository.findByNotebookIdOrderBySourceIdAscSeqAsc(notebookId)
                : chunkRepository.findByNotebookIdAndSourceIdInOrderBySourceIdAscSeqAsc(notebookId, sourceIds);
        if (chunks.isEmpty()) {
            throw new BusinessException(ErrorCode.NO_SOURCES);
        }
        return chunks;
    }

    private Map<Long, NotebookSource> sources(Long notebookId) {
        return sourceRepository.findByNotebookIdOrderByIdAsc(notebookId).stream()
                .collect(Collectors.toMap(NotebookSource::getId, Function.identity()));
    }
}
