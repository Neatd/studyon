package com.studyon.admin.product;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 제품 지표에서 세는 "무엇을 했나". 로그인한 요청의 경로로 정한다.
 * VISIT 는 무엇이든 요청한 날, 나머지는 조회(GET)가 아닌 실제 행동(기록 저장·질문·풀이·참여…)을 한 날.
 */
public enum ActivityFeature {
    VISIT("방문", null),
    FOCUS("집중 타이머", Pattern.compile("^/api/study-logs(/.*)?$")),
    TOGETHER("함께 집중", Pattern.compile("^/api/studies/[^/]+/together(/.*)?$")),
    REVIEW("문제·카드 복습", Pattern.compile("^/api/(quizzes|flashcards)(/.*)?$|^/api/(notebooks|studies)/[^/]+/(quizzes|flashcards)(/.*)?$")),
    NOTEBOOK("AI 노트북", Pattern.compile("^/api/notebooks(/.*)?$")),
    STUDY("스터디·게시판", Pattern.compile("^/api/(studies|posts|invites)(/.*)?$")),
    PLAN("계획·시험", Pattern.compile("^/api/(planner|exams|subjects)(/.*)?$"));

    private final String label;
    private final Pattern path;

    ActivityFeature(String label, Pattern path) {
        this.label = label;
        this.path = path;
    }

    public String label() {
        return label;
    }

    /** 위에서부터 처음 맞는 것 (함께 집중·복습이 스터디·노트북보다 먼저). 조회나 해당 없는 경로는 없음 */
    public static Optional<ActivityFeature> of(String method, String path) {
        if (method == null || path == null || "GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method)
                || "OPTIONS".equalsIgnoreCase(method)) {
            return Optional.empty();
        }
        for (ActivityFeature f : values()) {
            if (f.path != null && f.path.matcher(path).matches()) {
                return Optional.of(f);
            }
        }
        return Optional.empty();
    }
}
