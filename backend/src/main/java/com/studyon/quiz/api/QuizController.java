package com.studyon.quiz.api;

import com.studyon.global.security.LoginMember;
import com.studyon.notebook.service.StudyGuideService.GuideResponse;
import com.studyon.notebook.service.StudyGuideService;
import com.studyon.quiz.mastery.MasteryService.MasteryView;
import com.studyon.quiz.mastery.MasteryService;
import com.studyon.quiz.service.FeedbackCodec.Feedback;
import com.studyon.quiz.service.FeedbackService;
import com.studyon.quiz.service.QuizDtos.AttemptResult;
import com.studyon.quiz.service.QuizDtos.QuizRequest;
import com.studyon.quiz.service.QuizDtos.QuizSummary;
import com.studyon.quiz.service.QuizDtos.QuizView;
import com.studyon.quiz.service.QuizDtos.SubmitRequest;
import com.studyon.quiz.service.QuizService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Quiz", description = "AI 노트북: 학습 가이드 · 문제집")
@RestController
@RequiredArgsConstructor
public class QuizController {

    private final StudyGuideService guideService;
    private final QuizService quizService;
    private final FeedbackService feedbackService;
    private final MasteryService masteryService;

    @Operation(summary = "학습 가이드 (최근 생성본)", description = "없으면 204")
    @GetMapping("/api/notebooks/{notebookId}/guide")
    public ResponseEntity<GuideResponse> guide(@LoginMember Long memberId, @PathVariable Long notebookId) {
        return guideService.latest(memberId, notebookId).map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
    }

    @Operation(summary = "학습 가이드 만들기", description = "요약 · 핵심 · 용어 · 생각해 볼 질문. 다시 만들면 이전 가이드를 대체")
    @PostMapping("/api/notebooks/{notebookId}/guide")
    public GuideResponse generateGuide(@LoginMember Long memberId, @PathVariable Long notebookId) {
        return guideService.generate(memberId, notebookId);
    }

    @Operation(summary = "노트북의 문제집 목록 (최고/최근 점수)")
    @GetMapping("/api/notebooks/{notebookId}/quizzes")
    public List<QuizSummary> quizzes(@LoginMember Long memberId, @PathVariable Long notebookId) {
        return quizService.list(memberId, notebookId);
    }

    @Operation(summary = "문제집 만들기", description = "문제 수 3~20, 난이도, 유형(객관식·OX·단답), 집중할 주제, 자료 선택")
    @PostMapping("/api/notebooks/{notebookId}/quizzes")
    @ResponseStatus(HttpStatus.CREATED)
    public QuizView generate(@LoginMember Long memberId, @PathVariable Long notebookId, @Valid @RequestBody QuizRequest request) {
        return quizService.generate(memberId, notebookId, request);
    }

    @Operation(summary = "문제 풀기 화면 (정답 제외)")
    @GetMapping("/api/quizzes/{quizId}")
    public QuizView quiz(@LoginMember Long memberId, @PathVariable Long quizId) {
        return quizService.get(memberId, quizId);
    }

    @Operation(summary = "답안 제출 · 채점", description = "정답·해설·근거 출처를 돌려주고, 틀린 문제는 오답노트 카드로 만든다")
    @PostMapping("/api/quizzes/{quizId}/attempts")
    @ResponseStatus(HttpStatus.CREATED)
    public AttemptResult submit(@LoginMember Long memberId, @PathVariable Long quizId, @Valid @RequestBody SubmitRequest request) {
        return quizService.submit(memberId, quizId, request.answers());
    }

    @Operation(summary = "지난 풀이 결과")
    @GetMapping("/api/quizzes/{quizId}/attempts/{attemptId}")
    public AttemptResult attempt(@LoginMember Long memberId, @PathVariable Long quizId, @PathVariable Long attemptId) {
        return quizService.attempt(memberId, quizId, attemptId);
    }

    @Operation(summary = "문제집 삭제")
    @DeleteMapping("/api/quizzes/{quizId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@LoginMember Long memberId, @PathVariable Long quizId) {
        quizService.delete(memberId, quizId);
    }

    @Operation(summary = "왜 틀렸을까? (오답 원인 분석)",
            description = "헷갈린 지점·정답 이유·구분 요령·같은 개념의 새 연습 문제. 한 번 만들면 저장해 다시 AI 를 부르지 않는다")
    @PostMapping("/api/quizzes/{quizId}/attempts/{attemptId}/questions/{questionId}/feedback")
    public Feedback feedback(@LoginMember Long memberId, @PathVariable Long quizId, @PathVariable Long attemptId,
                             @PathVariable Long questionId) {
        return feedbackService.explain(memberId, quizId, attemptId, questionId);
    }

    @Operation(summary = "개념별 숙련도", description = "이 노트북 문제집 풀이와 오답 카드 복습으로 계산. 약한 개념 3개는 약점 집중 문제집 주제로")
    @GetMapping("/api/notebooks/{notebookId}/mastery")
    public MasteryView mastery(@LoginMember Long memberId, @PathVariable Long notebookId) {
        return masteryService.of(memberId, notebookId);
    }
}
