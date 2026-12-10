package com.studyon.studylog.domain;

import java.time.LocalDateTime;

public interface MemberWeekRow {

    Long getMemberId();

    Long getWeekSeconds();

    Long getTodaySeconds();

    LocalDateTime getLastStudiedAt();
}
