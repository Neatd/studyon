package com.studyon.studylog.domain;

/** 과목별 집계 결과 (JPA 인터페이스 프로젝션) */
public interface SubjectFocusRow {

    Long getSubjectId();

    Long getFocusSeconds();

    Long getSessions();
}
