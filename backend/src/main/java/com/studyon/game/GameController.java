package com.studyon.game;

import com.studyon.game.ChallengeService.ChallengeView;
import com.studyon.game.ChallengeService.CreateRequest;
import com.studyon.game.GameService.League;
import com.studyon.game.GameService.Profile;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Game", description = "레벨·배지·주간 리그·스터디 챌린지")
@RestController
@RequiredArgsConstructor
public class GameController {

    private final GameService gameService;
    private final ChallengeService challengeService;

    @Operation(summary = "내 레벨·배지·이번 주 요약", description = "새로 받은 배지가 있으면 저장하고 알림 (newlyEarned)")
    @GetMapping("/api/game/me")
    public Profile me(@LoginMember Long memberId) {
        return gameService.profile(memberId);
    }

    @Operation(summary = "주간 XP 리그", description = "studyId 가 없으면 전체(60초 캐시), 있으면 그 스터디 멤버끼리. 월요일 0시에 새로 시작")
    @GetMapping("/api/game/league")
    public League league(@LoginMember Long memberId, @RequestParam(required = false) Long studyId) {
        return gameService.league(memberId, studyId);
    }

    @Operation(summary = "스터디 챌린지", description = "진행 중 + 끝난 지 7일 이내. 멤버별 진행도")
    @GetMapping("/api/studies/{studyId}/challenges")
    public List<ChallengeView> challenges(@LoginMember Long memberId, @PathVariable Long studyId) {
        return challengeService.list(memberId, studyId);
    }

    @Operation(summary = "챌린지 열기", description = "스터디원 누구나, 진행 중 3개까지, 1~30일. 스터디원에게 알림")
    @PostMapping("/api/studies/{studyId}/challenges")
    @ResponseStatus(HttpStatus.CREATED)
    public ChallengeView create(@LoginMember Long memberId, @PathVariable Long studyId, @Valid @RequestBody CreateRequest request) {
        return challengeService.create(memberId, studyId, request);
    }

    @Operation(summary = "챌린지 삭제", description = "만든 사람 또는 스터디장")
    @DeleteMapping("/api/studies/{studyId}/challenges/{challengeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@LoginMember Long memberId, @PathVariable Long studyId, @PathVariable Long challengeId) {
        challengeService.delete(memberId, studyId, challengeId);
    }
}
