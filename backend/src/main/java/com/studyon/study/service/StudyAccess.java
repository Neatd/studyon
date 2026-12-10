package com.studyon.study.service;

import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.study.domain.Study;
import com.studyon.study.domain.StudyMember;
import com.studyon.study.domain.StudyMemberRepository;
import com.studyon.study.domain.StudyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 스터디 접근 권한 검사를 한 곳에 모아둔다. (게시판, 화상방, 학습 기록에서 공통 사용)
 */
@Component
@RequiredArgsConstructor
public class StudyAccess {

    private final StudyRepository studyRepository;
    private final StudyMemberRepository studyMemberRepository;

    public Study getStudy(Long studyId) {
        return studyRepository.findById(studyId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDY_NOT_FOUND));
    }

    /** 스터디가 존재하고, 회원이 그 스터디의 멤버인지 확인 */
    public StudyMember requireMember(Long studyId, Long memberId) {
        if (!studyRepository.existsById(studyId)) {
            throw new BusinessException(ErrorCode.STUDY_NOT_FOUND);
        }
        return studyMemberRepository.findByStudyIdAndMemberId(studyId, memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_STUDY_MEMBER));
    }

    public Study requireLeader(Long studyId, Long memberId) {
        Study study = getStudy(studyId);
        if (!study.isLeader(memberId)) {
            throw new BusinessException(ErrorCode.NOT_STUDY_LEADER);
        }
        return study;
    }
}
