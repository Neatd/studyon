package com.studyon.admin;

import java.time.LocalDate;

public interface DailyLearningRow {

    LocalDate getDay();

    Long getLearners();

    Long getSessions();

    Long getFocusSeconds();

    Double getPostureScore();
}
