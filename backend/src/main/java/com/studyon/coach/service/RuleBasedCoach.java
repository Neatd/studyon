package com.studyon.coach.service;

import com.studyon.coach.service.CoachStats.IssueStat;
import com.studyon.studylog.domain.PostureIssue;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 규칙 기반 코치: Gemini 키가 없거나, AI 응답이 실패/부적합할 때 사용하는 결정적(deterministic) 리포트.
 * 같은 통계면 항상 같은 결과가 나와서 테스트하기 쉽다.
 */
@Component
public class RuleBasedCoach {

    static final Map<PostureIssue, String> POSTURE_TIPS = new EnumMap<>(PostureIssue.class);

    static {
        POSTURE_TIPS.put(PostureIssue.HEAD_DOWN, "모니터 윗부분을 눈높이에 맞추고 턱을 살짝 당겨 보세요.");
        POSTURE_TIPS.put(PostureIssue.FORWARD_HEAD, "귀가 어깨 바로 위에 오게 앉고, 벽에 뒤통수를 대고 턱 당기기를 10번 해 보세요.");
        POSTURE_TIPS.put(PostureIssue.SHOULDER_TILT, "턱을 괴거나 다리를 꼬지 않았는지 확인해 보세요.");
        POSTURE_TIPS.put(PostureIssue.HEAD_TILT, "모니터를 몸 정면에 두고 고개를 곧게 세워 보세요.");
        POSTURE_TIPS.put(PostureIssue.HEAD_SIDE, "모니터와 키보드를 몸 정면 가운데에 놓아 보세요.");
        POSTURE_TIPS.put(PostureIssue.TOO_CLOSE, "화면과 50~70cm 거리를 유지해 보세요.");
        POSTURE_TIPS.put(PostureIssue.SLOUCH, "엉덩이를 의자 깊숙이 넣고 등받이에 기대 보세요.");
    }

    public CoachAdvice advise(CoachStats s) {
        List<String> strengths = new ArrayList<>();
        List<String> improvements = new ArrayList<>();
        List<String> postureTips = new ArrayList<>();
        List<String> plan = new ArrayList<>();

        long change = s.totalFocusMinutes() - s.previousTotalFocusMinutes();
        if (s.currentStreak() >= 3) strengths.add(s.currentStreak() + "일 연속으로 공부하고 있어요.");
        if (s.goalAchievedDays() > 0) strengths.add("7일 중 " + s.goalAchievedDays() + "일 목표를 달성했어요.");
        if (change > 0 && s.previousTotalFocusMinutes() > 0) strengths.add("지난주보다 " + change + "분 더 집중했어요.");
        if (s.postureScore() != null && s.postureScore() >= 85) strengths.add("자세 점수 " + s.postureScore() + "점으로 바른 자세를 잘 유지했어요.");
        if (strengths.isEmpty()) strengths.add("이번 주에도 " + s.sessions() + "번 집중 세션을 시작했어요.");

        if (s.studyDays() < 5) improvements.add("이번 주 공부한 날이 " + s.studyDays() + "일이에요. 짧게라도 매일 공부해 보세요.");
        if (s.goalAchievedDays() < 3) improvements.add("하루 목표 " + s.dailyGoalMinutes() + "분이 버겁다면 목표를 조금 낮춰 보세요.");
        if (s.averageSessionMinutes() > 0 && s.averageSessionMinutes() < 25) {
            improvements.add("한 번에 평균 " + s.averageSessionMinutes() + "분 집중했어요. 25분 이상 이어가는 연습을 해 보세요.");
        }
        if (s.postureScore() != null && s.postureScore() < 70) improvements.add("자세 점수가 " + s.postureScore() + "점이에요. 기준 자세를 다시 잡아 보세요.");
        if (improvements.isEmpty()) improvements.add("지금 리듬을 그대로 유지해 보세요.");

        for (IssueStat issue : s.topIssues()) {
            postureTips.add(issue.label() + " " + issue.count() + "회 — " + POSTURE_TIPS.get(issue.issue()));
        }
        if (postureTips.isEmpty()) postureTips.add("집중 모드에서 '바른 자세를 기준으로 잡기'를 하면 더 정확하게 알려드려요.");

        if (s.bestHour() != null) plan.add("가장 집중이 잘 된 " + s.bestHour() + "시 전후에 중요한 공부를 배치해 보세요.");
        plan.add("다음 7일 동안 하루 " + Math.max(10, s.dailyGoalMinutes()) + "분 목표로 " + Math.min(7, s.studyDays() + 1) + "일 이상 공부하기");
        plan.add("50분 집중 후 5분 스트레칭으로 자세를 풀어 주세요.");

        String headline = s.goalAchievedDays() >= 5
                ? "목표를 꾸준히 지키고 있어요! 👏"
                : change > 0 ? "지난주보다 성장하고 있어요" : "작은 습관부터 다시 쌓아 봐요";
        String summary = "최근 7일 동안 " + s.studyDays() + "일, 총 " + s.totalFocusMinutes() + "분 집중했어요"
                + (s.postureScore() != null ? " (자세 점수 " + s.postureScore() + "점)." : ".");

        return new CoachAdvice(headline, summary, limit(strengths), limit(improvements), limit(postureTips), limit(plan));
    }

    private static List<String> limit(List<String> items) {
        return items.size() > 4 ? items.subList(0, 4) : items;
    }
}
