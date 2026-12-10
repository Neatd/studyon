package com.studyon.subject.dto;

import com.studyon.subject.domain.Exam;
import com.studyon.subject.domain.Subject;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

public final class SubjectDtos {

    private SubjectDtos() {
    }

    public record SubjectRequest(
            @NotBlank @Size(max = 30) String name,
            @NotBlank @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "색상은 #RRGGBB 형식이어야 합니다.") String color
    ) {
    }

    public record SubjectResponse(Long id, String name, String color) {
        public static SubjectResponse from(Subject s) {
            return new SubjectResponse(s.getId(), s.getName(), s.getColor());
        }
    }

    /** 과목별 공부 시간. subjectId 가 null 인 행은 "과목 없음" */
    public record SubjectFocus(Long subjectId, String name, String color, long focusSeconds, long sessions, int percent) {
    }

    public record SubjectStats(int days, long totalSeconds, List<SubjectFocus> subjects) {
    }

    public record ExamRequest(
            @NotBlank @Size(max = 50) String title,
            @NotNull LocalDate examDate,
            Long subjectId
    ) {
    }

    /** dDay: 시험까지 남은 날 (0 이면 오늘이 시험일) */
    public record ExamResponse(Long id, String title, LocalDate examDate, Long subjectId, long dDay) {
        public static ExamResponse of(Exam exam, LocalDate today) {
            return new ExamResponse(exam.getId(), exam.getTitle(), exam.getExamDate(), exam.getSubjectId(),
                    ChronoUnit.DAYS.between(today, exam.getExamDate()));
        }
    }
}
