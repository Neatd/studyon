package com.studyon.report.domain;

public enum ReportReason {
    SPAM("광고·도배"),
    ABUSE("욕설·괴롭힘"),
    SEXUAL("음란물"),
    ILLEGAL("불법 정보"),
    OTHER("기타");

    private final String label;

    ReportReason(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
