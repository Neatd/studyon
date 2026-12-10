package com.studyon.coach.service;

import java.util.List;

/**
 * 코치 리포트 본문 (AI 와 규칙 기반이 같은 형식을 쓴다)
 */
public record CoachAdvice(
        String headline,
        String summary,
        List<String> strengths,
        List<String> improvements,
        List<String> postureTips,
        List<String> nextWeekPlan
) {
}
