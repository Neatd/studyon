package com.studyon.subject.service;

import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.studylog.domain.StudyLogRepository;
import com.studyon.studylog.domain.SubjectFocusRow;
import com.studyon.subject.domain.Exam;
import com.studyon.subject.domain.ExamRepository;
import com.studyon.subject.domain.Subject;
import com.studyon.subject.domain.SubjectRepository;
import com.studyon.subject.dto.SubjectDtos.ExamRequest;
import com.studyon.subject.dto.SubjectDtos.ExamResponse;
import com.studyon.subject.dto.SubjectDtos.SubjectFocus;
import com.studyon.subject.dto.SubjectDtos.SubjectRequest;
import com.studyon.subject.dto.SubjectDtos.SubjectResponse;
import com.studyon.subject.dto.SubjectDtos.SubjectStats;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SubjectService {

    static final int MAX_SUBJECTS = 20;
    static final int MAX_UPCOMING_EXAMS = 10;

    private final SubjectRepository subjectRepository;
    private final ExamRepository examRepository;
    private final StudyLogRepository studyLogRepository;
    private final Clock clock;

    public List<SubjectResponse> subjects(Long memberId) {
        return subjectRepository.findByMemberIdOrderByCreatedAtAsc(memberId).stream()
                .map(SubjectResponse::from)
                .toList();
    }

    @Transactional
    public SubjectResponse create(Long memberId, SubjectRequest request) {
        String name = request.name().trim();
        if (subjectRepository.countByMemberId(memberId) >= MAX_SUBJECTS) {
            throw new BusinessException(ErrorCode.SUBJECT_LIMIT);
        }
        if (subjectRepository.existsByMemberIdAndName(memberId, name)) {
            throw new BusinessException(ErrorCode.DUPLICATE_SUBJECT);
        }
        return SubjectResponse.from(subjectRepository.save(new Subject(memberId, name, request.color().toLowerCase())));
    }

    @Transactional
    public SubjectResponse update(Long memberId, Long subjectId, SubjectRequest request) {
        Subject subject = owned(memberId, subjectId);
        String name = request.name().trim();
        if (!subject.getName().equals(name) && subjectRepository.existsByMemberIdAndName(memberId, name)) {
            throw new BusinessException(ErrorCode.DUPLICATE_SUBJECT);
        }
        subject.update(name, request.color().toLowerCase());
        return SubjectResponse.from(subject);
    }

    /** 과목을 지워도 공부 기록은 남는다 ("과목 없음" 으로 집계) */
    @Transactional
    public void delete(Long memberId, Long subjectId) {
        Subject subject = owned(memberId, subjectId);
        studyLogRepository.detachSubject(subject.getId());
        examRepository.detachSubject(subject.getId());
        subjectRepository.delete(subject);
    }

    /** 최근 N일 과목별 공부 시간 (많은 순) */
    public SubjectStats stats(Long memberId, int days) {
        int safeDays = Math.clamp(days, 1, 365);
        LocalDate today = LocalDate.now(clock);
        List<SubjectFocusRow> rows = studyLogRepository.sumBySubject(memberId, today.minusDays(safeDays - 1L).atStartOfDay());
        Map<Long, Subject> subjects = subjectRepository.findByMemberIdOrderByCreatedAtAsc(memberId).stream()
                .collect(Collectors.toMap(Subject::getId, Function.identity()));
        long total = rows.stream().mapToLong(r -> r.getFocusSeconds() == null ? 0 : r.getFocusSeconds()).sum();

        List<SubjectFocus> result = rows.stream()
                .filter(r -> r.getFocusSeconds() != null && r.getFocusSeconds() > 0)
                .map(r -> {
                    Subject s = r.getSubjectId() == null ? null : subjects.get(r.getSubjectId());
                    int percent = total == 0 ? 0 : (int) Math.round(r.getFocusSeconds() * 100.0 / total);
                    return new SubjectFocus(
                            s == null ? null : s.getId(),
                            s == null ? "과목 없음" : s.getName(),
                            s == null ? "#94a3b8" : s.getColor(),
                            r.getFocusSeconds(), r.getSessions(), percent);
                })
                .sorted(Comparator.comparingLong(SubjectFocus::focusSeconds).reversed())
                .toList();
        return new SubjectStats(safeDays, total, result);
    }

    public List<ExamResponse> upcomingExams(Long memberId) {
        LocalDate today = LocalDate.now(clock);
        return examRepository.findByMemberIdAndExamDateGreaterThanEqualOrderByExamDateAsc(memberId, today).stream()
                .map(e -> ExamResponse.of(e, today))
                .toList();
    }

    @Transactional
    public ExamResponse createExam(Long memberId, ExamRequest request) {
        LocalDate today = LocalDate.now(clock);
        if (request.examDate().isBefore(today)) {
            throw new BusinessException(ErrorCode.EXAM_IN_PAST);
        }
        if (examRepository.countByMemberIdAndExamDateGreaterThanEqual(memberId, today) >= MAX_UPCOMING_EXAMS) {
            throw new BusinessException(ErrorCode.EXAM_LIMIT);
        }
        Long subjectId = request.subjectId() == null ? null : owned(memberId, request.subjectId()).getId();
        Exam exam = examRepository.save(new Exam(memberId, request.title().trim(), request.examDate(), subjectId));
        return ExamResponse.of(exam, today);
    }

    @Transactional
    public void deleteExam(Long memberId, Long examId) {
        examRepository.delete(examRepository.findByIdAndMemberId(examId, memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.EXAM_NOT_FOUND)));
    }

    private Subject owned(Long memberId, Long subjectId) {
        return subjectRepository.findByIdAndMemberId(subjectId, memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SUBJECT_NOT_FOUND));
    }
}
