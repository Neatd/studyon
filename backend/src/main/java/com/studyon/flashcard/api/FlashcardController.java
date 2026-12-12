package com.studyon.flashcard.api;

import com.studyon.flashcard.service.FlashcardService;
import com.studyon.flashcard.service.FlashcardService.CardRequest;
import com.studyon.flashcard.service.FlashcardService.CardResponse;
import com.studyon.flashcard.service.FlashcardService.GenerateRequest;
import com.studyon.flashcard.service.FlashcardService.ReviewRequest;
import com.studyon.flashcard.service.FlashcardService.Stats;
import com.studyon.global.security.LoginMember;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Flashcard", description = "플래시카드 · 간격 반복 복습 · 오답노트")
@RestController
@RequiredArgsConstructor
public class FlashcardController {

    private final FlashcardService flashcardService;

    @Operation(summary = "노트북 자료로 카드 만들기")
    @PostMapping("/api/notebooks/{notebookId}/flashcards")
    @ResponseStatus(HttpStatus.CREATED)
    public List<CardResponse> generate(@LoginMember Long memberId, @PathVariable Long notebookId, @Valid @RequestBody GenerateRequest request) {
        return flashcardService.generate(memberId, notebookId, request);
    }

    @Operation(summary = "노트북의 카드 목록")
    @GetMapping("/api/notebooks/{notebookId}/flashcards")
    public List<CardResponse> inNotebook(@LoginMember Long memberId, @PathVariable Long notebookId) {
        return flashcardService.inNotebook(memberId, notebookId);
    }

    @Operation(summary = "지금 복습할 카드", description = "notebookId 를 주면 그 노트북만")
    @GetMapping("/api/flashcards/due")
    public List<CardResponse> due(@LoginMember Long memberId, @RequestParam(required = false) Long notebookId,
                                  @RequestParam(defaultValue = "50") int limit) {
        return flashcardService.due(memberId, notebookId, limit);
    }

    @Operation(summary = "복습 현황", description = "지금 복습할 카드 수, 오늘 복습한 수와 기억률")
    @GetMapping("/api/flashcards/stats")
    public Stats stats(@LoginMember Long memberId) {
        return flashcardService.stats(memberId);
    }

    @Operation(summary = "복습 평가", description = "AGAIN(모름)·HARD·GOOD·EASY → 다음 복습 날짜를 SM-2 로 계산")
    @PostMapping("/api/flashcards/{cardId}/review")
    public CardResponse review(@LoginMember Long memberId, @PathVariable Long cardId, @Valid @RequestBody ReviewRequest request) {
        return flashcardService.review(memberId, cardId, request.grade());
    }

    @Operation(summary = "카드 직접 만들기")
    @PostMapping("/api/flashcards")
    @ResponseStatus(HttpStatus.CREATED)
    public CardResponse create(@LoginMember Long memberId, @Valid @RequestBody CardRequest request) {
        return flashcardService.create(memberId, request);
    }

    @Operation(summary = "카드 고치기")
    @PutMapping("/api/flashcards/{cardId}")
    public CardResponse edit(@LoginMember Long memberId, @PathVariable Long cardId, @Valid @RequestBody CardRequest request) {
        return flashcardService.edit(memberId, cardId, request);
    }

    @Operation(summary = "카드 삭제")
    @DeleteMapping("/api/flashcards/{cardId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@LoginMember Long memberId, @PathVariable Long cardId) {
        flashcardService.delete(memberId, cardId);
    }
}
