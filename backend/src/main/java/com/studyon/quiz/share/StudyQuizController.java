package com.studyon.quiz.share;

import com.studyon.global.security.LoginMember;
import com.studyon.quiz.share.StudyQuizService.Leaderboard;
import com.studyon.quiz.share.StudyQuizService.ShareRequest;
import com.studyon.quiz.share.StudyQuizService.ShareTarget;
import com.studyon.quiz.share.StudyQuizService.SharedQuiz;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Study Quiz", description = "문제집을 스터디에 공유하고 함께 풀기")
@RestController
@RequiredArgsConstructor
public class StudyQuizController {

    private final StudyQuizService service;

    @Operation(summary = "스터디에 공유된 문제집", description = "푼 사람 수, 평균(첫 도전), 내 점수")
    @GetMapping("/api/studies/{studyId}/quizzes")
    public List<SharedQuiz> list(@LoginMember Long memberId, @PathVariable Long studyId) {
        return service.list(memberId, studyId);
    }

    @Operation(summary = "문제집 공유", description = "내가 만든 문제집을 내가 가입한 스터디에. 스터디원에게 알림")
    @PostMapping("/api/studies/{studyId}/quizzes")
    @ResponseStatus(HttpStatus.CREATED)
    public SharedQuiz share(@LoginMember Long memberId, @PathVariable Long studyId, @Valid @RequestBody ShareRequest request) {
        return service.share(memberId, studyId, request);
    }

    @Operation(summary = "공유 해제", description = "공유한 사람 또는 스터디장")
    @DeleteMapping("/api/studies/{studyId}/quizzes/{quizId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unshare(@LoginMember Long memberId, @PathVariable Long studyId, @PathVariable Long quizId) {
        service.unshare(memberId, studyId, quizId);
    }

    @Operation(summary = "함께 푼 순위", description = "첫 도전 점수 순. 문제별 정답률은 직접 푼 사람에게만")
    @GetMapping("/api/studies/{studyId}/quizzes/{quizId}/leaderboard")
    public Leaderboard leaderboard(@LoginMember Long memberId, @PathVariable Long studyId, @PathVariable Long quizId) {
        return service.leaderboard(memberId, studyId, quizId);
    }

    @Operation(summary = "공유할 수 있는 스터디", description = "내가 가입한 스터디와 이미 공유했는지 여부")
    @GetMapping("/api/quizzes/{quizId}/shares")
    public List<ShareTarget> targets(@LoginMember Long memberId, @PathVariable Long quizId) {
        return service.targets(memberId, quizId);
    }
}
