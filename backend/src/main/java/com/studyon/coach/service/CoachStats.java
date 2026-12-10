package com.studyon.coach.service;

import com.studyon.studylog.domain.PostureIssue;

import java.util.List;

/**
 * 코치에게 넘기는 최근 7일 학습 통계 (숫자만 담는다. 닉네임 같은 사용자 입력은 넣지 않는다)
 *
 * @param dailyMinutes          최근 7일 일별 집중 시간(분), 오래된 날부터
 * @param postureScore          집중 시간 가중평균 자세 점수 (없으면 null)
 * @param previousPostureScore  그 전 7일의 자세 점수 (비교용, 없으면 null)
 * @param bestHour              가장 많이 집중한 시작 시각(0~23시), 기록이 없으면 null
 */
public record CoachStats(
        long totalFocusMinutes,
        long previousTotalFocusMinutes,
        int studyDays,
        int sessions,
        int averageSessionMinutes,
        int dailyGoalMinutes,
        int goalAchievedDays,
        int currentStreak,
        Integer postureScore,
        Integer previousPostureScore,
        long postureWarnings,
        List<IssueStat> topIssues,
        Integer bestHour,
        List<Long> dailyMinutes
) {

    public record IssueStat(PostureIssue issue, String label, long count) {
    }

    public boolean hasData() {
        return sessions > 0;
    }
}
