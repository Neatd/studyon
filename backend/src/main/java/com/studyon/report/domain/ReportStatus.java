package com.studyon.report.domain;

public enum ReportStatus {
    OPEN,       // 검토 대기
    HIDDEN,     // 운영자가 숨김 처리
    DISMISSED   // 문제없음으로 종료
}
