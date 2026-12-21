package com.studyon.notebook.service;

import com.studyon.notebook.domain.Extraction;
import com.studyon.notebook.domain.Notebook;
import com.studyon.notebook.domain.NotebookSource;
import com.studyon.notebook.domain.SourceType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class NotebookDtos {

    private NotebookDtos() {
    }

    public record NotebookRequest(@NotBlank @Size(max = 100) String title, @Size(max = 8) String emoji) {
    }

    public record NotebookSummary(Long id, String title, String emoji, long sourceCount, LocalDateTime updatedAt) {
        public static NotebookSummary of(Notebook n, long sourceCount) {
            return new NotebookSummary(n.getId(), n.getTitle(), n.getEmoji(), sourceCount, n.getUpdatedAt());
        }
    }

    public record SourceResponse(Long id, String title, SourceType type, int pageCount, int charCount,
                                 Extraction extraction, LocalDateTime createdAt) {
        public static SourceResponse from(NotebookSource s) {
            return new SourceResponse(s.getId(), s.getTitle(), s.getType(), s.getPageCount(), s.getCharCount(),
                    s.getExtraction(), s.getCreatedAt());
        }
    }

    public record NotebookDetail(Long id, String title, String emoji, List<SourceResponse> sources,
                                 AiStatus ai, LocalDateTime createdAt) {
    }

    /** AI 사용 가능 여부와 오늘 남은 횟수 (화면 안내용) */
    public record AiStatus(boolean available, long remainingToday, int dailyLimit) {
    }

    public record TextSourceRequest(@NotBlank @Size(max = 200) String title, @NotBlank @Size(max = 200_000) String text) {
    }

    /** 인용: 어느 자료의 어느 쪽, 어떤 구절인지 */
    public record Citation(int index, Long chunkId, Long sourceId, String sourceTitle, String page, String excerpt) {
    }

    /** mode: TUTOR 면 튜터 모드 답변 (null 은 일반 답변) */
    public record ChatMessage(Long id, String role, String content, List<Citation> citations, String generatedBy,
                              LocalDateTime createdAt, String mode) {
    }

    /** tutor: 튜터 모드 — 바로 답하지 않고 질문으로 스스로 떠올리게 이끈다 */
    public record AskRequest(@NotBlank @Size(max = 1000) String question, Boolean tutor) {
        public boolean tutorMode() {
            return Boolean.TRUE.equals(tutor);
        }
    }
}
