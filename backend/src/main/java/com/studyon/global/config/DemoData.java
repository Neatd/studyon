package com.studyon.global.config;

import com.studyon.auth.dto.AuthDtos.SignupRequest;
import com.studyon.auth.service.AuthService;
import com.studyon.member.domain.Category;
import com.studyon.member.domain.Member;
import com.studyon.member.domain.MemberRepository;
import com.studyon.member.domain.Terms;
import com.studyon.notebook.service.NotebookDtos;
import com.studyon.notebook.service.NotebookService;
import com.studyon.study.domain.StudyRepository;
import com.studyon.study.dto.StudyDtos.StudyDetail;
import com.studyon.study.dto.StudyDtos.StudyRequest;
import com.studyon.study.service.StudyService;
import com.studyon.studylog.domain.PostureIssue;
import com.studyon.studylog.domain.StudyLog;
import com.studyon.studylog.domain.StudyLogRepository;
import com.studyon.subject.domain.Exam;
import com.studyon.subject.domain.ExamRepository;
import com.studyon.subject.domain.Subject;
import com.studyon.subject.domain.SubjectRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 데모 데이터 (app.demo.enabled=true 일 때만 동작)
 * - local 프로필: 기본으로 켜짐
 * - 운영: 환경변수 DEMO_DATA=true 로 켜서 면접관이 바로 둘러볼 수 있는 계정을 만든다
 * 로그인: demo@studyon.dev / password1234
 * 이미 데모 계정이 있으면 아무것도 하지 않으므로 재시작해도 중복으로 생기지 않는다.
 * (기존 TestDataInit 은 모든 환경에서 실행되고, 재시작할 때마다 같은 회원이 중복으로 들어갔음)
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "app.demo", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class DemoData implements ApplicationRunner {

    private static final String PASSWORD = "password1234";

    private final AuthService authService;
    private final StudyService studyService;
    private final MemberRepository memberRepository;
    private final StudyRepository studyRepository;
    private final StudyLogRepository studyLogRepository;
    private final SubjectRepository subjectRepository;
    private final ExamRepository examRepository;
    private final NotebookService notebookService;
    private final Clock clock;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        var existing = memberRepository.findByEmail("demo@studyon.dev");
        if (existing.isPresent()) {
            // 이미 만들어진 데모 계정에도 나중에 추가된 기능의 데모 데이터를 채운다
            Member demo = existing.get();
            if (!demo.hasAgreedTerms(Terms.CURRENT_VERSION)) {
                // 약관 기능보다 먼저 만든 데모 계정이 방문자마다 동의 화면에 걸리지 않도록
                demo.agreeTerms(Terms.CURRENT_VERSION, LocalDateTime.now(clock), false);
            }
            ensureSubjects(demo.getId());
            ensureNotebook(demo.getId());
            return;
        }
        Long demo = authService.signup(SignupRequest.agreed("demo@studyon.dev", PASSWORD, "데모유저", Set.of(Category.IT_PROGRAMMING))).id();
        Long kim = authService.signup(SignupRequest.agreed("kim@studyon.dev", PASSWORD, "김코딩", Set.of(Category.CAREER))).id();
        Long lee = authService.signup(SignupRequest.agreed("lee@studyon.dev", PASSWORD, "이알고", Set.of(Category.ACADEMICS))).id();

        StudyDetail algo = studyService.create(kim, new StudyRequest("매일 알고리즘 1문제", "백준/프로그래머스 하루 한 문제 풀고 인증해요.", Category.IT_PROGRAMMING, 8));
        StudyDetail toeic = studyService.create(lee, new StudyRequest("토익 900 목표반", "주 3회 캠스터디 + 모의고사 리뷰", Category.ACADEMICS, 6));
        studyService.create(kim, new StudyRequest("면접 스터디", "CS 질문 돌아가며 답변하기", Category.CAREER, 4));
        studyService.create(demo, new StudyRequest("새벽 6시 기상 스터디", "기상 인증 후 1시간 공부", Category.LIFE, 10));

        studyService.join(algo.id(), demo);
        studyService.join(toeic.id(), kim);

        LocalDateTime now = LocalDateTime.now(clock);
        // 회원, 스터디, 며칠 전, 집중 초, 자세 경고, 자세 점수, 주로 나온 자세 문제
        List<Object[]> logs = List.of(
                new Object[]{demo, algo.id(), 0, 3600, 2, 88, PostureIssue.HEAD_DOWN},
                new Object[]{demo, null, 1, 5400, 5, 71, PostureIssue.HEAD_DOWN},
                new Object[]{demo, algo.id(), 2, 2700, 1, 93, PostureIssue.SHOULDER_TILT},
                new Object[]{demo, null, 4, 4200, 4, 76, PostureIssue.TOO_CLOSE},
                new Object[]{kim, algo.id(), 0, 7200, 3, 85, PostureIssue.SLOUCH},
                new Object[]{kim, toeic.id(), 3, 4800, 0, 97, PostureIssue.HEAD_SIDE},
                new Object[]{lee, toeic.id(), 0, 6000, 4, 79, PostureIssue.HEAD_DOWN});
        for (Object[] l : logs) {
            LocalDateTime start = now.minusDays((Integer) l[2]).withHour(9).withMinute(0);
            int seconds = (Integer) l[3];
            int warnings = (Integer) l[4];
            studyLogRepository.save(new StudyLog(
                    memberRepository.getReferenceById((Long) l[0]),
                    l[1] == null ? null : studyRepository.getReferenceById((Long) l[1]),
                    start, start.plusSeconds(seconds), seconds, warnings, (Integer) l[5],
                    warnings == 0 ? Map.of() : Map.of((PostureIssue) l[6], warnings)));
        }
        ensureSubjects(demo);
        ensureNotebook(demo);
        log.info("데모 데이터 생성 완료 — 로그인: demo@studyon.dev / {}", PASSWORD);
    }

    /** 데모 계정의 과목 / 시험 D-day (과목이 하나도 없을 때만) */
    private void ensureSubjects(Long demo) {
        if (subjectRepository.countByMemberId(demo) > 0) {
            return;
        }
        Subject algorithm = subjectRepository.save(new Subject(demo, "알고리즘", "#6366f1"));
        Subject engineer = subjectRepository.save(new Subject(demo, "정보처리기사", "#10b981"));
        subjectRepository.save(new Subject(demo, "토익 RC", "#f59e0b"));
        LocalDate today = LocalDate.now(clock);
        examRepository.save(new Exam(demo, "정보처리기사 필기", today.plusDays(40), engineer.getId()));
        examRepository.save(new Exam(demo, "토익 정기시험", today.plusDays(12), null));

        for (StudyLog entry : studyLogRepository.findByMemberIdAndStartedAtGreaterThanEqual(demo, today.minusYears(1).atStartOfDay())) {
            if (entry.getSubjectId() == null) {
                entry.assignSubject(entry.getStudy() != null ? algorithm.getId() : engineer.getId());
            }
        }
    }

    /** 데모 계정의 AI 노트북 (자료만 넣어 두고, 가이드·문제집은 방문자가 직접 만들어 보게) */
    private void ensureNotebook(Long demo) {
        if (!notebookService.list(demo).isEmpty()) {
            return;
        }
        try {
            String notes = new String(new ClassPathResource("demo/database-notes.txt").getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            Long notebookId = notebookService.create(demo, new NotebookDtos.NotebookRequest("정보처리기사 · 데이터베이스", "💾")).id();
            notebookService.addText(demo, notebookId, "데이터베이스 핵심 정리", notes);
        } catch (IOException e) {
            log.warn("데모 노트북 자료를 읽지 못했습니다", e);
        }
    }
}
