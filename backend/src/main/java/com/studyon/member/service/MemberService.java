package com.studyon.member.service;

import com.studyon.ai.AiUsageRepository;
import com.studyon.auth.domain.RefreshTokenRepository;
import com.studyon.auth.security.KnownDeviceRepository;
import com.studyon.auth.security.RecoveryCodeRepository;
import com.studyon.auth.password.PasswordResetTokenRepository;
import com.studyon.coach.domain.CoachReportRepository;
import com.studyon.flashcard.service.FlashcardService;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.game.MemberBadgeRepository;
import com.studyon.game.StudyChallengeRepository;
import com.studyon.member.domain.Member;
import com.studyon.member.domain.MemberRepository;
import com.studyon.member.domain.Terms;
import com.studyon.member.dto.MemberDtos.ChangePasswordRequest;
import com.studyon.member.dto.MemberDtos.ConsentRequest;
import com.studyon.member.dto.MemberDtos.MemberResponse;
import com.studyon.member.dto.MemberDtos.UpdateGoalRequest;
import com.studyon.member.dto.MemberDtos.UpdateProfileRequest;
import com.studyon.notebook.service.NotebookService;
import com.studyon.notification.domain.NotificationRepository;
import com.studyon.planner.StudyPlanRepository;
import com.studyon.post.domain.PostRepository;
import com.studyon.push.PushSubscriptionRepository;
import com.studyon.quiz.service.QuizService;
import com.studyon.quiz.share.StudyQuizRepository;
import com.studyon.report.domain.ReportRepository;
import com.studyon.study.domain.Study;
import com.studyon.study.domain.StudyMemberRepository;
import com.studyon.study.domain.StudyRepository;
import com.studyon.studylog.domain.StudyLogRepository;
import com.studyon.subject.domain.ExamRepository;
import com.studyon.subject.domain.SubjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberService {

    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final RecoveryCodeRepository recoveryCodeRepository;
    private final KnownDeviceRepository knownDeviceRepository;
    private final CoachReportRepository coachReportRepository;
    private final StudyRepository studyRepository;
    private final StudyMemberRepository studyMemberRepository;
    private final PostRepository postRepository;
    private final StudyLogRepository studyLogRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final SubjectRepository subjectRepository;
    private final ExamRepository examRepository;
    private final NotificationRepository notificationRepository;
    private final ReportRepository reportRepository;
    private final NotebookService notebookService;
    private final FlashcardService flashcardService;
    private final QuizService quizService;
    private final StudyQuizRepository studyQuizRepository;
    private final StudyPlanRepository studyPlanRepository;
    private final PushSubscriptionRepository pushSubscriptionRepository;
    private final AiUsageRepository aiUsageRepository;
    private final MemberBadgeRepository memberBadgeRepository;
    private final StudyChallengeRepository studyChallengeRepository;

    public MemberResponse me(Long memberId) {
        return MemberResponse.from(getMember(memberId));
    }

    @Transactional
    public MemberResponse updateProfile(Long memberId, UpdateProfileRequest request) {
        Member member = getMember(memberId);
        member.changeProfile(request.nickname().trim(), request.interests());
        return MemberResponse.from(member);
    }

    @Transactional
    public MemberResponse consent(Long memberId, ConsentRequest request) {
        Member member = getMember(memberId);
        member.agreeTerms(Terms.CURRENT_VERSION, LocalDateTime.now(clock), Boolean.TRUE.equals(request.agreeMarketing()));
        return MemberResponse.from(member);
    }

    @Transactional
    public MemberResponse updateGoal(Long memberId, UpdateGoalRequest request) {
        Member member = getMember(memberId);
        member.changeDailyGoal(request.dailyGoalMinutes());
        return MemberResponse.from(member);
    }

    /** 비밀번호 변경 시 모든 기기의 refresh token 을 폐기해 다른 곳의 로그인을 끊는다. */
    @Transactional
    public void changePassword(Long memberId, ChangePasswordRequest request) {
        Member member = getMember(memberId);
        if (!passwordEncoder.matches(request.currentPassword(), member.getPassword())) {
            throw new BusinessException(ErrorCode.WRONG_PASSWORD);
        }
        member.changePassword(passwordEncoder.encode(request.newPassword()));
        refreshTokenRepository.deleteAllByMemberId(memberId);
        passwordResetTokenRepository.deleteAllByMemberId(memberId);
    }

    /**
     * 회원 탈퇴
     * - 다른 멤버가 남아 있는 스터디의 스터디장이면 탈퇴 불가 (스터디가 주인 없이 남는 것 방지)
     * - 혼자 남은 스터디는 함께 삭제, 작성 글/학습 기록/가입 정보는 삭제
     */
    @Transactional
    public void withdraw(Long memberId) {
        Member member = getMember(memberId);
        List<Study> ledStudies = studyRepository.findByLeaderId(memberId);
        if (ledStudies.stream().anyMatch(s -> s.getMemberCount() > 1)) {
            throw new BusinessException(ErrorCode.LEADER_CANNOT_WITHDRAW);
        }
        List<Long> ledStudyIds = ledStudies.stream().map(Study::getId).toList();

        refreshTokenRepository.deleteAllByMemberId(memberId);
        passwordResetTokenRepository.deleteAllByMemberId(memberId);
        recoveryCodeRepository.deleteAllByMemberId(memberId);
        knownDeviceRepository.deleteAllByMemberId(memberId);
        notificationRepository.deleteAllByMemberId(memberId);
        notebookService.deleteAllOf(memberId);      // 노트북·자료·채팅·가이드·문제집 (이벤트로 연쇄 삭제)
        flashcardService.deleteAllOf(memberId);
        quizService.deleteAttemptsOf(memberId);     // 공유받은 문제집에 남긴 풀이
        aiUsageRepository.deleteAllByMemberId(memberId);
        memberBadgeRepository.deleteAllByMemberId(memberId);
        studyChallengeRepository.deleteAllByCreatorId(memberId);
        reportRepository.deleteAllByReporterId(memberId);
        coachReportRepository.deleteAllByMemberId(memberId);
        studyLogRepository.deletePostureIssuesByMemberId(memberId);
        studyLogRepository.deleteAllByMemberId(memberId);
        examRepository.deleteAllByMemberId(memberId);
        studyPlanRepository.deleteAllByMemberId(memberId);
        pushSubscriptionRepository.deleteAllByMemberId(memberId);
        subjectRepository.deleteAllByMemberId(memberId);
        postRepository.deleteAllByAuthorId(memberId);
        for (Long studyId : ledStudyIds) {
            postRepository.deleteAllByStudyId(studyId);
            studyQuizRepository.deleteAllByStudyId(studyId);
            studyChallengeRepository.deleteAllByStudyId(studyId);
            studyLogRepository.detachStudy(studyId);
            studyMemberRepository.deleteAllByStudyId(studyId);
            studyRepository.deleteById(studyId);
        }
        // 가입했던 다른 스터디들의 인원 수 감소
        studyRepository.decreaseMemberCountOfJoinedStudies(memberId);
        studyMemberRepository.deleteAllByMemberId(memberId);

        memberRepository.delete(memberRepository.findById(member.getId()).orElseThrow());
    }

    private Member getMember(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
    }
}
