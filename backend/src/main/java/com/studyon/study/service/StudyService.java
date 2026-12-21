package com.studyon.study.service;

import com.studyon.game.StudyChallengeRepository;
import com.studyon.global.common.PageResponse;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.member.domain.Category;
import com.studyon.member.domain.Member;
import com.studyon.member.domain.MemberRepository;
import com.studyon.notification.service.NotificationEvents.StudyJoined;
import com.studyon.post.domain.PostRepository;
import com.studyon.quiz.share.StudyQuizRepository;
import com.studyon.study.domain.Study;
import com.studyon.study.domain.StudyMember;
import com.studyon.study.domain.StudyMemberRepository;
import com.studyon.study.domain.StudyRepository;
import com.studyon.study.domain.StudyRole;
import com.studyon.study.dto.StudyDtos.InviteCodeResponse;
import com.studyon.study.dto.StudyDtos.RecommendedStudy;
import com.studyon.study.dto.StudyDtos.StudyDetail;
import com.studyon.study.dto.StudyDtos.StudyMemberResponse;
import com.studyon.study.dto.StudyDtos.StudyRequest;
import com.studyon.study.dto.StudyDtos.StudySummary;
import com.studyon.studylog.domain.StudyActivityRow;
import com.studyon.studylog.domain.StudyLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudyService {

    private final StudyRepository studyRepository;
    private final StudyMemberRepository studyMemberRepository;
    private final StudyQuizRepository studyQuizRepository;
    private final StudyChallengeRepository studyChallengeRepository;
    private final MemberRepository memberRepository;
    private final PostRepository postRepository;
    private final StudyLogRepository studyLogRepository;
    private final StudyAccess studyAccess;
    private static final int CANDIDATE_LIMIT = 200;

    private final Clock clock;
    private final ApplicationEventPublisher events;

    @Transactional
    public StudyDetail create(Long memberId, StudyRequest request) {
        Member leader = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        Study study = studyRepository.save(new Study(
                request.name().trim(), request.description().trim(), request.category(), request.maxMembers(), leader));

        // 개설자는 자동으로 스터디장으로 가입
        study.increaseMemberCount();
        studyMemberRepository.save(new StudyMember(study, leader, StudyRole.LEADER, LocalDateTime.now(clock)));
        return StudyDetail.of(study, StudyRole.LEADER);
    }

    public PageResponse<StudySummary> search(Category category, String keyword, Pageable pageable) {
        String normalized = StringUtils.hasText(keyword) ? keyword.trim() : null;
        return PageResponse.of(studyRepository.search(category, normalized, pageable), StudySummary::from);
    }

    public PageResponse<StudySummary> recruiting(Long memberId, Pageable pageable) {
        return PageResponse.of(studyRepository.findRecruiting(memberId, pageable), StudySummary::from);
    }

    public PageResponse<StudySummary> myStudies(Long memberId, Pageable pageable) {
        return PageResponse.of(studyMemberRepository.findByMemberId(memberId, pageable),
                sm -> StudySummary.from(sm.getStudy()));
    }

    public StudyDetail getDetail(Long studyId, Long memberIdOrNull) {
        Study study = studyRepository.findWithLeaderById(studyId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDY_NOT_FOUND));
        StudyRole myRole = memberIdOrNull == null ? null
                : studyMemberRepository.findByStudyIdAndMemberId(studyId, memberIdOrNull)
                .map(StudyMember::getRole)
                .orElse(null);
        if (study.isHidden() && myRole == null) {
            throw new BusinessException(ErrorCode.STUDY_NOT_FOUND); // 숨긴 스터디는 기존 멤버만 볼 수 있다
        }
        return StudyDetail.of(study, myRole);
    }

    public List<StudyMemberResponse> members(Long studyId) {
        if (!studyRepository.existsById(studyId)) {
            throw new BusinessException(ErrorCode.STUDY_NOT_FOUND);
        }
        return studyMemberRepository.findByStudyIdOrderByJoinedAtAsc(studyId).stream()
                .map(StudyMemberResponse::from)
                .toList();
    }

    @Transactional
    public StudyDetail update(Long studyId, Long memberId, StudyRequest request) {
        Study study = studyAccess.requireLeader(studyId, memberId);
        study.update(request.name().trim(), request.description().trim(), request.category(), request.maxMembers());
        return StudyDetail.of(study, StudyRole.LEADER);
    }

    @Transactional
    public void delete(Long studyId, Long memberId) {
        Study study = studyAccess.requireLeader(studyId, memberId);
        postRepository.deleteAllByStudyId(studyId);
        studyQuizRepository.deleteAllByStudyId(studyId);
        studyChallengeRepository.deleteAllByStudyId(studyId);
        studyLogRepository.detachStudy(studyId);
        studyMemberRepository.deleteAllByStudyId(studyId);
        studyRepository.deleteById(study.getId());
    }

    /**
     * 스터디 가입
     * - 스터디 행을 FOR UPDATE 로 잠근 뒤 인원을 확인하므로 동시에 가입해도 정원을 넘지 않는다.
     * - (study_id, member_id) 유니크 제약이 최종 방어선.
     * (기존 코드는 GET /study/join/{id} 로 가입했고, 객체 주소(==) 비교로 중복을 검사해서 중복 가입이 가능했음)
     */
    @Transactional
    public StudyDetail join(Long studyId, Long memberId) {
        Study study = studyRepository.findByIdForUpdate(studyId)
                .filter(s -> !s.isHidden())
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDY_NOT_FOUND));
        if (studyMemberRepository.existsByStudyIdAndMemberId(studyId, memberId)) {
            throw new BusinessException(ErrorCode.ALREADY_JOINED);
        }
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));

        study.increaseMemberCount();
        studyMemberRepository.save(new StudyMember(study, member, StudyRole.MEMBER, LocalDateTime.now(clock)));
        events.publishEvent(new StudyJoined(study.getId(), study.getName(), study.getLeader().getId(), member.getNickname()));
        return getDetail(studyId, memberId);
    }

    /**
     * 관심 분야와 최근 활동량으로 고른 추천 스터디.
     * 후보는 최근 만든 가입 가능 스터디 최대 200개 (스터디 수가 아주 많아지면 카테고리별 후보 조회로 바꾼다)
     */
    public List<RecommendedStudy> recommended(Long memberId, int limit) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        List<Study> candidates = studyRepository.findJoinableCandidates(memberId, PageRequest.of(0, CANDIDATE_LIMIT));
        if (candidates.isEmpty()) {
            return List.of();
        }
        LocalDateTime weekAgo = LocalDate.now(clock).minusDays(6).atStartOfDay();
        Map<Long, Long> activity = studyLogRepository.sumByStudies(candidates.stream().map(Study::getId).toList(), weekAgo)
                .stream()
                .collect(Collectors.toMap(StudyActivityRow::getStudyId, StudyActivityRow::getFocusSeconds));
        return StudyRecommender.rank(candidates, member.getInterests(), activity, Math.clamp(limit, 1, 20)).stream()
                .map(sc -> new RecommendedStudy(StudySummary.from(sc.study()), sc.reasons()))
                .toList();
    }

    /** 스터디원이면 누구나 초대 링크를 받을 수 있다 (없으면 이때 만든다) */
    @Transactional
    public InviteCodeResponse inviteCode(Long studyId, Long memberId) {
        Study study = studyAccess.requireMember(studyId, memberId).getStudy();
        if (study.getInviteCode() == null) {
            study.changeInviteCode(newInviteCode());
        }
        return new InviteCodeResponse(study.getInviteCode());
    }

    /** 스터디장만: 새 코드로 바꿔 예전 링크를 무효화 (링크가 원치 않는 곳에 퍼졌을 때) */
    @Transactional
    public InviteCodeResponse regenerateInviteCode(Long studyId, Long memberId) {
        Study study = studyAccess.requireLeader(studyId, memberId);
        study.changeInviteCode(newInviteCode());
        return new InviteCodeResponse(study.getInviteCode());
    }

    public StudySummary findByInviteCode(String code) {
        return StudySummary.from(studyByInvite(code));
    }

    @Transactional
    public StudyDetail joinByInviteCode(String code, Long memberId) {
        return join(studyByInvite(code).getId(), memberId);
    }

    private Study studyByInvite(String code) {
        return studyRepository.findByInviteCode(InviteCodes.normalize(code))
                .filter(study -> !study.isHidden())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_INVITE));
    }

    private String newInviteCode() {
        for (int i = 0; i < 5; i++) {
            String code = InviteCodes.generate();
            if (!studyRepository.existsByInviteCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("초대 코드를 만들지 못했습니다.");
    }

    @Transactional
    public void leave(Long studyId, Long memberId) {
        Study study = studyRepository.findByIdForUpdate(studyId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDY_NOT_FOUND));
        StudyMember membership = studyMemberRepository.findByStudyIdAndMemberId(studyId, memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_STUDY_MEMBER));
        if (membership.isLeader()) {
            throw new BusinessException(ErrorCode.LEADER_CANNOT_LEAVE);
        }
        studyQuizRepository.deleteByStudyIdAndSharedBy(studyId, memberId);
        studyMemberRepository.delete(membership);
        study.decreaseMemberCount();
    }
}
